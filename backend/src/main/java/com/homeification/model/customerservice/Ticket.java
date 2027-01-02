package com.homeification.model.customerservice;

import com.homeification.model.operations.Job;
import com.homeification.model.operations.Testing;
import com.homeification.model.sales.Call;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/** A ticket: a question or a problem, with its own statuses and its messages, as each reader needs it. */
public final class Ticket {

    public static final String NEW = "New";
    public static final String ANSWERED = "Answered";
    public static final String SOLVED = "Solved";
    public static final String CLOSED = "Closed";

    /** The reason a ticket is closed when the customer never wrote back. */
    public static final String NO_ANSWER = "no answer";

    public static final String QUESTION = "Question";
    /** A warranty problem: a customer can always reach a person about one. */
    public static final String INSTALLED = "Something we installed";
    public static final String NOT_HAPPY = "Not happy";

    private Ticket() {
    }

    /** A ticket as the rules need it, with the status it has now. */
    public record Saved(long id, Long customerId, Long requestId, String name, String email, String kind, String link,
            OffsetDateTime openedAt, Long ownerId, String owner, long statusId, String status, OffsetDateTime since,
            String waitingFor, String reason, int changes) {

        public boolean fromContactForm() {
            return customerId == null;
        }

        public boolean open() {
            return NEW.equals(status) || ANSWERED.equals(status);
        }

        public String firstName() {
            return name.split(" ")[0];
        }
    }

    /**
     * What the ticket's page showed when someone pressed a button: its status, and how many messages,
     * calls, visits, refunds and lessons it had. If either changed since, the backend refuses, so a
     * double click, or two people at once, never answer twice.
     */
    public record Seen(Long statusId, Integer changes) {
    }

    /** One moment of a ticket, as the journey's table prints it. `lastedSeconds` is empty for the last row of a ticket that is over. */
    public record Status(long id, String status, OffsetDateTime since, String whoHasIt, String waitingFor,
            String reason, Long lastedSeconds) {
    }

    /** One message. `ours` is true when one of our people wrote it; then `by` is who, and `role` what they are. */
    public record Message(long id, boolean ours, String by, String role, String text, OffsetDateTime at) {
    }

    /** A row of Customer Service's "Tickets". `care` is true for a customer with a package that is answered first. */
    public record Row(long ticketId, Long customerId, String from, boolean fromContactForm, String kind,
            String firstWords, OffsetDateTime opened, String status, OffsetDateTime since, String whoHasIt,
            String waitingFor, String packageName, boolean care, boolean yours) {
    }

    /** An answer that is ready to insert, in the journey's words. */
    public record Ready(String title, String text) {
    }

    /** What a customer support role may still approve alone for this customer, and what they paid. */
    public record RefundRoom(long limitCents, long hadCents, long aloneCents, long mostCents) {
    }

    public record Lesson(long id, Long ticketId, String about, String whatHappened, String whatWeDo, String toldBy,
            OffsetDateTime toldAt, List<TakenUp> takenUp, boolean youMayTakeUp) {
    }

    public record TakenUp(String department, String by, OffsetDateTime at) {
    }

    /** Another ticket of the same customer, so nobody asks twice. */
    public record Other(long ticketId, String firstWords, String status, OffsetDateTime opened) {
    }

    /**
     * The rest of the customer's record, beside the ticket: what is in the home and where, how it was
     * set up, and what was fixed.
     */
    public record Beside(String phone, String address, LocalDate freeHelpUntil, LocalDate warrantyUntil,
            boolean freeHelpNow, boolean warrantyNow, String packageName, List<Job.Piece> pieces,
            List<Testing.Fix> fixed, List<String> setUp, List<Other> otherTickets) {
    }

    /**
     * The ticket's page for Customer Service. For a ticket from the contact form `beside` is empty and
     * `customerId` too: we don't know who is asking, and `rule` reminds the reader of it.
     */
    public record Page(long ticketId, boolean fromContactForm, Long customerId, Long requestId, String name,
            String email, String kind, OffsetDateTime opened, String status, String whoHasIt, String waitingFor,
            boolean yours, List<Status> statuses, List<Message> messages, List<Call> calls, List<Testing.Fix> visits,
            List<Refund.Row> refunds, RefundRoom refundRoom, Lesson lesson, Beside beside, List<Ready> readyAnswers,
            String rule, List<String> actions, Seen seen) {
    }

    /** A ticket in the list on the customer's own page. */
    public record Mine(long id, long requestId, String kind, String status, OffsetDateTime opened,
            OffsetDateTime since, String firstWords, String waitingFor) {
    }

    /** A visit of ours that a ticket led to, as the customer reads it. */
    public record Visit(String why, LocalDate day, String time, String whoGoes, String whatWeDid, OffsetDateTime doneAt) {
    }

    /**
     * A ticket's own page for whoever asked: the customer, or the asker of a contact-form question.
     * `canSolve` is true only when we answered: only they say it is solved.
     */
    public record Conversation(long id, String kind, String status, String reason, OffsetDateTime opened,
            OffsetDateTime since, List<Message> messages, List<Visit> visits, boolean canSolve, String writeLabel,
            Seen seen, String says) {

        public Conversation saying(String words) {
            return new Conversation(id, kind, status, reason, opened, since, messages, visits, canSolve, writeLabel,
                    seen, words);
        }
    }
}
