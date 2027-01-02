package com.homeification.service.operations;

import com.homeification.config.ApiErrors.NotFound;
import com.homeification.config.ApiErrors.Refused;
import com.homeification.model.operations.Installation;
import com.homeification.model.operations.Job;
import com.homeification.model.operations.OperationsRequests.PieceEntry;
import com.homeification.model.operations.Order;
import com.homeification.model.product.PriceGuide.Piece;
import com.homeification.model.projects.Project;
import com.homeification.model.sales.HomeCheck.CheckRoom;
import com.homeification.model.sales.Quote;
import com.homeification.model.sales.RequestRow;
import com.homeification.model.sales.Requirements;
import com.homeification.model.sales.Want;
import com.homeification.model.security.SignedInUser;
import com.homeification.repository.operations.OrderRepository;
import com.homeification.repository.operations.OrderRepository.Sold;
import com.homeification.repository.operations.PieceRepository;
import com.homeification.repository.projects.ProjectRepository;
import com.homeification.repository.sales.CallRepository;
import com.homeification.repository.sales.HomeRepository;
import com.homeification.repository.sales.NoteRepository;
import com.homeification.repository.sales.RequestRepository;
import com.homeification.service.product.PriceGuideService;
import com.homeification.service.sales.CallingService;
import com.homeification.service.sales.HomeCheckService;
import com.homeification.service.sales.QuoteService;
import com.homeification.service.sales.RequirementsService;
import com.homeification.service.sales.SigningService;
import com.homeification.service.security.CustomerAccountService;
import com.homeification.service.shared.StatusService;
import com.homeification.service.shared.Words;
import com.homeification.service.technology.CompanyClock;
import com.homeification.service.technology.EmailService;
import com.homeification.service.technology.HistoryService;
import com.homeification.service.technology.WorkingDays;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Installation day. The installation specialist starts when the team arrives, marks each smart device as
 * installed, with its room and what it controls, starting with the hub, and finishes only when every
 * smart device the customer bought is marked or taken out. An extra is added only if the customer says yes
 * in writing on their own page. Then the customer gets the list of things to try.
 */
@Service
public class InstallingService {

    public static final String SEE = "operations.jobs.see";
    public static final String DO = "operations.jobs.do";

    /** What we never do in a home. The Job page shows these to the people who are there. */
    public static final List<String> NEVER = List.of(
            "We never do electrical wiring. Smart plugs go into the outlets the home has, and smart bulbs into its "
                    + "light sockets.",
            "We never ask the customer for their password. They type it themselves.",
            "Sensors only notice movement. They are not cameras, and they record nothing.");

    private static final List<String> ON_THE_PAGE = List.of(StatusService.SIGNED_AND_PAID, StatusService.ORDERED,
            StatusService.SMART_DEVICES_ARRIVED, StatusService.READY_TO_INSTALL, StatusService.INSTALLING,
            StatusService.TESTING,
            StatusService.SOMETHING_TO_FIX, StatusService.FINISHED);
    /** From here on every smart device is in the home, and the customer's page shows them room by room. */
    private static final List<String> INSTALLED = List.of(StatusService.TESTING, StatusService.SOMETHING_TO_FIX,
            StatusService.FINISHED);
    private static final int MOST_OF_AN_EXTRA = 100;

    private final PieceRepository pieces;
    private final OrderRepository orders;
    private final ProjectRepository projects;
    private final RequestRepository requests;
    private final HomeRepository homes;
    private final NoteRepository notes;
    private final CallRepository calls;
    private final InstallationService installations;
    private final TeamService team;
    private final StatusService statuses;
    private final RequirementsService requirements;
    private final PriceGuideService priceGuide;
    private final QuoteService quotes;
    private final HomeCheckService homeCheck;
    private final EmailService emails;
    private final CustomerAccountService accounts;
    private final HistoryService history;
    private final CompanyClock clock;
    private final TestingReader testing;

    public InstallingService(PieceRepository pieces, OrderRepository orders, ProjectRepository projects,
            RequestRepository requests, HomeRepository homes, NoteRepository notes, CallRepository calls,
            InstallationService installations, TeamService team, StatusService statuses,
            RequirementsService requirements, PriceGuideService priceGuide, QuoteService quotes,
            HomeCheckService homeCheck, EmailService emails, CustomerAccountService accounts, HistoryService history,
            CompanyClock clock, TestingReader testing) {
        this.testing = testing;
        this.pieces = pieces;
        this.orders = orders;
        this.projects = projects;
        this.requests = requests;
        this.homes = homes;
        this.notes = notes;
        this.calls = calls;
        this.installations = installations;
        this.team = team;
        this.statuses = statuses;
        this.requirements = requirements;
        this.priceGuide = priceGuide;
        this.quotes = quotes;
        this.homeCheck = homeCheck;
        this.emails = emails;
        this.accounts = accounts;
        this.history = history;
        this.clock = clock;
    }

    // ------------------------------------------------------------------ what the customer bought

