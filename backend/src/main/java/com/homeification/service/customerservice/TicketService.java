package com.homeification.service.customerservice;

import com.homeification.config.ApiErrors.NotFound;
import com.homeification.config.ApiErrors.Refused;
import com.homeification.model.customerservice.Ticket;
import com.homeification.model.customerservice.Ticket.Saved;
import com.homeification.model.customerservice.Ticket.Seen;
import com.homeification.model.customerservice.TicketRequests.NewTicket;
import com.homeification.model.operations.Job;
import com.homeification.model.operations.Testing;
import com.homeification.model.sales.Customer;
import com.homeification.model.sales.RequestRow;
import com.homeification.model.security.SignedInUser;
import com.homeification.repository.customerservice.LessonRepository;
import com.homeification.repository.customerservice.PackageRepository;
import com.homeification.repository.customerservice.TicketRepository;
import com.homeification.repository.operations.PieceRepository;
import com.homeification.repository.operations.TestingRepository;
import com.homeification.repository.sales.CustomerRepository;
import com.homeification.repository.sales.RequestRepository;
import com.homeification.service.product.PriceGuideService;
import com.homeification.service.security.CustomerAccountService;
import com.homeification.service.shared.StatusService;
import com.homeification.service.shared.Words;
import com.homeification.service.technology.CompanyClock;
import com.homeification.service.technology.EmailService;
import com.homeification.service.technology.HistoryService;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Customer Service's tickets. A customer writes on their own page, and it becomes a ticket on their
 * record. A ticket has its own status: New (it waits for Customer Service), Answered (it waits for
 * the customer), Solved. Only whoever asked says it is solved: we never close a ticket because an
 * answer was sent. The request stays "Finished".
 *
 * A ticket from the contact form has no customer: we don't know who is asking, so it never shows or
 * links anyone's record, and we talk about nobody's home there.
 */
@Service
public class TicketService {

    public static final String SEE = "service.tickets.see";
    public static final String WORK = "service.tickets.work";

    public static final String THE_ASKER = "The person who asked";
    public static final String CHANGED = "This ticket changed while you were looking at it. Look at it again.";

    /** What the specialist reads before answering someone we don't know. */
    public static final String RULE = "We don't know who is asking here. If they ask about a customer's home, we "
            + "tell them nothing: not whether someone is our customer, and nothing about what is in a home. We talk "
            + "about a home only with its customer, on their own page.";

    public static final String SAFETY = "If you smell burning, or an outlet is hot: leave it alone. If there is smoke "
            + "or fire, call the emergency services now. Then call a licensed electrician.";

    /** Safety wording that is ready to insert, in the words of the customer's journey. */
    public static final List<Ticket.Ready> READY = List.of(
            new Ticket.Ready("A burning smell, or a hot outlet",
                    "Please leave it alone: don't touch the outlet, and don't plug anything in or out. If there is "
                            + "smoke or fire, call the emergency services now. Then call a licensed electrician. "
                            + "We don't explain wiring: an electrician has to look at it. When it is safe, write "
                            + "back here, and we'll help with what we installed."),
            new Ticket.Ready("The internet at home is down",
                    "We'll say it honestly: this is not something we can fix. Your smart home needs the internet at "
                            + "your home, and right now it is down. Please call your internet company. Your lights "
                            + "and plugs still work by hand. When the internet is back, everything works as before. "
                            + "If it doesn't, write back here."));

    private static final int LONGEST = 4000;
    private static final String DEPARTMENT_KEY = "service";

    private final TicketRepository tickets;
    private final RequestRepository requests;
    private final CustomerRepository customers;
    private final TestingRepository testing;
    private final PieceRepository pieces;
    private final PackageService packages;
    private final RefundService refunds;
    private final LessonRepository lessons;
    private final EmailService emails;
    private final CustomerAccountService accounts;
    private final HistoryService history;
    private final CompanyClock clock;
    private final SecureRandom random = new SecureRandom();

    public TicketService(TicketRepository tickets, RequestRepository requests, CustomerRepository customers,
            TestingRepository testing, PieceRepository pieces, PackageService packages, RefundService refunds,
            LessonRepository lessons, EmailService emails, CustomerAccountService accounts, HistoryService history,
            CompanyClock clock) {
        this.tickets = tickets;
        this.requests = requests;
        this.customers = customers;
        this.testing = testing;
        this.pieces = pieces;
        this.packages = packages;
        this.refunds = refunds;
        this.lessons = lessons;
        this.emails = emails;
        this.accounts = accounts;
        this.history = history;
        this.clock = clock;
    }

