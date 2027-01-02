package com.homeification.service.operations;

import com.homeification.config.ApiErrors.NotFound;
import com.homeification.config.ApiErrors.Refused;
import com.homeification.model.operations.Calendar;
import com.homeification.model.operations.Installation;
import com.homeification.model.people.DayAway;
import com.homeification.model.projects.Project;
import com.homeification.model.sales.RequestRow;
import com.homeification.model.security.SignedInUser;
import com.homeification.repository.operations.CrewRepository;
import com.homeification.repository.operations.CrewRepository.Member;
import com.homeification.repository.operations.VisitRepository;
import com.homeification.repository.people.DaysAwayRepository;
import com.homeification.repository.projects.ProjectRepository;
import com.homeification.repository.sales.NoteRepository;
import com.homeification.repository.sales.RequestRepository;
import com.homeification.service.security.CustomerAccountService;
import com.homeification.service.shared.StatusService;
import com.homeification.service.shared.Words;
import com.homeification.service.technology.CompanyClock;
import com.homeification.service.technology.EmailService;
import com.homeification.service.technology.HistoryService;
import com.homeification.service.technology.WorkingDays;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The team of an installation: an installation specialist and one more installer. Once the smart
 * devices have arrived, the project specialist schedules the installation, and the installation
 * manager chooses the team. Only people who are not away that day, and not in another home that day,
 * can be chosen. The day before, the customer is told who is coming.
 */
@Service
public class TeamService {

    /** Who chooses the team: the installation manager and the chief of operations. */
    public static final String PLAN = "operations.installations.plan";
    public static final String SEE_CALENDAR = "operations.calendar.see";

    /** The statuses in which the day can still change. */
    public static final List<String> BEFORE_INSTALLING = List.of(StatusService.SIGNED_AND_PAID, StatusService.ORDERED,
            StatusService.SMART_DEVICES_ARRIVED, StatusService.READY_TO_INSTALL);

    /** The team is chosen this many working days before the installation, or it is late. */
    public static final int CHOOSE_WORKING_DAYS_BEFORE = 2;

    private static final String CHIEF_CHOOSES = "The project specialist schedules the installation if it isn't "
            + "scheduled yet. The chief of operations chooses the team with the installation manager, or tells the "
            + "customer that nobody is free.";

    public static final String WHO_IS_COMING = "who-is-coming";

    private static final String SPECIALIST = "installation-specialist";
    private static final int CALENDAR_DAYS = 10;

    private final ProjectRepository projects;
    private final CrewRepository crews;
    private final DaysAwayRepository daysAway;
    private final VisitRepository visits;
    private final RequestRepository requests;
    private final NoteRepository notes;
    private final InstallationService installations;
    private final StatusService statuses;
    private final EmailService emails;
    private final CustomerAccountService accounts;
    private final HistoryService history;
    private final CompanyClock clock;

    public TeamService(ProjectRepository projects, CrewRepository crews, DaysAwayRepository daysAway,
            VisitRepository visits, RequestRepository requests, NoteRepository notes, InstallationService installations,
            StatusService statuses, EmailService emails, CustomerAccountService accounts, HistoryService history, CompanyClock clock) {
        this.projects = projects;
        this.crews = crews;
        this.daysAway = daysAway;
        this.visits = visits;
        this.requests = requests;
        this.notes = notes;
        this.installations = installations;
        this.statuses = statuses;
        this.emails = emails;
        this.accounts = accounts;
        this.history = history;
        this.clock = clock;
    }

    /** Everyone on a project now, with their role on it. */
    public List<Project.Person> people(long projectId) {
        return projects.team(projectId).stream()
                .map(member -> new Project.Person(member.personId(), member.name(), member.role(), member.avatar()))
                .toList();
    }