    /**
     * What has to be installed, line by line: the smart devices of the signed quote, a switch cover for each
     * sensor, and the extras the customer said yes to, less what was taken out. Each line says how
     * many of it are marked as installed.
     */
    public List<Job.Bought> bought(long requestId) {
        Map<String, String> names = new LinkedHashMap<>();
        Map<String, Integer> howMany = new LinkedHashMap<>();
        for (Sold sold : orders.sold(requestId)) {
            if (!PriceGuideService.INSTALLATION.equals(sold.pieceKey())) {
                count(names, howMany, sold.pieceKey(), sold.piece(), sold.howMany());
            }
        }
        for (Job.Extra extra : pieces.extrasOf(requestId)) {
            if (Job.ADDED.equals(extra.kind()) && Job.YES.equals(extra.answer())) {
                count(names, howMany, extra.pieceKey(), extra.piece(), extra.howMany());
            } else if (Job.TAKEN_OUT.equals(extra.kind())) {
                count(names, howMany, extra.pieceKey(), extra.piece(), -extra.howMany());
            }
        }
        Map<String, Integer> installed = new LinkedHashMap<>();
        for (Job.Piece piece : pieces.ofRequest(requestId)) {
            if (piece.removedAt() == null) {
                installed.merge(piece.pieceKey(), piece.howMany(), Integer::sum);
            }
        }
        List<Job.Bought> lines = new ArrayList<>();
        howMany.forEach((key, many) -> {
            if (many > 0 || installed.getOrDefault(key, 0) > 0) {
                lines.add(new Job.Bought(key, names.get(key), Math.max(0, many), installed.getOrDefault(key, 0)));
            }
        });
        return lines;
    }

    /** A sensor always comes with its switch cover with a button, so the light can still be switched by hand. */
    private static void count(Map<String, String> names, Map<String, Integer> howMany, String key, String name, int many) {
        names.putIfAbsent(key, name);
        howMany.merge(key, many, Integer::sum);
        if (PriceGuideService.SENSOR.equals(key)) {
            names.putIfAbsent(Order.SWITCH_COVER, Order.SWITCH_COVER_NAME);
            howMany.merge(Order.SWITCH_COVER, many, Integer::sum);
        }
    }

    /** The second half, with the extras the customer said yes to, less the smart devices we took out. */
    public long lastPaymentCents(long requestId) {
        long cents = quotes.mine(requestId).map(Quote.Mine::afterTestingCents).orElse(0L);
        for (Job.Extra extra : pieces.extrasOf(requestId)) {
            if (Job.ADDED.equals(extra.kind()) && Job.YES.equals(extra.answer())) {
                cents += extra.totalCents();
            } else if (Job.TAKEN_OUT.equals(extra.kind())) {
                cents -= extra.totalCents();
            }
        }
        return Math.max(0, cents);
    }

    /** A smart device of the price guide, and what the customer was to pay for one of it. */
    record Priced(int pieceId, String piece, long cents) {
    }

    /**
     * The price of a smart device the customer bought: from the signed quote, or from an extra they
     * said yes to. Nothing for what the installation includes, such as the switch covers.
     */
    Optional<Priced> priceOf(long requestId, String pieceKey) {
        Optional<Sold> sold = orders.sold(requestId).stream().filter(each -> each.pieceKey().equals(pieceKey))
                .findFirst();
        if (sold.isPresent()) {
            return sold.map(each -> new Priced(each.pieceId(), each.piece(), each.priceCents()));
        }
        Optional<Job.Extra> extra = pieces.extrasOf(requestId).stream().filter(each -> Job.ADDED.equals(each.kind())
                && Job.YES.equals(each.answer()) && each.pieceKey().equals(pieceKey)).findFirst();
        Optional<Piece> inGuide = priceGuide.guide().pieces().stream().filter(each -> each.key().equals(pieceKey))
                .findFirst();
        return extra.isPresent() && inGuide.isPresent()
                ? Optional.of(new Priced(inGuide.get().id(), extra.get().piece(), extra.get().priceCents()))
                : Optional.empty();
    }

    /** The smart devices that are installed now, room by room. */
    public List<Job.Piece> installed(long requestId) {
        return pieces.ofRequest(requestId).stream().filter(piece -> piece.removedAt() == null).toList();
    }

    public List<Job.Extra> extras(long requestId) {
        return pieces.extrasOf(requestId);
    }

    // ------------------------------------------------------------------ the Jobs pages

    /** The installations this person is on, from today: today's first. */
    @Transactional(readOnly = true)
    public List<Job.Row> jobs(SignedInUser reader) {
        if (reader.personId() == null) {
            return List.of();
        }
        LocalDate today = clock.today();
        List<Job.Row> rows = new ArrayList<>();
        for (ProjectRepository.Member member : projects.installingFrom(reader.personId(), today)) {
            rows.add(row(member, requests.byId(member.requestId()).orElseThrow(), today));
        }
        // A job stays on the list after its day while the customer tests, and while something is to fix.
        for (ProjectRepository.Member member : projects.installedBefore(reader.personId(), today)) {
            RequestRow request = requests.byId(member.requestId()).orElseThrow();
            if (StatusService.TESTING.equals(request.status())
                    || StatusService.SOMETHING_TO_FIX.equals(request.status())) {
                rows.add(row(member, request, today));
            }
        }
        // A finished home comes back while a fix from a ticket is open, though its project is closed.
        for (ProjectRepository.Member member : projects.withTicketFix(reader.personId())) {
            RequestRow request = requests.byId(member.requestId()).orElseThrow();
            if (StatusService.FINISHED.equals(request.status())
                    && rows.stream().noneMatch(row -> row.requestId() == request.id())) {
                rows.add(row(member, request, today));
            }
        }
        return rows;
    }

