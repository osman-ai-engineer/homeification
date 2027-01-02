package com.homeification.model.security;

import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.List;

/** What Security's simple pages show. */
public final class SecurityViews {

    private SecurityViews() {
    }

    /** One role and everything it may see or do. */
    public record RoleAccess(String title, String department, String team, List<String> permissions) {
    }

    /** Someone who is signed in now. `you` marks the session that is asking. */
    public record SignedIn(long id, long accountId, String name, String email, String roles, OffsetDateTime since,
            OffsetDateTime until, boolean you) {

        public SignedIn yours() {
            return new SignedIn(id, accountId, name, email, roles, since, until, true);
        }
    }

    /** One line of the history. `refused` marks something that was tried and refused. */
    public record HistoryLine(long id, OffsetDateTime at, String who, String role, String what, String record,
            boolean refused) {
    }

    /** One page of the history, the newest first, with how many lines the filters found in all. */
    public record HistoryPage(List<HistoryLine> lines, int page, int pages, long found) {
    }

    /** Something that went wrong with security: what happened, when, and what we did. */
    public record Incident(long id, String whatHappened, OffsetDateTime happenedAt, String whatWeDid, String enteredBy,
            OffsetDateTime enteredAt, String closedBy, OffsetDateTime closedAt) {
    }

    public record NewIncident(
            @Size(max = 2000, message = "Please keep what happened under 2,000 letters.") String whatHappened,
            String happenedAt,
            @Size(max = 2000, message = "Please keep what we did under 2,000 letters.") String whatWeDid,
            Integer incidents) {
    }

    public record CloseIncident(
            @Size(max = 2000, message = "Please keep what we did under 2,000 letters.") String whatWeDid) {
    }
}
