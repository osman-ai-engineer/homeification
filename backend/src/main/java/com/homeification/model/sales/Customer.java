package com.homeification.model.sales;

/** A customer as Sales and Marketing keeps them. */
public record Customer(long id, String firstName, String lastName, String phone, String email) {

    public String name() {
        return firstName + " " + lastName;
    }
}
