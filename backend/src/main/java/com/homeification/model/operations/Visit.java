package com.homeification.model.operations;

import com.homeification.model.sales.HomeCheck;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/** A paid home check, as each reader needs it. */
public final class Visit {

    public static final String MORNING = "Morning";
    public static final String AFTERNOON = "Afternoon";
    public static final String BOOKED = "Booked";
    public static final String DONE = "Done";

    private Visit() {
    }

    /** A free time the customer can pick. */
    public record Time(LocalDate day, String part) {
    }

    /** The visit on the customer's own page: the fee, the free times, and the visit once it is booked. */
    public record Mine(long feeCents, List<Time> times, Booked booked) {
    }

    public record Booked(LocalDate day, String part, String whoGoes) {
    }

    /** The visit on the customer's record. */
    public record OnRecord(long id, LocalDate day, String part, String state, String whoGoes, OffsetDateTime bookedAt,
            OffsetDateTime doneAt) {
    }

    /** Someone the installation manager can choose. `free` is false when they are in another home then. */
    public record Candidate(long personId, String name, boolean free) {
    }

    /**
     * A visit on Operations' page. `yours` is true when the reader is the one who goes, and `canEnter`
     * once the day has come. `candidates` is filled only for who may choose who goes.
     */
    public record Row(long id, long requestId, long customerId, String customer, String address, String zipCode,
            String phone, LocalDate day, String part, String state, String whoGoes, Long whoGoesId, boolean yours,
            boolean canEnter, List<Candidate> candidates) {
    }

    /** What the person who went needs to enter the counts and photos on the customer's behalf. */
    public record Check(Row visit, HomeCheck homeCheck) {
    }
}
