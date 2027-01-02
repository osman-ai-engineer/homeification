package com.homeification.model.sales;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.util.List;

/** What the Sales pages and the customer's page send. The lengths are limits against abuse: the rules are in the services. */
public final class SalesRequests {

    private static final String TOO_LONG = "That is too long.";

    private SalesRequests() {
    }

    /** A button without anything typed: taking a request, a call without an answer, sending the link. */
    public record Act(Seen seen) {
    }

    public record AgreeTime(Seen seen,
            @Size(max = 200, message = TOO_LONG) String words,
            @Size(max = 40, message = TOO_LONG) String at) {
    }

    public record WantLine(
            @Size(max = 1000, message = TOO_LONG) String what,
            @Size(max = 1000, message = TOO_LONG) String howToTry) {
    }

    public record Confirm(Seen seen,
            @Size(max = 20, message = TOO_LONG) String ownsOrRents,
            @Size(max = 1000, message = TOO_LONG) String address,
            @Size(max = 5000, message = TOO_LONG) String ownWords,
            @Size(max = 5000, message = TOO_LONG) String whatElse,
            @Size(max = 1000, message = TOO_LONG) String plugsOff,
            @Size(max = 1000, message = TOO_LONG) String neverOff,
            @Size(max = 1000, message = TOO_LONG) String kind,
            @Size(max = 100, message = "That is too many rooms.") List<@Size(max = 300, message = TOO_LONG) String> roomsInside,
            @Size(max = 100, message = "That is too many places outside.") List<@Size(max = 300, message = TOO_LONG) String> outside,
            @Size(max = 1000, message = TOO_LONG) String counts,
            @Size(max = 20, message = TOO_LONG) String firstCheck,
            @Size(max = 500, message = TOO_LONG) String heardFrom,
            @Size(max = 50, message = "That is too many things.") List<@Valid WantLine> wants,
            Boolean saidYes) {
    }

    public record Close(Seen seen,
            @Size(max = 500, message = TOO_LONG) String reason,
            @Size(max = 2000, message = TOO_LONG) String said) {
    }

    /** The customer's answer to "When is a good time?". */
    public record GoodTime(@Size(max = 1000, message = TOO_LONG) String text) {
    }

    // ------------------------------------------------------------------ step 4: the list, the photos and the quote

    /** A room as a form sends it. Without a number, it is a room that is new. */
    public record RoomEntry(Long id,
            @Size(max = 300, message = TOO_LONG) String name,
            Boolean outside,
            Integer outlets,
            Integer lights,
            @Size(max = 2000, message = TOO_LONG) String pluggedIn,
            @Size(max = 2000, message = TOO_LONG) String toControl) {
    }

    public record RoomList(@Size(max = 100, message = "That is too many rooms.") List<@Valid RoomEntry> rooms) {
    }

    /** A phone call after the first one, such as the call on day 7 when the photos haven't come. */
    public record PhoneCall(Seen seen, Boolean answered, @Size(max = 1000, message = TOO_LONG) String about) {
    }

    /** One photo or one room again, or a room that is missing: then both numbers stay empty. */
    public record AskAgain(Seen seen, Long photoId, Long roomId, @Size(max = 2000, message = TOO_LONG) String what) {
    }

    public record UnsafeOutlet(Seen seen, Long photoId, @Size(max = 1000, message = TOO_LONG) String where) {
    }

    public record ElectricianRoom(Long roomId, Integer outlets, @Size(max = 500, message = TOO_LONG) String why) {
    }

    public record Electrician(Seen seen,
            @Size(max = 100, message = "That is too many rooms.") List<@Valid ElectricianRoom> rooms) {
    }

    public record ProductQuestion(Seen seen, @Size(max = 5000, message = TOO_LONG) String question) {
    }

    public record QuoteLineEntry(Integer pieceId, Integer howMany) {
    }

    /** The quote, with the answers to the three questions of the check. */
    public record WriteQuote(Seen seen,
            @Size(max = 200, message = "That is too many smart devices.") List<QuoteLineEntry> lines,
            @Size(max = 5000, message = TOO_LONG) String electrician,
            Boolean askedFor,
            Boolean numbersMatch,
            Boolean fitsPhotos) {
    }

    public record Answer(Seen seen, @Size(max = 5000, message = TOO_LONG) String text) {
    }

    public record SendBack(@Size(max = 2000, message = TOO_LONG) String why) {
    }

    /** The customer books the visit. `paymentWorks` false tries a pretend payment that fails. */
    public record BookVisit(@Size(max = 20, message = TOO_LONG) String day,
            @Size(max = 20, message = TOO_LONG) String part,
            Boolean paymentWorks) {
    }

    public record Question(@Size(max = 5000, message = TOO_LONG) String text) {
    }

    public record SayNo(@Size(max = 5000, message = TOO_LONG) String reason) {
    }

    /** "It costs too much": the customer asks for a price with fewer rooms. */
    public record FewerRooms(@Size(max = 5000, message = TOO_LONG) String text) {
    }

    /**
     * "Yes, go ahead": the day, the signature and the first payment, all at once. `drawn` is the
     * signature as a small PNG picture, and `typedName` the name typed instead. `quoteId` is the price
     * the page showed. `paymentWorks` false tries a pretend payment that fails.
     */
    public record Sign(Long quoteId,
            @Size(max = 20, message = TOO_LONG) String day,
            Boolean agreed,
            @Size(max = 1000, message = TOO_LONG) String typedName,
            @Size(max = 400000, message = "That picture is too big.") String drawn,
            @Size(max = 2000, message = TOO_LONG) String address,
            Boolean paymentWorks) {
    }

    /** "Cancel my installation". `fullRefund` is what the page told the customer they get back. */
    public record Cancel(Boolean fullRefund) {
    }
}
