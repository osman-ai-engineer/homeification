package com.homeification.service.sales;

import com.homeification.config.ApiErrors;
import com.homeification.model.sales.Call;
import com.homeification.model.sales.Customer;
import com.homeification.model.sales.CustomerRecord;
import com.homeification.model.sales.CustomerRecord.Event;
import com.homeification.model.finance.Payment;
import com.homeification.model.sales.Home;
import com.homeification.model.sales.Note;
import com.homeification.model.sales.RequestRecord;
import com.homeification.model.sales.RequestRow;
import com.homeification.model.sales.Seen;
import com.homeification.model.sales.ToDo;
import com.homeification.model.security.SignedInUser;
import com.homeification.model.shared.StatusRow;
import com.homeification.model.technology.Email;
import com.homeification.repository.sales.CallRepository;
import com.homeification.repository.sales.CustomerRepository;
import com.homeification.repository.sales.HomeRepository;
import com.homeification.repository.sales.NoteRepository;
import com.homeification.repository.sales.RequestRepository;
import com.homeification.service.security.CustomerAccountService;
import com.homeification.model.customerservice.Help;
import com.homeification.model.customerservice.Ticket;
import com.homeification.service.customerservice.HappyService;
import com.homeification.service.customerservice.PackageService;
import com.homeification.service.customerservice.RefundService;
import com.homeification.service.customerservice.TicketService;
import com.homeification.service.finance.PaymentService;
import com.homeification.service.operations.InstallationService;
import com.homeification.service.operations.TestingReader;
import com.homeification.service.operations.VisitService;
import com.homeification.service.product.PriceGuideService;
import com.homeification.service.shared.StatusService;
import com.homeification.service.technology.EmailService;
import java.util.ArrayList;
import java.util.Comparator;
import com.homeification.model.projects.Project;
import com.homeification.service.projects.ProjectService;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The customer's record: everything about one customer, in the order it happened.
 * Every department that works for customers reads it, so nobody asks the customer the same thing twice.
 * Each department changes only its own part: the record says what the person reading may do.
 */
@Service
public class CustomerRecordService {

    /** The permission of the roles that call customers and write down what they want. */
    public static final String MAKE_CALLS = "sales.calls.make";

    /** The permission of the roles that write and send quotes. */
    public static final String WRITE_QUOTES = "sales.quotes.write";

    private final CustomerRepository customers;
    private final HomeRepository homes;
    private final RequestRepository requests;
    private final NoteRepository notes;
    private final CallRepository calls;
    private final StatusService statuses;
    private final RequirementsService requirements;
    private final SalesToDo toDo;
    private final EmailService emails;
    private final HomeCheckService homeCheck;
    private final VisitService visits;
    private final QuoteService quotes;
    private final PriceGuideService priceGuide;
    private final InstallationService installations;
    private final SigningService signing;
    private final PaymentService payments;
    private final RefundService refunds;
    private final ProjectService projects;
    private final TestingReader testing;
    private final TicketService tickets;
    private final PackageService packages;
    private final HappyService happy;
    private final com.homeification.service.executive.WaitService waits;

    public CustomerRecordService(CustomerRepository customers, HomeRepository homes, RequestRepository requests,
            NoteRepository notes, CallRepository calls, StatusService statuses, RequirementsService requirements,
            SalesToDo toDo, EmailService emails, HomeCheckService homeCheck, VisitService visits, QuoteService quotes,
            PriceGuideService priceGuide, InstallationService installations, SigningService signing,
            PaymentService payments, RefundService refunds, ProjectService projects, TestingReader testing,
            TicketService tickets, PackageService packages, HappyService happy,
            com.homeification.service.executive.WaitService waits) {
        this.waits = waits;
        this.tickets = tickets;
        this.packages = packages;
        this.happy = happy;
        this.testing = testing;
        this.projects = projects;
        this.installations = installations;
        this.signing = signing;
        this.payments = payments;
        this.refunds = refunds;
        this.homeCheck = homeCheck;
        this.visits = visits;
        this.quotes = quotes;
        this.priceGuide = priceGuide;
        this.customers = customers;
        this.homes = homes;
        this.requests = requests;
        this.notes = notes;
        this.calls = calls;
        this.statuses = statuses;
        this.requirements = requirements;
        this.toDo = toDo;
        this.emails = emails;
    }

