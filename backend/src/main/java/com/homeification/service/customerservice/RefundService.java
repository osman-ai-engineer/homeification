package com.homeification.service.customerservice;

import com.homeification.config.ApiErrors.NotFound;
import com.homeification.config.ApiErrors.Refused;
import com.homeification.model.customerservice.Refund;
import com.homeification.model.customerservice.Refund.Row;
import com.homeification.model.customerservice.Refund.Saved;
import com.homeification.model.sales.Customer;
import com.homeification.model.security.SignedInUser;
import com.homeification.repository.customerservice.RefundRepository;
import com.homeification.repository.finance.PaymentRepository;
import com.homeification.repository.sales.CustomerRepository;
import com.homeification.repository.sales.NoteRepository;
import com.homeification.service.product.PriceGuideService;
import com.homeification.service.security.CustomerAccountService;
import com.homeification.service.shared.Words;
import com.homeification.service.technology.CompanyClock;
import com.homeification.service.technology.EmailService;
import com.homeification.service.technology.HistoryService;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Customer Service's refund requests. Our refund policy approves some by itself, and Finance pays
 * those. A refund the policy leaves open waits for the customer support manager, who approves an
 * amount or refuses, always with a reason, and never decides a refund they asked for themselves.
 * A refund is never more than what the customer paid.
 */
@Service
public class RefundService {

    public static final String SEE = "service.refunds.see";
    public static final String DECIDE = "service.refunds.decide";

    public static final String ASK = "service.refunds.ask";
    /** Approving a small refund alone: up to the limit for one customer in all. */
    public static final String SMALL = "service.refunds.small";
    public static final long LIMIT_CENTS = 100_00;

    private final RefundRepository refunds;
    private final PaymentRepository payments;
    private final CustomerRepository customers;
    private final NoteRepository notes;
    private final EmailService emails;
    private final CustomerAccountService accounts;
    private final HistoryService history;
    private final CompanyClock clock;

    public RefundService(RefundRepository refunds, PaymentRepository payments, CustomerRepository customers,
            NoteRepository notes, EmailService emails, CustomerAccountService accounts, HistoryService history,
            CompanyClock clock) {
        this.refunds = refunds;
        this.payments = payments;
        this.customers = customers;
        this.notes = notes;
        this.emails = emails;
        this.accounts = accounts;
        this.history = history;
        this.clock = clock;
    }

    /** The policy says yes by itself: the refund is approved, and waits only for Finance to pay it. */
    public long approvedByPolicy(long requestId, Long ticketId, long amountCents, String why, Long askedBy) {
        return refunds.addApprovedByPolicy(requestId, ticketId, amountCents, why, askedBy, clock.now());
    }

    /** The policy leaves it open: someone has to decide. `amountCents` may stay empty; `mostCents` is the limit. */
    public long toDecide(long requestId, Long ticketId, Long amountCents, long mostCents, String why, Long askedBy) {
        return refunds.addToDecide(requestId, ticketId, amountCents, mostCents, why, askedBy, clock.now());
    }

    /**
     * What is left to give back for a request: what the customer paid on it, less what is approved
     * already. A refund is never more than this.
     */
    public long leftOf(long requestId) {
        return Math.max(0, payments.paidInAll(requestId) - refunds.approvedOf(requestId));
    }

    /** Every refund a customer has had, on all their requests. The $100 limit counts all of them. */
    public long hadOf(long customerId) {
        return refunds.hadOfCustomer(customerId);
    }

    /**
     * A refund from a ticket. A customer support specialist approves it alone while everything this
     * customer has had, with this refund, stays within $100: not for each request, and not for each
     * ticket. Above that it waits for someone else to decide. The answer is true when it was approved
     * alone. The caller holds the customer, so two refunds for one customer go one after the other.
     */
    public boolean fromTicket(SignedInUser by, long customerId, long requestId, long ticketId, long amountCents,
            String why) {
        long left = leftOf(requestId);
        if (left <= 0) {
            throw new Refused("This customer has got back everything they paid for this home.");
        }
        if (amountCents > left) {
            throw new Refused("A refund is never more than what the customer paid. For this home, that leaves "
                    + money(left) + ".");
        }
        Customer customer = customers.byId(customerId).orElseThrow();
        boolean alone = by.may(SMALL) && hadOf(customerId) + amountCents <= LIMIT_CENTS;
        if (!alone) {
            refunds.addToDecide(requestId, ticketId, amountCents, left, why, by.personId(), clock.now());
            history.record(by, "Asked for a refund of " + money(amountCents) + ". It is above the "
                    + money(LIMIT_CENTS) + " for one customer, so someone else decides", record(requestId));
            return false;
        }
        refunds.addApprovedAlone(requestId, ticketId, amountCents, why, by.personId(), clock.now());
        notes.add(customerId, "A refund of " + money(amountCents) + " is approved: " + why, by.personId(), clock.now());
        emails.send(customerId, requestId, "refund-decided", null, customer.email(), customer.firstName(),
                "Your refund is approved",
                "You get back " + money(amountCents) + ". Our reason: " + sentence(why)
                        + " Our Finance team pays it, and we email you when it's done.",
                accounts.pageOf(customerId).orElse(null));
        history.record(by, "Approved a refund of " + money(amountCents) + " alone, within the " + money(LIMIT_CENTS)
                + " for one customer", record(requestId));
        return true;
    }

    /** The refunds asked for in one ticket. */
    public List<Row> ofTicket(long ticketId, SignedInUser reader) {
        return refunds.ofTicket(ticketId).stream().map(row -> forReader(row, reader)).toList();
    }