    /** Everyone who is in a crew that day, with whether they are free, and how full their week is. */
    public List<Project.Candidate> candidates(long projectId, LocalDate day) {
        Map<Long, String> notFree = crews.notFree(day, projectId);
        LocalDate monday = day.with(java.time.DayOfWeek.MONDAY);
        Map<Long, Integer> thatWeek = crews.homes(monday, monday.plusDays(6), projectId);
        return crews.members(day).stream()
                .map(member -> new Project.Candidate(member.id(), member.name(), member.role(), member.crew(),
                        member.leads(), !notFree.containsKey(member.id()), notFree.get(member.id()),
                        thatWeek.getOrDefault(member.id(), 0)))
                .toList();
    }

    /**
     * Chooses the team: an installation specialist, who runs the installation, and one more installer.
     * Only the installation manager or the chief of operations, and only after the project specialist
     * scheduled the installation. The first team makes the request "Ready to install". Choosing the
     * same two again changes nothing. The database itself refuses someone who is in another home that
     * day, or away.
     */
    @Transactional
    public void choose(SignedInUser by, long requestId, Long specialistId, Long installerId) {
        crews.holdPeople(Stream.of(specialistId, installerId).filter(Objects::nonNull).toList());
        if (!requests.hold(requestId)) {
            throw noSuchProject();
        }
        RequestRow request = requests.byId(requestId).orElseThrow(TeamService::noSuchProject);
        Project.Saved project = projects.ofRequest(requestId).filter(open -> open.closedAt() == null)
                .orElseThrow(() -> new Refused("No project specialist has taken this project yet."));
        if (!by.may(PLAN)) {
            throw new Refused("Only the installation manager, or the chief of operations, chooses the team.");
        }
        if (!BEFORE_INSTALLING.contains(request.status())) {
            throw new Refused("The team can't change once the installation has started.");
        }
        boolean first = StatusService.SMART_DEVICES_ARRIVED.equals(request.status());
        if (!first && !StatusService.READY_TO_INSTALL.equals(request.status())) {
            throw new Refused("The smart devices have not arrived yet. The team is chosen after that.");
        }
        if (first && project.teamAskedAt() == null) {
            throw new Refused(project.runByName() + " has not scheduled this installation yet.");
        }
        Installation.Saved installation = installations.of(requestId)
                .orElseThrow(() -> new Refused("This project has no installation day."));
        if (installation.mayMove()) {
            throw new Refused("The customer picks a new day first. Then choose the team for that day.");
        }
        LocalDate day = installation.day();
        if (day.isBefore(clock.today())) {
            throw new Refused("That day is over.");
        }
        if (specialistId == null || installerId == null) {
            throw new Refused("Choose an installation specialist, and one more installer.");
        }
        if (specialistId.equals(installerId)) {
            throw new Refused("Choose two different people.");
        }
        List<Member> crew = crews.members(day);
        Member specialist = in(crew, specialistId);
        Member installer = in(crew, installerId);
        if (!SPECIALIST.equals(specialist.roleKey())) {
            throw new Refused("An installation specialist runs the installation. " + specialist.name() + " is an "
                    + specialist.role().toLowerCase(java.util.Locale.ROOT) + ".");
        }
        Map<Long, String> notFree = crews.notFree(day, project.id());
        for (Member chosen : List.of(specialist, installer)) {
            if (notFree.containsKey(chosen.id())) {
                throw new Refused(chosen.name() + " can't come on " + Words.day(day) + ". " + notFree.get(chosen.id())
                        + ". Choose someone else.");
            }
        }
        List<ProjectRepository.Member> now = projects.team(project.id()).stream()
                .filter(member -> member.day() != null).toList();
        boolean same = now.size() == 2
                && now.stream().anyMatch(m -> m.personId() == specialist.id() && Project.INSTALLATION_SPECIALIST.equals(m.role()))
                && now.stream().anyMatch(m -> m.personId() == installer.id() && Project.INSTALLER.equals(m.role()));
        if (same) {
            return;
        }
        OffsetDateTime at = clock.now();
        now.forEach(member -> projects.removeFromTeam(member.teamId(), at));
        try {
            projects.addToTeam(project.id(), specialist.id(), Project.INSTALLATION_SPECIALIST, day, by.personId(), at);
            projects.addToTeam(project.id(), installer.id(), Project.INSTALLER, day, by.personId(), at);
        } catch (DataIntegrityViolationException e) {
            throw new Refused("One of them was just chosen for another home, or is away that day. Look at the list again.");
        }
        notes.add(request.customerId(), specialist.name() + " and " + installer.name() + " install on " + Words.day(day)
                + ".", by.personId(), at);
        history.record(by, "Chose the team of an installation: " + specialist.name() + " and " + installer.name(),
                record(requestId));
        if (first) {
            statuses.set(requestId, StatusService.READY_TO_INSTALL, StatusService.PICKED_DAY);
        }
        tellWhoIsComing(requests.byId(requestId).orElseThrow(), project, installation);
    }