    private Job.Row row(ProjectRepository.Member member, RequestRow request, LocalDate today) {
        Optional<TestingReader.Due> due = testing.due(request);
        return new Job.Row(request.id(), request.customerId(), request.customer(), requests.addressOf(request.id()),
                request.phone(), member.day(), request.status(), member.role(),
                Project.INSTALLATION_SPECIALIST.equals(member.role()), today.equals(member.day()),
                installers(member.projectId()), due.map(TestingReader.Due::what).orElse(null),
                due.map(TestingReader.Due::late).orElse(false));
    }

    private List<Project.Person> installers(long projectId) {
        return team.people(projectId).stream().filter(person -> !Project.PROJECT_SPECIALIST.equals(person.role()))
                .toList();
    }

    /** One job: the requirements, the smart devices line by line, the rooms, and what this reader may do now. */
    @Transactional(readOnly = true)
    public Job.View job(SignedInUser reader, long requestId) {
        RequestRow request = requests.byId(requestId).orElseThrow(InstallingService::noSuchJob);
        Project.Saved project = projects.ofRequest(requestId).orElseThrow(InstallingService::noSuchJob);
        LocalDate day = installations.newestDay(requestId);
        boolean today = day != null && day.equals(clock.today());
        boolean yours = isSpecialistOf(reader, project.id());
        boolean mayMove = installations.of(requestId).map(Installation.Saved::mayMove).orElse(false);
        List<Job.Piece> all = pieces.ofRequest(requestId);
        List<Job.Piece> now = all.stream().filter(piece -> piece.removedAt() == null).toList();
        List<Job.Bought> bought = bought(requestId);
        List<Job.RoomToDo> rooms = new ArrayList<>();
        for (CheckRoom room : homes.listOf(request.homeId())) {
            List<Job.Piece> inRoom = now.stream().filter(piece -> piece.roomId() == room.id()).toList();
            rooms.add(new Job.RoomToDo(room.id(), room.name(), room.outside(),
                    suggested(room, bought, inRoom, pieces.notUsedIn(requestId, room.id())), inRoom));
        }
        List<String> actions = new ArrayList<>();
        if (yours && reader.may(DO)) {
            if (StatusService.READY_TO_INSTALL.equals(request.status()) && today && !mayMove) {
                actions.addAll(List.of("start", "nobody-home"));
            } else if (StatusService.INSTALLING.equals(request.status())) {
                actions.addAll(List.of("pieces", "extra", "unsafe-outlet", "hub-moved", "note", "finish"));
            } else if (StatusService.TESTING.equals(request.status())) {
                actions.addAll(List.of("call", "answers"));
            } else if (StatusService.SOMETHING_TO_FIX.equals(request.status())
                    || StatusService.FINISHED.equals(request.status()) && testing.hasOpenTicketFix(requestId)) {
                actions.addAll(List.of("call", "plan-fix", "do-fix"));
            }
        }
        boolean finished = INSTALLED.contains(request.status());
        Long hubRoom = now.stream().filter(piece -> PriceGuideService.HUB.equals(piece.pieceKey()))
                .map(Job.Piece::roomId).findFirst().orElse(null);
        return new Job.View(requestId, request.customerId(), request.customer(), requests.addressOf(requestId),
                request.phone(), day, request.status(), yours, today, installers(project.id()),
                requirements.of(requestId).orElse(null), bought, rooms, hubRoom, pieces.extrasOf(requestId), canAdd(),
                requirements.of(requestId).map(Requirements::wants).orElse(List.of()), NEVER,
                lastPaymentCents(requestId), actions, new Job.Seen(request.statusId(), pieces.changes(requestId)),
                finished ? null : whyNotFinish(requestId, bought),
                testing.onRecord(requestId, request.status()).orElse(null),
                testing.due(request).map(TestingReader.Due::what).orElse(null));
    }

