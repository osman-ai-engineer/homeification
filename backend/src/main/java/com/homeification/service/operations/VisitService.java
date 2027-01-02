package com.homeification.service.operations;

import com.homeification.config.ApiErrors.NotFound;
import com.homeification.config.ApiErrors.Refused;
import com.homeification.model.operations.OpenDay;
import com.homeification.model.operations.Visit;
import com.homeification.model.sales.HomeCheck;
import com.homeification.model.sales.RequestRow;
import com.homeification.model.sales.SalesRequests.RoomEntry;
import com.homeification.model.security.SignedInUser;
import com.homeification.repository.operations.CrewRepository;
import com.homeification.repository.operations.OpenDayRepository;
import com.homeification.repository.operations.VisitRepository;
import com.homeification.repository.operations.VisitRepository.Listed;
import com.homeification.repository.operations.VisitRepository.Person;
import com.homeification.repository.operations.VisitRepository.Saved;
import com.homeification.repository.sales.NoteRepository;
import com.homeification.repository.sales.RequestRepository;
import com.homeification.service.finance.PaymentService;
import com.homeification.service.sales.CallingService;
import com.homeification.service.sales.HomeCheckService;
import com.homeification.service.security.CustomerAccountService;
import com.homeification.service.shared.StatusService;
import com.homeification.service.technology.CompanyClock;
import com.homeification.service.technology.EmailService;
import com.homeification.service.technology.HistoryService;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The $199 visit: the customer picks a day and a half of it, and pays. The installation manager
 * chooses who goes. The person who went enters the counts and photos on the customer's behalf,
 * and the request goes on to Sales and Marketing exactly as if the customer had sent them.
 */
@Service
public class VisitService {

    public static final String PLAN = "operations.visits.plan";
    public static final String DO = "operations.visits.do";

