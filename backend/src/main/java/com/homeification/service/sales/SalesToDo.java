package com.homeification.service.sales;

import com.homeification.model.sales.RequestRow;
import com.homeification.model.sales.ToDo;
import com.homeification.service.product.PriceGuideService;
import com.homeification.service.shared.StatusService;
import com.homeification.service.shared.Words;
import com.homeification.service.technology.CompanyClock;
import com.homeification.service.technology.WorkingDays;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Service;

/**
 * What happens next on a request before the customer signs: what, whether Sales and Marketing has to
 * do it now, and whether it is late. The journey's days are counted on the company's clock.
 */
@Service
public class SalesToDo {

    /** A new request is called within two working days. After that, the sales manager is told. */
    public static final int FIRST_CALL_WORKING_DAYS = 2;
    /** No answer: we call again the next working day and on day 7, and close the request on day 30. */
    public static final int CALL_AGAIN_DAY = 7;
    public static final int CLOSE_DAY = 30;

    /** The photos don't come: a reminder on day 3, a call on day 7, and the request is closed on day 30. */
    public static final int REMINDER_DAY = 3;

    /** A quote is sent within two working days after the list and photos arrive. */
    public static final int QUOTE_WORKING_DAYS = 2;

    private final CompanyClock clock;

    public SalesToDo(CompanyClock clock) {
        this.clock = clock;
    }

    public ToDo of(RequestRow request) {
        LocalDate today = clock.today();
        OffsetDateTime now = clock.now();
        LocalDate since = day(request.since());
        long days = ChronoUnit.DAYS.between(since, today);
        int workingDays = WorkingDays.between(since, today);

        switch (request.status()) {
            case StatusService.NEW -> {
                boolean late = workingDays >= FIRST_CALL_WORKING_DAYS;
                return new ToDo(late ? "First call. It is late: the sales manager is told" : "First call", true, late);
            }
            case StatusService.CALLED_NO_ANSWER -> {
                if (request.answeredSince() != null) {
                    return new ToDo("Agree a time: the customer answered our email", true, workingDays >= 1);
                }
                boolean calledOnDay7 = request.lastCallSince() != null
                        && ChronoUnit.DAYS.between(since, day(request.lastCallSince())) >= CALL_AGAIN_DAY;
                boolean day7 = days >= CALL_AGAIN_DAY && !calledOnDay7;
                boolean nextDay = days >= 1 && days < CALL_AGAIN_DAY && WorkingDays.isWorkingDay(today)
                        && request.callsSince() < 2;
                if (nextDay || day7) {
                    return new ToDo("Call again", true, day7);
                }
                return new ToDo("Wait for an answer to our email", false, false);
            }
            case StatusService.CALL_AGREED -> {
                if (request.callAt() == null) {
                    return new ToDo("Call", true, false);
                }
                String when = Words.when(request.callAt());
                if (!day(request.callAt()).isAfter(today)) {
                    // An hour after the agreed time, the customer is waiting for us.
                    boolean late = Duration.between(request.callAt(), now).toMinutes() >= 60;
                    return new ToDo("Call: " + when, true, late);
                }
                return new ToDo("Wait for the call: " + when, false, false);
            }
            case StatusService.REQUIREMENTS_CONFIRMED -> {
                String what = "Visit".equals(request.firstCheck())
                        ? "Email the link to pick a day for the visit"
                        : "Email the private link";
                return new ToDo(what, true, workingDays >= 1);
            }
            case StatusService.WAITING_FOR_PHOTOS, StatusService.VISIT_REQUESTED -> {
                // "The photos never come: we send a reminder on day 3 and call on day 7."
                boolean called = request.lastCallSince() != null
                        && ChronoUnit.DAYS.between(since, day(request.lastCallSince())) >= CALL_AGAIN_DAY;
                boolean photos = StatusService.WAITING_FOR_PHOTOS.equals(request.status());
                if (days >= CALL_AGAIN_DAY && !called) {
                    return new ToDo(photos ? "Call: the list and photos haven't come" : "Call: no day is picked for the visit",
                            true, true);
                }
                return new ToDo(photos ? "Wait for the list and photos" : "Wait for the customer to pick a day", false, false);
            }
            case StatusService.VISIT_BOOKED -> {
                return new ToDo("Wait for our visit", false, false);
            }
            case StatusService.PHOTOS_RECEIVED -> {
                // "It takes longer than two working days: the sales manager is told, and the customer gets an email."
                boolean late = workingDays >= QUOTE_WORKING_DAYS;
                String isLate = late ? ". It is late: the sales manager is told" : "";
                if (request.quoteWaitingCents() != null) {
                    return new ToDo("The sales manager checks the quote: "
                            + PriceGuideService.dollars(request.quoteWaitingCents()) + isLate, true, late);
                }
                return new ToDo((request.listChecked() ? "Write the quote" : "Go through the list and photos") + isLate,
                        true, late);
            }
            case StatusService.QUOTE_SENT -> {
                if (request.quoteWaitingCents() != null) {
                    return new ToDo("The sales manager checks the new quote: "
                            + PriceGuideService.dollars(request.quoteWaitingCents()), true, false);
                }
                if (request.openQuestion() != null) {
                    return new ToDo("Answer the customer's question about the price", true, workingDays(request) >= 1);
                }
                // "It costs too much: we write a new quote with fewer rooms." It is late like any other quote.
                if (request.fewerRooms() != null) {
                    boolean late = WorkingDays.between(day(request.fewerRoomsAt()), today) >= QUOTE_WORKING_DAYS;
                    return new ToDo("Write a new quote with fewer rooms" + (late ? ". It is late: the sales manager is told" : ""),
                            true, late);
                }
                // A price is valid for 30 days. After that it can't be signed, and only a new quote helps.
                if (request.quoteValidUntil() != null && today.isAfter(request.quoteValidUntil())) {
                    return new ToDo("Write a new quote: the price is no longer valid", true, true);
                }
                // "She doesn't decide: we send a reminder on day 3 and call on day 7."
                boolean called = request.lastCallSince() != null
                        && ChronoUnit.DAYS.between(since, day(request.lastCallSince())) >= CALL_AGAIN_DAY;
                if (days >= CALL_AGAIN_DAY && !called) {
                    return new ToDo("Call: the customer hasn't answered the price", true, true);
                }
                return new ToDo("Wait for the customer's answer", false, false);
            }
            case StatusService.SIGNED_AND_PAID -> {
                return new ToDo("A project specialist takes the new project", false, false);
            }
            default -> {
                boolean ours = StatusService.SALES.equals(request.waitingFor());
                return new ToDo(ours ? "See the record" : "Nothing for Sales and Marketing", ours, false);
            }
        }
    }

    /** Working days since the customer's newest question: it is late from the next working day on. */
    private int workingDays(RequestRow request) {
        return request.openQuestionAt() == null ? 0 : WorkingDays.between(day(request.openQuestionAt()), clock.today());
    }

    private static LocalDate day(OffsetDateTime moment) {
        return moment.atZoneSameInstant(CompanyClock.ZONE).toLocalDate();
    }
}
