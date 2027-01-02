package com.homeification.model.product;

import java.time.OffsetDateTime;

/** A sales specialist's question about something that isn't in the price guide, and Product and Services' answer. */
public record PriceQuestion(long id, long requestId, long customerId, String customer, String question, String askedBy,
        OffsetDateTime askedAt, String answer, String answeredBy, OffsetDateTime answeredAt) {
}
