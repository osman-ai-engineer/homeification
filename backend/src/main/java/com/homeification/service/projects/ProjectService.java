package com.homeification.service.projects;

import com.homeification.config.ApiErrors.NotFound;
import com.homeification.config.ApiErrors.Refused;
import com.homeification.model.operations.Installation;
import com.homeification.model.operations.Order;
import com.homeification.model.projects.NewProject;
import com.homeification.model.projects.Project;
import com.homeification.model.sales.RequestRow;
import com.homeification.model.sales.Seen;
import com.homeification.model.security.SignedInUser;
import com.homeification.repository.projects.ProjectRepository;
import com.homeification.repository.sales.NoteRepository;
import com.homeification.repository.sales.RequestRepository;
import com.homeification.service.operations.InstallationService;
import com.homeification.service.operations.InstallingService;
import com.homeification.service.operations.OrderService;
import com.homeification.service.operations.TeamService;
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
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Project Management's projects. A request that is signed and paid waits in "New projects" until a
 * project specialist takes it. From then on that person runs it to the last test: orders the smart
 * devices, which Supply Chain then buys, schedules the installation, for which the installation
 * manager then chooses the team, tells the customer when something is late, and keeps the risks and
 * problems. Another project specialist, or the chief, can take over.
 */
@Service
public class ProjectService {

    public static final String SEE_NEW = "projects.new.see";
    public static final String SEE = "projects.see";
    public static final String RUN = "projects.run";

    private final ProjectRepository projects;
    private final RequestRepository requests;
    private final NoteRepository notes;
    private final InstallationService installations;
    private final OrderService orders;
    private final TeamService team;
    private final InstallingService installing;
    private final StatusService statuses;
    private final EmailService emails;
    private final CustomerAccountService accounts;
    private final HistoryService history;
    private final CompanyClock clock;

    public ProjectService(ProjectRepository projects, RequestRepository requests, NoteRepository notes,
            InstallationService installations, OrderService orders, TeamService team, InstallingService installing,
            StatusService statuses, EmailService emails, CustomerAccountService accounts, HistoryService history, CompanyClock clock) {
        this.projects = projects;
        this.requests = requests;
        this.notes = notes;
        this.installations = installations;
        this.orders = orders;
        this.team = team;
        this.installing = installing;
        this.statuses = statuses;
        this.emails = emails;
        this.accounts = accounts;
        this.history = history;
        this.clock = clock;
    }

    public List<NewProject> newOnes() {
        return projects.newOnes();
    }

    // ------------------------------------------------------------------ who runs it

    /** Takes a new project. The first to take it runs it, and from now on has the request. */
    @Transactional
    public void take(SignedInUser by, long requestId) {
        RequestRow request = held(requestId);
        if (by.personId() == null) {
            throw new Refused("Only someone who works here can take a project.");
        }
        Optional<Project.Saved> taken = projects.ofRequest(requestId);
        if (taken.isPresent()) {
            if (taken.get().runBy() == by.personId()) {
                return;
            }
            throw new Refused(taken.get().runByName() + " already has this project.");
        }
        if (!StatusService.SIGNED_AND_PAID.equals(request.status())) {
            throw new Refused("Only a request that is signed and paid becomes a project.");
        }
        OffsetDateTime now = clock.now();
        long project = projects.add(requestId, by.personId(), now);
        projects.addToTeam(project, by.personId(), Project.PROJECT_SPECIALIST, null, by.personId(), now);
        requests.giveTo(requestId, by.personId());
        notes.add(request.customerId(), by.name() + " took the project, and runs it from here.", by.personId(), now);
        history.record(by, "Took a project", record(requestId));
    }

    /** When a colleague is away, another project specialist or the chief takes their project over. */
    @Transactional
    public void takeOver(SignedInUser by, long requestId) {
        RequestRow request = held(requestId);
        Project.Saved project = open(requestId);
        if (by.personId() == null) {
            throw new Refused("Only someone who works here can take a project.");
        }
        if (project.runBy() == by.personId()) {
            return;
        }
        OffsetDateTime now = clock.now();
        projects.team(project.id()).stream().filter(member -> Project.PROJECT_SPECIALIST.equals(member.role()))
                .forEach(member -> projects.removeFromTeam(member.teamId(), now));
        projects.addToTeam(project.id(), by.personId(), Project.PROJECT_SPECIALIST, null, by.personId(), now);
        projects.runBy(project.id(), by.personId());
        // While the installation specialist has the request, in the home, it stays with them.
        if (request.ownerId() != null && request.ownerId() == project.runBy()) {
            requests.giveTo(requestId, by.personId());
        }
        notes.add(request.customerId(), by.name() + " took the project over from " + project.runByName() + ".",
                by.personId(), now);
        history.record(by, "Took a project over from " + project.runByName(), record(requestId));
    }