    /**
     * What the customer's list says belongs in a room, and isn't marked there yet: a plug for each
     * thing to control, a bulb for each light, and inside a sensor with its switch cover. Only smart devices
     * the customer bought are suggested, and no plug for an outlet we did not use.
     */
    private static List<Job.Suggested> suggested(CheckRoom room, List<Job.Bought> bought, List<Job.Piece> inRoom,
            List<String> notUsed) {
        List<Job.Suggested> all = new ArrayList<>();
        String plug = room.outside() ? PriceGuideService.PLUG_OUTSIDE : PriceGuideService.PLUG_INSIDE;
        for (String thing : HomeCheckService.things(room.toControl())) {
            if (notUsed.stream().noneMatch(thing::equalsIgnoreCase)) {
                all.add(new Job.Suggested(plug, null, 1, thing));
            }
        }
        int lights = room.lights() == null ? 0 : room.lights();
        if (lights > 0) {
            all.add(new Job.Suggested(PriceGuideService.BULB, null, lights, "The lights"));
            if (!room.outside()) {
                all.add(new Job.Suggested(PriceGuideService.SENSOR, null, 1, "The lights, when nobody is in the room"));
                all.add(new Job.Suggested(Order.SWITCH_COVER, null, 1, "The lights, by hand"));
            }
        }
        List<Job.Suggested> left = new ArrayList<>();
        for (Job.Suggested each : all) {
            Optional<Job.Bought> line = bought.stream().filter(b -> b.pieceKey().equals(each.pieceKey())).findFirst();
            boolean marked = inRoom.stream().anyMatch(piece -> piece.pieceKey().equals(each.pieceKey())
                    && piece.controls().equalsIgnoreCase(each.controls()));
            if (line.isPresent() && !marked) {
                left.add(new Job.Suggested(each.pieceKey(), line.get().piece(), each.howMany(), each.controls()));
            }
        }
        return left;
    }

    /** The smart devices that can be offered as an extra: everything we sell, except the hub and the installation itself. */
    private List<Piece> canAdd() {
        return priceGuide.sold().stream().filter(piece -> !PriceGuideService.HUB.equals(piece.key())
                && !PriceGuideService.INSTALLATION.equals(piece.key())).toList();
    }

    private String whyNotFinish(long requestId, List<Job.Bought> bought) {
        boolean waiting = pieces.extrasOf(requestId).stream()
                .anyMatch(extra -> Job.ADDED.equals(extra.kind()) && extra.answer() == null);
        if (waiting) {
            return "The customer hasn't answered the extra yet. They say yes or no on their own page.";
        }
        String missing = bought.stream().filter(line -> line.installed() < line.howMany())
                .map(line -> (line.howMany() - line.installed()) + " x " + line.piece())
                .collect(Collectors.joining(", "));
        return missing.isEmpty() ? null : "Not every smart device is marked yet: " + missing + ".";
    }

    // ------------------------------------------------------------------ what every action checks

    /**
     * Only the installation specialist of a job works on it. This is asked before the action itself,
     * so the refusal is written in the history and stays there.
     */
    public void theirs(SignedInUser by, long requestId) {
        Project.Saved project = projects.ofRequest(requestId).orElseThrow(InstallingService::noSuchJob);
        if (!isSpecialistOf(by, project.id())) {
            history.record(by, "Tried to work on the job of another installation specialist, and was refused",
                    record(requestId));
            throw new AccessDeniedException("This job belongs to another installation specialist.");
        }
    }

    boolean isSpecialistOf(SignedInUser person, long projectId) {
        return person.personId() != null && projects.team(projectId).stream()
                .anyMatch(member -> member.personId() == person.personId()
                        && Project.INSTALLATION_SPECIALIST.equals(member.role()));
    }

    /**
     * Holds the request, and checks that the job is still as the page showed it and that this may be
     * done at its status. That keeps a double click, or two people at once, from installing twice.
     */
    RequestRow held(SignedInUser by, long requestId, Job.Seen seen, String status) {
        return held(by, requestId, seen, List.of(status));
    }

    RequestRow held(SignedInUser by, long requestId, Job.Seen seen, List<String> statuses) {
        if (!requests.hold(requestId)) {
            throw noSuchJob();
        }
        RequestRow request = requests.byId(requestId).orElseThrow(InstallingService::noSuchJob);
        Project.Saved project = projects.ofRequest(requestId).orElseThrow(InstallingService::noSuchJob);
        if (!isSpecialistOf(by, project.id())) {
            throw new AccessDeniedException("This job belongs to another installation specialist.");
        }
        if (seen == null || seen.statusId() == null || seen.changes() == null || seen.statusId() != request.statusId()
                || seen.changes() != pieces.changes(requestId)) {
            throw new Refused(CallingService.CHANGED);
        }
        if (!statuses.contains(request.status())) {
            throw new Refused(StatusService.isOver(request.status())
                    ? "This request is " + request.status().toLowerCase(Locale.ROOT) + ". Nothing more can be done with it."
                    : "This can't be done while the status is \"" + request.status() + "\".");
        }
        return request;
    }

    /** The day of a job that is ready, which must be today and must not be waiting for a new day. */
    private Installation.Saved today(long requestId) {
        Installation.Saved installation = installations.of(requestId)
                .orElseThrow(() -> new Refused("This job has no installation day."));
        if (installation.mayMove()) {
            throw new Refused("The customer picks a new day for this installation.");
        }
        if (!installation.day().equals(clock.today())) {
            throw new Refused("This installation is on " + Words.day(installation.day()) + ".");
        }
        return installation;
    }

    // ------------------------------------------------------------------ at the door

