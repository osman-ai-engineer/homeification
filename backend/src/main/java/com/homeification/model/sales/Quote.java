package com.homeification.model.sales;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * A quote on the customer's record. `state` is "Sent", "Waiting for the check", "Sent back" or
 * "Taken back". A sent quote never changes; `current` marks the newest one that was sent.
 * `youMayCheck` is true when the person reading may check it now.
 */
public record Quote(long id, String state, boolean current, List<Line> lines, long totalCents, long visitCreditCents,
        String electrician, String writtenBy, OffsetDateTime writtenAt, String checkedBy, OffsetDateTime checkedAt,
        OffsetDateTime sentAt, LocalDate validUntil, String sentBackWhy, boolean youMayCheck) {

    public static final String SENT = "Sent";
    public static final String WAITING = "Waiting for the check";
    public static final String SENT_BACK = "Sent back";
    public static final String TAKEN_BACK = "Taken back";

    /** One kind of smart device, with the price it had when the quote was written. */
    public record Line(String piece, String unit, int howMany, long priceCents, long totalCents) {
    }

    /** What the quote form starts from: the smart devices we sell, and what the customer's list suggests. */
    public record Draft(List<com.homeification.model.product.PriceGuide.Piece> pieces, List<Suggested> suggested,
            String electrician, long visitCreditCents, long checkAboveCents) {
    }

    public record Suggested(int pieceId, int howMany) {
    }

    /** The price as its customer sees it: every smart device, what they pay when, and until when it is valid. */
    public record Mine(long id, List<Line> lines, long totalCents, long visitCreditCents, long atSigningCents,
            long afterTestingCents, String electrician, OffsetDateTime sentAt, LocalDate validUntil, boolean valid) {
    }

    /** A quote above $5,000 that waits for the sales manager. `yours` is true for the person who wrote it. */
    public record ToCheck(long quoteId, long requestId, long customerId, String customer, long totalCents,
            String writtenBy, OffsetDateTime writtenAt, boolean yours) {
    }
}