    // ------------------------------------------------------------------ what the project specialist does

    /** "Order smart devices": asks Supply Chain to place the order. It then shows on their page as an order to place. */
    @Transactional
    public void askForOrder(SignedInUser by, long requestId) {
        RequestRow request = held(requestId);
        Project.Saved project = mine(by, requestId);
        if (project.orderAskedAt() != null) {
            throw new Refused("Supply Chain was asked already.");
        }
        if (!StatusService.SIGNED_AND_PAID.equals(request.status())) {
            throw new Refused("This can't be done while the status is \"" + request.status() + "\".");
        }
        OffsetDateTime now = clock.now();
        projects.orderAsked(project.id(), by.personId(), now);
        notes.add(request.customerId(), "Asked Supply Chain to place the order.", by.personId(), now);
        history.record(by, "Asked Supply Chain to place the order", record(requestId));
    }

    /**
     * "Schedule the installation": once the smart devices have arrived, the job goes to the
     * installation manager, who chooses the team. The request then waits for Operations.
     */
    @Transactional
    public void scheduleInstallation(SignedInUser by, long requestId) {
        RequestRow request = held(requestId);
        Project.Saved project = mine(by, requestId);
        if (project.teamAskedAt() != null) {
            throw new Refused("This installation is scheduled already. The installation manager has it.");
        }
        if (!StatusService.SMART_DEVICES_ARRIVED.equals(request.status())) {
            throw new Refused(List.of(StatusService.SIGNED_AND_PAID, StatusService.ORDERED).contains(request.status())
                    ? "The smart devices have not arrived yet. Schedule the installation after that."
                    : "This can't be done while the status is \"" + request.status() + "\".");
        }
        Installation.Saved installation = installations.of(requestId)
                .orElseThrow(() -> new Refused("This project has no installation day."));
        if (installation.mayMove()) {
            throw new Refused("The customer picks a new day first. Then schedule the installation.");
        }
        OffsetDateTime now = clock.now();
        projects.teamAsked(project.id(), by.personId(), now);
        statuses.set(requestId, StatusService.SMART_DEVICES_ARRIVED, StatusService.OPERATIONS);
        notes.add(request.customerId(), "Scheduled the installation on " + Words.day(installation.day())
                + ". The installation manager chooses the team.", by.personId(), now);
        history.record(by, "Scheduled an installation: the installation manager chooses the team", record(requestId));
    }

    /**
     * "The order is late, or a smart device is missing: Elena tells Maya, and she picks a new day for free."
     * The customer gets an email, and picks the new day on their own page.
     */
    @Transactional
    public void orderLate(SignedInUser by, long requestId, String typed) {
        RequestRow request = held(requestId);
        Project.Saved project = mine(by, requestId);
        if (!StatusService.ORDERED.equals(request.status())) {
            throw new Refused(List.of(StatusService.SMART_DEVICES_ARRIVED, StatusService.READY_TO_INSTALL)
                    .contains(request.status())
                    ? "Every smart device of this order has arrived."
                    : "This can't be done while the status is \"" + request.status() + "\".");
        }
        Installation.Saved installation = installations.of(requestId)
                .orElseThrow(() -> new Refused("This project has no installation day."));
        if (installation.mayMove()) {
            throw new Refused("The customer was told already, and picks a new day.");
        }
        String what = Words.tidy(typed);
        if (what == null) {
            throw new Refused("Write what is late or missing. The customer reads it.");
        }
        if (what.length() > 300) {
            throw new Refused("Please keep it under 300 letters.");
        }
        String day = Words.day(installation.day());
        OffsetDateTime now = clock.now();
        installations.mayMove(installation, "The order is late: " + what, false);
        projects.team(project.id()).stream().filter(member -> member.day() != null)
                .forEach(member -> projects.removeFromTeam(member.teamId(), now));
        projects.addIssue(project.id(), Project.PROBLEM, "The order is late: " + what + ".",
                "The customer picks a new day for free.", by.personId(), now);
        notes.add(request.customerId(), "The order is late: " + what + ". We told the customer, who picks a new day "
                + "for free.", by.personId(), now);
        emails.send(request.customerId(), requestId, "order-late", null, request.email(), request.firstName(),
                "Your order is late. Please pick a new day",
                "We're sorry. Part of your order is late: " + what + ". We can't install on " + day
                        + ". Please pick a new day on your page. It costs nothing.",
                accounts.pageOf(request.customerId()).orElse(null));
        history.record(by, "Told the customer that the order is late: " + what, record(requestId));
    }