    /** The record as one person reads it, with what they may do on each request now. */
    @Transactional(readOnly = true)
    public CustomerRecord of(long customerId, SignedInUser reader) {
        Customer customer = customers.byId(customerId)
                .orElseThrow(() -> new ApiErrors.NotFound("There is no customer with this number."));
        List<Call> theirCalls = calls.ofCustomer(customerId);
        List<RequestRecord> theirRequests = requests.ofCustomer(customerId).stream()
                .map(r -> request(r, customer, theirCalls, reader))
                .toList();
        List<Note> theirNotes = notes.ofCustomer(customerId);
        // A link to choose a password opens the customer's page, so the record shows the email without it.
        List<Email> theirEmails = emails.ofCustomer(customerId).stream().map(CustomerRecordService::withoutThePrivateLink)
                .toList();
        List<Home> theirHomes = homes.ofCustomer(customerId).stream()
                .map(home -> home.with(homes.roomsOf(home.id()))).toList();

        // Things saved at the same moment stay in this order: asking, the call, the status, the note, the email.
        List<Event> timeline = new ArrayList<>();
        for (RequestRecord request : theirRequests) {
            timeline.add(new Event(request.arrived(), "Asked for help: " + request.picked(), customer.name()));
        }
        for (Call call : theirCalls) {
            timeline.add(new Event(call.at(), "Called: " + (call.answered() ? "answered" : "no answer") + ". "
                    + call.about(), call.by()));
        }
        for (RequestRecord request : theirRequests) {
            for (StatusRow status : request.statuses()) {
                timeline.add(new Event(status.since(), statusLine(status), status.whoHasIt(), status.lastedSeconds()));
            }
        }
        // A payment for a visit is in the customer's own note. The first and the last payment are shown here,
        // also when one failed.
        for (RequestRecord request : theirRequests) {
            for (Payment payment : request.payments()) {
                boolean first = PaymentService.FIRST.equals(payment.whatFor());
                if (first || PaymentService.LAST.equals(payment.whatFor())) {
                    timeline.add(new Event(payment.paidAt(), (payment.worked() ? "Paid " : "A payment failed: ")
                            + PriceGuideService.dollars(payment.amountCents()) + (first ? ", the first payment"
                                    : ", the last payment"), customer.name()));
                }
            }
        }
        for (Note note : theirNotes) {
            timeline.add(new Event(note.writtenAt(), note.note(), note.writtenBy()));
        }
        for (Email email : theirEmails) {
            timeline.add(new Event(email.sentAt(), "We emailed: " + email.subject(), "Homeification"));
        }
        // Customer Service's part: what happened after a home was finished.
        List<Ticket.Page> theirTickets = tickets.ofCustomer(customerId, reader);
        for (Ticket.Page ticket : theirTickets) {
            for (Ticket.Status status : ticket.statuses()) {
                timeline.add(new Event(status.since(), "Ticket " + ticket.ticketId() + ": " + status.status()
                        + (status.reason() == null ? "" : ": " + status.reason())
                        + ("Nobody".equals(status.waitingFor()) ? "" : ". Waiting for " + status.waitingFor()),
                        status.whoHasIt(), status.lastedSeconds()));
            }
            for (Ticket.Message message : ticket.messages()) {
                timeline.add(new Event(message.at(), "Ticket " + ticket.ticketId() + ": \"" + message.text() + "\"",
                        message.ours() ? message.by() : customer.name()));
            }
        }
        List<Help.Sold> theirPackages = packages.ofCustomer(customerId, reader);
        for (Help.Sold sold : theirPackages) {
            timeline.add(new Event(sold.startedAt(), "Took the " + sold.name() + " package, for "
                    + PriceGuideService.dollars(sold.priceCents()) + " a month", customer.name()));
            if (sold.endedAt() != null) {
                timeline.add(new Event(sold.endedAt(), "Stopped the " + sold.name() + " package", customer.name()));
            }
        }
        List<Help.HappyOf> theirAnswers = new ArrayList<>();
        for (RequestRecord request : theirRequests) {
            Help.Happy answer = happy.of(request.id());
            if (answer.asked()) {
                theirAnswers.add(new Help.HappyOf(request.id(), answer));
            }
            if (answer.answeredAt() != null) {
                timeline.add(new Event(answer.answeredAt(), "Answered \"Are you happy with your home?\": "
                        + (answer.happy() ? "Yes" : "No") + (answer.words() == null ? "" : ". \"" + answer.words() + "\""),
                        customer.name()));
            }
        }
        timeline.sort(Comparator.comparing(Event::at));
        // "We kept every status with its time, so now we can add them up": one finished request's waits.
        List<CustomerRecord.WaitsOf> theirWaits = new ArrayList<>();
        for (RequestRecord request : theirRequests) {
            waits.of(request.id()).ifPresent(found -> theirWaits.add(new CustomerRecord.WaitsOf(request.id(),
                    inTheirName(found, customer.firstName()))));
        }
        return new CustomerRecord(customer, theirHomes, theirRequests, theirNotes, theirEmails, timeline,
                new Help.OnRecord(theirTickets, theirPackages, theirAnswers), theirWaits);
    }

