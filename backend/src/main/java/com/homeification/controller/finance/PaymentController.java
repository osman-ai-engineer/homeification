package com.homeification.controller.finance;

import com.homeification.model.customerservice.Refund;
import com.homeification.model.finance.Payment;
import com.homeification.model.operations.OperationsRequests.AgreeParts;
import com.homeification.model.operations.OperationsRequests.FinanceCall;
import com.homeification.model.operations.Testing;
import com.homeification.model.security.SignedInUser;
import com.homeification.service.finance.PaymentService;
import com.homeification.service.operations.TestingService;
import com.homeification.service.security.AccessService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Finance's payments and refunds. A payment is read here and never changed: every payment is a
 * pretend one. A refund is paid here once it was approved. A last payment that stays open is
 * called about, and on day 30 Finance agrees on a way to pay it in parts.
 */
@RestController
@RequestMapping("/api/finance")
public class PaymentController {

    public static final String SEE = "finance.payments.see";
    public static final String PAY_REFUNDS = PaymentService.PAY_REFUNDS;
    public static final String COLLECT = TestingService.COLLECT;

    private final PaymentService payments;
    private final TestingService testing;
    private final AccessService access;

    public PaymentController(PaymentService payments, TestingService testing, AccessService access) {
        this.testing = testing;
        this.payments = payments;
        this.access = access;
    }

    @GetMapping("/payments")
    List<Payment> payments(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, SEE, "see the payments", null);
        return payments.newest();
    }

    /** The last payments, the open ones first, each with what Finance does now. */
    @GetMapping("/last-payments")
    List<Testing.LastPayment> lastPayments(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, SEE, "see the last payments", null);
        return testing.lastPayments(user);
    }

    /** "Finance calls on day 7": the call about a last payment that is still open. */
    @PostMapping("/last-payments/{requestId}/call")
    List<Testing.LastPayment> call(@PathVariable long requestId, @Valid @RequestBody FinanceCall body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, COLLECT, "save a call about a last payment", "Request " + requestId);
        testing.financeCall(user, requestId, body);
        return testing.lastPayments(user);
    }

    /** "On day 30, Finance agrees on a way to pay in parts." */
    @PostMapping("/last-payments/{requestId}/parts")
    List<Testing.LastPayment> parts(@PathVariable long requestId, @Valid @RequestBody AgreeParts body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, COLLECT, "agree on a way to pay in parts", "Request " + requestId);
        testing.agreeParts(user, requestId, body);
        return testing.lastPayments(user);
    }

    /** The approved refunds: those still to pay, and the ones we paid. */
    @GetMapping("/refunds")
    List<Refund.Row> refunds(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, SEE, "see the refunds", null);
        return payments.refunds(user);
    }

    /** "Pay the refund": only an accounting role, only an approved refund, and only once. */
    @PostMapping("/refunds/{id}/pay")
    List<Refund.Row> payRefund(@PathVariable long id, @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PAY_REFUNDS, "pay a refund", "Refund " + id);
        payments.payRefund(user, id);
        return payments.refunds(user);
    }
}
