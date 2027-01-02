package com.homeification.model.executive;

import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * The results of a week. They have no table: everything is counted from the other departments'
 * data, and nothing here says who a customer is.
 */
public final class Results {

    private Results() {
    }

    /** One week, from its Monday: how many asked, got a price, signed, became smart, and were closed. */
    public record Week(LocalDate from, LocalDate to, int asked, int gotAPrice, int signed, int finished, int closed) {
    }

    /** Why requests were closed in a week: each saved reason, and how many. */
    public record Reason(String reason, int howMany) {
    }

    /** The money of a week, in whole cents. */
    public record Money(long salesSignedCents, long paymentsCents, long refundsCents, long supplierBillsCents) {
    }

    /** How long we waited for one of the four: in seconds, and in the journey's words, such as "Almost 6 days". */
    public record Wait(String who, long seconds, String inWords) {
    }

    /** The longest single time a request waited for us: after which status, from when to when. */
    public record Longest(String status, long seconds, OffsetDateTime from, OffsetDateTime to, boolean overAWeekend) {
    }

    /**
     * From the first request to the last test, split by who we waited for. For several homes each
     * number is the average of them. `inWords` is the whole time, such as "16 days".
     */
    public record Waits(int homes, long seconds, String inWords, List<Wait> by, Longest longest) {
    }

    /** A goal beside the number of the week: what, where we stood, how much, by when. */
    public record Goal(int id, String measure, String what, int today, int howMuch, LocalDate byWhen, int thisWeek,
            String setBy) {
    }

    /**
     * The page. `week` is the week asked for and `weekBefore` the one before it. `weeks` are the last
     * eight, the newest first. `waits` covers the homes finished in those eight weeks. `thisWeek` is
     * the Monday of the company's current week: the picker goes no further.
     */
    public record Page(Week week, Week weekBefore, List<Reason> closedWhy, List<Reason> closedWhyBefore, Money money,
            Money moneyBefore, Waits waits, List<Goal> goals, List<Week> weeks, LocalDate thisWeek,
            boolean youMaySetGoals) {
    }

    public record SetGoal(@Size(max = 40, message = "Choose what the goal counts.") String measure, Integer today,
            Integer howMuch, @Size(max = 40, message = "Choose the day.") String byWhen) {
    }
}