    /** Where the count says "The customer", the record says who that is: "Maya", and "The day Maya picked". */
    private static com.homeification.model.executive.Results.Waits inTheirName(
            com.homeification.model.executive.Results.Waits found, String firstName) {
        return new com.homeification.model.executive.Results.Waits(found.homes(), found.seconds(), found.inWords(),
                found.by().stream().map(wait -> new com.homeification.model.executive.Results.Wait(
                        StatusService.waitingFor(wait.who(), firstName), wait.seconds(), wait.inWords())).toList(),
                found.longest());
    }

    private RequestRecord request(RequestRecord r, Customer customer, List<Call> theirCalls, SignedInUser reader) {
        // Where the database says "The customer", the record says who that is.
        List<StatusRow> itsStatuses = statuses.of(r.id()).stream()
                .map(status -> status.waitingFor() != null
                        ? status.waitingFor(StatusService.waitingFor(status.waitingFor(), customer.firstName())) : status)
                .toList();
        String waitingFor = StatusService.waitingFor(r.waitingFor(), customer.firstName());
        List<Call> itsCalls = theirCalls.stream().filter(call -> call.requestId() == r.id()).toList();
        RequestRow row = requests.byId(r.id()).orElseThrow();
        boolean open = !StatusService.isOver(r.status());
        Optional<Project.View> project = projects.of(r.id(), reader);
        // Once a project specialist runs it, what is due is the project's, not Sales and Marketing's.
        ToDo next = !open ? null : project.filter(view -> view.due() != null)
                .map(view -> new ToDo(view.due(), false, view.late())).orElseGet(() -> toDo.of(row));
        List<String> actions = actions(row, reader, quotes.newQuoteNeeded(row));
        // Only "Called, no answer" waits for an answer to our email: later notes from the customer are not one.
        String answered = StatusService.CALLED_NO_ANSWER.equals(r.status()) ? inTheirWords(row.answeredSince()) : null;
        String question = row.openQuestion() == null || !open ? null
                : row.openQuestion().substring(RequestRepository.PRICE_QUESTION.length());
        return new RequestRecord(r.id(), r.homeId(), r.picked(), r.arrived(), r.heardFrom(), r.status(), r.whoHasIt(),
                waitingFor, itsStatuses, r.callAt(), r.callWords(), next == null ? null : next.what(),
                next != null && next.late(), answered, itsCalls,
                requirements.of(r.id()).orElse(null), actions, new Seen(row.statusId(), row.calls()),
                homeCheck.of(r.id(), HomeCheckService.forStaff(customer.id())).orElse(null),
                visits.onRecord(r.id()).orElse(null), quotes.onRecord(row, reader),
                actions.contains("quote") ? quotes.draft(row) : null, priceGuide.questionsOf(r.id()), question,
                row.fewerRooms() == null || !open ? null
                        : row.fewerRooms().substring(RequestRepository.FEWER_ROOMS.length()),
                installations.onRecord(r.id()).orElse(null), signing.onRecord(r.id()).orElse(null),
                payments.ofRequest(r.id()), refunds.ofRequest(r.id(), reader), project.orElse(null),
                testing.onRecord(r.id(), r.status()).orElse(null));
    }

