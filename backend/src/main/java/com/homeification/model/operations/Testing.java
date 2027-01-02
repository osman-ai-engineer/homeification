package com.homeification.model.operations;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/** The test list, the fixes and the last payment, as each reader needs them. */
public final class Testing {

    public static final String FIXED = "Fixed";
    public static final String REPLACED = "Replaced a smart device";
    public static final String TOOK_OUT = "Took it out";

    private Testing() {
    }

    /**
     * One line of the test list: something the customer asked for, and what they try. `takenOut` is
     * true for something we could not make work: it was taken out, is not charged, and needs no Yes.
     */
    public record Line(long wantId, String what, String howToTry, boolean takenOut) {
    }

    /** The customer's answer to one line, in one round. A No comes with their own words. */
    public record Answer(long wantId, boolean works, String comment) {
    }

    /**
     * One time the customer sent the list. `enteredBy` is the installation specialist who typed the
     * answers with the customer on the phone, and is empty when the customer sent them.
     */
    public record Round(int round, OffsetDateTime answeredAt, String enteredBy, List<Answer> answers) {
    }

    /**
     * A fix: why, when we go back and who goes, and what we did. `time` is the time of day, such as
     * "17:30". `wantId` is filled when we took out the thing the customer asked for. `ticketId` is
     * filled when Customer Service handed it to Operations from a ticket, after the home was finished.
     */
    public record Fix(long id, long requestId, Long answerId, String why, OffsetDateTime createdAt, LocalDate day,
            String time, Long whoGoesId, String whoGoes, String whatWeDid, String outcome, Long wantId, String doneBy,
            OffsetDateTime doneAt, Long ticketId) {
    }

    /** The signed test list, with the days the free help and the warranty end. */
    public record Signed(int round, String signedName, String signatureImage, OffsetDateTime signedAt,
            long lastPaymentCents, LocalDate freeHelpUntil, LocalDate warrantyUntil) {
    }

    /** One part of a way to pay in parts. `paidAt` is empty until it is paid. */
    public record Part(int position, LocalDate dueDay, long amountCents, OffsetDateTime paidAt) {
    }

    public record Plan(long wholeCents, String agreedBy, OffsetDateTime agreedAt, List<Part> parts) {
    }

    /**
     * The last payment: what it is in all, what is paid and what is still open. `nextCents` is what
     * the pretend button pays now: everything that is open, or the next part of the way to pay.
     */
    public record Money(long lastPaymentCents, long paidCents, long openCents, long nextCents, Plan plan) {
    }

    /**
     * Step 7 on the customer's own page. `nextRound` goes back with their answers, so a double click
     * never sends a round twice. `canSign` is true only when every answer of the newest round is Yes.
     * `signed` and `money` are filled from the moment they signed.
     */
    public record Mine(List<Line> lines, List<Round> rounds, List<Fix> fixes, boolean canAnswer, int nextRound,
            boolean canSign, long lastPaymentCents, Signed signed, Money money, boolean askedForSomethingNew) {
    }

    /** Step 7 on the customer's record and on the job page. */
    public record OnRecord(List<Line> lines, List<Round> rounds, List<Fix> fixes, Signed signed, Money money) {
    }

    /** The signed list as the customer opens and prints it: every line with its last answer, and the signature. */
    public record SignedList(long requestId, String customer, String address, List<Line> lines, List<Round> rounds,
            Signed signed) {
    }

    /**
     * A row of Finance's "Last payments". `toDo` says what Finance does now, and is empty while
     * nothing is due. `mayCall` and `mayAgreeParts` say what this reader may do with it.
     */
    public record LastPayment(long requestId, long customerId, String customer, String phone,
            OffsetDateTime signedAt, int daysOpen, Money money, int calls, OffsetDateTime lastCallAt, String toDo,
            boolean late, boolean mayCall, boolean mayAgreeParts) {
    }

    /** A customer Operations handed over to Customer Service, with what is in their home. */
    public record Handed(long requestId, long customerId, String customer, String address, String phone,
            String email, OffsetDateTime finishedAt, LocalDate freeHelpUntil, LocalDate warrantyUntil,
            boolean freeHelpNow, boolean warrantyNow, int pieces, int rooms, long openCents) {
    }
}
