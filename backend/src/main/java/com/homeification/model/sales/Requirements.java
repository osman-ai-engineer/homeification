package com.homeification.model.sales;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * What the customer confirmed on the first call: the answers to the journey's twelve questions.
 * Everyone who works for the customer after this reads the same words.
 */
public record Requirements(String ownsOrRents, String address, String ownWords, String whatElse, String plugsOff,
        String neverOff, String kind, List<String> roomsInside, List<String> outside, String counts,
        String firstCheck, String heardFrom, List<Want> wants, String confirmedBy, OffsetDateTime confirmedAt) {
}
