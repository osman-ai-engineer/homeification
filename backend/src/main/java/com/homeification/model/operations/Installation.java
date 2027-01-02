package com.homeification.model.operations;

import java.time.LocalDate;
import java.time.OffsetDateTime;

/** The day we install, as each reader needs it. */
public final class Installation {

    public static final String KEPT = "Kept until the payment works";
    public static final String BOOKED = "Booked";
    public static final String GIVEN_BACK = "Given back";

    private Installation() {
    }

    /** A day as the rules need it. While `heldUntil` is filled, the first payment hasn't worked yet. */
    public record Saved(long id, long requestId, LocalDate day, int slot, boolean mayMove, OffsetDateTime takenAt,
            OffsetDateTime heldUntil, OffsetDateTime freedAt, String moveWhy, boolean moneyBack) {
    }

    /**
     * The day on the customer's record. `state` is "Kept until the payment works", "Booked" or "Given back".
     * While `mayMove` is true the customer may pick a new day for free, and `moveWhy` says why.
     */
    public record OnRecord(LocalDate day, String state, boolean mayMove, OffsetDateTime takenAt,
            OffsetDateTime heldUntil, OffsetDateTime freedAt, String moveWhy) {
    }
}
