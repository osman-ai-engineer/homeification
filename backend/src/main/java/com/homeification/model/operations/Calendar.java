package com.homeification.model.operations;

import com.homeification.model.people.DayAway;
import com.homeification.model.projects.Project;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/** The installation manager's calendar: each day's installations and visits, who goes, and who is away. */
public record Calendar(LocalDate today, List<Day> days) {

    public record Day(LocalDate day, List<Installing> installations, List<Visiting> visits, List<DayAway> away) {
    }

    /**
     * An installation on a day. `needsSomeone` is true while it has no installation specialist or no
     * second installer. `candidates` are filled for someone who may choose the team.
     */
    public record Installing(long requestId, long customerId, String customer, String address, String status,
            List<Project.Person> team, boolean needsSomeone, boolean mayMove, String moveWhy, boolean youMayChoose,
            boolean youMayTellTheCustomer, List<Project.Candidate> candidates) {
    }

    /**
     * An installation that waits for its team. `askedAt` and `askedBy` say when the project
     * specialist scheduled it. They are empty when it is late and nobody scheduled it yet. `late` is
     * true from two working days before the day.
     */
    public record ToSchedule(LocalDate day, OffsetDateTime askedAt, String askedBy, boolean late,
            Installing installation) {
    }

    public record Visiting(long id, long customerId, String customer, String part, String whoGoes) {
    }
}