    private static Member in(List<Member> crew, long personId) {
        return crew.stream().filter(member -> member.id() == personId).findFirst()
                .orElseThrow(() -> new Refused("Choose people from the installation crews."));
    }

    /**
     * Someone on the team is away. They leave every installation of that day that hasn't started, the
     * project gets a problem, and the installation manager sends someone else. The person and the
     * requests are held first, so an installation that starts at this moment keeps its people.
     */
    @Transactional
    public void isAway(SignedInUser by, long personId, LocalDate day, String reason) {
        OffsetDateTime at = clock.now();
        crews.holdPeople(List.of(personId));
        projects.installingOn(personId, day).forEach(member -> requests.hold(member.requestId()));
        for (ProjectRepository.Member member : projects.installingOn(personId, day)) {
            RequestRow request = requests.byId(member.requestId()).orElseThrow();
            if (!BEFORE_INSTALLING.contains(request.status())) {
                continue;
            }
            projects.removeFromTeam(member.teamId(), at);
            projects.addIssue(member.projectId(), Project.PROBLEM,
                    member.name() + " is away on " + Words.day(day) + ": " + reason + ".",
                    "The installation manager sends someone else. If nobody is free, the customer picks a new day "
                            + "for free, or gets their money back.", null, at);
            notes.add(request.customerId(), member.name() + " can't come on " + Words.day(day)
                    + ". The installation manager sends someone else.", by.personId(), at);
        }
    }

    /**
     * Nobody is free: the installation manager tells the customer. They pick a new day for free on
     * their own page, or cancel and get back everything they paid.
     */
    @Transactional
    public void cannotCome(SignedInUser by, long requestId) {
        if (!requests.hold(requestId)) {
            throw noSuchProject();
        }
        RequestRow request = requests.byId(requestId).orElseThrow(TeamService::noSuchProject);
        if (!BEFORE_INSTALLING.contains(request.status())) {
            throw new Refused(StatusService.isOver(request.status()) ? "This request is closed."
                    : "The installation has started already.");
        }
        Installation.Saved installation = installations.of(requestId)
                .orElseThrow(() -> new Refused("This request has no installation day."));
        if (installation.mayMove()) {
            throw new Refused("The customer was told already, and picks a new day.");
        }
        Optional<Project.Saved> project = projects.ofRequest(requestId);
        long installers = project.map(p -> projects.team(p.id()).stream().filter(m -> m.day() != null).count()).orElse(0L);
        if (installers >= 2) {
            throw new Refused("This installation has its team. Take someone off only when they are away.");
        }
        String day = Words.day(installation.day());
        OffsetDateTime at = clock.now();
        installations.mayMove(installation, "Nobody of our installation team is free on " + day, true);
        project.ifPresent(p -> {
            projects.team(p.id()).stream().filter(m -> m.day() != null)
                    .forEach(m -> projects.removeFromTeam(m.teamId(), at));
            projects.addIssue(p.id(), Project.PROBLEM, "Nobody of the installation team is free on " + day + ".",
                    "The customer picks a new day for free, or gets their money back.", by.personId(), at);
        });
        notes.add(request.customerId(), "Nobody of our installation team is free on " + day
                + ". The customer picks a new day for free, or gets their money back.", by.personId(), at);
        emails.send(request.customerId(), requestId, "cannot-come", null, request.email(), request.firstName(),
                "We can't come on " + day,
                "We're sorry. Someone of our installation team is away, and nobody else is free on " + day
                        + ". Please pick a new day on your page. It costs nothing. If no day suits you, you can cancel "
                        + "on your page, and you get back everything you paid.",
                accounts.pageOf(request.customerId()).orElse(null));
        history.record(by, "Told the customer that nobody is free on " + installation.day(), record(requestId));
    }