    /** The team is in the home: "Installing". From now on the installation specialist has the request. */
    @Transactional
    public void start(SignedInUser by, long requestId, Job.Seen seen) {
        RequestRow request = held(by, requestId, seen, StatusService.READY_TO_INSTALL);
        today(requestId);
        requests.giveTo(requestId, by.personId());
        statuses.set(requestId, StatusService.INSTALLING, StatusService.OPERATIONS);
        notes.add(request.customerId(), "The team arrived, and the installation started.", by.personId(), clock.now());
        history.record(by, "Started the installation", record(requestId));
    }

    /**
     * Nobody is home. The installation specialist calls and waits 15 minutes, and records both. Then
     * the customer picks a new day on their own page.
     */
    @Transactional
    public void nobodyHome(SignedInUser by, long requestId, Job.Seen seen, Boolean called, Boolean waited) {
        RequestRow request = held(by, requestId, seen, StatusService.READY_TO_INSTALL);
        Installation.Saved installation = today(requestId);
        if (!Boolean.TRUE.equals(called) || !Boolean.TRUE.equals(waited)) {
            throw new Refused("First call the customer and wait 15 minutes. Then tick both boxes.");
        }
        String day = Words.day(installation.day());
        OffsetDateTime now = clock.now();
        calls.add(requestId, by.personId(), now, false, "Nobody was home for the installation. Waited 15 minutes.");
        installations.mayMove(installation, "Nobody was home on " + day, false);
        Project.Saved project = projects.ofRequest(requestId).orElseThrow();
        projects.addIssue(project.id(), Project.PROBLEM, "Nobody was home on " + day + ".",
                "The customer picks a new day on their own page.", by.personId(), now);
        notes.add(request.customerId(), "Nobody was home on " + day + ". We called, and waited 15 minutes. The customer "
                + "picks a new day.", by.personId(), now);
        emails.send(request.customerId(), requestId, "nobody-home", null, request.email(), request.firstName(),
                "We were at your home, and nobody was there",
                "We came for your installation today, and nobody was home. We called you, and waited 15 minutes. "
                        + "Please pick a new day on your page. It costs nothing.",
                accounts.pageOf(request.customerId()).orElse(null));
        history.record(by, "Recorded that nobody was home: called, and waited 15 minutes", record(requestId));
    }

    // ------------------------------------------------------------------ marking the smart devices

    /**
     * Marks smart devices as installed in one room, each with what it controls. The hub comes first: every
     * other smart device talks to it. Nothing more can be marked than the customer bought.
     */
    @Transactional
    public void mark(SignedInUser by, long requestId, Job.Seen seen, Long roomId, List<PieceEntry> entries) {
        RequestRow request = held(by, requestId, seen, StatusService.INSTALLING);
        CheckRoom room = roomOf(request, roomId);
        if (entries == null || entries.isEmpty() || entries.stream().anyMatch(Objects::isNull)) {
            throw new Refused("Tick at least one smart device.");
        }
        List<Job.Bought> bought = bought(requestId);
        boolean hubIsIn = bought.stream().anyMatch(line -> PriceGuideService.HUB.equals(line.pieceKey())
                && line.installed() > 0);
        boolean hasHub = bought.stream().anyMatch(line -> PriceGuideService.HUB.equals(line.pieceKey()));
        boolean hubNow = entries.stream().anyMatch(entry -> PriceGuideService.HUB.equals(entry.piece()));
        if (hasHub && !hubIsIn && !hubNow) {
            throw new Refused("Start with the hub. Every other smart device talks to it.");
        }
        Map<String, Integer> left = new LinkedHashMap<>();
        bought.forEach(line -> left.put(line.pieceKey(), line.howMany() - line.installed()));
        OffsetDateTime now = clock.now();
        int marked = 0;
        for (PieceEntry entry : entries) {
            Job.Bought line = bought.stream().filter(each -> each.pieceKey().equals(entry.piece())).findFirst()
                    .orElseThrow(() -> new Refused("The customer didn't buy this smart device. Offer it as an extra first."));
            int many = entry.howMany() == null ? 0 : entry.howMany();
            if (many < 1) {
                throw new Refused("Type how many of \"" + line.piece() + "\" you installed.");
            }
            if (many > left.get(line.pieceKey())) {
                throw new Refused("The customer bought " + line.howMany() + " of \"" + line.piece() + "\", and "
                        + (line.howMany() - left.get(line.pieceKey())) + " are marked. That leaves "
                        + left.get(line.pieceKey()) + ".");
            }
            String controls = Words.tidy(entry.controls());
            if (controls == null) {
                if (!PriceGuideService.HUB.equals(line.pieceKey())) {
                    throw new Refused("Write what \"" + line.piece() + "\" controls, such as \"TV\".");
                }
                controls = "Every smart device in the home";
            }
            if (controls.length() > 200) {
                throw new Refused("Please keep what it controls under 200 letters.");
            }
            left.merge(line.pieceKey(), -many, Integer::sum);
            pieces.add(request.homeId(), requestId, room.id(), line.pieceKey(), line.piece(), many, controls,
                    by.personId(), now);
            marked += many;
        }
        history.record(by, "Marked " + marked + (marked == 1 ? " smart device" : " smart devices") + " as installed in the "
                + room.name(), record(requestId));
    }