    /**
     * What this reader may do with a request now. Only the roles that call customers get any, and the
     * backend checks each one again when it is done.
     */
    private static List<String> actions(RequestRow request, SignedInUser reader, boolean newQuoteNeeded) {
        if (!reader.may(MAKE_CALLS) || !CallingService.BEFORE_SIGNING.contains(request.status())) {
            return List.of();
        }
        if (request.ownerId() == null) {
            return List.of("take");
        }
        if (!request.ownerId().equals(reader.personId())) {
            return List.of("take-over");
        }
        List<String> actions = new ArrayList<>();
        if (CallingService.NOT_TALKED.contains(request.status())) {
            actions.addAll(List.of("no-answer", "agree-time", "requirements"));
        }
        if (StatusService.REQUIREMENTS_CONFIRMED.equals(request.status())) {
            actions.add("send-link");
        }
        boolean received = StatusService.PHOTOS_RECEIVED.equals(request.status());
        boolean priced = StatusService.QUOTE_SENT.equals(request.status());
        if (StatusService.WAITING_FOR_PHOTOS.equals(request.status()) || received) {
            actions.addAll(List.of("ask-again", "unsafe-outlet"));
        }
        if (received) {
            actions.add("electrician");
            if (!request.listChecked()) {
                actions.add("list-complete");
            }
        }
        // A sent quote is done, until the customer asks for a change or the price is no longer valid.
        boolean quoteDone = priced && !newQuoteNeeded;
        if (received || (priced && !quoteDone)) {
            actions.add("product-question");
        }
        if (received || priced) {
            if (reader.may(WRITE_QUOTES)) {
                if (request.quoteWaitingCents() != null) {
                    actions.add("quote-take-back");
                } else if (quoteDone) {
                    actions.add("quote-done");
                } else if (priced || request.listChecked()) {
                    actions.add("quote");
                }
            }
        }
        if (priced && request.openQuestion() != null) {
            actions.add("answer-question");
        }
        if (CallingService.TALKED.contains(request.status())) {
            actions.add("call");
        }
        actions.add("close");
        return actions;
    }

    /** The customer's answer to "When is a good time?", without the words the note starts with. */
    private static String inTheirWords(String note) {
        return note != null && note.startsWith(RequestService.GOOD_TIME) ? note.substring(RequestService.GOOD_TIME.length()) : note;
    }

    private static Email withoutThePrivateLink(Email email) {
        boolean secret = email.link() != null && email.link().startsWith(CustomerAccountService.CHOOSE_PASSWORD);
        return secret ? email.withoutLink() : email;
    }

    private static String statusLine(StatusRow status) {
        String line = "Status: " + status.status();
        if (status.reason() != null) {
            line += ": " + status.reason();
        }
        if (status.waitingFor() != null) {
            // "Waiting for the supplier", and "Waiting for the day Maya picked".
            String who = status.waitingFor();
            line += ". Waiting for " + (who.startsWith("The ") ? "the " + who.substring(4) : who);
        }
        return line;
    }
}
