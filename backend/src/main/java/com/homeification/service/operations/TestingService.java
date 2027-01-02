package com.homeification.service.operations;

import com.homeification.config.ApiErrors.NotFound;
import com.homeification.config.ApiErrors.Refused;
import com.homeification.model.operations.Job;
import com.homeification.model.operations.OperationsRequests.AgreeParts;
import com.homeification.model.operations.OperationsRequests.DoFix;
import com.homeification.model.operations.OperationsRequests.FinanceCall;
import com.homeification.model.operations.OperationsRequests.PayLast;
import com.homeification.model.operations.OperationsRequests.PlanFix;
import com.homeification.model.operations.OperationsRequests.SignList;
import com.homeification.model.operations.OperationsRequests.TestAnswer;
import com.homeification.model.operations.Testing;
import com.homeification.model.projects.Project;
import com.homeification.model.sales.MyRequest;
import com.homeification.model.sales.RequestRow;
import com.homeification.model.security.SignedInUser;
import com.homeification.repository.operations.PieceRepository;
import com.homeification.repository.operations.TestingRepository;
import com.homeification.repository.projects.ProjectRepository;
import com.homeification.repository.sales.CallRepository;
import com.homeification.repository.sales.NoteRepository;
import com.homeification.repository.sales.RequestRepository;
import com.homeification.service.customerservice.TicketService;
import com.homeification.service.finance.PaymentService;
import com.homeification.service.product.PriceGuideService;
import com.homeification.service.sales.CallingService;
import com.homeification.service.sales.HomeCheckService;
import com.homeification.service.sales.SigningService;
import com.homeification.service.security.CustomerAccountService;
import com.homeification.service.shared.StatusService;
import com.homeification.service.shared.Words;
import com.homeification.service.technology.CompanyClock;
import com.homeification.service.technology.EmailService;
import com.homeification.service.technology.HistoryService;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Step 7 of the journey: the test list, the fixes and the last payment. The list comes from what the
 * customer asked for, and only the customer says whether it works. A No is fixed for free, and nobody
 * asks for money while there is one. The customer signs and pays only when every answer of the newest
 * round is Yes. Then the request is "Finished", the 30 days of free help and the 12-month warranty
 * start, and Operations hands the customer over to Customer Service.
 */
@Service
public class TestingService {

    public static final String LAST = TestingReader.LAST;
    public static final int FREE_HELP_DAYS = 30;
    public static final int WARRANTY_MONTHS = 12;

    /** "The last payment fails: we send a reminder on day 3, Finance calls on day 7, and on day 30 agrees a way to pay in parts." */
    public static final int REMINDER_DAY = 3;
    public static final int CALL_DAY = 7;
    public static final int PARTS_DAY = 30;
    public static final int FEWEST_PARTS = 2;
    public static final int MOST_PARTS = 12;

    public static final String COLLECT = "finance.payments.collect";
    public static final String SEE_PAYMENTS = "finance.payments.see";
    public static final String SEE_CUSTOMERS = "service.customers.see";

    /** What a customer picks when they want something new: it becomes a new request, for a new quote. */
    public static final String SOMETHING_NEW = "I want something new for my home";

    private static final List<String> STEP = List.of(StatusService.TESTING, StatusService.SOMETHING_TO_FIX,
            StatusService.FINISHED);
    private static final List<String> FIXING = List.of(StatusService.SOMETHING_TO_FIX, StatusService.FINISHED);
    private static final int LONGEST_WORDS = 500;
    private static final int LONGEST_TEXT = 1000;

    private final TestingRepository testing;
    private final TestingReader reader;
    private final InstallingService installing;
    private final PieceRepository pieces;
    private final ProjectRepository projects;
    private final RequestRepository requests;
    private final NoteRepository notes;
    private final CallRepository calls;
    private final TeamService team;
    private final StatusService statuses;
    private final PaymentService payments;
    private final HomeCheckService homeCheck;
    private final EmailService emails;
    private final CustomerAccountService accounts;
    private final HistoryService history;
    private final CompanyClock clock;
    private final TicketService tickets;

    public TestingService(TestingRepository testing, TestingReader reader, InstallingService installing,
            PieceRepository pieces, ProjectRepository projects, RequestRepository requests,
            NoteRepository notes, CallRepository calls, TeamService team, StatusService statuses,
            PaymentService payments, HomeCheckService homeCheck, EmailService emails,
            CustomerAccountService accounts, HistoryService history, CompanyClock clock, TicketService tickets) {
        this.tickets = tickets;
        this.testing = testing;
        this.reader = reader;
        this.installing = installing;
        this.pieces = pieces;
        this.projects = projects;
        this.requests = requests;
        this.notes = notes;
        this.calls = calls;
        this.team = team;
        this.statuses = statuses;
        this.payments = payments;
        this.homeCheck = homeCheck;
        this.emails = emails;
        this.accounts = accounts;
        this.history = history;
        this.clock = clock;
    }

    // ------------------------------------------------------------------ the pages

    /** Step 7 as its customer sees it, from "Testing" on. */
    public Optional<Testing.Mine> mine(long requestId, long customerId, String status) {
        if (!STEP.contains(status)) {
            return Optional.empty();
        }
        List<Testing.Line> lines = testing.lines(requestId);
        List<Testing.Round> rounds = testing.rounds(requestId);
        Optional<Testing.Signed> signed = testing.signed(requestId);
        boolean canAnswer = StatusService.TESTING.equals(status) && signed.isEmpty();
        return Optional.of(new Testing.Mine(lines, rounds, testing.fixes(requestId), canAnswer, nextRound(rounds),
                canAnswer && TestingReader.allYes(lines, rounds), installing.lastPaymentCents(requestId),
                signed.orElse(null), reader.money(requestId).orElse(null), askedForSomethingNew(customerId)));
    }

