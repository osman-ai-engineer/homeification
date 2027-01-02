package com.homeification.model.shared;

import java.time.OffsetDateTime;

/**
 * One moment of a request: its status, since when, who has it and who we wait for.
 * `lastedSeconds` is how long it lasted. For the status a request has now, it is how long so far,
 * and it is empty once the request is finished or closed.
 */
public record StatusRow(long id, String status, OffsetDateTime since, String whoHasIt, String waitingFor,
        String reason, Long lastedSeconds) {

    public StatusRow lasting(Long seconds) {
        return new StatusRow(id, status, since, whoHasIt, waitingFor, reason, seconds);
    }

    public StatusRow waitingFor(String who) {
        return new StatusRow(id, status, since, whoHasIt, who, reason, lastedSeconds);
    }
}
