package com.homeification.model.sales;

/** A room, or a yard. The counts stay empty until the customer, or our visit, has counted them. */
public record Room(long id, String name, boolean outside, Integer outlets, Integer lights, String pluggedIn,
        String toControl) {
}
