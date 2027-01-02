package com.homeification.model.people;

import java.util.List;

/** What a portal shows before its own pages are built. */
public record PortalView(String key, String name, String ledBy, List<TeamView> teams) {
}
