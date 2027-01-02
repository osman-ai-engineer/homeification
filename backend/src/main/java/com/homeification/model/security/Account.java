package com.homeification.model.security;

/**
 * An account as Security keeps it. The password is only ever the scrambled form.
 * An account made for a customer has no password until the customer chooses one with a link.
 */
public record Account(long id, Long personId, Long customerId, String email, String passwordHash, boolean open,
        boolean passwordChosen) {

    public boolean isCustomer() {
        return customerId != null;
    }
}
