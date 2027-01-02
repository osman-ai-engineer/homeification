package com.homeification.model.people;

import java.util.List;

/**
 * "The company": every department with its teams and roles, and who fills each role today.
 * A role nobody fills has no people: the page shows it as open.
 */
public record Company(int people, List<Department> departments) {

    public record Department(String key, String name, int people, List<Seat> leaders, List<Team> teams) {
    }

    public record Team(String name, List<Seat> roles) {
    }

    /** One role, and the people who fill it today. */
    public record Seat(String title, String genericRole, List<Filler> people) {
    }

    public record Filler(long id, String name) {
    }
}