    // ------------------------------------------------------------------ the customer

    /**
     * A customer's new ticket, about one of their finished homes. A question reaches a person in the
     * first 30 days, or with a package. A problem with something we installed always does, while the
     * warranty runs. `tickets` is how many the page showed, so a double click opens one.
     */
    @Transactional
    public String open(SignedInUser customer, NewTicket body) {
        if (customer.customerId() == null) {
            throw new Refused("Only a customer opens a ticket here.");
        }
        customers.hold(customer.customerId());
        Customer who = customers.byId(customer.customerId()).orElseThrow();
        RequestRow request = body.requestId() == null ? null : requests.byId(body.requestId()).orElse(null);
        if (request == null || request.customerId() != who.id()) {
            throw new NotFound("You have no request with this number.");
        }
        Testing.Signed signed = testing.signed(request.id())
                .orElseThrow(() -> new Refused("Help opens here once your home is finished."));
        if (body.tickets() == null || body.tickets() != tickets.countOfCustomer(who.id())) {
            throw new Refused("Your page is out of date. Look at it again before you send this.");
        }
        String text = text(body.text(), "Please write what you need help with.");
        LocalDate today = clock.today();
        if (Ticket.INSTALLED.equals(body.kind())) {
            if (today.isAfter(signed.warrantyUntil())) {
                throw new Refused("Your warranty ended on " + Words.date(signed.warrantyUntil()) + ". A repair is "
                        + "now a new quote: choose \"I want something new\" on your page, and tell us "
                        + "what doesn't work.");
            }
        } else if (Ticket.QUESTION.equals(body.kind())) {
            if (today.isAfter(signed.freeHelpUntil()) && packages.active(who.id()).isEmpty()) {
                throw new Refused(noPersonalHelp(signed));
            }
        } else {
            throw new Refused("Choose what it is about: a question, or something we installed that doesn't work.");
        }
        OffsetDateTime now = clock.now();
        long id = tickets.open(who.id(), request.id(), who.name(), who.email(), DEPARTMENT_KEY, secretLink(), now,
                body.kind());
        tickets.addMessage(id, null, text, now);
        tickets.addStatus(id, Ticket.NEW, now, null, StatusService.CUSTOMER_SERVICE, null);
        history.record(customer, "Opened a ticket: " + body.kind(), record(id));
        return thanks(who.firstName());
    }

    /** What we say when the free help is over and there is no package: what is still free, and what the choices are. */
    public String noPersonalHelp(Testing.Signed signed) {
        StringBuilder words = new StringBuilder("Your 30 days of free help ended on "
                + Words.date(signed.freeHelpUntil()) + ". Our help articles are always free. For personal help, you "
                + "can take a package on this page:");
        List<String> each = packages.offers().stream()
                .map(offer -> " " + offer.name() + " for " + PriceGuideService.dollars(offer.priceCents()) + " a month")
                .toList();
        words.append(String.join(", or", each)).append(". You don't have to.");
        if (!clock.today().isAfter(signed.warrantyUntil())) {
            words.append(" If something we installed doesn't work, choose that instead: your warranty covers it until ")
                    .append(Words.date(signed.warrantyUntil())).append(".");
        }
        return words.toString();
    }

    /** A "No" to "Are you happy with your home?" opens a ticket at once, and the customer support manager has it. */
    public long openNotHappy(Customer who, long requestId, String words) {
        OffsetDateTime now = clock.now();
        long id = tickets.open(who.id(), requestId, who.name(), who.email(), DEPARTMENT_KEY, secretLink(), now,
                Ticket.NOT_HAPPY);
        tickets.addMessage(id, null, words, now);
        Long manager = tickets.whoIs("customer-support-manager", clock.today()).orElse(null);
        if (manager != null) {
            tickets.giveTo(id, manager);
        }
        tickets.addStatus(id, Ticket.NEW, now, manager, StatusService.CUSTOMER_SERVICE, null);
        history.recordUnknown("Homeification", "Opened a ticket: the customer is not happy with their home",
                record(id));
        return id;
    }

    /** The customer's tickets for their own page, newest first. */
    public List<Ticket.Mine> mine(long customerId) {
        return tickets.ofCustomer(customerId).stream()
                .map(each -> new Ticket.Mine(each.id(), each.requestId(), each.kind(), each.status(), each.openedAt(),
                        each.since(), tickets.firstWords(each.id()), forAsker(each)))
                .toList();
    }