    /** A mark made by mistake is taken back. The row stays, with the moment it was taken back. */
    @Transactional
    public void takeBack(SignedInUser by, long requestId, Job.Seen seen, long pieceId) {
        held(by, requestId, seen, StatusService.INSTALLING);
        if (!pieces.remove(requestId, pieceId, clock.now(), "Marked by mistake")) {
            throw new NotFound("This job has no such smart device.");
        }
        history.record(by, "Took back a smart device that was marked by mistake", record(requestId));
    }

    /**
     * "A room is too far from the hub": the hub goes to another room, and a note says so. The old row
     * stays, as taken out of that room.
     */
    @Transactional
    public void hubMoved(SignedInUser by, long requestId, Job.Seen seen, Long roomId, String typedWhy) {
        RequestRow request = held(by, requestId, seen, StatusService.INSTALLING);
        CheckRoom room = roomOf(request, roomId);
        Job.Piece hub = installed(requestId).stream().filter(piece -> PriceGuideService.HUB.equals(piece.pieceKey()))
                .findFirst().orElseThrow(() -> new Refused("The hub isn't installed yet."));
        if (hub.roomId() == room.id()) {
            throw new Refused("The hub is in the " + room.name() + " already.");
        }
        String why = Words.tidy(typedWhy);
        if (why != null && why.length() > 300) {
            throw new Refused("Please keep the reason under 300 letters.");
        }
        OffsetDateTime now = clock.now();
        pieces.remove(requestId, hub.id(), now, "Moved to the " + room.name());
        pieces.add(request.homeId(), requestId, room.id(), hub.pieceKey(), hub.piece(), 1, hub.controls(),
                by.personId(), now);
        notes.add(request.customerId(), "The hub was moved from the " + hub.room() + " to the " + room.name() + ": "
                + (why == null ? "a room was too far from it" : why) + ".", by.personId(), now);
        history.record(by, "Moved the hub from the " + hub.room() + " to the " + room.name(), record(requestId));
    }

    private CheckRoom roomOf(RequestRow request, Long roomId) {
        return homes.listOf(request.homeId()).stream().filter(room -> roomId != null && room.id() == roomId)
                .findFirst().orElseThrow(() -> new Refused("Choose a room of this home."));
    }

    // ------------------------------------------------------------------ what can go wrong in the home

    /**
     * "She forgot something": an extra from the price guide, at the guide's price. It is only offered
     * here. It is added to what the customer pays last only if they say yes in writing on their own page.
     */
    @Transactional
    public void offerExtra(SignedInUser by, long requestId, Job.Seen seen, Integer pieceId, Integer howMany) {
        RequestRow request = held(by, requestId, seen, StatusService.INSTALLING);
        Piece piece = canAdd().stream().filter(each -> pieceId != null && each.id() == pieceId).findFirst()
                .orElseThrow(() -> new Refused("Choose a smart device from the price guide."));
        if (howMany == null || howMany < 1 || howMany > MOST_OF_AN_EXTRA) {
            throw new Refused("Type how many, from 1 to " + MOST_OF_AN_EXTRA + ".");
        }
        OffsetDateTime now = clock.now();
        pieces.addExtra(requestId, piece.id(), piece.name(), piece.priceCents(), howMany, Job.ADDED, null, null, null,
                by.personId(), now);
        String what = howMany + " x " + piece.name();
        String cost = PriceGuideService.dollars(piece.priceCents() * howMany);
        notes.add(request.customerId(), "Offered an extra: " + what + ", " + cost + ". It is added only if the customer "
                + "says yes in writing.", by.personId(), now);
        emails.send(request.customerId(), requestId, "extra", null, request.email(), request.firstName(),
                "An extra for your home: please say yes or no",
                "We can add " + what + " for " + cost + ". It is added to your last payment only if you say yes in "
                        + "writing on your page. You can also say no, and nothing changes.",
                accounts.pageOf(request.customerId()).orElse(null));
        history.record(by, "Offered an extra: " + what + ", " + cost, record(requestId));
    }