    public Optional<Testing.OnRecord> onRecord(long requestId, String status) {
        return reader.onRecord(requestId, status);
    }

    private static int nextRound(List<Testing.Round> rounds) {
        return rounds.isEmpty() ? 1 : rounds.get(rounds.size() - 1).round() + 1;
    }

    /** The customer's own signed list, to read and print. Someone else's is answered like one that doesn't exist. */
    @Transactional(readOnly = true)
    public Testing.SignedList signedList(SignedInUser customer, long requestId) {
        Long customerId = customer.customerId();
        if (customerId == null || requests.customerOf(requestId).filter(owner -> owner.equals(customerId)).isEmpty()) {
            throw new NotFound("You have no request with this number.");
        }
        RequestRow request = requests.byId(requestId).orElseThrow();
        Testing.Signed signed = testing.signed(requestId)
                .orElseThrow(() -> new NotFound("This request has no signed test list."));
        return new Testing.SignedList(requestId, request.customer(), requests.addressOf(requestId),
                testing.lines(requestId), testing.rounds(requestId), signed);
    }

    // ------------------------------------------------------------------ the customer answers

    /**
     * The customer sends the list: Yes or No for every line, and with a No their own words. Each send
     * is a new round. One No makes it "Something to fix", and a fix is opened for each No.
     */
    @Transactional
    public void answer(SignedInUser customer, long requestId, Integer round, List<TestAnswer> answers) {
        RequestRow request = homeCheck.own(customer, requestId);
        if (!StatusService.TESTING.equals(request.status())) {
            throw new Refused(StatusService.SOMETHING_TO_FIX.equals(request.status())
                    ? "We have your answers, and we are fixing what doesn't work. You can try again after that."
                    : "There is no test list to answer right now.");
        }
        if (round == null || round != nextRound(testing.rounds(requestId))) {
            throw new Refused("We have these answers already. Look at your page again.");
        }
        List<Said> said = save(request, answers, null);
        List<Said> noes = said.stream().filter(each -> !each.works()).toList();
        notes.addFromCustomer(request.customerId(), noes.isEmpty() ? "Tried the test list: everything works."
                : "Tried the test list. " + inWords(noes), clock.now());
        history.record(customer, noes.isEmpty() ? "Answered the test list: every answer is Yes"
                : "Answered the test list: " + noes.size() + (noes.size() == 1 ? " answer is No" : " answers are No"),
                record(requestId));
    }

    /** One answer as it was saved: the line, Yes or No, and the customer's words. */
    private record Said(Testing.Line line, boolean works, String comment) {
    }

    private static String inWords(List<Said> noes) {
        return noes.stream().map(no -> "No to \"" + no.line().what() + "\": \"" + no.comment() + "\"")
                .collect(Collectors.joining(". ")) + ".";
    }

    /**
     * Saves a round, for a request that is held and is "Testing". Every line that was not taken out
     * gets exactly one answer. With a No the request becomes "Something to fix".
     */
    private List<Said> save(RequestRow request, List<TestAnswer> answers, Long enteredBy) {
        List<Testing.Line> lines = testing.lines(request.id()).stream().filter(line -> !line.takenOut()).toList();
        List<TestAnswer> sent = answers == null ? List.of() : answers;
        Set<Long> seen = new HashSet<>();
        List<Said> said = new ArrayList<>();
        for (Testing.Line line : lines) {
            List<TestAnswer> forLine = sent.stream().filter(each -> each != null && each.wantId() != null
                    && each.wantId() == line.wantId()).toList();
            if (forLine.size() != 1 || forLine.get(0).works() == null) {
                throw new Refused("Answer Yes or No for every line. This one is missing: \"" + line.what() + "\".");
            }
            seen.add(line.wantId());
            String comment = Words.tidy(forLine.get(0).comment());
            boolean works = forLine.get(0).works();
            if (!works && comment == null) {
                throw new Refused("Tell us in your own words what doesn't work: \"" + line.what() + "\".");
            }
            if (comment != null && comment.length() > LONGEST_WORDS) {
                throw new Refused("Please keep each answer under " + LONGEST_WORDS + " letters.");
            }
            said.add(new Said(line, works, comment));
        }
        if (sent.stream().anyMatch(each -> each == null || each.wantId() == null || !seen.contains(each.wantId()))) {
            throw new Refused("One of these answers isn't on your list. Look at your page again.");
        }
        OffsetDateTime now = clock.now();
        int round = nextRound(testing.rounds(request.id()));
        List<Said> noes = new ArrayList<>();
        for (Said each : said) {
            long answer = testing.addAnswer(each.line().wantId(), round, each.works(), each.comment(), now, enteredBy);
            if (!each.works()) {
                testing.addFix(request.id(), answer, each.line().what() + ": " + sentence(each.comment()), now);
                noes.add(each);
            }
        }
        if (!noes.isEmpty()) {
            statuses.set(request.id(), StatusService.SOMETHING_TO_FIX, StatusService.OPERATIONS);
            emails.send(request.customerId(), request.id(), "something-to-fix", null, request.email(),
                    request.firstName(), "We'll fix it, for free",
                    "Thank you for trying everything. This doesn't work yet: " + noes.stream()
                            .map(no -> no.line().what()).collect(Collectors.joining("; ")) + ". We call you to find "
                            + "a time, and come back to fix it. It costs nothing, and you don't pay until everything works.",
                    accounts.pageOf(request.customerId()).orElse(null));
        }
        return said;
    }

