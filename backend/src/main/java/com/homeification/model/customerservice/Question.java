package com.homeification.model.customerservice;

import java.time.OffsetDateTime;

/** A question from the contact form, with the status its ticket has now. */
public record Question(long ticketId, String name, String email, String text, OffsetDateTime arrived, String status,
        String whoHasIt, String waitingFor) {
}
