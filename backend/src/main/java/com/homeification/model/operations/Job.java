package com.homeification.model.operations;

import com.homeification.model.product.PriceGuide;
import com.homeification.model.projects.Project;
import com.homeification.model.sales.Requirements;
import com.homeification.model.sales.Want;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/** An installation, as the people in the home and the customer need it. */
public final class Job {

    public static final String ADDED = "Added";
    public static final String TAKEN_OUT = "Taken out";
    public static final String YES = "Yes";
    public static final String NO = "No";

    private Job() {
    }

    /**
     * What the Job page showed when someone pressed a button: the status of the request, and how many
     * things were marked. If either has changed since, the backend refuses, so a double click, or two
     * people at once, never installs anything twice.
     */
    public record Seen(Long statusId, Integer changes) {
    }

    /**
     * A row of "My jobs". `yours` is true for the installation specialist of the job. `toDo` is what
     * is due while the customer tests and while something is to fix.
     */
    public record Row(long requestId, long customerId, String customer, String address, String phone, LocalDate day,
            String status, String yourRole, boolean yours, boolean today, List<Project.Person> team, String toDo,
            boolean late) {
    }

    /** A smart device we installed: in which room, and what it controls. One that was taken out keeps its row. */
    public record Piece(long id, long roomId, String room, String pieceKey, String piece, int howMany, String controls,
            String installedBy, OffsetDateTime installedAt, OffsetDateTime removedAt, String removedWhy) {
    }

    /**
     * An extra, or a smart device taken out. An extra is "Added": it counts only once the customer said yes
     * in writing. "Taken out" is a smart device we couldn't install, and its price comes off the last payment.
     */
    public record Extra(long id, String kind, String pieceKey, String piece, int howMany, long priceCents,
            long totalCents, String why, String offeredBy, OffsetDateTime offeredAt, String answer, String signedName,
            String signatureImage, OffsetDateTime answeredAt) {
    }

    /** One line of what the customer bought, with how many of it are marked as installed. */
    public record Bought(String pieceKey, String piece, int howMany, int installed) {
    }

    /** A smart device the customer's list says belongs in a room, and that isn't marked there yet. */
    public record Suggested(String pieceKey, String piece, int howMany, String controls) {
    }

    public record RoomToDo(long id, String name, boolean outside, List<Suggested> suggested, List<Piece> installed) {
    }

    /**
     * The Job page. `actions` are what the person reading may do now, and `seen` goes back with each.
     * `never` are the things we never do in a home. `whyNotFinish` says what is still missing.
     * From "Testing" on, `testing` is the test list with every round and the fixes, and `toDo` what is due.
     */
    public record View(long requestId, long customerId, String customer, String address, String phone, LocalDate day,
            String status, boolean yours, boolean today, List<Project.Person> team, Requirements requirements,
            List<Bought> bought, List<RoomToDo> rooms, Long hubRoomId, List<Extra> extras, List<PriceGuide.Piece> canAdd,
            List<Want> toTry, List<String> never, long lastPaymentCents, List<String> actions, Seen seen,
            String whyNotFinish, Testing.OnRecord testing, String toDo) {
    }

    /**
     * The installation on the customer's own page, from "Signed and paid" on. `days` are the days to
     * pick from while `mayMove` is true. `moneyBack` is true when cancelling gives everything back,
     * because we couldn't come. `toTry` is filled once the installation is finished.
     */
    public record Mine(LocalDate day, boolean mayMove, String moveWhy, boolean moneyBack, List<LocalDate> days,
            List<Project.Person> whoComes, OffsetDateTime orderedAt, OffsetDateTime arrivedAt, List<Order.Line> order,
            List<Extra> extras, List<Piece> pieces, List<Want> toTry, long lastPaymentCents) {
    }
}
