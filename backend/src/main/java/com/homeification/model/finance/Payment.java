package com.homeification.model.finance;

import java.time.OffsetDateTime;

/** A pretend payment: what it was for, the amount in cents, whether it worked, and when. Never a card number. */
public record Payment(long id, long requestId, long customerId, String customer, String whatFor, long amountCents,
        boolean worked, OffsetDateTime paidAt) {
}