    // ------------------------------------------------------------------ the customer signs and pays

    /**
     * The customer signs the list and pays the last payment, in one step, with the pretend button.
     * Only when every answer of the newest round is Yes. The signature and the payment are saved
     * together or not at all. A payment that fails still signs the list: the request is "Finished",
     * the help and the warranty go on, and the payment stays open. The answer says whether it worked.
     */
    @Transactional
    public boolean sign(SignedInUser customer, long requestId, SignList body) {
        RequestRow request = homeCheck.own(customer, requestId);
        if (testing.signed(requestId).isPresent()) {
            throw new Refused("You signed your list already. Look at your page again.");
        }
        if (!StatusService.TESTING.equals(request.status())) {
            throw new Refused(StatusService.SOMETHING_TO_FIX.equals(request.status())
                    ? "We are still fixing something. You sign and pay only when everything works."
                    : "There is no test list to sign right now.");
        }
        List<Testing.Line> lines = testing.lines(requestId);
        List<Testing.Round> rounds = testing.rounds(requestId);
        if (rounds.isEmpty()) {
            throw new Refused("First try each thing on your list, and answer Yes or No.");
        }
        Testing.Round newest = rounds.get(rounds.size() - 1);
        if (body.round() == null || body.round() != newest.round()) {
            throw new Refused("Your list changed while you were looking at it. Look at your page again.");
        }
        if (!TestingReader.allYes(lines, rounds)) {
            throw new Refused("You sign and pay only when every answer is Yes. Please try your list again, and "
                    + "tell us what doesn't work. We fix it for free.");
        }
        String name = SigningService.typedName(body.typedName(), request.customer());
        byte[] picture = SigningService.picture(body.drawn());
        if (name == null && picture == null) {
            throw new Refused("Sign your list: draw your signature, or type your name.");
        }
        long owed = installing.lastPaymentCents(requestId);
        OffsetDateTime now = clock.now();
        LocalDate today = clock.today();
        LocalDate freeHelpUntil = today.plusDays(FREE_HELP_DAYS);
        LocalDate warrantyUntil = today.plusMonths(WARRANTY_MONTHS);
        testing.sign(requestId, newest.round(), name, picture, now, owed, freeHelpUntil, warrantyUntil);
        boolean works = owed == 0 || !Boolean.FALSE.equals(body.paymentWorks());
        if (owed > 0) {
            payments.pay(requestId, LAST, owed, works);
        }
        statuses.finish(requestId);

        String amount = PriceGuideService.dollars(owed);
        notes.addFromCustomer(request.customerId(), "Signed the test list: everything works." + (owed == 0 ? ""
                : works ? " Paid the last payment of " + amount + "."
                : " The last payment of " + amount + " didn't work, and is still open."), now);
        int howMany = installing.installed(requestId).stream().mapToInt(Job.Piece::howMany).sum();
        notes.add(request.customerId(), "Operations handed the customer over to Customer Service, with the list of the "
                + howMany + " smart devices in the home and where each is. Free help until " + Words.date(freeHelpUntil)
                + ", and the warranty until " + Words.date(warrantyUntil) + ".", null, now);
        emails.send(request.customerId(), requestId, "finished", null, request.email(), request.firstName(),
                "Your home is finished",
                "Thank you. You signed your test list"
                        + (owed > 0 && works ? " and paid your last payment of " + amount : "")
                        + ". Your 30 days of free help and your 12-month warranty start today: free help until "
                        + Words.date(freeHelpUntil) + ", and the warranty until " + Words.date(warrantyUntil)
                        + ". Your signed list and your receipt are on your page, and you can print them there."
                        + (works ? "" : " Your last payment of " + amount + " didn't work. You can try again on your "
                                + "page. Your help and your warranty go on."),
                accounts.pageOf(request.customerId()).orElse(null));
        history.record(customer, "Signed the test list" + (owed == 0 ? "" : works ? ", and paid the last payment of "
                + amount : ". The last payment of " + amount + " failed"), record(requestId));
        return works;
    }

    /**
     * The pretend button for a last payment that is still open: everything that is open, or the next
     * part when Finance agreed on a way to pay in parts. `openCents` is what the page showed, so a
     * double click never pays twice. The answer says whether the payment worked.
     */
    @Transactional
    public boolean payLast(SignedInUser customer, long requestId, PayLast body) {
        RequestRow request = homeCheck.own(customer, requestId);
        Testing.Money money = reader.money(requestId)
                .orElseThrow(() -> new Refused("You pay the last payment when you sign your test list."));
        if (money.openCents() <= 0) {
            throw new Refused("Your last payment is paid. Thank you.");
        }
        if (body.openCents() == null || body.openCents() != money.openCents()) {
            throw new Refused("Your page is out of date. Look at it again before you pay.");
        }
        boolean works = !Boolean.FALSE.equals(body.paymentWorks());
        long amount = money.nextCents();
        long payment = payments.pay(requestId, LAST, amount, works);
        String dollars = PriceGuideService.dollars(amount);
        long left = money.openCents() - (works ? amount : 0);
        if (works && money.plan() != null) {
            money.plan().parts().stream().filter(part -> part.paidAt() == null).findFirst()
                    .ifPresent(part -> testing.partPaid(requestId, part.position(), payment));
        }
        notes.addFromCustomer(request.customerId(), works ? "Paid " + dollars + " of the last payment."
                + (left > 0 ? " " + PriceGuideService.dollars(left) + " is still open." : " Everything is paid.")
                : "A payment of " + dollars + " for the last payment didn't work.", clock.now());
        if (works) {
            emails.send(request.customerId(), requestId, "last-payment-paid", null, request.email(),
                    request.firstName(), "We have your payment of " + dollars,
                    "Thank you. We have your payment of " + dollars + "." + (left > 0 ? " "
                            + PriceGuideService.dollars(left) + " is still open." : " Everything is paid.")
                            + " Your receipt is on your page.",
                    accounts.pageOf(request.customerId()).orElse(null));
        }
        history.record(customer, works ? "Paid " + dollars + " of the last payment"
                : "A payment of " + dollars + " for the last payment failed", record(requestId));
        return works;
    }