    // ------------------------------------------------------------------ the day before

    /**
     * The email "Dana and one more team member will be with you tomorrow, between 9 and 9:30 am.", with
     * the installation specialist's drawn picture. It goes out on the working day before, once for
     * each team: if the team changes after that, the customer is told the new names. Safe to run twice.
     */
    @Transactional
    public void tellWhoIsComing() {
        LocalDate today = clock.today();
        for (Installation.Saved installation : installations.between(today, today.plusDays(4))) {
            RequestRow request = requests.byId(installation.requestId()).orElseThrow();
            projects.ofRequest(request.id()).ifPresent(project -> tellWhoIsComing(request, project, installation));
        }
    }

    private void tellWhoIsComing(RequestRow request, Project.Saved project, Installation.Saved installation) {
        LocalDate today = clock.today();
        LocalDate day = installation.day();
        if (!StatusService.READY_TO_INSTALL.equals(request.status()) || installation.mayMove()
                || today.isBefore(dayBefore(day)) || today.isAfter(day)) {
            return;
        }
        List<ProjectRepository.Member> team = projects.team(project.id());
        Optional<ProjectRepository.Member> specialist = team.stream()
                .filter(member -> Project.INSTALLATION_SPECIALIST.equals(member.role())).findFirst();
        Optional<ProjectRepository.Member> installer = team.stream()
                .filter(member -> Project.INSTALLER.equals(member.role())).findFirst();
        if (specialist.isEmpty() || installer.isEmpty()) {
            return;
        }
        String first = firstName(specialist.get().name());
        String when = when(today, day);
        emails.sendWithPicture(request.customerId(), request.id(), WHO_IS_COMING,
                once(request.id(), day, specialist.get().personId(), installer.get().personId()), request.email(),
                request.firstName(), "We'll be with you " + when,
                sentence(first, when) + " This is " + first + "'s picture, so you know who is at your door.",
                accounts.pageOf(request.customerId()).orElse(null), specialist.get().personId());
    }

    /** The email as the project page shows it: its words, the day it goes out, and when it went. */
    public Optional<Project.Coming> coming(long requestId, long projectId, LocalDate day) {
        List<ProjectRepository.Member> team = projects.team(projectId);
        Optional<ProjectRepository.Member> specialist = team.stream()
                .filter(member -> Project.INSTALLATION_SPECIALIST.equals(member.role())).findFirst();
        Optional<ProjectRepository.Member> installer = team.stream()
                .filter(member -> Project.INSTALLER.equals(member.role())).findFirst();
        if (specialist.isEmpty() || installer.isEmpty() || day == null) {
            return Optional.empty();
        }
        return Optional.of(new Project.Coming(sentence(firstName(specialist.get().name()), "tomorrow"), dayBefore(day),
                emails.sentAt(WHO_IS_COMING, once(requestId, day, specialist.get().personId(),
                        installer.get().personId())).orElse(null)));
    }

    private static String sentence(String firstName, String when) {
        return firstName + " and one more team member will be with you " + when + ", between 9 and 9:30 am.";
    }