    /**
     * An outlet is loose or hot. We don't use it, and we never work on wiring: the customer is told
     * to call a licensed electrician, it is saved on the record, the plug for it is not installed, and
     * its price comes off the last payment.
     */
    @Transactional
    public void unsafeOutlet(SignedInUser by, long requestId, Job.Seen seen, Long roomId, String typedControls,
            String typedWhat) {
        RequestRow request = held(by, requestId, seen, StatusService.INSTALLING);
        CheckRoom room = roomOf(request, roomId);
        String controls = Words.tidy(typedControls);
        if (controls == null) {
            throw new Refused("Write what the plug was for, such as \"Heater\".");
        }
        String what = Words.tidy(typedWhat);
        if (what == null) {
            throw new Refused("Write what is wrong with the outlet, such as \"loose\" or \"hot\".");
        }
        if (controls.length() > 200 || what.length() > 200) {
            throw new Refused("Please keep each answer under 200 letters.");
        }
        String key = room.outside() ? PriceGuideService.PLUG_OUTSIDE : PriceGuideService.PLUG_INSIDE;
        Priced plug = priceOf(requestId, key)
                .orElseThrow(() -> new Refused("The customer bought no smart plug for " + (room.outside()
                        ? "outside" : "inside") + ", so there is nothing to take out."));
        Job.Bought line = bought(requestId).stream().filter(each -> each.pieceKey().equals(key)).findFirst()
                .orElse(null);
        if (line == null || line.installed() >= line.howMany()) {
            throw new Refused("Every \"" + plug.piece() + "\" is marked as installed. If the plug in this outlet is "
                    + "marked, take that mark back first.");
        }
        OffsetDateTime now = clock.now();
        String outlet = "The outlet for the " + controls + " in the " + room.name() + " is " + what;
        String off = PriceGuideService.dollars(plug.cents());
        pieces.addExtra(requestId, plug.pieceId(), plug.piece(), plug.cents(), 1, Job.TAKEN_OUT, outlet + ".",
                room.id(), controls, by.personId(), now);
        Project.Saved project = projects.ofRequest(requestId).orElseThrow();
        projects.addIssue(project.id(), Project.PROBLEM, outlet + ". We did not use it.",
                "The customer calls a licensed electrician. The plug is not installed, and " + off
                        + " comes off the last payment.", by.personId(), now);
        notes.add(request.customerId(), outlet + ". We did not use it, and told the customer to call a licensed "
                + "electrician. The plug for it is not installed, and " + off + " comes off the last payment.",
                by.personId(), now);
        emails.send(request.customerId(), requestId, "unsafe-outlet", null, request.email(), request.firstName(),
                "One outlet needs a licensed electrician",
                outlet + ". We did not use it. We never work on wiring, so please call a licensed electrician. "
                        + "We did not install the plug for this outlet, and " + off + " comes off your last payment.",
                accounts.pageOf(request.customerId()).orElse(null));
        history.record(by, "Did not use an outlet that is not safe: " + outlet, record(requestId));
    }

    /** A note about the job, such as how Goodnight is set up. It goes on the customer's record. */
    @Transactional
    public void note(SignedInUser by, long requestId, Job.Seen seen, String typed) {
        RequestRow request = held(by, requestId, seen, StatusService.INSTALLING);
        String text = Words.tidy(typed);
        if (text == null) {
            throw new Refused("Write the note first.");
        }
        if (text.length() > 1000) {
            throw new Refused("Please keep the note under 1,000 letters.");
        }
        notes.add(request.customerId(), text, by.personId(), clock.now());
        history.record(by, "Wrote a note about the installation", record(requestId));
    }

    /**
     * "Finish the installation": only when every smart device is marked or taken out, and every extra is
     * answered. The request is "Testing", and the customer gets the list of things to try.
     */
    @Transactional
    public void finish(SignedInUser by, long requestId, Job.Seen seen) {
        RequestRow request = held(by, requestId, seen, StatusService.INSTALLING);
        String whyNot = whyNotFinish(requestId, bought(requestId));
        if (whyNot != null) {
            throw new Refused(whyNot);
        }
        statuses.set(requestId, StatusService.TESTING, StatusService.CUSTOMER);
        List<Job.Piece> now = installed(requestId);
        int howMany = now.stream().mapToInt(Job.Piece::howMany).sum();
        long rooms = now.stream().map(Job.Piece::roomId).distinct().count();
        notes.add(request.customerId(), "Finished the installation: " + howMany + " smart devices in " + rooms
                + (rooms == 1 ? " room" : " rooms") + ". The customer has the list of things to try.", by.personId(),
                clock.now());
        List<Want> wants = requirements.of(requestId).map(Requirements::wants).orElse(List.of());
        StringBuilder list = new StringBuilder();
        for (int i = 0; i < wants.size(); i++) {
            list.append(' ').append(i + 1).append(". ").append(wants.get(i).what()).append(": ")
                    .append(wants.get(i).howToTry()).append('.');
        }
        emails.send(request.customerId(), requestId, "test-list", null, request.email(), request.firstName(),
                "Everything is installed. Try these this evening",
                "Everything is installed. Try these this evening:" + list + " The list is on your page too. You pay "
                        + "the second half only once you have tested everything and it works.",
                accounts.pageOf(request.customerId()).orElse(null));
        history.record(by, "Finished the installation: " + howMany + " smart devices", record(requestId));
    }

    // ------------------------------------------------------------------ the customer's own page

    /** The installation as its customer sees it, from the moment a project specialist can work on it. */
    public Optional<Job.Mine> mine(long requestId, String status) {
        if (!ON_THE_PAGE.contains(status)) {
            return Optional.empty();
        }
        Optional<Installation.Saved> installation = installations.of(requestId);
        boolean mayMove = TeamService.BEFORE_INSTALLING.contains(status)
                && installation.map(Installation.Saved::mayMove).orElse(false);
        Optional<Order.Saved> order = orders.ofRequest(requestId);
        List<Project.Person> whoComes = mayMove ? List.<Project.Person>of()
                : projects.ofRequest(requestId).map(project -> installers(project.id())).orElse(List.of());
        boolean finished = INSTALLED.contains(status);
        return Optional.of(new Job.Mine(installations.newestDay(requestId), mayMove,
                mayMove ? installation.get().moveWhy() : null, mayMove && installation.get().moneyBack(),
                mayMove ? otherDays(requestId, installation.get().day()) : List.of(), whoComes,
                order.map(Order.Saved::orderedAt).orElse(null), order.map(Order.Saved::arrivedAt).orElse(null),
                order.map(saved -> orders.linesOf(saved.id())).orElse(List.of()), pieces.extrasOf(requestId),
                finished ? installed(requestId) : List.of(),
                finished ? requirements.of(requestId).map(Requirements::wants).orElse(List.of()) : List.of(),
                lastPaymentCents(requestId)));
    }