    private static final int DAYS_TO_PICK_FROM = 10;
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.US);

    private final VisitRepository visits;
    private final CrewRepository crews;
    private final OpenDayRepository days;
    private final RequestRepository requests;
    private final NoteRepository notes;
    private final PaymentService payments;
    private final HomeCheckService homeCheck;
    private final StatusService statuses;
    private final EmailService emails;
    private final CustomerAccountService accounts;
    private final HistoryService history;
    private final CompanyClock clock;

    public VisitService(VisitRepository visits, CrewRepository crews, OpenDayRepository days, RequestRepository requests,
            NoteRepository notes, PaymentService payments, HomeCheckService homeCheck, StatusService statuses, EmailService emails,
            CustomerAccountService accounts, HistoryService history, CompanyClock clock) {
        this.visits = visits;
        this.crews = crews;
        this.days = days;
        this.requests = requests;
        this.notes = notes;
        this.payments = payments;
        this.homeCheck = homeCheck;
        this.statuses = statuses;
        this.emails = emails;
        this.accounts = accounts;
        this.history = history;
        this.clock = clock;
    }

    // ------------------------------------------------------------------ the customer picks a day and pays

    /** The visit on the customer's own page: the times they can pick, or the visit they booked. */
    public Optional<Visit.Mine> mine(long requestId, String status) {
        if (StatusService.VISIT_REQUESTED.equals(status)) {
            return Optional.of(new Visit.Mine(CallingService.VISIT_FEE_CENTS, freeTimes(), null));
        }
        if (StatusService.VISIT_BOOKED.equals(status)) {
            return visits.booked(requestId).map(visit -> new Visit.Mine(CallingService.VISIT_FEE_CENTS, List.of(),
                    new Visit.Booked(visit.day(), visit.part(), visit.whoGoes())));
        }
        return Optional.empty();
    }

    /** The halves of the next open days that still have room. */
    private List<Visit.Time> freeTimes() {
        List<Visit.Time> times = new ArrayList<>();
        int shown = 0;
        for (OpenDay day : days.after(clock.today(), OpenDayService.DAYS_AHEAD)) {
            boolean morning = visits.free(day.day(), Visit.MORNING) > 0;
            boolean afternoon = visits.free(day.day(), Visit.AFTERNOON) > 0;
            if (morning) {
                times.add(new Visit.Time(day.day(), Visit.MORNING));
            }
            if (afternoon) {
                times.add(new Visit.Time(day.day(), Visit.AFTERNOON));
            }
            if ((morning || afternoon) && ++shown == DAYS_TO_PICK_FROM) {
                break;
            }
        }
        return times;
    }

    /**
     * Books the visit and takes the $199. Looking for a free place and taking it is one step: the
     * day is held first, so two customers can never get the same place. A payment that fails is
     * saved, and books nothing: the answer is then false.
     */
    @Transactional
    public boolean book(SignedInUser customer, long requestId, String typedDay, String part, boolean paymentWorks) {
        RequestRow request = homeCheck.own(customer, requestId);
        if (!StatusService.VISIT_REQUESTED.equals(request.status())) {
            throw new Refused(StatusService.VISIT_BOOKED.equals(request.status())
                    ? "Your visit is booked already."
                    : "You can't book a visit right now.");
        }
        LocalDate day;
        try {
            day = LocalDate.parse(typedDay == null ? "" : typedDay.strip());
        } catch (DateTimeParseException e) {
            throw new Refused("Pick a day for our visit.");
        }
        if (!Visit.MORNING.equals(part) && !Visit.AFTERNOON.equals(part)) {
            throw new Refused("Pick the morning or the afternoon.");
        }
        if (!day.isAfter(clock.today()) || days.hold(day).isEmpty() || visits.free(day, part) == 0) {
            throw new Refused("That time isn't free any more. Please pick another one.");
        }
        long payment = payments.pay(requestId, PaymentService.VISIT, CallingService.VISIT_FEE_CENTS, paymentWorks);
        if (!paymentWorks) {
            history.record(customer, "A payment for a visit failed", record(requestId));
            return false;
        }
        visits.book(requestId, day, part, payment, clock.now())
                .orElseThrow(() -> new IllegalStateException("A free place was held, and then it was gone."));
        statuses.set(requestId, StatusService.VISIT_BOOKED, StatusService.OPERATIONS);
        String when = DAY.format(day) + ", in the " + part.toLowerCase(Locale.ROOT);
        notes.addFromCustomer(request.customerId(), "Booked our visit for " + when + ", and paid $"
                + CallingService.VISIT_FEE_CENTS / 100 + ".", clock.now());
        emails.send(request.customerId(), requestId, "visit-booked", null, request.email(), request.firstName(),
                "Your visit is on " + DAY.format(day),
                "We'll come to your home on " + when + ". We count your outlets and lights, and take the photos. "
                        + "You paid $" + CallingService.VISIT_FEE_CENTS / 100 + ", and we take it off the price if "
                        + "you go ahead.",
                accounts.pageOf(request.customerId()).orElse(null));
        history.record(customer, "Booked and paid a visit for " + day, record(requestId));
        return true;
    }

    // ------------------------------------------------------------------ Operations' page

    /** The visit on the customer's record. */
    public Optional<Visit.OnRecord> onRecord(long requestId) {
        return visits.ofRequest(requestId).map(visit -> new Visit.OnRecord(visit.id(), visit.day(), visit.part(),
                visit.state(), visit.whoGoes(), visit.bookedAt(), visit.doneAt()));
    }

    /** Every visit as this reader sees it. Only who plans the visits gets the people to choose from. */
    public List<Visit.Row> rows(SignedInUser reader) {
        List<Person> people = reader.may(PLAN) ? visits.whoCanGo(DO, clock.today()) : List.of();
        Map<Long, Set<Long>> busy = people.isEmpty() ? Map.of() : visits.busy();
        return visits.all().stream()
                .map(visit -> row(visit, reader, people, busy.getOrDefault(visit.id(), Set.of()))).toList();
    }

    private Visit.Row row(Listed visit, SignedInUser reader, List<Person> people, Set<Long> busy) {
        boolean booked = Visit.BOOKED.equals(visit.state());
        boolean yours = reader.personId() != null && reader.personId().equals(visit.whoGoesId());
        List<Visit.Candidate> candidates = !booked ? List.of() : people.stream()
                .map(person -> new Visit.Candidate(person.id(), person.name(), !busy.contains(person.id())))
                .toList();
        return new Visit.Row(visit.id(), visit.requestId(), visit.customerId(), visit.customer(), visit.address(),
                visit.zipCode(), visit.phone(), visit.day(), visit.part(), visit.state(), visit.whoGoes(),
                visit.whoGoesId(), yours, yours && booked && !visit.day().isAfter(clock.today()), candidates);
    }

    /** The installation manager chooses who goes. Nobody is in two homes in the same half of a day. */
    @Transactional
    public void whoGoes(SignedInUser by, long visitId, Long personId) {
        if (personId != null) {
            crews.holdPeople(List.of(personId));
        }
        if (!visits.hold(visitId)) {
            throw noSuchVisit();
        }
        Saved visit = visits.byId(visitId).orElseThrow(VisitService::noSuchVisit);
        if (!Visit.BOOKED.equals(visit.state())) {
            throw new Refused("This visit is done already.");
        }
        Person person = visits.whoCanGo(DO, clock.today()).stream()
                .filter(each -> personId != null && each.id() == personId).findFirst()
                .orElseThrow(() -> new Refused("Choose someone from the installation team."));
        if (personId.equals(visit.whoGoesId())) {
            return;
        }
        if (visits.busy().getOrDefault(visitId, Set.of()).contains(person.id())) {
            throw new Refused(person.name() + " goes to another home then. Choose someone else.");
        }
        try {
            visits.whoGoes(visitId, person.id());
        } catch (DuplicateKeyException e) {
            throw new Refused(person.name() + " goes to another home then. Choose someone else.");
        }
        long customerId = requests.customerOf(visit.requestId()).orElseThrow();
        notes.add(customerId, person.name() + " goes to the visit on " + DAY.format(visit.day()) + ", in the "
                + visit.part().toLowerCase(Locale.ROOT) + ".", by.personId(), clock.now());
        history.record(by, "Chose who goes to a visit: " + person.name(), record(visit.requestId()));
    }

    // ------------------------------------------------------------------ the person who went

    /** One visit with the list as it is now, for the person who goes there. */
    @Transactional
    public Visit.Check check(SignedInUser by, long visitId) {
        Saved visit = theirs(by, visitId, false);
        RequestRow request = requests.byId(visit.requestId()).orElseThrow();
        Listed listed = visits.all().stream().filter(each -> each.id() == visitId).findFirst()
                .orElseThrow(VisitService::noSuchVisit);
        HomeCheck list = homeCheck.of(request.id(), HomeCheckService.forStaff(request.customerId()))
                .orElseThrow(VisitService::noSuchVisit);
        return new Visit.Check(row(listed, by, List.of(), Set.of()), list);
    }

    @Transactional
    public void saveRooms(SignedInUser by, long visitId, List<RoomEntry> rooms) {
        Saved visit = theirs(by, visitId, true);
        homeCheck.saveRooms(requests.byId(visit.requestId()).orElseThrow(), rooms, false);
    }

    @Transactional
    public void addPhotos(SignedInUser by, long visitId, String kind, Long roomId, List<HomeCheckService.Sent> files) {
        Saved visit = theirs(by, visitId, true);
        homeCheck.addPhotos(requests.byId(visit.requestId()).orElseThrow(), kind, roomId, files, by.personId());
        history.record(by, "Saved " + files.size() + (files.size() == 1 ? " file" : " files") + " from a visit",
                record(visit.requestId()));
    }

    @Transactional
    public void removePhoto(SignedInUser by, long visitId, long photoId) {
        Saved visit = theirs(by, visitId, true);
        homeCheck.removePhoto(requests.byId(visit.requestId()).orElseThrow(), photoId);
    }

    /** The check is done: the request goes on to Sales and Marketing, as if the customer had sent the list. */
    @Transactional
    public void done(SignedInUser by, long visitId, List<RoomEntry> rooms) {
        Saved visit = theirs(by, visitId, true);
        RequestRow request = requests.byId(visit.requestId()).orElseThrow();
        homeCheck.saveRooms(request, rooms, true);
        HomeCheck list = homeCheck.complete(request);
        visits.done(visitId, clock.now());
        statuses.set(request.id(), StatusService.PHOTOS_RECEIVED, StatusService.SALES);
        notes.add(request.customerId(), "We checked the home at our visit: " + HomeCheckService.inWords(list) + ".",
                by.personId(), clock.now());
        history.record(by, "Finished a visit", record(request.id()));
    }

    /**
     * The visit, held with its request, for the person who goes there. To write, the day must have
     * come: nobody enters counts for a home they have not been to yet.
     */
    private Saved theirs(SignedInUser by, long visitId, boolean toWrite) {
        Saved found = visits.byId(visitId).orElseThrow(VisitService::noSuchVisit);
        requests.hold(found.requestId());
        visits.hold(visitId);
        Saved visit = visits.byId(visitId).orElseThrow(VisitService::noSuchVisit);
        if (by.personId() == null || !by.personId().equals(visit.whoGoesId())) {
            throw new Refused("Only the person who goes to this home enters its counts and photos.");
        }
        if (!Visit.BOOKED.equals(visit.state())) {
            throw new Refused("This visit is done already.");
        }
        String status = requests.byId(visit.requestId()).orElseThrow().status();
        if (toWrite && !StatusService.VISIT_BOOKED.equals(status)) {
            throw new Refused("This request is " + status.toLowerCase(Locale.ROOT) + ". Nothing more can be done with its visit.");
        }
        if (toWrite && visit.day().isAfter(clock.today())) {
            throw new Refused("This visit is on " + DAY.format(visit.day()) + ". Enter the counts and photos once you have been there.");
        }
        return visit;
    }

    private static String record(long requestId) {
        return "Request " + requestId;
    }

    private static NotFound noSuchVisit() {
        return new NotFound("There is no visit with this number.");
    }
}
