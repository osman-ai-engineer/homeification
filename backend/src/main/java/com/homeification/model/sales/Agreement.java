package com.homeification.model.sales;

import com.homeification.model.customerservice.Refund;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/** The agreement a customer signs, as each reader needs it. */
public final class Agreement {

    private Agreement() {
    }

    /**
     * What a customer needs to say yes: the days they can pick, the agreement to read, and what they
     * pay now. `keptDay` is a day we keep for them after a payment that failed, until `keptUntil`.
     * `whyNot` says in plain words why they can't sign right now, and is empty when they can.
     */
    public record ToSign(long quoteId, List<LocalDate> days, LocalDate keptDay, OffsetDateTime keptUntil, String text,
            boolean addressNeeded, long payNowCents, String whyNot) {
    }

    /**
     * After signing, on the customer's own page: their day and what they paid. `fullRefund` says what
     * cancelling gives back today, and `freeUntil` is the last day on which that is everything.
     * `refunds` are filled once they cancelled.
     */
    public record Mine(LocalDate day, OffsetDateTime signedAt, long paidCents, boolean canCancel, boolean fullRefund,
            LocalDate freeUntil, List<Refund.Mine> refunds) {
    }

    /** The signed agreement, word for word, with the signature: a typed name, a small picture, or both. */
    public record Signed(long requestId, String customer, int termsVersion, String text, String signedName,
            String signatureImage, OffsetDateTime signedAt) {
    }

    /** One line of a receipt: a payment that worked, or a refund we paid. */
    public record ReceiptLine(String what, long amountCents, OffsetDateTime at) {
    }

    /** The customer's receipt: what they paid, and what we paid back. */
    public record Receipt(long requestId, String customer, List<ReceiptLine> paid, List<ReceiptLine> paidBack) {
    }
}
