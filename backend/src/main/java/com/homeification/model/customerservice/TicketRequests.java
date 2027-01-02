package com.homeification.model.customerservice;

import jakarta.validation.constraints.Size;

/** What the pages of step 8 and step 9 send. The lengths are limits against abuse: the rules are in the services. */
public final class TicketRequests {

    private TicketRequests() {
    }

    /** A customer's new ticket. `tickets` is how many the page showed, so a double click opens one. */
    public record NewTicket(Long requestId, String kind, @Size(max = 5000, message = "That is too long.") String text,
            Integer tickets) {
    }

    /** A message, from the customer or from us. `seen` is what the page showed. */
    public record Write(Ticket.Seen seen, @Size(max = 5000, message = "That is too long.") String text) {
    }

    /** The same from the page of a contact-form question, which is opened with its secret link. */
    public record ByLink(@Size(max = 200, message = "That is too long.") String link, Ticket.Seen seen,
            @Size(max = 5000, message = "That is too long.") String text) {
    }

    /** Opening the page of a contact-form question: only its secret link. */
    public record Link(@Size(max = 200, message = "That is too long.") String link) {
    }

    public record JustSeen(Ticket.Seen seen) {
    }

    /** Care's yearly review call. `nextReviewOn` is what the list showed, so a double click saves one call. */
    public record ReviewCall(String nextReviewOn, Boolean answered,
            @Size(max = 2000, message = "That is too long.") String about) {
    }

    public record SaveCall(Ticket.Seen seen, Boolean answered,
            @Size(max = 2000, message = "That is too long.") String about) {
    }

    public record ToOperations(Ticket.Seen seen, @Size(max = 2000, message = "That is too long.") String why) {
    }

    public record AskRefund(Ticket.Seen seen, Long amountCents,
            @Size(max = 2000, message = "That is too long.") String why) {
    }

    public record TellLesson(Ticket.Seen seen, @Size(max = 2000, message = "That is too long.") String whatHappened,
            @Size(max = 2000, message = "That is too long.") String whatWeDo) {
    }

    /** Taking a package, or paying its next month. `paidUntil` is what the page showed, so a double click pays once. */
    public record TakePackage(Long requestId, @Size(max = 40, message = "That is too long.") String packageKey,
            Boolean paymentWorks) {
    }

    public record PayMonth(String paidUntil, Boolean paymentWorks) {
    }

    public record HappyAnswer(Boolean happy, @Size(max = 5000, message = "That is too long.") String words) {
    }

    /** A help article as its editor types it. Paragraphs of `body` are separated by an empty line. */
    public record ArticleText(@Size(max = 300, message = "That is too long.") String title,
            @Size(max = 100, message = "That is too long.") String category,
            @Size(max = 1000, message = "That is too long.") String summary,
            @Size(max = 30000, message = "That is too long.") String body,
            @Size(max = 500, message = "That is too long.") String keywords) {
    }
}