    // ------------------------------------------------------------------ she wants something new

    private boolean askedForSomethingNew(long customerId) {
        return requests.mine(customerId).stream().anyMatch(other -> SOMETHING_NEW.equals(other.picked())
                && CallingService.BEFORE_SIGNING.contains(other.status()));
    }

    /**
     * "She wants something new: that is a new quote." A new request for the same customer and home
     * starts with Sales and Marketing, and this one goes on as it is.
     */
    @Transactional
    public void somethingNew(SignedInUser customer, long requestId, String typed) {
        RequestRow request = homeCheck.own(customer, requestId);
        if (!STEP.contains(request.status())) {
            throw new Refused("To change what you ordered, please contact us.");
        }
        String text = Words.tidy(typed);
        if (text == null) {
            throw new Refused("Tell us what you'd like to add.");
        }
        if (text.length() > LONGEST_TEXT) {
            throw new Refused("Please keep it under 1,000 letters.");
        }
        if (askedForSomethingNew(request.customerId())) {
            throw new Refused("We have your new request already. A sales specialist will call you.");
        }
        OffsetDateTime now = clock.now();
        long added = requests.add(request.customerId(), request.homeId(), SOMETHING_NEW, now);
        statuses.set(added, StatusService.NEW, StatusService.SALES);
        notes.addFromCustomer(request.customerId(), "Wants something new: " + text, now);
        emails.send(request.customerId(), added, "something-new", null, request.email(), request.firstName(),
                "We have your new request",
                "You asked for something new: \"" + text + "\". That is a new quote. A sales specialist will call "
                        + "you, usually within two working days. Nothing changes for what we installed.",
                accounts.pageOf(request.customerId()).orElse(null));
        history.record(customer, "Asked for something new: a new request for a new quote", record(added));
    }

    // ------------------------------------------------------------------ the installation specialist

    /** A call about the list or about the fix. It is saved as a call, like every call to a customer. */
    @Transactional
    public void call(SignedInUser by, long requestId, Job.Seen seen, Boolean answered, String typed) {
        RequestRow request = installing.held(by, requestId, seen,
                List.of(StatusService.TESTING, StatusService.SOMETHING_TO_FIX, StatusService.FINISHED));
        afterFinishedOnlyForATicket(request);
        if (answered == null) {
            throw new Refused("Choose: the customer answered, or didn't.");
        }
        String about = Words.tidy(typed);
        if (answered && about == null) {
            throw new Refused("Write what the customer said.");
        }
        if (about != null && about.length() > LONGEST_TEXT) {
            throw new Refused("Please keep it under 1,000 letters.");
        }
        boolean fixing = !StatusService.TESTING.equals(request.status());
        calls.add(requestId, by.personId(), clock.now(), answered, (fixing ? "The fix: " : "The test list: ")
                + (about == null ? "no answer." : about));
        history.record(by, "Called the customer about the " + (fixing ? "fix" : "test list") + ": "
                + (answered ? "answered" : "no answer"), record(requestId));
    }

    /**
     * "We offer to go through it with her": the installation specialist types the customer's answers,
     * with the customer on the phone. The round says who entered it. The customer still signs and
     * pays on their own page.
     */
    @Transactional
    public void answersWithCustomer(SignedInUser by, long requestId, Job.Seen seen, List<TestAnswer> answers) {
        RequestRow request = installing.held(by, requestId, seen, StatusService.TESTING);
        List<Said> said = save(request, answers, by.personId());
        List<Said> noes = said.stream().filter(each -> !each.works()).toList();
        OffsetDateTime now = clock.now();
        calls.add(requestId, by.personId(), now, true, "The test list: went through it together on the phone.");
        notes.add(request.customerId(), "Went through the test list with the customer on the phone, and entered the "
                + "answers. " + (noes.isEmpty() ? "Everything works. The customer signs and pays on their own page."
                : inWords(noes)), by.personId(), now);
        if (noes.isEmpty()) {
            emails.send(request.customerId(), requestId, "sign-your-list", null, request.email(), request.firstName(),
                    "Everything works. Please sign your list",
                    "We went through your list together, and every answer is Yes. Please sign it and pay the last "
                            + "payment on your page.",
                    accounts.pageOf(request.customerId()).orElse(null));
        }
        history.record(by, "Entered the test list's answers with the customer on the phone", record(requestId));
    }

