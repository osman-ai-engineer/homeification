package com.homeification.model.sales;

import com.homeification.model.technology.Email;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Everything about one customer. Each department reads it, and changes only its own part.
 * `timeline` is the same story in the order it happened. `help` is Customer Service's part, after a
 * home is finished: the tickets with their statuses and messages, the packages, and the answer to
 * "Are you happy with your home?". `waits` says, for each finished request, how long it took from the
 * first request to the last test, and who we waited for.
 */
public record CustomerRecord(Customer customer, List<Home> homes, List<RequestRecord> requests, List<Note> notes,
        List<Email> emails, List<Event> timeline, com.homeification.model.customerservice.Help.OnRecord help,
        List<WaitsOf> waits) {

    /** A finished request's waits. */
    public record WaitsOf(long requestId, com.homeification.model.executive.Results.Waits waits) {
    }

    /**
     * One thing that happened: when, what, and who did it. For a status, `lastedSeconds` is how long it
     * lasted (so far, for the status the request has now), and it is empty for everything else.
     */
    public record Event(OffsetDateTime at, String what, String who, Long lastedSeconds) {

        public Event(OffsetDateTime at, String what, String who) {
            this(at, what, who, null);
        }
    }
}