    /** One ticket of the customer's own. Someone else's is answered exactly like one that doesn't exist. */
    @Transactional(readOnly = true)
    public Ticket.Conversation conversation(SignedInUser customer, long ticketId) {
        return conversation(own(customer, tickets.byId(ticketId)));
    }

    @Transactional
    public Ticket.Conversation write(SignedInUser customer, long ticketId, Seen seen, String typed) {
        Saved ticket = own(customer, tickets.hold(ticketId));
        wrote(ticket, seen, typed);
        history.record(customer, "Wrote in a ticket", record(ticketId));
        return conversation(tickets.byId(ticketId).orElseThrow()).saying(thanks(ticket.firstName()));
    }

    /** "This solved it", with their own words if they like. Only whoever asked can say so. */
    @Transactional
    public Ticket.Conversation solved(SignedInUser customer, long ticketId, Seen seen, String typed) {
        Saved ticket = own(customer, tickets.hold(ticketId));
        saidSolved(ticket, seen, typed);
        history.record(customer, "Said the ticket is solved", record(ticketId));
        return conversation(tickets.byId(ticketId).orElseThrow()).saying(glad(ticket.firstName()));
    }

    private static Saved own(SignedInUser customer, Optional<Saved> found) {
        return found.filter(ticket -> customer.customerId() != null && customer.customerId().equals(ticket.customerId()))
                .orElseThrow(() -> new NotFound("You have no ticket with this number."));
    }

    // ------------------------------------------------------------------ whoever asked on the contact form

    /** The page of a question from the contact form, opened with the secret link from its email. */
    @Transactional(readOnly = true)
    public Ticket.Conversation byLink(String link) {
        return conversation(linked(link, false));
    }

    @Transactional
    public Ticket.Conversation writeByLink(String link, Seen seen, String typed) {
        Saved ticket = linked(link, true);
        wrote(ticket, seen, typed);
        history.recordUnknown("The contact form", "Wrote in a question", record(ticket.id()));
        return conversation(tickets.byId(ticket.id()).orElseThrow()).saying(thanks(ticket.firstName()));
    }

    @Transactional
    public Ticket.Conversation solvedByLink(String link, Seen seen, String typed) {
        Saved ticket = linked(link, true);
        saidSolved(ticket, seen, typed);
        history.recordUnknown("The contact form", "Said the question is answered", record(ticket.id()));
        return conversation(tickets.byId(ticket.id()).orElseThrow()).saying(glad(ticket.firstName()));
    }

    private Saved linked(String link, boolean hold) {
        NotFound none = new NotFound("This link doesn't work. Please use the one in our email.");
        if (link == null || link.isBlank()) {
            throw none;
        }
        long id = tickets.byLink(link.strip()).orElseThrow(() -> none);
        return (hold ? tickets.hold(id) : tickets.byId(id)).orElseThrow(() -> none);
    }

    // ------------------------------------------------------------------ what both askers do

    private Ticket.Conversation conversation(Saved ticket) {
        List<Ticket.Visit> visits = ticket.fromContactForm() ? List.of()
                : testing.ofTicket(ticket.id()).stream()
                        .map(fix -> new Ticket.Visit(fix.why(), fix.day(),
                                fix.time() == null ? null : Words.time(LocalTime.parse(fix.time())), fix.whoGoes(),
                                fix.whatWeDid(), fix.doneAt()))
                        .toList();
        String label = switch (ticket.status()) {
            case Ticket.NEW -> "Add something";
            case Ticket.ANSWERED -> "Write back";
            default -> "Open it again";
        };
        return new Ticket.Conversation(ticket.id(), ticket.kind(), ticket.status(), ticket.reason(), ticket.openedAt(),
                ticket.since(), tickets.messages(ticket.id(), clock.today()), visits, Ticket.ANSWERED.equals(ticket.status()), label,
                new Seen(ticket.statusId(), ticket.changes()), null);
    }

    /** Whoever asked writes. If we had answered, or the ticket was over, it is new again, and whoever had it keeps it. */
    private void wrote(Saved ticket, Seen seen, String typed) {
        same(ticket, seen);
        String text = text(typed, "Please write your message.");
        OffsetDateTime now = clock.now();
        tickets.addMessage(ticket.id(), null, text, now);
        if (!Ticket.NEW.equals(ticket.status())) {
            tickets.addStatus(ticket.id(), Ticket.NEW, now, ticket.ownerId(), StatusService.CUSTOMER_SERVICE, null);
        }
    }

