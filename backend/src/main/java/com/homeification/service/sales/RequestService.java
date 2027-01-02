package com.homeification.service.sales;

import com.homeification.config.ApiErrors.NotFound;
import com.homeification.config.ApiErrors.Refused;
import com.homeification.model.operations.Testing;
import com.homeification.model.sales.MyRequest;
import com.homeification.model.sales.RequestRow;
import com.homeification.model.sales.Requirements;
import com.homeification.model.sales.ToDo;
import com.homeification.model.sales.WaitingRequest;
import com.homeification.model.security.SignedInUser;
import com.homeification.model.technology.Email;
import com.homeification.repository.sales.NoteRepository;
import com.homeification.repository.sales.RequestRepository;
import com.homeification.repository.shared.StatusRepository;
import com.homeification.service.operations.TestingService;
import com.homeification.service.operations.VisitService;
import com.homeification.service.shared.StatusService;
import com.homeification.service.shared.Words;
import com.homeification.service.technology.CompanyClock;
import com.homeification.service.technology.EmailService;
import com.homeification.service.technology.HistoryService;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Sales and Marketing's lists of requests, and what a customer sees and does on their own page. */
@Service
public class RequestService {

    /** How a customer's answer to "When is a good time?" starts on their record. */
    public static final String GOOD_TIME = "A good time for the call: ";

    private final RequestRepository requests;
    private final NoteRepository notes;
    private final StatusRepository statuses;
    private final RequirementsService requirements;
    private final HomeCheckService homeCheck;
    private final VisitService visits;
    private final QuoteService quotes;
    private final SigningService signing;
    private final com.homeification.service.operations.InstallingService installing;
    private final TestingService testing;
    private final SalesToDo toDo;
    private final EmailService emails;
    private final HistoryService history;
    private final CompanyClock clock;

    public RequestService(RequestRepository requests, NoteRepository notes, StatusRepository statuses,
            RequirementsService requirements, HomeCheckService homeCheck, VisitService visits, QuoteService quotes,
            SigningService signing, SalesToDo toDo, EmailService emails, HistoryService history, CompanyClock clock,
            com.homeification.service.operations.InstallingService installing, TestingService testing) {
        this.testing = testing;
        this.installing = installing;
        this.signing = signing;
        this.homeCheck = homeCheck;
        this.visits = visits;
        this.quotes = quotes;
        this.requests = requests;
        this.notes = notes;
        this.statuses = statuses;
        this.requirements = requirements;
        this.toDo = toDo;
        this.emails = emails;
        this.history = history;
        this.clock = clock;
    }

    // ------------------------------------------------------------------ Sales and Marketing's lists

    /** The customers Sales and Marketing has to act for today, the longest wait first. */
    public List<WaitingRequest> waiting() {
        return rows(ToDo::ours);
    }

    /** The requests that wait for the customer, or for the time they picked. */
    public List<WaitingRequest> withTheCustomer() {
        return rows(next -> !next.ours());
    }

    /** The requests that have waited too long. The sales manager is told here. */
    public List<WaitingRequest> late() {
        return rows(ToDo::late);
    }

    /** The quotes that take longer than two working days. The sales manager is told here. */
    public List<WaitingRequest> quotesLate() {
        List<WaitingRequest> rows = new ArrayList<>();
        for (RequestRow request : requests.open()) {
            ToDo next = toDo.of(request);
            if (StatusService.PHOTOS_RECEIVED.equals(request.status()) && next.late()) {
                rows.add(row(request, next));
            }
        }
        return rows;
    }

    private List<WaitingRequest> rows(Predicate<ToDo> which) {
        List<WaitingRequest> rows = new ArrayList<>();
        for (RequestRow request : requests.open()) {
            ToDo next = toDo.of(request);
            if (CallingService.BEFORE_SIGNING.contains(request.status()) && which.test(next)) {
                rows.add(row(request, next));
            }
        }
        return rows;
    }

    private static WaitingRequest row(RequestRow request, ToDo toDo) {
        String waitingFor = StatusService.waitingFor(request.waitingFor(), request.firstName());
        return new WaitingRequest(request.id(), request.customerId(), request.customer(), request.status(),
                request.picked(), request.zipCode(), request.phone(), request.email(), request.askedAt(), waitingFor,
                request.since(), request.owner(), toDo.what(), toDo.late());
    }

    // ------------------------------------------------------------------ the customer's own page

    /** A customer's own requests, each with what happens next in plain words. */
    public List<MyRequest> of(long customerId) {
        return requests.mine(customerId).stream().map(r -> {
            boolean asks = StatusService.CALLED_NO_ANSWER.equals(r.status());
            String answer = asks ? answerSince(customerId, r.id()) : null;
            Optional<Requirements> confirmed = requirements.of(r.id());
            String firstCheck = confirmed.map(Requirements::firstCheck).orElse(null);
            // Each part is on the page only while the request is at that step.
            boolean listed = StatusService.WAITING_FOR_PHOTOS.equals(r.status())
                    || StatusService.PHOTOS_RECEIVED.equals(r.status());
            boolean priced = StatusService.QUOTE_SENT.equals(r.status());
            String question = priced ? requests.byId(r.id()).map(RequestRow::openQuestion)
                    .map(note -> note.substring(RequestRepository.PRICE_QUESTION.length())).orElse(null) : null;
            Testing.Mine testList = testing.mine(r.id(), customerId, r.status()).orElse(null);
            String stepSeven = TestingService.forCustomer(r, testList);
            MyRequest mine = new MyRequest(r.id(), r.picked(), r.arrived(), r.zipCode(), r.status(), r.reason(),
                    forCustomer(r, answer, firstCheck), r.callAt(), r.callWords(), asks, answer, confirmed.orElse(null),
                    listed ? homeCheck.of(r.id(), HomeCheckService::mine).orElse(null) : null,
                    visits.mine(r.id(), r.status()).orElse(null),
                    priced ? quotes.mine(r.id()).orElse(null) : null, question,
                    priced && requests.byId(r.id()).map(RequestRow::fewerRooms).isPresent(),
                    priced ? signing.toSign(r.id()).orElse(null) : null,
                    signing.mine(r.id(), r.status()).orElse(null), installing.mine(r.id(), r.status()).orElse(null),
                    testList);
            return stepSeven == null ? mine : mine.forYou(stepSeven);
        }).toList();
    }