    /** Adds a risk or a problem: what it is, and what we do about it. */
    @Transactional
    public void addIssue(SignedInUser by, long requestId, String kind, String typedWhat, String typedDo) {
        held(requestId);
        Project.Saved project = mine(by, requestId);
        if (!Project.RISK.equals(kind) && !Project.PROBLEM.equals(kind)) {
            throw new Refused("Choose: a risk, or a problem.");
        }
        String what = Words.tidy(typedWhat);
        String whatWeDo = Words.tidy(typedDo);
        if (what == null) {
            throw new Refused("Write what the " + kind.toLowerCase(java.util.Locale.ROOT) + " is.");
        }
        if (whatWeDo == null) {
            throw new Refused("Write what we do about it.");
        }
        if (what.length() > 500 || whatWeDo.length() > 500) {
            throw new Refused("Please keep each answer under 500 letters.");
        }
        projects.addIssue(project.id(), kind, what, whatWeDo, by.personId(), clock.now());
        history.record(by, "Added a " + kind.toLowerCase(java.util.Locale.ROOT) + " to a project: " + what,
                record(requestId));
    }

    @Transactional
    public void solveIssue(SignedInUser by, long requestId, long issueId) {
        held(requestId);
        Project.Saved project = mine(by, requestId);
        if (!projects.solveIssue(project.id(), issueId, by.personId(), clock.now())) {
            throw new Refused("This is solved already, or it isn't on this project. Look at the page again.");
        }
        history.record(by, "Marked a risk or a problem of a project as solved", record(requestId));
    }

    /**
     * Closes a project. Only once the request is "Finished": the customer signed the test list. A
     * last payment that is still open is Finance's, and holds nothing up here.
     */
    @Transactional
    public void close(SignedInUser by, long requestId) {
        RequestRow request = held(requestId);
        mine(by, requestId);
        if (!StatusService.FINISHED.equals(request.status())) {
            throw new Refused("A project closes once the customer has signed the test list. This request is \"" + request.status() + "\".");
        }
        OffsetDateTime now = clock.now();
        projects.closeFinished(requestId, now, by.personId());
        notes.add(request.customerId(), "Closed the project: everything is installed, tested and signed.",
                by.personId(), now);
        history.record(by, "Closed a project", record(requestId));
    }

    // ------------------------------------------------------------------ the pages

    /** Every project that is not closed, with what is due, the reader's own first. */
    @Transactional(readOnly = true)
    public List<Project.Listed> list(SignedInUser reader) {
        List<Project.Listed> rows = new ArrayList<>();
        for (Project.Saved project : projects.open()) {
            RequestRow request = requests.byId(project.requestId()).orElseThrow();
            Optional<Installation.Saved> installation = installations.of(request.id());
            Due due = due(request, project, installation, orders.ofRequest(request.id()));
            rows.add(new Project.Listed(request.id(), request.customerId(), request.customer(),
                    requests.addressOf(request.id()), request.status(),
                    StatusService.waitingFor(request.waitingFor(), request.firstName()),
                    installation.map(Installation.Saved::day).orElse(null), project.runByName(),
                    yours(reader, project), due.what(), due.late()));
        }
        rows.sort((a, b) -> Boolean.compare(b.yours(), a.yours()));
        return rows;
    }

    /** The project of a request, as this reader sees it. Nothing before a project specialist took it. */
    public Optional<Project.View> of(long requestId, SignedInUser reader) {
        return projects.ofRequest(requestId).map(project -> view(project, reader));
    }

    @Transactional(readOnly = true)
    public Project.View page(long requestId, SignedInUser reader) {
        return of(requestId, reader).orElseThrow(ProjectService::noSuchProject);
    }

