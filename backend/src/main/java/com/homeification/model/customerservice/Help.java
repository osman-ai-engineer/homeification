package com.homeification.model.customerservice;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/** Help on the customer's own page: their tickets, their package, and "Are you happy with your home?". */
public final class Help {

    private Help() {
    }

    /** A support package we offer, from Product and Services' guide. */
    public record Offer(int id, String key, String name, long priceCents, String whatIsInIt, boolean answeredFirst,
            boolean yearlyReview) {
    }

    /** A month the customer paid for. */
    public record Month(LocalDate from, LocalDate until, long amountCents, OffsetDateTime paidAt) {
    }

    /**
     * The package a customer has. `paidNow` is false when the month that was paid is over: then it
     * gives no personal help until the next month is paid.
     */
    public record Package(long id, String key, String name, long priceCents, OffsetDateTime startedAt,
            LocalDate paidUntil, boolean paidNow, LocalDate nextReviewOn, List<Month> months) {
    }

    /** "Are you happy with your home?": whether we asked, and what they answered. */
    public record Happy(boolean asked, OffsetDateTime askedAt, Boolean happy, String words, OffsetDateTime answeredAt) {
    }

    /**
     * One finished home. `personalHelp` says whether a team member answers a question now: with a
     * package, or in the first 30 days. A warranty problem reaches a person while `warrantyNow`.
     */
    public record Home(long requestId, String address, LocalDate freeHelpUntil, LocalDate warrantyUntil,
            boolean freeHelpNow, boolean warrantyNow, boolean personalHelp, Happy happy) {
    }

    /** Everything the Help part of the customer's page shows. `says` is what the page answers after a change. */
    public record Mine(List<Home> homes, Package yourPackage, List<Offer> offers, List<Ticket.Mine> tickets,
            String safety, String says) {

        public Mine saying(String words) {
            return new Mine(homes, yourPackage, offers, tickets, safety, words);
        }
    }

    /** The answer about one home, for the customer's record. */
    public record HappyOf(long requestId, Happy happy) {
    }

    /** Customer Service's part of a customer's record: their tickets, their packages and their answers. */
    public record OnRecord(List<Ticket.Page> tickets, List<Sold> packages, List<HappyOf> answers) {
    }

    /** A package on Customer Service's list. `reviewDue` is true when the yearly review call is due. */
    public record Sold(long id, long customerId, String customer, String phone, String name, long priceCents,
            OffsetDateTime startedAt, LocalDate paidUntil, boolean paidNow, LocalDate nextReviewOn, boolean reviewDue,
            OffsetDateTime endedAt, int monthsPaid, boolean youMayCall) {
    }

    /** One answer on "What customers say". `journeyDays` is from their first request to the signed test list. */
    public record Said(String firstName, boolean happy, String words, OffsetDateTime answeredAt, int journeyDays,
            Long customerId) {
    }

    /** "What customers say": the answers of this week, newest first, and the ones before. */
    public record Week(LocalDate weekStarts, LocalDate weekEnds, List<Said> thisWeek, List<Said> earlier,
            int asked, int notAnswered) {
    }
}