    /**
     * Plans a time to go back: the day, the time and who goes. First the customer is called: the time
     * is agreed on the phone. A fix that is not done yet can be planned again.
     */
    @Transactional
    public void planFix(SignedInUser by, long requestId, PlanFix body) {
        RequestRow request = installing.held(by, requestId, body.seen(), FIXING);
        afterFinishedOnlyForATicket(request);
        Testing.Fix fix = openFix(requestId, body.fixId());
        // After "Finished" the status doesn't say when the fix began: the fix itself does.
        OffsetDateTime since = fix.ticketId() == null ? request.since() : fix.createdAt();
        if (testing.callsSince(requestId, since).answered() == 0) {
            throw new Refused("First call the customer, and agree on a time. Then plan the fix.");
        }
        LocalDate day;
        LocalTime time;
        try {
            day = LocalDate.parse(body.day() == null ? "" : body.day().strip());
        } catch (DateTimeParseException e) {
            throw new Refused("Choose the day you go back.");
        }
        try {
            time = LocalTime.parse(body.time() == null ? "" : body.time().strip()).truncatedTo(ChronoUnit.MINUTES);
        } catch (DateTimeParseException e) {
            throw new Refused("Type the time you go back, such as 5:30 pm.");
        }
        LocalDate today = clock.today();
        if (day.isBefore(today)) {
            throw new Refused("That day is over. Choose today or a later day.");
        }
        if (day.isAfter(today.plusDays(60))) {
            throw new Refused("Choose a day in the next 60 days.");
        }
        Project.Saved project = projects.ofRequest(requestId).orElseThrow();
        Project.Person who = team.people(project.id()).stream()
                .filter(person -> !Project.PROJECT_SPECIALIST.equals(person.role()))
                .filter(person -> body.whoGoesId() != null && person.id() == body.whoGoesId()).findFirst()
                .orElseThrow(() -> new Refused("Choose who goes: someone of this job's team."));
        if (testing.isAway(who.id(), day)) {
            throw new Refused(who.name() + " is away on " + Words.day(day) + ". Choose another day, or someone else.");
        }
        if (day.equals(fix.day()) && time.toString().equals(fix.time()) && fix.whoGoesId() != null
                && fix.whoGoesId() == who.id()) {
            // A double click on the same plan changes nothing, and the customer gets one email.
            return;
        }
        OffsetDateTime now = clock.now();
        testing.plan(requestId, fix.id(), day, time, who.id(), by.personId(), now);
        String when = Words.day(day) + ", at " + Words.time(time);
        notes.add(request.customerId(), "Planned the fix: " + who.name() + " goes back on " + when + ". "
                + sentence(fix.why()), by.personId(), now);
        emails.send(request.customerId(), requestId, "fix-planned", null, request.email(), request.firstName(),
                "We come back on " + when,
                who.name().split(" ")[0] + " comes back on " + when + ", to fix this: " + sentence(fix.why())
                        + " It costs nothing.",
                accounts.pageOf(request.customerId()).orElse(null));
        history.record(by, "Planned a fix for " + day + " at " + time, record(requestId));
    }

    /**
     * A finished home has a job again only while a fix from a ticket is open: Customer Service handed
     * the problem to Operations.
     */
    private void afterFinishedOnlyForATicket(RequestRow request) {
        if (StatusService.FINISHED.equals(request.status()) && !reader.hasOpenTicketFix(request.id())) {
            throw new Refused("This request is finished. Nothing more can be done with it.");
        }
    }

    private Testing.Fix openFix(long requestId, Long fixId) {
        Testing.Fix fix = testing.fixes(requestId).stream().filter(each -> fixId != null && each.id() == fixId)
                .findFirst().orElseThrow(() -> new NotFound("This job has no such fix."));
        if (fix.doneAt() != null) {
            throw new Refused("This fix is done already. Look at the page again.");
        }
        return fix;
    }

