package com.homeification.model.projects;

import java.time.LocalDate;
import java.time.OffsetDateTime;

/** A request that is signed and paid, and waits for a project specialist. */
public record NewProject(long requestId, long customerId, String customer, String address, String zipCode,
        OffsetDateTime since, LocalDate day, long totalCents, long paidCents) {
}
