package com.homeification.model.customerservice;

import java.time.OffsetDateTime;

/** A refund someone asked for, as each reader needs it. */
public final class Refund {

    public static final String WAITING = "Waiting";
    public static final String APPROVED = "Approved";
    public static final String REFUSED = "Refused";

    private Refund() {
    }

    /**
     * A refund request with what happened to it. `amountCents` is empty when the policy leaves the
     * amount open, and it is never more than `mostCents`. `byPolicy` is true when the refund policy
     * approved it by itself. `youMayDecide` and `youMayPay` say what the person reading may do now.
     * `ticketId` is the ticket it was asked in, and `withinLimit` is true when a customer support role
     * approved it alone: at most $100 for one customer in all.
     */
    public record Row(long id, long requestId, long customerId, String customer, Long amountCents, long mostCents,
            String why, String askedBy, OffsetDateTime askedAt, String state, boolean byPolicy, String decidedBy,
            OffsetDateTime decidedAt, String decidedWhy, Long approvedCents, OffsetDateTime paidAt, String paidBy,
            boolean youMayDecide, boolean youMayPay, Long ticketId, boolean withinLimit) {

        public Row forReader(boolean mayDecide, boolean mayPay) {
            return new Row(id, requestId, customerId, customer, amountCents, mostCents, why, askedBy, askedAt, state,
                    byPolicy, decidedBy, decidedAt, decidedWhy, approvedCents, paidAt, paidBy, mayDecide, mayPay,
                    ticketId, withinLimit);
        }
    }

    /** A refund as its customer sees it. */
    public record Mine(String state, Long approvedCents, String decidedWhy, OffsetDateTime paidAt) {
    }

    /** As the rules need it. */
    public record Saved(long id, long requestId, long customerId, String state, Long askedById, long mostCents,
            Long approvedCents, boolean paid, Long ticketId) {
    }
}