    /**
     * What we did. A fix costs the customer nothing. A broken smart device is replaced with a new one for
     * free. What we can't make work is taken out, and its price comes off the last payment. When no
     * fix is open any more, the request is "Testing" again, and the customer tries the list.
     */
    @Transactional
    public void doFix(SignedInUser by, long requestId, DoFix body) {
        RequestRow request = installing.held(by, requestId, body.seen(), FIXING);
        afterFinishedOnlyForATicket(request);
        Testing.Fix fix = openFix(requestId, body.fixId());
        boolean fromTicket = StatusService.FINISHED.equals(request.status());
        if (fix.day() == null) {
            throw new Refused("Plan the fix first: the day, the time and who goes.");
        }
        if (fix.day().isAfter(clock.today())) {
            throw new Refused("This fix is planned for " + Words.day(fix.day()) + ". If you went earlier, plan it "
                    + "again first.");
        }
        String whatWeDid = Words.tidy(body.whatWeDid());
        if (whatWeDid == null) {
            throw new Refused("Write what you did. The customer reads it.");
        }
        if (whatWeDid.length() > LONGEST_TEXT) {
            throw new Refused("Please keep it under 1,000 letters.");
        }
        OffsetDateTime now = clock.now();
        Long wantId = null;
        String more = "";
        if (Testing.REPLACED.equals(body.outcome())) {
            Job.Piece old = installed(requestId, body.pieceId());
            pieces.remove(requestId, old.id(), now, "Replaced: it was broken");
            pieces.add(request.homeId(), requestId, old.roomId(), old.pieceKey(), old.piece(), old.howMany(),
                    old.controls(), by.personId(), now);
            more = " Replaced a broken smart device with a new one, for free: " + old.piece() + " in the " + old.room() + ".";
        } else if (fromTicket && Testing.TOOK_OUT.equals(body.outcome())) {
            // The test list is signed and paid: nothing comes off it any more.
            throw new Refused("Choose what you did: fixed it, or replaced a smart device.");
        } else if (Testing.TOOK_OUT.equals(body.outcome())) {
            wantId = fix.answerId() == null ? null : testing.wantOf(fix.answerId()).orElse(null);
            more = takeOut(by, request, wantId, body.pieceIds(), now);
        } else if (!Testing.FIXED.equals(body.outcome())) {
            throw new Refused("Choose what you did: fixed it, replaced a smart device, or took it out.");
        }
        testing.done(requestId, fix.id(), sentence(whatWeDid), body.outcome(), wantId, by.personId(), now);
        notes.add(request.customerId(), "Did the fix, for free: " + sentence(whatWeDid)
                + more, by.personId(), now);
        history.record(by, "Did a fix: " + body.outcome(), record(requestId));
        if (fromTicket) {
            // The request stays "Finished". The ticket goes back to the customer: only they say it is solved.
            if (fix.ticketId() != null) {
                tickets.fixDone(by, fix.ticketId(), "We came to your home. What we did: " + sentence(whatWeDid) + more
                        + " It cost nothing. Please tell us on this page whether it works now.");
            }
            return;
        }
        if (testing.fixes(requestId).stream().allMatch(each -> each.doneAt() != null)) {
            statuses.set(requestId, StatusService.TESTING, StatusService.CUSTOMER);
            emails.send(request.customerId(), requestId, "try-again", null, request.email(), request.firstName(),
                    "We fixed it. Please try your list again",
                    "What we did: " + sentence(whatWeDid) + more + " It cost nothing. "
                            + "Please look at your list on your page again, and tell us whether everything works.",
                    accounts.pageOf(request.customerId()).orElse(null));
        }
    }

    private Job.Piece installed(long requestId, Long pieceId) {
        return installing.installed(requestId).stream().filter(piece -> pieceId != null && piece.id() == pieceId)
                .findFirst().orElseThrow(() -> new Refused("Choose a smart device that is installed in this home."));
    }

    /**
     * "We can't make something work: we take it out, and take its price off the last payment." The
     * smart devices go, each at the price the customer was to pay for it, and the line of the test list no
     * longer needs a Yes. Something always stays on the list.
     */
    private String takeOut(SignedInUser by, RequestRow request, Long wantId, List<Long> pieceIds, OffsetDateTime now) {
        long requestId = request.id();
        List<Testing.Line> lines = testing.lines(requestId);
        Testing.Line line = lines.stream().filter(each -> wantId != null && each.wantId() == wantId).findFirst()
                .orElseThrow(() -> new Refused("This fix has no line of the test list to take out."));
        if (lines.stream().filter(each -> !each.takenOut()).count() <= 1) {
            throw new Refused("Something has to stay on the list. If nothing can be made to work, talk to the "
                    + "installation manager.");
        }
        if (pieceIds == null || pieceIds.isEmpty()) {
            throw new Refused("Tick the smart devices you took out.");
        }
        long off = 0;
        List<String> gone = new ArrayList<>();
        for (Long pieceId : new java.util.LinkedHashSet<>(pieceIds)) {
            Job.Piece piece = installed(requestId, pieceId);
            if (PriceGuideService.HUB.equals(piece.pieceKey())) {
                throw new Refused("The hub stays. Every other smart device talks to it.");
            }
            pieces.remove(requestId, piece.id(), now, "Taken out: we couldn't make it work");
            gone.add(piece.howMany() + " x " + piece.piece() + " in the " + piece.room());
            Optional<InstallingService.Priced> price = installing.priceOf(requestId, piece.pieceKey());
            if (price.isPresent()) {
                pieces.addExtra(requestId, price.get().pieceId(), piece.piece(), price.get().cents(), piece.howMany(),
                        Job.TAKEN_OUT, "We couldn't make this work: " + line.what() + ".", null, null, by.personId(), now);
                off += price.get().cents() * piece.howMany();
            }
        }
        String amount = PriceGuideService.dollars(off);
        emails.send(request.customerId(), requestId, "taken-out", null, request.email(), request.firstName(),
                "We took something out, and you don't pay for it",
                "We couldn't make this work: " + line.what() + ". We took out " + String.join(", ", gone) + ". "
                        + (off > 0 ? amount + " comes off your last payment." : "It costs you nothing."),
                accounts.pageOf(request.customerId()).orElse(null));
        return " We couldn't make this work: " + line.what() + ". Took out " + String.join(", ", gone) + "."
                + (off > 0 ? " " + amount + " comes off the last payment." : "");
    }

    // ------------------------------------------------------------------ Finance