    private void saidSolved(Saved ticket, Seen seen, String typed) {
        same(ticket, seen);
        if (!Ticket.ANSWERED.equals(ticket.status())) {
            throw new Refused(Ticket.NEW.equals(ticket.status())
                    ? "We haven't answered yet. A team member will answer you on the next working day."
                    : "This is " + ticket.status().toLowerCase() + " already. If it came back, write to us here.");
        }
        String words = Words.tidy(typed);
        if (words != null && words.length() > LONGEST) {
            throw new Refused("Please keep it under 4,000 letters.");
        }
        OffsetDateTime now = clock.now();
        if (words != null) {
            tickets.addMessage(ticket.id(), null, words, now);
        }
        tickets.addStatus(ticket.id(), Ticket.SOLVED, now, ticket.ownerId(), null, null);
    }

    private static void same(Saved ticket, Seen seen) {
        if (seen == null || seen.statusId() == null || seen.changes() == null || seen.statusId() != ticket.statusId()
                || seen.changes() != ticket.changes()) {
            throw new Refused(CHANGED);
        }
    }

    private static String text(String typed, String whenEmpty) {
        String text = Words.tidy(typed);
        if (text == null) {
            throw new Refused(whenEmpty);
        }
        if (text.length() > LONGEST) {
            throw new Refused("Please keep it under 4,000 letters.");
        }
        return text;
    }

    private static String thanks(String firstName) {
        return "Thank you, " + firstName + ". A team member will answer you on the next working day.";
    }

    private static String glad(String firstName) {
        return "Thank you, " + firstName + ". We're glad it's solved.";
    }

    /** Who a ticket waits for, as whoever asked reads it. */
    private static String forAsker(Saved ticket) {
        if (!ticket.open()) {
            return "Nobody";
        }
        return StatusService.CUSTOMER.equals(ticket.waitingFor()) || THE_ASKER.equals(ticket.waitingFor()) ? "You"
                : StatusService.OPERATIONS.equals(ticket.waitingFor()) ? "Our Operations team" : "Us";
    }

    // ------------------------------------------------------------------ Customer Service reads

    /**
     * "Tickets": first the ones that wait for us, then the ones that wait for the customer, then the
     * ones that are over. In the first two, Care customers come before the others, and the oldest is on
     * top. Among the ones that are over, the newest to end is on top, Care or not.
     */
    @Transactional(readOnly = true)
    public List<Ticket.Row> rows(SignedInUser reader) {
        Map<Long, String> firstWords = tickets.firstWordsOfAll();
        Map<Long, PackageRepository.Saved> active = packages.activeOfAll();
        List<Ticket.Row> rows = new ArrayList<>();
        for (Saved ticket : tickets.all()) {
            Optional<PackageRepository.Saved> has = ticket.fromContactForm() ? Optional.empty()
                    : Optional.ofNullable(active.get(ticket.customerId()));
            rows.add(new Ticket.Row(ticket.id(), ticket.customerId(), ticket.name(), ticket.fromContactForm(),
                    ticket.fromContactForm() ? "From the contact form" : ticket.kind(),
                    firstWords.getOrDefault(ticket.id(), ""), ticket.openedAt(), ticket.status(), ticket.since(),
                    ticket.owner() == null ? "Nobody yet" : ticket.owner(), forStaff(ticket),
                    has.map(PackageRepository.Saved::name).orElse(null),
                    has.map(PackageRepository.Saved::answeredFirst).orElse(false),
                    reader.personId() != null && reader.personId().equals(ticket.ownerId())));
        }
        rows.sort(Comparator.comparingInt((Ticket.Row row) -> group(row.status()))
                .thenComparing(row -> group(row.status()) == 2 || !row.care())
                .thenComparing((a, b) -> group(a.status()) == 2 ? b.since().compareTo(a.since())
                        : a.opened().compareTo(b.opened())));
        return rows;
    }

    private static int group(String status) {
        return Ticket.NEW.equals(status) ? 0 : Ticket.ANSWERED.equals(status) ? 1 : 2;
    }

    private static String forStaff(Saved ticket) {
        if (!ticket.open()) {
            return "Nobody";
        }
        return StatusService.waitingFor(ticket.waitingFor(), ticket.firstName());
    }