    private static String when(LocalDate today, LocalDate day) {
        if (today.equals(day)) {
            return "today";
        }
        return today.plusDays(1).equals(day) ? "tomorrow" : "on " + Words.day(day);
    }

    private static String once(long requestId, LocalDate day, long specialistId, long installerId) {
        return "request " + requestId + " on " + day + " with " + specialistId + " and " + installerId;
    }

    /** The working day before a day. */
    public static LocalDate dayBefore(LocalDate day) {
        LocalDate before = day.minusDays(1);
        while (!WorkingDays.isWorkingDay(before)) {
            before = before.minusDays(1);
        }
        return before;
    }

    private static String firstName(String name) {
        int space = name.indexOf(' ');
        return space < 0 ? name : name.substring(0, space);
    }

    // ------------------------------------------------------------------ the calendar

    /** The next working days: each day's installations and visits, who goes, and who is away. */
    @Transactional(readOnly = true)
    public Calendar calendar(SignedInUser reader) {
        LocalDate today = clock.today();
        List<LocalDate> days = new ArrayList<>();
        LocalDate day = WorkingDays.isWorkingDay(today) ? today : WorkingDays.next(today);
        while (days.size() < CALENDAR_DAYS) {
            days.add(day);
            day = WorkingDays.next(day);
        }
        LocalDate last = days.get(days.size() - 1);
        List<Installation.Saved> booked = installations.between(today, last);
        List<VisitRepository.Listed> visiting = visits.all().stream()
                .filter(visit -> "Booked".equals(visit.state())).toList();
        List<DayAway> away = daysAway.from(today);
        List<Calendar.Day> shown = new ArrayList<>();
        for (LocalDate each : days) {
            shown.add(new Calendar.Day(each,
                    booked.stream().filter(i -> i.day().equals(each)).map(i -> installing(i, reader)).toList(),
                    visiting.stream().filter(v -> v.day().equals(each))
                            .map(v -> new Calendar.Visiting(v.id(), v.customerId(), v.customer(), v.part(), v.whoGoes()))
                            .toList(),
                    away.stream().filter(a -> a.day().equals(each)).toList()));
        }
        return new Calendar(today, shown);
    }

    private Calendar.Installing installing(Installation.Saved installation, SignedInUser reader) {
        RequestRow request = requests.byId(installation.requestId()).orElseThrow();
        Optional<Project.Saved> project = projects.ofRequest(request.id());
        List<Project.Person> team = project.map(p -> people(p.id())).orElse(List.of()).stream()
                .filter(person -> !Project.PROJECT_SPECIALIST.equals(person.role())).toList();
        boolean canChange = project.isPresent() && isOperations(request.status(), project.get());
        boolean needsSomeone = canChange && team.size() < 2;
        boolean mayChoose = canChange && !installation.mayMove() && reader.may(PLAN);
        return new Calendar.Installing(request.id(), request.customerId(), request.customer(), addressOf(request),
                request.status(), team, needsSomeone, installation.mayMove(), installation.moveWhy(), mayChoose,
                needsSomeone && !installation.mayMove() && reader.may(PLAN),
                mayChoose ? candidates(project.get().id(), installation.day()) : List.of());
    }

    /** Whether the team is Operations' to choose now: the installation is scheduled, or it had a team before. */
    private static boolean isOperations(String status, Project.Saved project) {
        return StatusService.READY_TO_INSTALL.equals(status)
                || StatusService.SMART_DEVICES_ARRIVED.equals(status) && project.teamAskedAt() != null;
    }

    // ------------------------------------------------------------------ installations to schedule

    /** The last day to choose the team without being late. */
    public static LocalDate lastDayToChoose(LocalDate day) {
        LocalDate last = day;
        for (int i = 0; i < CHOOSE_WORKING_DAYS_BEFORE; i++) {
            last = dayBefore(last);
        }
        return last;
    }

