package com.homeification.model.security;

import com.homeification.model.people.RoleView;
import java.util.List;

/** What the website needs to know about who is signed in. */
public record SessionView(
        boolean signedIn,
        String kind,
        String name,
        String email,
        List<RoleView> roles,
        List<PortalLink> portals,
        List<String> permissions) {

    public record PortalLink(String key, String name) {
    }

    public static SessionView nobody() {
        return new SessionView(false, null, null, null, List.of(), List.of(), List.of());
    }
}
