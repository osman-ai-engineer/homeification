package com.homeification.model.product;

import jakarta.validation.constraints.Size;

/** What Product and Services' pages send. The lengths are limits against abuse: the rules are in the services. */
public final class ProductRequests {

    private static final String TOO_LONG = "That is too long.";

    private ProductRequests() {
    }

    /** A step of the home-check guide. `position` is its new place in the order, from 1, when it moves. */
    public record StepRequest(
            @Size(max = 1000, message = TOO_LONG) String whatToDo,
            @Size(max = 1000, message = TOO_LONG) String whatToPhotograph,
            Integer position) {
    }

    public record PieceRequest(
            @Size(max = 300, message = TOO_LONG) String name,
            @Size(max = 100, message = TOO_LONG) String unit,
            Long priceCents,
            Boolean sold) {
    }

    public record AnswerRequest(@Size(max = 5000, message = TOO_LONG) String answer) {
    }
}