    /** Whether an installation on this day is late without a team today. */
    public boolean isLateWithoutTeam(LocalDate day) {
        return day != null && !clock.today().isBefore(lastDayToChoose(day));
    }

    /**
     * The installations that wait for their team, the nearest day first: the project specialist
     * scheduled them, or someone left a team that was chosen. One that is late is here even when
     * nobody scheduled it yet, so Operations sees it, and can't choose its team before that.
     */
    @Transactional(readOnly = true)
    public List<Calendar.ToSchedule> toSchedule(SignedInUser reader) {
        List<Calendar.ToSchedule> rows = new ArrayList<>();
        for (Waiting waiting : waiting()) {
            rows.add(new Calendar.ToSchedule(waiting.installation().day(), waiting.project().teamAskedAt(),
                    waiting.project().teamAskedBy(), isLateWithoutTeam(waiting.installation().day()),
                    installing(waiting.installation(), reader)));
        }
        return rows;
    }

    private record Waiting(Project.Saved project, Installation.Saved installation) {
    }

    private List<Waiting> waiting() {
        return projects.open().stream().map(this::waiting).flatMap(Optional::stream).toList();
    }

    /** This project, when its installation waits for a team. */
    private Optional<Waiting> waiting(Project.Saved project) {
        RequestRow request = requests.byId(project.requestId()).orElseThrow();
        Optional<Installation.Saved> installation = installations.of(request.id());
        if (installation.isEmpty() || installation.get().mayMove()) {
            return Optional.empty();
        }
        boolean lateAndNotScheduled = StatusService.SMART_DEVICES_ARRIVED.equals(request.status())
                && isLateWithoutTeam(installation.get().day());
        if (!isOperations(request.status(), project) && !lateAndNotScheduled) {
            return Optional.empty();
        }
        boolean hasTeam = projects.team(project.id()).stream().filter(member -> member.day() != null).count() >= 2;
        return hasTeam ? Optional.empty() : Optional.of(new Waiting(project, installation.get()));
    }

    /**
     * Two working days before an installation, its team must be chosen. When it isn't, the project
     * gets a problem: the project specialist sees it on the project, and the chief of operations
     * sees the installation as late on "Installations to schedule". Safe to run twice.
     */
    @Transactional
    public void sayWhichTeamsAreLate() {
        // By the number of the request: the order in which all work holds several requests.
        for (Waiting found : waiting().stream().sorted(Comparator.comparingLong(each -> each.project().requestId())).toList()) {
            if (newProblem(found).isEmpty()) {
                continue;
            }
            // Another run may be writing the same problem, or a team may be chosen now: hold the request, and look again.
            long requestId = found.project().requestId();
            requests.hold(requestId);
            projects.ofRequest(requestId).filter(project -> project.closedAt() == null).flatMap(this::waiting)
                    .flatMap(this::newProblem).ifPresent(what -> projects.addIssue(found.project().id(), Project.PROBLEM,
                            what, CHIEF_CHOOSES, null, clock.now()));
        }
    }

    /** The problem of an installation that is late without a team, unless its project has or had it. */
    private Optional<String> newProblem(Waiting waiting) {
        LocalDate day = waiting.installation().day();
        if (!isLateWithoutTeam(day) || day.isBefore(clock.today())) {
            return Optional.empty();
        }
        String what = "No team is chosen for the installation on " + Words.day(day) + ", "
                + CHOOSE_WORKING_DAYS_BEFORE + " working days before it.";
        return projects.hadIssue(waiting.project().id(), what) ? Optional.empty() : Optional.of(what);
    }

    private String addressOf(RequestRow request) {
        return requests.addressOf(request.id());
    }

    private static String record(long requestId) {
        return "Request " + requestId;
    }

    private static NotFound noSuchProject() {
        return new NotFound("There is no project with this number.");
    }
}