    private Project.View view(Project.Saved project, SignedInUser reader) {
        long requestId = project.requestId();
        RequestRow request = requests.byId(requestId).orElseThrow();
        Optional<Installation.Saved> installation = installations.of(requestId);
        LocalDate day = installations.newestDay(requestId);
        Optional<Order.OnRecord> order = orders.ofRequest(requestId);
        List<Project.Person> people = team.people(project.id());
        boolean open = project.closedAt() == null;
        boolean mayMove = open && installation.map(Installation.Saved::mayMove).orElse(false);
        boolean yours = yours(reader, project);
        Due due = open ? due(request, project, installation, order) : new Due(null, false);
        // A closed project still shows the email that went out. One that never went out is not coming any more.
        Optional<Project.Coming> coming = team.coming(requestId, project.id(), day)
                .filter(email -> open || email.sentAt() != null);

        List<String> actions = new ArrayList<>();
        if (open && reader != null) {
            if (reader.may(RUN)) {
                if (!yours) {
                    actions.add("take-over");
                } else {
                    if (StatusService.SIGNED_AND_PAID.equals(request.status()) && project.orderAskedAt() == null) {
                        actions.add("ask-for-order");
                    }
                    if (StatusService.ORDERED.equals(request.status()) && !mayMove) {
                        actions.add("order-late");
                    }
                    if (StatusService.SMART_DEVICES_ARRIVED.equals(request.status()) && project.teamAskedAt() == null
                            && !mayMove && installation.isPresent()) {
                        actions.add("schedule-installation");
                    }
                    actions.add("issues");
                    if (StatusService.FINISHED.equals(request.status())) {
                        actions.add("close");
                    }
                }
            }
        }
        return new Project.View(requestId, request.customerId(), request.customer(), requests.addressOf(requestId),
                request.phone(), request.status(), StatusService.waitingFor(request.waitingFor(), request.firstName()),
                day, mayMove, mayMove ? installation.get().moveWhy() : null, project.runByName(), yours,
                project.startedAt(), project.closedAt(), due.what(), due.late(),
                plan(request, project, installation, order, people, coming), people, projects.issues(project.id()),
                project.orderAskedAt(), order.orElse(null), installing.installed(requestId),
                installing.extras(requestId), installing.lastPaymentCents(requestId), coming.orElse(null), actions,
                new Seen(request.statusId(), request.calls()), project.teamAskedAt());
    }

    private static boolean yours(SignedInUser reader, Project.Saved project) {
        return reader != null && reader.personId() != null && reader.personId() == project.runBy();
    }

    /** What is due on a project, and whether it is late. */
    private record Due(String what, boolean late) {
    }

    private Due due(RequestRow request, Project.Saved project, Optional<Installation.Saved> installation,
            Optional<Order.OnRecord> order) {
        LocalDate today = clock.today();
        LocalDate day = installation.map(Installation.Saved::day).orElse(null);
        boolean mayMove = installation.map(Installation.Saved::mayMove).orElse(false);
        boolean hasTeam = projects.team(project.id()).stream().filter(member -> member.day() != null).count() >= 2;
        boolean dayIsNear = day != null && !today.isBefore(TeamService.dayBefore(day));
        boolean teamIsLate = team.isLateWithoutTeam(day);
        switch (request.status()) {
            case StatusService.SIGNED_AND_PAID -> {
                if (project.orderAskedAt() == null) {
                    boolean late = WorkingDays.between(dayOf(project.startedAt()), today) >= 1;
                    return new Due("Order smart devices", late);
                }
                return new Due("Wait for Supply Chain to place the order", false);
            }
            case StatusService.ORDERED -> {
                if (mayMove) {
                    return new Due("Wait for the customer to pick a new day", false);
                }
                // The smart devices have to be here before the day. The day before is the last moment to say so.
                if (dayIsNear) {
                    return new Due("The order is late: tell the customer", true);
                }
                return new Due("Wait for the smart devices to arrive", false);
            }
            case StatusService.SMART_DEVICES_ARRIVED -> {
                if (mayMove) {
                    return new Due("Wait for the customer to pick a new day", false);
                }
                if (project.teamAskedAt() == null) {
                    boolean late = teamIsLate || WorkingDays.between(dayOf(request.since()), today) >= 1;
                    return new Due("Schedule the installation", late);
                }
                return new Due("Wait for the installation manager to choose the team", teamIsLate);
            }
            case StatusService.READY_TO_INSTALL -> {
                if (mayMove) {
                    return new Due("Wait for the customer to pick a new day", false);
                }
                if (!hasTeam) {
                    return new Due("Wait for the installation manager to choose the team", teamIsLate);
                }
                return new Due("Wait for the installation on " + Words.day(day), false);
            }
            case StatusService.INSTALLING -> {
                return new Due("The installation specialist is in the home", false);
            }
            case StatusService.TESTING -> {
                return new Due("Wait for the customer to test everything", false);
            }
            case StatusService.SOMETHING_TO_FIX -> {
                return new Due("The installation specialist goes back to fix something", false);
            }
            case StatusService.FINISHED -> {
                boolean late = WorkingDays.between(dayOf(request.since()), today) >= 1;
                return new Due("Close the project", late);
            }
            default -> {
                return new Due(null, false);
            }
        }
    }