    private static String sentence(String words) {
        return words.endsWith(".") || words.endsWith("!") || words.endsWith("?") ? words : words + ".";
    }

    /** What is approved for a request so far. A new refund can only be what is left of what the customer paid. */
    public long approvedOf(long requestId) {
        return refunds.approvedOf(requestId);
    }

    /** Every refund request as this reader sees it: the ones that wait first. */
    public List<Row> rows(SignedInUser reader) {
        return refunds.forService().stream().map(row -> forReader(row, reader)).toList();
    }

    /** The refunds of one request, for the customer's record. */
    public List<Row> ofRequest(long requestId, SignedInUser reader) {
        return refunds.ofRequest(requestId).stream().map(row -> forReader(row, reader)).toList();
    }

    /** The refunds of one request as its customer sees them. */
    public List<Refund.Mine> mine(long requestId) {
        return refunds.ofRequest(requestId).stream()
                .map(row -> new Refund.Mine(row.state(), row.approvedCents(), row.byPolicy() ? null : row.decidedWhy(),
                        row.paidAt()))
                .toList();
    }

    private Row forReader(Row row, SignedInUser reader) {
        boolean waits = Refund.WAITING.equals(row.state());
        boolean approvedAndUnpaid = Refund.APPROVED.equals(row.state()) && row.paidAt() == null;
        // Nobody decides a refund they asked for, so the page doesn't offer it to them.
        boolean mayDecide = reader != null && waits && reader.may(DECIDE) && reader.personId() != null
                && refunds.byId(row.id()).map(saved -> !reader.personId().equals(saved.askedById())).orElse(false);
        return row.forReader(mayDecide,
                reader != null && approvedAndUnpaid && reader.may("finance.refunds.pay"));
    }

    /**
     * Nobody decides a refund they asked for. This is asked before the decision itself, so the
     * refusal is written in the history and stays there.
     */
    public void notTheAsker(SignedInUser by, long refundId) {
        Saved refund = refunds.byId(refundId).orElseThrow(RefundService::noSuchRefund);
        if (by.personId() == null || by.personId().equals(refund.askedById())) {
            history.record(by, "Refused: tried to decide a refund they asked for themselves", record(refund.requestId()));
            throw new Refused("You asked for this refund, so someone else has to decide it.");
        }
    }

    /** The decision: approve an amount, or refuse. Both need a reason, and the customer is told by email. */
    @Transactional
    public void decide(SignedInUser by, long refundId, Boolean approve, Long amountCents, String typedWhy) {
        Saved refund = refunds.hold(refundId).orElseThrow(RefundService::noSuchRefund);
        if (!Refund.WAITING.equals(refund.state())) {
            throw new Refused("This refund is decided already. Look at the list again.");
        }
        if (by.personId() == null || by.personId().equals(refund.askedById())) {
            throw new Refused("You asked for this refund, so someone else has to decide it.");
        }
        if (approve == null) {
            throw new Refused("Choose: approve an amount, or refuse.");
        }
        String why = Words.tidy(typedWhy);
        if (why == null) {
            throw new Refused(approve ? "Write why you approve this amount." : "Write why you refuse. The customer reads it.");
        }
        if (why.length() > 500) {
            throw new Refused("Please keep the reason under 500 letters.");
        }
        // Two refunds of one customer are decided one after the other. Otherwise both could see the same
        // amount left, and together give back more than the customer paid.
        customers.hold(refund.customerId());
        // What is left: what the customer paid, less what is approved for this request already.
        long most = Math.min(refund.mostCents(), leftOf(refund.requestId()));
        if (approve && most <= 0) {
            throw new Refused("This customer has got back everything they paid for this home. Refuse this one.");
        }
        if (approve && (amountCents == null || amountCents < 1 || amountCents > most)) {
            throw new Refused("Type an amount from $0.01 to " + PriceGuideService.dollars(most)
                    + ". A refund is never more than what the customer paid.");
        }
        refunds.decide(refundId, approve, amountCents, by.personId(), clock.now(), why);
        Customer customer = customers.byId(refund.customerId()).orElseThrow();
        String page = accounts.pageOf(customer.id()).orElse(null);
        // A refund without a ticket comes from a cancellation.
        String looked = refund.ticketId() == null ? "We looked at your cancellation" : "We looked at your refund";
        if (approve) {
            notes.add(customer.id(), "A refund of " + money(amountCents) + " is approved: " + why, by.personId(),
                    clock.now());
            emails.send(customer.id(), refund.requestId(), "refund-decided", null, customer.email(),
                    customer.firstName(), "Your refund is approved",
                    looked + ", and you get back " + money(amountCents) + ". Our reason: " + why
                            + " Our Finance team pays it, and we email you when it's done.",
                    page);
            history.record(by, "Approved a refund of " + money(amountCents), record(refund.requestId()));
        } else {
            notes.add(customer.id(), "A refund was refused: " + why, by.personId(), clock.now());
            emails.send(customer.id(), refund.requestId(), "refund-decided", null, customer.email(),
                    customer.firstName(), "About your refund",
                    looked + ", and we can't pay anything back. Our reason: " + why
                            + " If you think this is wrong, please contact us.",
                    page);
            history.record(by, "Refused a refund", record(refund.requestId()));
        }
    }

    /** "$1,500", or "$25.50" when it isn't a whole number of dollars. */
    public static String money(long cents) {
        return PriceGuideService.dollars(cents);
    }

    private static String record(long requestId) {
        return "Request " + requestId;
    }

    private static NotFound noSuchRefund() {
        return new NotFound("There is no refund with this number.");
    }
}
