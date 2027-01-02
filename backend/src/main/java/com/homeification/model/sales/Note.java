package com.homeification.model.sales;

import java.time.OffsetDateTime;

/** Something worth remembering about a customer, and who wrote it: one of us, the website, or the customer. */
public record Note(long id, String note, String writtenBy, OffsetDateTime writtenAt, boolean fromCustomer) {
}