    /** The last payments, the open ones first, each with what Finance does now. */
    @Transactional(readOnly = true)
    public List<Testing.LastPayment> lastPayments(SignedInUser reader) {
        LocalDate today = clock.today();
        List<Testing.LastPayment> rows = new ArrayList<>();
        Map<Long, Testing.Plan> plans = testing.plans();
        for (TestingRepository.Owed owed : testing.owed()) {
            Testing.Money money = TestingReader.money(owed.lastPaymentCents(), owed.paidCents(),
                    plans.get(owed.requestId()));
            TestingRepository.Calls made = owed.calls();
            int days = daysOpen(owed.signedAt(), today);
            boolean open = money.openCents() > 0;
            String toDo = null;
            boolean late = false;
            if (open && money.plan() != null) {
                Testing.Part next = money.plan().parts().stream().filter(part -> part.paidAt() == null).findFirst()
                        .orElseThrow();
                late = next.dueDay().isBefore(today);
                toDo = late ? "Part " + next.position() + " was due on " + Words.day(next.dueDay()) + ". Call the customer"
                        : "Wait for part " + next.position() + ", due on " + Words.day(next.dueDay());
            } else if (open && days >= PARTS_DAY) {
                toDo = "Agree on a way to pay in parts";
                late = true;
            } else if (open && days >= CALL_DAY) {
                late = made.howMany() == 0;
                toDo = late ? "Call about the last payment" : "Called. On day " + PARTS_DAY + ", agree on a way to pay in parts";
            } else if (open) {
                toDo = days >= REMINDER_DAY ? "We sent a reminder. Call on day " + CALL_DAY
                        : "The customer can try again on their page. We send a reminder on day " + REMINDER_DAY;
            }
            boolean may = open && reader != null && reader.may(COLLECT);
            rows.add(new Testing.LastPayment(owed.requestId(), owed.customerId(), owed.customer(), owed.phone(),
                    owed.signedAt(), days, money, made.howMany(), made.last(), toDo, late, may,
                    may && money.plan() == null && days >= PARTS_DAY));
        }
        rows.sort((a, b) -> Boolean.compare(b.money().openCents() > 0, a.money().openCents() > 0));
        return rows;
    }

    private static int daysOpen(OffsetDateTime signedAt, LocalDate today) {
        return (int) ChronoUnit.DAYS.between(signedAt.atZoneSameInstant(CompanyClock.ZONE).toLocalDate(), today);
    }

    /** A last payment that is still open, held until this piece of work is saved. */
    private Testing.Money stillOpen(long requestId) {
        if (!requests.hold(requestId)) {
            throw new NotFound("There is no last payment with this number.");
        }
        Testing.Money money = reader.money(requestId)
                .orElseThrow(() -> new NotFound("There is no last payment with this number."));
        if (money.openCents() <= 0) {
            throw new Refused("This last payment is paid. Nothing is open.");
        }
        return money;
    }

    /** "Finance calls on day 7." The call is saved on the customer's record. */
    @Transactional
    public void financeCall(SignedInUser by, long requestId, FinanceCall body) {
        stillOpen(requestId);
        RequestRow request = requests.byId(requestId).orElseThrow();
        Testing.Signed signed = testing.signed(requestId).orElseThrow();
        if (by.personId() == null) {
            throw new Refused("Only someone who works here calls a customer.");
        }
        if (body.calls() == null || body.calls() != testing.paymentCallsSince(requestId, signed.signedAt())) {
            throw new Refused(CallingService.CHANGED);
        }
        if (body.answered() == null) {
            throw new Refused("Choose: the customer answered, or didn't.");
        }
        String about = Words.tidy(body.about());
        if (body.answered() && about == null) {
            throw new Refused("Write what the customer said.");
        }
        if (about != null && about.length() > LONGEST_TEXT) {
            throw new Refused("Please keep it under 1,000 letters.");
        }
        calls.add(requestId, by.personId(), clock.now(), body.answered(), TestingRepository.ABOUT_LAST_PAYMENT
                + (about == null ? "no answer." : about));
        history.record(by, "Called " + request.customer() + " about the last payment: "
                + (body.answered() ? "answered" : "no answer"), record(requestId));
    }

    /**
     * "On day 30, Finance agrees on a way to pay in parts": equal parts, a month apart, from the day
     * Finance and the customer agreed on. Together the parts are exactly what is open.
     */
    @Transactional
    public void agreeParts(SignedInUser by, long requestId, AgreeParts body) {
        Testing.Money money = stillOpen(requestId);
        RequestRow request = requests.byId(requestId).orElseThrow();
        Testing.Signed signed = testing.signed(requestId).orElseThrow();
        if (by.personId() == null) {
            throw new Refused("Only someone who works here agrees on a way to pay.");
        }
        if (money.plan() != null) {
            throw new Refused("A way to pay in parts is agreed already. Look at the page again.");
        }
        LocalDate today = clock.today();
        int days = daysOpen(signed.signedAt(), today);
        if (days < PARTS_DAY) {
            throw new Refused("We agree on a way to pay in parts once a last payment has been open for " + PARTS_DAY
                    + " days. This one has been open for " + days + (days == 1 ? " day." : " days."));
        }
        if (body.parts() == null || body.parts() < FEWEST_PARTS || body.parts() > MOST_PARTS) {
            throw new Refused("Type how many parts, from " + FEWEST_PARTS + " to " + MOST_PARTS + ".");
        }
        LocalDate first;
        try {
            first = LocalDate.parse(body.firstDay() == null ? "" : body.firstDay().strip());
        } catch (DateTimeParseException e) {
            throw new Refused("Choose the day the first part is due.");
        }
        if (first.isBefore(today) || first.isAfter(today.plusDays(90))) {
            throw new Refused("The first part is due today or later, in the next 90 days.");
        }
        int parts = body.parts();
        long open = money.openCents();
        if (open < parts) {
            throw new Refused("That is too many parts for " + PriceGuideService.dollars(open) + ".");
        }
        OffsetDateTime now = clock.now();
        long plan = testing.addPlan(requestId, open, parts, by.personId(), now);
        // Equal parts, rounded up to a whole cent. The last part is what is left, so nothing is paid twice.
        long each = (open + parts - 1) / parts;
        long left = open;
        List<String> said = new ArrayList<>();
        for (int i = 0; i < parts; i++) {
            long amount = i == parts - 1 ? left : Math.min(each, left - (parts - 1 - i));
            LocalDate due = first.plusMonths(i);
            testing.addPart(plan, i + 1, due, amount);
            said.add(PriceGuideService.dollars(amount) + " by " + Words.date(due));
            left -= amount;
        }
        String whole = PriceGuideService.dollars(open);
        notes.add(request.customerId(), "Agreed on a way to pay the last payment of " + whole + " in " + parts
                + " parts: " + String.join(", ", said) + ".", by.personId(), now);
        emails.send(request.customerId(), requestId, "pay-in-parts", null, request.email(), request.firstName(),
                "Your last payment, in " + parts + " parts",
                "We agreed on a way to pay your last payment of " + whole + " in " + parts + " parts: "
                        + String.join(", ", said) + ". You pay each part on your page. Your help and your warranty go on.",
                accounts.pageOf(request.customerId()).orElse(null));
        history.record(by, "Agreed on a way to pay " + whole + " in " + parts + " parts", record(requestId));
    }

