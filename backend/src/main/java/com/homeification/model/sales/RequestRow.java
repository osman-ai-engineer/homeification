package com.homeification.model.sales;

import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * An open request as the rules need it: the request, its customer, the status it has now, and what
 * happened since that status began. `answeredSince` is the last thing the customer told us since then,
 * and `answeredAt` is when. `listChecked` says a sales specialist found the list and photos
 * complete since then, `quoteWaitingCents` is the total of a quote that waits for the sales manager,
 * and `openQuestion` is the customer's question about the price that nobody has answered.
 * `fewerRooms` is what the customer wrote when the price was too much, and `quoteValidUntil` is the
 * last day the newest sent quote can be signed.
 */
public record RequestRow(long id, long customerId, long homeId, String firstName, String lastName, String phone,
        String email, String zipCode, String picked, OffsetDateTime askedAt, Long ownerId, String owner,
        String ownerName, OffsetDateTime callAt, String callWords, long statusId, String status,
        OffsetDateTime since, String waitingFor, int calls, int callsSince, OffsetDateTime lastCallSince,
        String answeredSince, OffsetDateTime answeredAt, String firstCheck, boolean listChecked, Long quoteWaitingCents, String openQuestion,
        OffsetDateTime openQuestionAt, String fewerRooms, OffsetDateTime fewerRoomsAt, LocalDate quoteValidUntil) {

    public String customer() {
        return firstName + " " + lastName;
    }
}
