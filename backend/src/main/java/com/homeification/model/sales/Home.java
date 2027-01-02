package com.homeification.model.sales;

import java.util.List;

/**
 * A home with its rooms. The address, and whether they own or rent, stay empty until the first call.
 * The address may stay empty until the customer signs.
 */
public record Home(long id, String address, String zipCode, String ownsOrRents, String kind, List<Room> rooms) {

    public Home with(List<Room> itsRooms) {
        return new Home(id, address, zipCode, ownsOrRents, kind, itsRooms);
    }
}
