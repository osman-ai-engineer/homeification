package com.homeification.controller.customerservice;

import com.homeification.model.customerservice.Refund;
import com.homeification.model.customerservice.RefundRequests.Decide;
import com.homeification.model.security.SignedInUser;
import com.homeification.service.customerservice.RefundService;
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
 * Customer Service's refund requests. The customer support team sees them. The customer support
 * manager decides the ones our refund policy leaves open, and never one they asked for themselves.
 */
@RestController
@RequestMapping("/api/service")
public class RefundController {

    public static final String SEE = RefundService.SEE;
    public static final String DECIDE = RefundService.DECIDE;

    private final RefundService refunds;
    private final AccessService access;

    public RefundController(RefundService refunds, AccessService access) {
        this.refunds = refunds;
        this.access = access;
    }

    @GetMapping("/refunds")
    List<Refund.Row> refunds(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, SEE, "see the refund requests", null);
        return refunds.rows(user);
    }

    @PostMapping("/refunds/{id}/decide")
    List<Refund.Row> decide(@PathVariable long id, @Valid @RequestBody Decide body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, DECIDE, "decide a refund", "Refund " + id);
        refunds.notTheAsker(user, id);
        refunds.decide(user, id, body.approve(), body.amountCents(), body.why());
        return refunds.rows(user);
    }
}
