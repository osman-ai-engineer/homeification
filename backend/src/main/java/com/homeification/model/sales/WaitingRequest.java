package com.homeification.model.sales;

import java.time.OffsetDateTime;

/** One row of the list of customers waiting, with the journey's columns, who has it, and what to do. */
public record WaitingRequest(long requestId, long customerId, String customer, String status, String picked,
        String zipCode, String phone, String email, OffsetDateTime arrived, String waitingFor,
        OffsetDateTime waitingSince, String whoHasIt, String toDo, boolean late) {
}
