package com.homeification.model.sales;

import com.homeification.model.customerservice.Refund;
import com.homeification.model.finance.Payment;
import com.homeification.model.operations.Installation;
import com.homeification.model.operations.Visit;
import com.homeification.model.product.PriceQuestion;
import com.homeification.model.shared.StatusRow;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * A request with the status it has now, every status it had, its calls and its requirements.
 * `actions` are the things the person reading may do with it now; for other departments it is empty.
 * `seen` goes back with every action, so the backend knows what the page showed.
 * From step 4 on it also carries the list and photos, the visit, every quote, the questions to
 * Product and Services, and the customer's question about the price that nobody has answered yet.
 * `quoteDraft` is filled when the reader may write a quote now.
 * From step 5 on it carries the day, the signed agreement, the payments and the refunds, and
 * `fewerRooms` is what the customer wrote when the price was too much, until a new quote is sent.
 * From step 6 on, `project` carries the project, the order, the team, each installed smart device and the extras.
 * From step 7 on, `testing` carries the test list with every round, the fixes, the signed list and the last payment.
 */
public record RequestRecord(long id, long homeId, String picked, OffsetDateTime arrived, String heardFrom,
        String status, String whoHasIt, String waitingFor, List<StatusRow> statuses, OffsetDateTime callAt,
        String callWords, String toDo, boolean late, String answered, List<Call> calls, Requirements requirements,
        List<String> actions, Seen seen, HomeCheck homeCheck, Visit.OnRecord visit, List<Quote> quotes,
        Quote.Draft quoteDraft, List<PriceQuestion> priceQuestions, String customerQuestion,
        String fewerRooms, Installation.OnRecord installation, Agreement.Signed agreement, List<Payment> payments,
        List<Refund.Row> refunds, com.homeification.model.projects.Project.View project,
        com.homeification.model.operations.Testing.OnRecord testing) {
}