    /** The plan in five lines: the order, the arrival, the team, the day, and the email to the customer. */
    private static List<Project.Step> plan(RequestRow request, Project.Saved project,
            Optional<Installation.Saved> installation, Optional<Order.OnRecord> order, List<Project.Person> people,
            Optional<Project.Coming> coming) {
        List<Project.Step> steps = new ArrayList<>();
        if (order.isPresent()) {
            steps.add(new Project.Step("The order", "Placed on " + Words.when(order.get().orderedAt()) + " by "
                    + order.get().placedBy(), true));
        } else {
            steps.add(new Project.Step("The order", project.orderAskedAt() == null
                    ? "Not asked for yet" : "Supply Chain was asked on " + Words.when(project.orderAskedAt()), false));
        }
        boolean arrived = order.isPresent() && order.get().arrivedAt() != null;
        if (arrived) {
            steps.add(new Project.Step("The arrival", "Everything arrived on " + Words.when(order.get().arrivedAt()), true));
        } else if (order.isPresent()) {
            long here = order.get().lines().stream().mapToInt(Order.Line::arrived).sum();
            long all = order.get().lines().stream().mapToInt(Order.Line::howMany).sum();
            steps.add(new Project.Step("The arrival", here + " of " + all + " smart devices have arrived", false));
        } else {
            steps.add(new Project.Step("The arrival", "Nothing is ordered yet", false));
        }
        List<Project.Person> installers = people.stream()
                .filter(person -> !Project.PROJECT_SPECIALIST.equals(person.role())).toList();
        steps.add(new Project.Step("The team", installers.size() >= 2
                ? installers.get(0).name() + " and " + installers.get(1).name()
                : installers.size() == 1 ? installers.get(0).name() + ", and one more to choose"
                : project.teamAskedAt() == null ? "Not chosen yet"
                : "The installation manager was asked on " + Words.when(project.teamAskedAt()), installers.size() >= 2));
        boolean started = List.of(StatusService.INSTALLING, StatusService.TESTING, StatusService.SOMETHING_TO_FIX,
                StatusService.FINISHED).contains(request.status());
        if (installation.isEmpty()) {
            steps.add(new Project.Step("The day", "No day", false));
        } else if (installation.get().mayMove() && !started) {
            steps.add(new Project.Step("The day", "The customer picks a new day. It was "
                    + Words.day(installation.get().day()), false));
        } else {
            steps.add(new Project.Step("The day", Words.day(installation.get().day()), started));
        }
        steps.add(new Project.Step("The email to the customer", coming.isEmpty()
                ? "Goes out the working day before, once the team is chosen"
                : coming.get().sentAt() != null ? "Sent on " + Words.when(coming.get().sentAt())
                : "Goes out on " + Words.day(coming.get().sendsOn()), coming.isPresent() && coming.get().sentAt() != null));
        return steps;
    }

    private static LocalDate dayOf(OffsetDateTime moment) {
        return moment.atZoneSameInstant(CompanyClock.ZONE).toLocalDate();
    }

    // ------------------------------------------------------------------ what every action checks

    /** Holds the request until this piece of work is saved, so two people go one after the other. */
    private RequestRow held(long requestId) {
        if (!requests.hold(requestId)) {
            throw noSuchProject();
        }
        return requests.byId(requestId).orElseThrow(ProjectService::noSuchProject);
    }

    private Project.Saved open(long requestId) {
        Project.Saved project = projects.ofRequest(requestId).orElseThrow(ProjectService::noSuchProject);
        if (project.closedAt() != null) {
            throw new Refused("This project is closed. Nothing more can be done with it.");
        }
        return project;
    }

    /** The project, which must be this person's to run. */
    private Project.Saved mine(SignedInUser by, long requestId) {
        Project.Saved project = open(requestId);
        if (by.personId() == null || by.personId() != project.runBy()) {
            throw new Refused(project.runByName() + " runs this project. Take over first.");
        }
        return project;
    }

    private static String record(long requestId) {
        return "Request " + requestId;
    }

    private static NotFound noSuchProject() {
        return new NotFound("There is no project with this number.");
    }
}
