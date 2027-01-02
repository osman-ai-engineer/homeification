package com.homeification.model.people;

import java.time.LocalDate;
import java.util.List;

/** A day someone is away. */
public record DayAway(long id, long personId, String name, LocalDate day, String reason) {

    /** Someone a day away can be entered for. */
    public record Person(long id, String name, String crew) {
    }

    /** The page: the days away from today on, and the people to choose from. */
    public record Page(List<DayAway> away, List<Person> people, boolean youMayEnter) {
    }

    public record Enter(Long personId, String day, @jakarta.validation.constraints.Size(max = 1000, message = "That is too long.") String reason) {
    }
}