    /** The days a customer can move to. The day we can't keep is not one of them. */
    private List<LocalDate> otherDays(long requestId, LocalDate notThisDay) {
        return installations.daysFrom(earliest(requestId)).stream().filter(day -> !day.equals(notThisDay)).toList();
    }

    /** The first day a customer can move to: tomorrow once the smart devices are here, or when they can have arrived. */
    private LocalDate earliest(long requestId) {
        boolean arrived = orders.ofRequest(requestId).map(order -> order.arrivedAt() != null).orElse(false);
        return arrived ? WorkingDays.next(clock.today()) : installations.firstDay();
    }

    /**
     * The customer picks a new day, for free. Only when we said they may: the order is late, nobody of
     * ours is free, or nobody was home. The team is chosen again for the new day.
     */
    @Transactional
    public void pickNewDay(SignedInUser customer, long requestId, String typedDay) {
        RequestRow request = homeCheck.own(customer, requestId);
        Installation.Saved installation = installations.of(requestId).orElse(null);
        if (!TeamService.BEFORE_INSTALLING.contains(request.status()) || installation == null || !installation.mayMove()) {
            throw new Refused("Your installation day stays as it is. To change it, please contact us.");
        }
        LocalDate day;
        try {
            day = LocalDate.parse(typedDay == null ? "" : typedDay.strip());
        } catch (DateTimeParseException e) {
            throw new Refused("Pick a day for your installation.");
        }
        if (day.equals(installation.day())) {
            throw new Refused("We can't come on that day. Please pick one of the days on the list.");
        }
        installations.move(requestId, day, earliest(requestId));
        OffsetDateTime now = clock.now();
        projects.ofRequest(requestId).ifPresent(project -> projects.team(project.id()).stream()
                .filter(member -> member.day() != null).forEach(member -> projects.removeFromTeam(member.teamId(), now)));
        notes.addFromCustomer(request.customerId(), "Picked a new installation day: " + Words.day(day) + ", instead of "
                + Words.day(installation.day()) + ".", now);
        emails.send(request.customerId(), requestId, "new-day", null, request.email(), request.firstName(),
                "Your new installation day: " + Words.day(day),
                "Your installation is now on " + Words.day(day) + ". It cost nothing to move it. The day before, we "
                        + "email you who is coming.",
                accounts.pageOf(request.customerId()).orElse(null));
        history.record(customer, "Picked a new installation day: " + day + " instead of " + installation.day(),
                record(requestId));
    }

    /**
     * The customer's answer to an extra. A yes is in writing: a drawn signature or a typed name, like
     * the agreement. Without one, nothing is added. An extra is answered once.
     */
    @Transactional
    public void answerExtra(SignedInUser customer, long requestId, long extraId, Boolean yes, String typedName,
            String drawn) {
        RequestRow request = homeCheck.own(customer, requestId);
        Job.Extra extra = pieces.holdExtra(requestId, extraId)
                .filter(each -> Job.ADDED.equals(each.kind()))
                .orElseThrow(() -> new NotFound("You have no extra with this number."));
        if (extra.answer() != null) {
            throw new Refused("You answered this already. Look at your page again.");
        }
        if (!StatusService.INSTALLING.equals(request.status())) {
            throw new Refused("Nothing can be added right now.");
        }
        if (yes == null) {
            throw new Refused("Choose yes or no.");
        }
        String what = extra.howMany() + " x " + extra.piece() + ", " + PriceGuideService.dollars(extra.totalCents());
        OffsetDateTime now = clock.now();
        if (!yes) {
            pieces.answer(extraId, Job.NO, null, null, now);
            notes.addFromCustomer(request.customerId(), "Said no to an extra: " + what + ". Nothing is added.", now);
            history.record(customer, "Said no to an extra: " + what, record(requestId));
            return;
        }
        String name = SigningService.typedName(typedName, request.customer());
        byte[] picture = SigningService.picture(drawn);
        if (name == null && picture == null) {
            throw new Refused("To say yes, sign: draw your signature, or type your name.");
        }
        pieces.answer(extraId, Job.YES, name, picture, now);
        notes.addFromCustomer(request.customerId(), "Said yes in writing to an extra: " + what
                + ". It is added to the last payment.", now);
        history.record(customer, "Said yes in writing to an extra: " + what, record(requestId));
    }

    private static String record(long requestId) {
        return "Request " + requestId;
    }

    private static NotFound noSuchJob() {
        return new NotFound("There is no job with this number.");
    }
}
