package com.homeification.model.sales;

import java.time.OffsetDateTime;

/** A phone call: who called, when, whether the customer answered, and what it was about. */
public record Call(long id, long requestId, OffsetDateTime at, String by, boolean answered, String about) {
}
