package com.homeification.service.finance;

import com.homeification.config.ApiErrors.NotFound;
import com.homeification.config.ApiErrors.Refused;
import com.homeification.model.customerservice.Refund;
import com.homeification.model.finance.Payment;
import com.homeification.model.sales.Customer;
import com.homeification.model.security.SignedInUser;
import com.homeification.repository.customerservice.RefundRepository;
import com.homeification.repository.finance.PaymentRepository;
import com.homeification.repository.finance.RefundPaidRepository;
import com.homeification.repository.sales.CustomerRepository;
import com.homeification.repository.sales.NoteRepository;
import com.homeification.service.product.PriceGuideService;
import com.homeification.service.security.CustomerAccountService;
import com.homeification.service.technology.CompanyClock;
import com.homeification.service.technology.EmailService;
import com.homeification.service.technology.HistoryService;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Finance's payments and paid refunds. Every payment here is pretend: a button, an amount, and
 * whether it worked. There is no card field anywhere, and no card number is ever saved. A payment is
 * never changed. Finance pays a refund only after it was approved, exactly the approved amount, once.
 */
@Service
public class PaymentService {

    public static final String VISIT = "Visit";
    public static final String FIRST = "First payment";
    /** The second half, paid when the customer signs the test list. */
    public static final String LAST = "Last payment";

    public static final String PAY_REFUNDS = "finance.refunds.pay";

    private final PaymentRepository payments;
    private final RefundRepository refunds;
    private final RefundPaidRepository refundsPaid;
    private final CustomerRepository customers;
    private final NoteRepository notes;
    private final EmailService emails;
    private final CustomerAccountService accounts;
    private final HistoryService history;
    private final CompanyClock clock;

    public PaymentService(PaymentRepository payments, RefundRepository refunds, RefundPaidRepository refundsPaid,
            CustomerRepository customers, NoteRepository notes, EmailService emails, CustomerAccountService accounts,
            HistoryService history, CompanyClock clock) {
        this.payments = payments;
        this.refunds = refunds;
        this.refundsPaid = refundsPaid;
        this.customers = customers;
        this.notes = notes;
        this.emails = emails;
        this.accounts = accounts;
        this.history = history;
        this.clock = clock;
    }

    /** Saves a pretend payment, also one that failed, and returns its number. */
    public long pay(long requestId, String whatFor, long amountCents, boolean works) {
        return payments.add(requestId, whatFor, amountCents, works, clock.now());
    }

    /** Every payment, the newest first, for Finance's page. */
    public List<Payment> newest() {
        return payments.newest(500);
    }

    /** The payments of one request, oldest first, also the ones that failed. */
    public List<Payment> ofRequest(long requestId) {
        return payments.ofRequest(requestId);
    }

    /** What the customer paid when they signed. */
    public long firstPaymentOf(long requestId) {
        return payments.paid(requestId, FIRST);
    }

    // ------------------------------------------------------------------ refunds

    /** The approved refunds as this reader sees them: those still to pay first, then the ones we paid. */
    public List<Refund.Row> refunds(SignedInUser reader) {
        return refunds.forFinance().stream()
                .map(row -> row.forReader(false, row.paidAt() == null && reader.may(PAY_REFUNDS)))
                .toList();
    }

    /**
     * "Pay the refund". The refund request is held first, so two people who press at the same moment
     * go one after the other, and the second is told it is paid already. Like every payment here it
     * is pretend: no money moves.
     */
    @Transactional
    public void payRefund(SignedInUser by, long refundId) {
        Refund.Saved refund = refunds.hold(refundId).orElseThrow(() -> new NotFound("There is no refund with this number."));
        if (!Refund.APPROVED.equals(refund.state())) {
            throw new Refused(Refund.WAITING.equals(refund.state())
                    ? "This refund isn't approved yet. Customer Service decides it first."
                    : "This refund was refused, so nothing is paid.");
        }
        if (refund.paid()) {
            throw new Refused("This refund is paid already.");
        }
        if (by.personId() == null) {
            throw new Refused("Only someone who works here pays a refund.");
        }
        long amount = refund.approvedCents();
        refundsPaid.add(refundId, amount, by.personId(), clock.now());
        Customer customer = customers.byId(refund.customerId()).orElseThrow();
        notes.add(customer.id(), "We paid a refund of " + PriceGuideService.dollars(amount) + ".", by.personId(),
                clock.now());
        emails.send(customer.id(), refund.requestId(), "refund-paid", null, customer.email(), customer.firstName(),
                "We paid your refund",
                "We paid back " + PriceGuideService.dollars(amount) + ". It's on your receipt, on your page.",
                accounts.pageOf(customer.id()).orElse(null));
        history.record(by, "Paid a refund of " + PriceGuideService.dollars(amount), "Request " + refund.requestId());
    }
}