    /** One ticket's page, with the rest of the customer's record beside it, and what this reader may do. */
    @Transactional(readOnly = true)
    public Ticket.Page page(SignedInUser reader, long ticketId) {
        Saved ticket = tickets.byId(ticketId).orElseThrow(TicketService::noSuchTicket);
        boolean yours = reader.personId() != null && reader.personId().equals(ticket.ownerId());
        boolean ours = !ticket.fromContactForm();
        List<Ticket.Status> statuses = timed(tickets.statuses(ticketId, clock.today()), ticket);
        Testing.Signed signed = ours ? testing.signed(ticket.requestId()).orElse(null) : null;
        LocalDate today = clock.today();
        Ticket.Lesson lesson = lessons.ofTicket(ticketId)
                .map(saved -> new Ticket.Lesson(saved.id(), saved.ticketId(), saved.about(), saved.whatHappened(),
                        saved.whatWeDo(), saved.toldBy(), saved.toldAt(), lessons.takenUp(saved.id()), false))
                .orElse(null);
        List<Testing.Fix> visits = ours ? testing.ofTicket(ticketId) : List.of();

        List<String> actions = new ArrayList<>();
        if (reader.may(WORK) && reader.personId() != null) {
            if (ticket.open() && ticket.ownerId() == null) {
                actions.add("take");
            } else if (ticket.open() && !yours) {
                actions.add("take-over");
            } else if (ticket.open()) {
                actions.add("answer");
                if (ours) {
                    actions.add("call");
                    if (signed != null && !today.isAfter(signed.warrantyUntil())
                            && visits.stream().allMatch(fix -> fix.doneAt() != null)) {
                        actions.add("to-operations");
                    }
                    if (reader.may(RefundService.ASK)) {
                        actions.add("refund");
                    }
                }
            }
            if (lesson == null && (yours || ticket.ownerId() == null)) {
                actions.add("lesson");
            }
        }

        Ticket.RefundRoom room = null;
        Ticket.Beside beside = null;
        if (ours) {
            long had = refunds.hadOf(ticket.customerId());
            long most = refunds.leftOf(ticket.requestId());
            long alone = reader.may(RefundService.SMALL) ? Math.max(0, Math.min(RefundService.LIMIT_CENTS - had, most)) : 0;
            room = new Ticket.RefundRoom(RefundService.LIMIT_CENTS, had, alone, most);
            Customer customer = customers.byId(ticket.customerId()).orElseThrow();
            List<Job.Piece> inTheHome = pieces.ofRequest(ticket.requestId()).stream()
                    .filter(piece -> piece.removedAt() == null).toList();
            List<Ticket.Other> others = tickets.ofCustomer(ticket.customerId()).stream()
                    .filter(other -> other.id() != ticketId)
                    .map(other -> new Ticket.Other(other.id(), tickets.firstWords(other.id()), other.status(),
                            other.openedAt()))
                    .toList();
            beside = new Ticket.Beside(customer.phone(), requests.addressOf(ticket.requestId()),
                    signed == null ? null : signed.freeHelpUntil(), signed == null ? null : signed.warrantyUntil(),
                    signed != null && !today.isAfter(signed.freeHelpUntil()),
                    signed != null && !today.isAfter(signed.warrantyUntil()),
                    packages.active(ticket.customerId()).map(PackageRepository.Saved::name).orElse(null),
                    inTheHome, testing.fixes(ticket.requestId()), tickets.setUp(ticket.requestId()), others);
        }
        return new Ticket.Page(ticketId, !ours, ticket.customerId(), ticket.requestId(), ticket.name(), ticket.email(),
                ours ? ticket.kind() : "From the contact form", ticket.openedAt(), ticket.status(),
                ticket.owner() == null ? "Nobody yet" : ticket.owner(), forStaff(ticket), yours, statuses,
                tickets.messages(ticketId, clock.today()), ours ? tickets.calls(ticketId) : List.of(), visits,
                ours ? refunds.ofTicket(ticketId, reader) : List.of(), room, lesson, beside, READY,
                ours ? null : RULE, actions, new Seen(ticket.statusId(), ticket.changes()));
    }

