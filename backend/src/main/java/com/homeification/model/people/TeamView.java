package com.homeification.model.people;

import java.util.List;

/** A team and the titles of its roles, from manager to associate. */
public record TeamView(String name, List<String> roles) {
}
