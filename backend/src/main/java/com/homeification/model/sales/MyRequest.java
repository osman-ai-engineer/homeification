package com.homeification.model.sales;

import com.homeification.model.operations.Visit;
import java.time.OffsetDateTime;

/**
 * A request as its own customer sees it. `forYou` says in plain words what happens next.
 * `asksForATime` is true while we wait for a good time to call, and `yourAnswer` is what they told us.
 * `homeCheck` is their list and photos, `visit` the $199 visit, and `quote` their price, each only
 * while the request is at that step. `yourQuestion` is their question about the price, until we answer.
 * `askedForFewerRooms` is true while we write them a smaller price. `signing` is what they need to say
 * yes, and `signed` is their day and what they paid, from the moment they signed. `installing` is
 * step 6 on their page: who is coming, what has arrived, a new day to pick, the extras to answer,
 * and at the end the list of things to try. `testing` is step 7: the test list with every round, the
 * fixes, the signed list and the last payment.
 */
public record MyRequest(long id, String picked, OffsetDateTime arrived, String zipCode, String status, String reason,
        String forYou, OffsetDateTime callAt, String callWords, boolean asksForATime, String yourAnswer,
        Requirements requirements, HomeCheck homeCheck, Visit.Mine visit, Quote.Mine quote, String yourQuestion,
        boolean askedForFewerRooms, Agreement.ToSign signing, Agreement.Mine signed,
        com.homeification.model.operations.Job.Mine installing,
        com.homeification.model.operations.Testing.Mine testing) {

    public MyRequest forYou(String words) {
        return new MyRequest(id, picked, arrived, zipCode, status, reason, words, callAt, callWords, asksForATime,
                yourAnswer, requirements, homeCheck, visit, quote, yourQuestion, askedForFewerRooms, signing, signed,
                installing, testing);
    }
}
