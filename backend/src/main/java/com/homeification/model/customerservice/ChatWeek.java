package com.homeification.model.customerservice;

import java.time.LocalDate;

/**
 * One week of the chatbot, counted. People outside our area are among those who left without details:
 * we saved only their zip code.
 */
public record ChatWeek(LocalDate weekStarts, long opened, long leftDetails, long leftWithoutDetails, long outsideArea) {
}