    // ------------------------------------------------------------------ Customer Service

    /** The finished customers Operations handed over, the newest first, with what is in their home. */
    @Transactional(readOnly = true)
    public List<Testing.Handed> handedOver() {
        LocalDate today = clock.today();
        List<Testing.Handed> rows = new ArrayList<>();
        for (TestingRepository.Home home : testing.finishedHomes()) {
            rows.add(new Testing.Handed(home.requestId(), home.customerId(), home.customer(), home.address(),
                    home.phone(), home.email(), home.signedAt(), home.freeHelpUntil(), home.warrantyUntil(),
                    !today.isAfter(home.freeHelpUntil()), !today.isAfter(home.warrantyUntil()), home.pieces(),
                    home.rooms(), TestingReader.money(home.lastPaymentCents(), home.paidCents(), null).openCents()));
        }
        return rows;
    }

    // ------------------------------------------------------------------ when days pass

    /**
     * What step 7 needs when days pass. "She doesn't try the list: we send a reminder on day 3." "The
     * last payment fails: we send a reminder on day 3." Safe to run twice: each email goes out once.
     */
    @Transactional
    public void followUp() {
        LocalDate today = clock.today();
        for (RequestRow open : requests.openToHold()) {
            if (!StatusService.TESTING.equals(open.status())) {
                continue;
            }
            // The customer may be answering right now: wait for them, then look at the request as it is.
            requests.hold(open.id());
            RequestRow request = requests.byId(open.id()).orElseThrow();
            long days = ChronoUnit.DAYS.between(request.since().atZoneSameInstant(CompanyClock.ZONE).toLocalDate(), today);
            if (StatusService.TESTING.equals(request.status()) && days >= TestingReader.REMINDER_DAY) {
                emails.send(request.customerId(), request.id(), "test-reminder", "status " + request.statusId(),
                        request.email(), request.firstName(), "Does everything work?",
                        "Please try each thing on your list, and tell us Yes or No on your page. If you'd like, "
                                + "we can go through it with you on the phone.",
                        accounts.pageOf(request.customerId()).orElse(null));
            }
        }
        for (long requestId : testing.openWithoutPlan()) {
            // The customer may be paying right now: wait for them, then look at the payment as it is.
            requests.hold(requestId);
            Testing.Money money = reader.money(requestId).orElseThrow();
            Testing.Signed signed = testing.signed(requestId).orElseThrow();
            if (money.openCents() > 0 && money.plan() == null && daysOpen(signed.signedAt(), today) >= REMINDER_DAY) {
                RequestRow request = requests.byId(requestId).orElseThrow();
                emails.send(request.customerId(), requestId, "last-payment-reminder", "last payment " + requestId,
                        request.email(), request.firstName(), "Your last payment is still open",
                        "Your last payment of " + PriceGuideService.dollars(money.openCents()) + " is still open. "
                                + "You can try again on your page. Your help and your warranty go on.",
                        accounts.pageOf(request.customerId()).orElse(null));
            }
        }
    }

    private static String record(long requestId) {
        return "Request " + requestId;
    }

    /** Typed words as a sentence: with a full stop, unless they end with one already. */
    private static String sentence(String words) {
        return words.matches("(?s).*[.!?][\"')]?") ? words : words + ".";
    }

    /** What the customer's page says at the top, for a status of step 7. */
    public static String forCustomer(MyRequest request, Testing.Mine mine) {
        if (mine == null) {
            return null;
        }
        if (StatusService.SOMETHING_TO_FIX.equals(request.status())) {
            return "Thank you for telling us what doesn't work. We come back and fix it, for free. You don't pay "
                    + "until everything works.";
        }
        if (StatusService.FINISHED.equals(request.status())) {
            return "Everything works, and your home is finished. Your 30 days of free help and your 12-month "
                    + "warranty have started." + (mine.money() != null && mine.money().openCents() > 0
                            ? " Your last payment is still open." : "");
        }
        if (mine.canSign()) {
            return "Every answer is Yes. Now you can sign your list and pay the last payment.";
        }
        return mine.fixes().isEmpty()
                ? "Everything is installed. Now it's your turn: try the things on your list this evening."
                : "We did the fix. Please try the things on your list again.";
    }
}
