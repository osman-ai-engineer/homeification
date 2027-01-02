package com.homeification.model.people;

import java.time.OffsetDateTime;
import java.util.List;

/** A role, a promotion, the end of a role or a raise that one person proposed and another decides. */
public final class Change {

    public static final String ROLE = "Role";
    public static final String PROMOTION = "Promotion";
    public static final String END = "End of a role";
    public static final String RAISE = "Raise";

    public static final String WAITING = "Waiting";
    public static final String APPROVED = "Approved";
    public static final String REFUSED = "Refused";

    private Change() {
    }

    /**
     * One change as a page shows it. `what` says it in a sentence. `pay` is filled only for a reader
     * who may see pay. `whoDecides` names the roles that decide it, and `youMayDecide` says if the reader is one.
     */
    public record Row(long id, String kind, long personId, String person, String what, String pay, String why,
            String proposedBy, OffsetDateTime proposedAt, String state, String decidedBy, OffsetDateTime decidedAt,
            String whoDecides, boolean youMayDecide) {
    }

    /** People's page "Changes": what waits, and what was decided. */
    public record Page(List<Row> waiting, List<Row> decided) {
    }

    /** A change as the database keeps it. */
    public record Saved(long id, String kind, long personId, String person, Integer roleId, String roleTitle,
            Integer roleLevel, String roleDepartmentKey, String roleDepartment, Long assignmentId,
            String employmentType, Integer hourlyPayCents, Integer hoursAWeek, java.time.LocalDate toDay, String why,
            long proposedById, String proposedBy, OffsetDateTime proposedAt, String state, String decidedBy,
            OffsetDateTime decidedAt) {
    }
}