    private String answerSince(long customerId, long requestId) {
        return statuses.ofRequest(requestId).stream().reduce((older, newer) -> newer)
                .flatMap(now -> notes.lastFromCustomerSince(customerId, now.since()))
                .map(note -> note.startsWith(GOOD_TIME) ? note.substring(GOOD_TIME.length()) : note)
                .orElse(null);
    }

    private static String forCustomer(MyRequest request, String answer, String firstCheck) {
        return switch (request.status()) {
            case StatusService.NEW -> TestingService.SOMETHING_NEW.equals(request.picked())
                    ? "We have your new request. A sales specialist will call you about what you'd like to add, "
                            + "usually within two working days."
                    : "We have your request. Our sales team will call you, usually within two working days.";
            case StatusService.CALLED_NO_ANSWER -> answer == null
                    ? "We tried to call you. When is a good time? Tell us below, and we'll call you then."
                    : "Thank you. We have your answer, and a sales specialist will call you then.";
            case StatusService.CALL_AGREED -> request.callAt() == null
                    ? "We agreed on a time for our call."
                    : "We'll call you on " + Words.when(request.callAt()) + ".";
            case StatusService.REQUIREMENTS_CONFIRMED -> CallingService.WE_VISIT.equals(firstCheck)
                    ? "We wrote down what you want. Next, we email you a link to pick a day for our visit."
                    : "We wrote down what you want. Next, we email you the link to check your home.";
            case StatusService.WAITING_FOR_PHOTOS ->
                    "It's your turn: check your home yourself. Go from room to room, count your outlets and lights, "
                            + "and take one photo of each kind of wall outlet and light socket. Our guide shows how.";
            case StatusService.VISIT_REQUESTED ->
                    "You chose our visit. It costs $" + CallingService.VISIT_FEE_CENTS / 100
                            + ", and we take it off the price if you go ahead. Next, you pick a day.";
            case StatusService.VISIT_BOOKED ->
                    "Your visit is booked and paid. We come to your home, count your outlets and lights, and take the photos.";
            case StatusService.PHOTOS_RECEIVED ->
                    "We have your list and photos. A sales specialist goes through them and writes your price, "
                            + "usually within two working days.";
            case StatusService.QUOTE_SENT -> "Your price is ready. It's one fixed price, with every smart device listed.";
            case StatusService.SIGNED_AND_PAID ->
                    "Thank you. You signed and paid, and your installation day is yours. Next, we order your smart devices.";
            case StatusService.ORDERED ->
                    "We ordered your smart devices. They take about five working days to arrive, and we tell you when they are here.";
            case StatusService.SMART_DEVICES_ARRIVED ->
                    "Every smart device for your home has arrived. Next, we choose who comes to your home.";
            case StatusService.READY_TO_INSTALL ->
                    "Every smart device for your home has arrived. The day before your installation, we email you who is coming.";
            case StatusService.INSTALLING ->
                    "We are in your home today, installing your smart devices.";
            case StatusService.TESTING ->
                    "Everything is installed. Now it's your turn: try the things on your list this evening.";
            case StatusService.CLOSED -> SigningService.CANCELLED.equals(request.reason())
                    ? "You cancelled your installation, and this request is closed. If you'd like our help again, "
                            + "ask us any time."
                    : "no answer".equals(request.reason())
                    ? "We didn't hear from you, so we closed this request. If you'd still like our help, ask us again."
                    : QuoteService.SAID_NO.equals(request.reason())
                    ? "Thank you for telling us. This request is closed. If you'd like our help again, ask us any time."
                    : "This request is closed. If you'd like our help again, ask us any time.";
            default -> "We are working on your request.";
        };
    }

    /**
     * The customer's answer to "We tried to call you. When is a good time?". It goes on their record
     * in their own words, and Sales and Marketing sees it on the list. No real email exists here,
     * so the customer's page stands in for the reply.
     */
    @Transactional
    public void answerGoodTime(SignedInUser customer, long requestId, String typed) {
        long customerId = customer.customerId();
        // Someone else's request is answered exactly like one that doesn't exist.
        if (!requests.customerOf(requestId).filter(owner -> owner == customerId).isPresent() || !requests.hold(requestId)) {
            throw new NotFound("You have no request with this number.");
        }
        RequestRow request = requests.byId(requestId).orElseThrow();
        if (!StatusService.CALLED_NO_ANSWER.equals(request.status())) {
            throw new Refused("We aren't waiting for a time from you right now.");
        }
        String text = Words.tidy(typed);
        if (text == null) {
            throw new Refused("Please tell us a day and a time that suit you.");
        }
        if (text.length() > 200) {
            throw new Refused("Please keep your answer under 200 letters.");
        }
        notes.addFromCustomer(customerId, GOOD_TIME + text, clock.now());
        history.record(customer, "Answered when a good time for a call is", "Request " + requestId);
    }

    /** The emails we sent to a customer, newest first, for their own page. */
    public List<Email> emailsOf(long customerId) {
        return emails.ofCustomer(customerId).stream().sorted((a, b) -> b.sentAt().compareTo(a.sentAt())).toList();
    }
}
