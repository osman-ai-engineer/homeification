package com.homeification.model.customerservice;

import jakarta.validation.constraints.Size;

/** What the refund pages send. */
public final class RefundRequests {

    private RefundRequests() {
    }

    /** The decision on a refund the policy leaves open: approve an amount, or refuse, always with a reason. */
    public record Decide(Boolean approve, Long amountCents,
            @Size(max = 2000, message = "That is too long.") String why) {
    }
}
