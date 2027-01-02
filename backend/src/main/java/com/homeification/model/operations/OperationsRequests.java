package com.homeification.model.operations;

import com.homeification.model.sales.Seen;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.util.List;

/** What Operations' pages send. */
public final class OperationsRequests {

    private static final String TOO_LONG = "That is too long.";

    private OperationsRequests() {
    }

    public record DayRequest(Integer installations, Integer visits) {
    }

    public record WhoGoes(Long personId) {
    }

    /** "Place the order": what the page showed, and the amount on the supplier's bill. */
    public record PlaceOrder(Seen seen, Long billCents) {
    }

    public record ArrivedLine(Long lineId, Integer arrived) {
    }

    /** How many of each smart device have arrived so far. */
    public record Arrived(@Size(max = 50, message = "That is too many lines.") List<ArrivedLine> lines) {
    }

    public record JobAct(Job.Seen seen) {
    }

    /** "Nobody is home": the installation specialist called, and waited 15 minutes. */
    public record NobodyHome(Job.Seen seen, Boolean called, Boolean waited) {
    }

    public record PieceEntry(@Size(max = 40, message = TOO_LONG) String piece, Integer howMany,
            @Size(max = 500, message = TOO_LONG) String controls) {
    }

    /** The smart devices installed in one room. */
    public record MarkPieces(Job.Seen seen, Long roomId,
            @Size(max = 60, message = "That is too many smart devices at once.") List<@Valid PieceEntry> pieces) {
    }

    public record OfferExtra(Job.Seen seen, Integer pieceId, Integer howMany) {
    }

    /** An outlet that is loose or hot: where, which plug it was for, and what it would have controlled. */
    public record UnsafeOutlet(Job.Seen seen, Long roomId,
            @Size(max = 500, message = TOO_LONG) String controls, @Size(max = 500, message = TOO_LONG) String what) {
    }

    public record HubMoved(Job.Seen seen, Long roomId, @Size(max = 500, message = TOO_LONG) String why) {
    }

    public record JobNote(Job.Seen seen, @Size(max = 2000, message = TOO_LONG) String text) {
    }

    /** The customer's answer to an extra. A yes is signed, like the agreement. */
    public record AnswerExtra(Boolean yes, @Size(max = 200, message = TOO_LONG) String typedName,
            @Size(max = 400000, message = "Your drawn signature is too big to save. Please draw it again, or type your name.")
            String drawn) {
    }

    public record NewDay(@Size(max = 20, message = TOO_LONG) String day) {
    }

    // ------------------------------------------------------------------ the test list, the fixes and the last payment

    /** One answer on the test list: Yes or No, and with a No the customer's own words. */
    public record TestAnswer(Long wantId, Boolean works, @Size(max = 2000, message = TOO_LONG) String comment) {
    }

    /** The customer sends their list. `round` is the round the page showed, so a double click sends it once. */
    public record TestAnswers(Integer round,
            @Size(max = 100, message = "That is too many lines.") List<@Valid TestAnswer> answers) {
    }

    /** The customer signs the list and pays the last payment, with the pretend button. */
    public record SignList(Integer round, @Size(max = 200, message = TOO_LONG) String typedName,
            @Size(max = 400000, message = "Your drawn signature is too big to save. Please draw it again, or type your name.")
            String drawn, Boolean paymentWorks) {
    }

    /** The pretend button for a last payment that is still open. `openCents` is what the page showed as open. */
    public record PayLast(Long openCents, Boolean paymentWorks) {
    }

    public record SomethingNew(@Size(max = 5000, message = TOO_LONG) String text) {
    }

    public record JobCall(Job.Seen seen, Boolean answered, @Size(max = 2000, message = TOO_LONG) String about) {
    }

    /** The installation specialist types the customer's answers, with the customer on the phone. */
    public record AnswersWithCustomer(Job.Seen seen,
            @Size(max = 100, message = "That is too many lines.") List<@Valid TestAnswer> answers) {
    }

    public record PlanFix(Job.Seen seen, Long fixId, @Size(max = 20, message = TOO_LONG) String day,
            @Size(max = 10, message = TOO_LONG) String time, Long whoGoesId) {
    }

    /**
     * What we did. `outcome` is "Fixed", "Replaced a smart device" (with `pieceId`) or "Took it out" (with
     * `pieceIds`, the smart devices that go).
     */
    public record DoFix(Job.Seen seen, Long fixId, @Size(max = 5000, message = TOO_LONG) String whatWeDid,
            @Size(max = 40, message = TOO_LONG) String outcome, Long pieceId,
            @Size(max = 200, message = "That is too many smart devices.") List<Long> pieceIds) {
    }

    /** Finance called about a last payment. `calls` is how many calls the page showed. */
    public record FinanceCall(Integer calls, Boolean answered, @Size(max = 2000, message = TOO_LONG) String about) {
    }

    public record AgreeParts(Integer parts, @Size(max = 20, message = TOO_LONG) String firstDay) {
    }
}