    /** Every status with how long it lasted. The last one of a ticket that is over lasted no time: it stays. */
    private List<Ticket.Status> timed(List<Ticket.Status> rows, Saved ticket) {
        OffsetDateTime now = clock.now();
        List<Ticket.Status> timed = new ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            Ticket.Status row = rows.get(i);
            boolean last = i == rows.size() - 1;
            Long lasted = !last ? Long.valueOf(Duration.between(row.since(), rows.get(i + 1).since()).getSeconds())
                    : ticket.open() ? Long.valueOf(Math.max(0, Duration.between(row.since(), now).getSeconds())) : null;
            String waiting = Ticket.SOLVED.equals(row.status()) || Ticket.CLOSED.equals(row.status()) ? "Nobody"
                    : StatusService.waitingFor(row.waitingFor(), ticket.firstName());
            timed.add(new Ticket.Status(row.id(), row.status(), row.since(), row.whoHasIt(), waiting, row.reason(),
                    lasted));
        }
        return timed;
    }

    /** A customer's tickets with their statuses, for their record. */
    public List<Ticket.Page> ofCustomer(long customerId, SignedInUser reader) {
        List<Ticket.Page> pages = new ArrayList<>();
        for (Saved ticket : tickets.ofCustomer(customerId)) {
            pages.add(page(reader, ticket.id()));
        }
        return pages;
    }

    // ------------------------------------------------------------------ Customer Service works

    /** Takes a ticket nobody has. It keeps its status: "New" still says nobody had it when it arrived. */
    @Transactional
    public void take(SignedInUser by, long ticketId, Seen seen) {
        Saved ticket = held(ticketId, seen);
        if (ticket.ownerId() != null) {
            throw new Refused(ticket.ownerId().equals(by.personId()) ? "You have this ticket already."
                    : ticket.owner() + " has this ticket already. Look at the page again.");
        }
        tickets.giveTo(ticketId, by.personId());
        history.record(by, "Took a ticket", record(ticketId));
    }

    /** Takes over a ticket someone else has, for when they are away. The history keeps who did. */
    @Transactional
    public void takeOver(SignedInUser by, long ticketId, Seen seen) {
        Saved ticket = held(ticketId, seen);
        if (ticket.ownerId() == null || ticket.ownerId().equals(by.personId())) {
            throw new Refused(ticket.ownerId() == null ? "Nobody has this ticket. Take it." : "You have this ticket already.");
        }
        tickets.giveTo(ticketId, by.personId());
        history.record(by, "Took over a ticket from " + ticket.owner(), record(ticketId));
    }

    /** Our answer. The ticket is "Answered" and waits for whoever asked, who gets an email. It is not solved. */
    @Transactional
    public void answer(SignedInUser by, long ticketId, Seen seen, String typed) {
        Saved ticket = yours(by, ticketId, seen);
        String text = text(typed, "Write your answer.");
        OffsetDateTime now = clock.now();
        tickets.addMessage(ticketId, by.personId(), text, now);
        String waitsFor = ticket.fromContactForm() ? THE_ASKER : StatusService.CUSTOMER;
        if (!Ticket.ANSWERED.equals(ticket.status()) || !waitsFor.equals(ticket.waitingFor())) {
            tickets.addStatus(ticketId, Ticket.ANSWERED, now, by.personId(), waitsFor, null);
        }
        tellTheAsker(ticket, text);
        history.record(by, "Answered a ticket", record(ticketId));
    }

    /**
     * The email after our answer. A customer reads the answer on their own page. Whoever asked on the
     * contact form has no page, so the answer itself is in the email, with the link to write back.
     */
    private void tellTheAsker(Saved ticket, String text) {
        if (ticket.fromContactForm()) {
            emails.send(null, null, "question-answer", null, ticket.email(), ticket.firstName(),
                    "Our answer to your question",
                    "Here is our answer to your question. " + text + " If this doesn't answer it, write back on "
                            + "your question's page.",
                    "/contact/question#" + ticket.link());
            return;
        }
        emails.send(ticket.customerId(), ticket.requestId(), "ticket-answer", null, ticket.email(), ticket.firstName(),
                "We answered you",
                "We wrote to you about this: \"" + shortened(tickets.firstWords(ticket.id())) + "\" Please read our "
                        + "message on your page, and tell us there whether it solved it.",
                accounts.pageOf(ticket.customerId()).map(page -> page + "/tickets/" + ticket.id()).orElse(null));
    }

    private static String shortened(String words) {
        String line = words.replaceAll("\\s+", " ");
        return line.length() <= 120 ? line : line.substring(0, 117) + "...";
    }

    /** "I'll call you": the call is saved on the ticket, like every call to a customer. */
    @Transactional
    public void call(SignedInUser by, long ticketId, Seen seen, Boolean answered, String typed) {
        Saved ticket = yours(by, ticketId, seen);
        knownCustomer(ticket);
        if (answered == null) {
            throw new Refused("Choose: the customer answered, or didn't.");
        }
        String about = Words.tidy(typed);
        if (answered && about == null) {
            throw new Refused("Write what you talked about.");
        }
        if (about != null && about.length() > 1000) {
            throw new Refused("Please keep it under 1,000 letters.");
        }
        tickets.addCall(ticket.requestId(), ticketId, by.personId(), clock.now(), answered,
                "Ticket " + ticketId + ": " + (about == null ? "no answer." : about));
        history.record(by, "Called the customer about a ticket: " + (answered ? "answered" : "no answer"),
                record(ticketId));
    }

    /**
     * Hands the problem to Operations: a fix on the job, which the installation specialist plans and
     * does. A smart device that stops working within the 12 months is replaced for free. After the warranty
     * a repair is a new quote, so nothing is handed over.
     */
    @Transactional
    public void toOperations(SignedInUser by, long ticketId, Seen seen, String typed) {
        Saved ticket = yours(by, ticketId, seen);
        knownCustomer(ticket);
        String why = Words.tidy(typed);
        if (why == null) {
            throw new Refused("Write what doesn't work. The installation specialist reads it.");
        }
        if (why.length() > 1000) {
            throw new Refused("Please keep it under 1,000 letters.");
        }
        Testing.Signed signed = testing.signed(ticket.requestId())
                .orElseThrow(() -> new Refused("This home isn't finished yet. Operations still has it."));
        if (clock.today().isAfter(signed.warrantyUntil())) {
            throw new Refused("The warranty ended on " + Words.date(signed.warrantyUntil()) + ". A repair is now a new "
                    + "quote: the customer asks for it on their page, with \"I want something new\".");
        }
        if (testing.ofTicket(ticketId).stream().anyMatch(fix -> fix.doneAt() == null)) {
            throw new Refused("Operations has this ticket's problem already.");
        }
        OffsetDateTime now = clock.now();
        testing.addTicketFix(ticket.requestId(), ticketId, sentence(why), now);
        String text = "We'd like to come and look at it. Our Operations team will call you to agree on a time. "
                + "It costs nothing: your warranty covers it.";
        tickets.addMessage(ticketId, by.personId(), text, now);
        tickets.addStatus(ticketId, Ticket.ANSWERED, now, by.personId(), StatusService.OPERATIONS, null);
        tellTheAsker(ticket, text);
        history.record(by, "Handed a ticket's problem to Operations", record(ticketId));
    }

    /**
     * Operations went to the home. The ticket goes back to the customer, with what was done: it is
     * solved when they say so.
     */
    public void fixDone(SignedInUser by, long ticketId, String text) {
        Saved ticket = tickets.hold(ticketId).orElseThrow(TicketService::noSuchTicket);
        OffsetDateTime now = clock.now();
        tickets.addMessage(ticketId, by.personId(), text, now);
        if (ticket.open()) {
            tickets.addStatus(ticketId, Ticket.ANSWERED, now, ticket.ownerId(), StatusService.CUSTOMER, null);
        }
        tellTheAsker(ticket, text);
    }

    /**
     * A refund from a ticket. The answer is true when it was approved alone, within the $100 for one
     * customer in all, and false when it waits for someone else to decide.
     */
    @Transactional
    public boolean refund(SignedInUser by, long ticketId, Seen seen, Long amountCents, String typed) {
        Saved ticket = yours(by, ticketId, seen);
        knownCustomer(ticket);
        if (amountCents == null || amountCents < 1) {
            throw new Refused("Type the amount to give back.");
        }
        String why = Words.tidy(typed);
        if (why == null) {
            throw new Refused("Write why. The customer reads it.");
        }
        if (why.length() > 500) {
            throw new Refused("Please keep the reason under 500 letters.");
        }
        // Everything this customer has had is counted, so two refunds for them go one after the other.
        customers.hold(ticket.customerId());
        return refunds.fromTicket(by, ticket.customerId(), ticket.requestId(), ticketId, amountCents, why);
    }

    /** "Tell Operations and Product and Services what happened": one short lesson for a ticket. */
    @Transactional
    public void lesson(SignedInUser by, long ticketId, Seen seen, String typedHappened, String typedDo) {
        Saved ticket = tickets.hold(ticketId).orElseThrow(TicketService::noSuchTicket);
        same(ticket, seen);
        if (ticket.ownerId() != null && !ticket.ownerId().equals(by.personId())) {
            throw new Refused(ticket.owner() + " has this ticket, and tells what happened.");
        }
        String happened = Words.tidy(typedHappened);
        String whatWeDo = Words.tidy(typedDo);
        if (happened == null) {
            throw new Refused("Write what happened, in a sentence or two.");
        }
        if (whatWeDo == null) {
            throw new Refused("Write what we do from now on.");
        }
        if (happened.length() > 1000 || whatWeDo.length() > 1000) {
            throw new Refused("Please keep each under 1,000 letters.");
        }
        if (!lessons.add(ticketId, happened, whatWeDo, by.personId(), clock.now())) {
            throw new Refused("Operations and Product and Services were told about this ticket already.");
        }
        history.record(by, "Told Operations and Product and Services what a ticket taught us", record(ticketId));
    }

    private Saved held(long ticketId, Seen seen) {
        Saved ticket = tickets.hold(ticketId).orElseThrow(TicketService::noSuchTicket);
        same(ticket, seen);
        if (!ticket.open()) {
            throw new Refused("This ticket is " + ticket.status().toLowerCase() + ". If the customer writes again, "
                    + "it is new again.");
        }
        return ticket;
    }

    /** Holds the ticket, and checks that it is as the page showed it, still open, and this person's own. */
    private Saved yours(SignedInUser by, long ticketId, Seen seen) {
        Saved ticket = held(ticketId, seen);
        if (by.personId() == null || !by.personId().equals(ticket.ownerId())) {
            throw new Refused(ticket.ownerId() == null ? "Take this ticket first." : ticket.owner()
                    + " has this ticket. Take it over first, if they are away.");
        }
        return ticket;
    }

    /** We call, visit and refund only a customer we know: never whoever wrote on the contact form. */
    private static void knownCustomer(Saved ticket) {
        if (ticket.fromContactForm()) {
            throw new Refused("This question came from the contact form. We don't know who is asking, so we only "
                    + "answer it by email.");
        }
    }

    // ------------------------------------------------------------------ when days pass

    public static final int REMINDER_DAY = 3;
    public static final int CLOSE_DAY = 7;

    /**
     * "She never writes back: we ask once more on day 3. On day 7, we close it, and she can open it
     * again." Only a ticket that waits for whoever asked. Safe to run twice.
     */
    @Transactional
    public void followUp() {
        LocalDate today = clock.today();
        for (Saved open : tickets.open()) {
            Saved ticket = tickets.hold(open.id()).orElseThrow();
            boolean waitsForThem = StatusService.CUSTOMER.equals(ticket.waitingFor())
                    || THE_ASKER.equals(ticket.waitingFor());
            if (!Ticket.ANSWERED.equals(ticket.status()) || !waitsForThem) {
                continue;
            }
            long days = java.time.temporal.ChronoUnit.DAYS.between(
                    ticket.since().atZoneSameInstant(CompanyClock.ZONE).toLocalDate(), today);
            String once = "ticket status " + ticket.statusId();
            String link = ticket.fromContactForm() ? "/contact/question#" + ticket.link()
                    : accounts.pageOf(ticket.customerId()).map(page -> page + "/tickets/" + ticket.id()).orElse(null);
            if (days >= CLOSE_DAY) {
                tickets.addStatus(ticket.id(), Ticket.CLOSED, clock.now(), ticket.ownerId(), null, Ticket.NO_ANSWER);
                emails.send(ticket.customerId(), ticket.requestId(), "ticket-closed", once, ticket.email(),
                        ticket.firstName(), "We've closed your question",
                        "We didn't hear back from you, so we closed your question. If it isn't solved, write to us "
                                + "on its page, and it opens again.",
                        link);
                history.recordUnknown("Homeification", "Closed a ticket: " + Ticket.NO_ANSWER, record(ticket.id()));
            } else if (days >= REMINDER_DAY) {
                emails.send(ticket.customerId(), ticket.requestId(), "ticket-reminder", once, ticket.email(),
                        ticket.firstName(), "Did our answer help?",
                        "We answered you a few days ago, and we'd like to know: did it help? Please tell us on the "
                                + "page of your question. If it's solved, one click says so.",
                        link);
            }
        }
    }

    private String secretLink() {
        byte[] bytes = new byte[24];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String sentence(String words) {
        return words.endsWith(".") || words.endsWith("!") || words.endsWith("?") ? words : words + ".";
    }

    private static String record(long ticketId) {
        return "Ticket " + ticketId;
    }

    private static NotFound noSuchTicket() {
        return new NotFound("There is no ticket with this number.");
    }
}
