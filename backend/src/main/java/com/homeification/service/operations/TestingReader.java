package com.homeification.service.operations;

import com.homeification.model.operations.Testing;
import com.homeification.model.sales.RequestRow;
import com.homeification.repository.finance.PaymentRepository;
import com.homeification.repository.operations.TestingRepository;
import com.homeification.service.shared.StatusService;
import com.homeification.service.shared.Words;
import com.homeification.service.technology.CompanyClock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * Reads step 7 for the pages: the test list with every round, the fixes, the signed list, what is
 * still open of the last payment, and what the installation specialist has to do next. It changes nothing.
 */
@Service
public class TestingReader {

    public static final String LAST = com.homeification.service.finance.PaymentService.LAST;

    /** "She doesn't try the list: we send a reminder on day 3 and call on day 7." */
    public static final int REMINDER_DAY = 3;
    public static final int CALL_DAY = 7;

    /** What is due on a job, and whether it is late. */
    public record Due(String what, boolean late) {
    }

    private final TestingRepository testing;
    private final PaymentRepository payments;
    private final CompanyClock clock;

    public TestingReader(TestingRepository testing, PaymentRepository payments, CompanyClock clock) {
        this.testing = testing;
        this.payments = payments;
        this.clock = clock;
    }

    /** True when the newest round has a Yes for everything on the list that was not taken out. */
    public static boolean allYes(List<Testing.Line> lines, List<Testing.Round> rounds) {
        if (rounds.isEmpty()) {
            return false;
        }
        Testing.Round newest = rounds.get(rounds.size() - 1);
        return lines.stream().filter(line -> !line.takenOut()).allMatch(line -> newest.answers().stream()
                .anyMatch(answer -> answer.wantId() == line.wantId() && answer.works()));
    }

    /** The last payment of a signed list: what is paid, what is open, and what the button pays now. */
    public Optional<Testing.Money> money(long requestId) {
        return testing.signed(requestId).map(signed -> money(signed.lastPaymentCents(),
                payments.paid(requestId, LAST), testing.plan(requestId).orElse(null)));
    }

    /** What is open of a last payment, and what the button pays now. `plan` is empty without a way to pay in parts. */
    static Testing.Money money(long lastPaymentCents, long paidCents, Testing.Plan plan) {
        long open = Math.max(0, lastPaymentCents - paidCents);
        long next = plan == null ? open : plan.parts().stream().filter(part -> part.paidAt() == null).findFirst()
                .map(Testing.Part::amountCents).orElse(open);
        return new Testing.Money(lastPaymentCents, paidCents, open, Math.min(next, open), plan);
    }

    /** True while a fix that Customer Service handed over from a ticket is not done. */
    public boolean hasOpenTicketFix(long requestId) {
        return testing.fixes(requestId).stream().anyMatch(fix -> fix.ticketId() != null && fix.doneAt() == null);
    }

    /** Step 7 of a request for the record and the job page, or nothing before the installation is finished. */
    public Optional<Testing.OnRecord> onRecord(long requestId, String status) {
        List<Testing.Round> rounds = testing.rounds(requestId);
        List<Testing.Fix> fixes = testing.fixes(requestId);
        Optional<Testing.Signed> signed = testing.signed(requestId);
        if (!StatusService.TESTING.equals(status) && rounds.isEmpty() && fixes.isEmpty() && signed.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new Testing.OnRecord(testing.lines(requestId), rounds, fixes, signed.orElse(null),
                money(requestId).orElse(null)));
    }

    /**
     * What the installation specialist does next with a job that is being tested or fixed: call,
     * plan the fix, go back. Nothing for any other status.
     */
    public Optional<Due> due(RequestRow request) {
        LocalDate today = clock.today();
        String first = request.firstName();
        boolean fromTicket = StatusService.FINISHED.equals(request.status());
        if (StatusService.SOMETHING_TO_FIX.equals(request.status()) || fromTicket) {
            List<Testing.Fix> open = testing.fixes(request.id()).stream().filter(fix -> fix.doneAt() == null).toList();
            if (open.isEmpty()) {
                return Optional.empty();
            }
            if (open.stream().anyMatch(fix -> fix.day() == null)) {
                OffsetDateTime since = fromTicket
                        ? open.stream().filter(fix -> fix.day() == null).map(Testing.Fix::createdAt)
                                .max(OffsetDateTime::compareTo).orElseThrow()
                        : request.since();
                boolean talked = testing.callsSince(request.id(), since).answered() > 0;
                return Optional.of(new Due(talked ? "Plan the fix" : "Call " + first + ", and plan the fix", false));
            }
            Optional<Testing.Fix> next = open.stream().min((a, b) -> a.day().compareTo(b.day()));
            return next.map(fix -> {
                String time = Words.time(LocalTime.parse(fix.time()));
                if (fix.day().isBefore(today)) {
                    return new Due("The fix was planned for " + Words.day(fix.day()) + ". Do it, or plan it again", true);
                }
                return fix.day().equals(today) ? new Due("Fix today, at " + time, false)
                        : new Due("Go back on " + Words.day(fix.day()) + ", at " + time, false);
            });
        }
        if (StatusService.TESTING.equals(request.status())) {
            long days = ChronoUnit.DAYS.between(request.since().atZoneSameInstant(CompanyClock.ZONE).toLocalDate(), today);
            if (days >= CALL_DAY && request.callsSince() == 0) {
                return Optional.of(new Due("Call " + first + ", and offer to go through the list together", true));
            }
            return Optional.of(new Due("Wait for " + first + " to try the list", false));
        }
        return Optional.empty();
    }
}
