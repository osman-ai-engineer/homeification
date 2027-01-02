package com.homeification.model.security;

import com.homeification.model.people.RoleView;
import java.util.List;
import java.util.Set;

/**
 * The person or customer behind a request, with what they may do.
 * Only a customer has a customer id, and only someone who works here has a person id.
 */
public record SignedInUser(
        long accountId,
        Long personId,
        Long customerId,
        String kind,
        String name,
        String email,
        List<RoleView> roles,
        Set<String> permissions) {

    public static final String STAFF = "staff";
    public static final String CUSTOMER = "customer";

    public boolean may(String permission) {
        return permissions.contains(permission);
    }

    /** The titles of the roles this person fills, for the history. Empty for a customer. */
    public String roleTitles() {
        return roles.isEmpty() ? null : String.join(", ", roles.stream().map(RoleView::title).toList());
    }
}
