package com.homeification.service.sales;

import com.homeification.model.sales.RequestRow;
import com.homeification.repository.sales.RequestRepository;
import com.homeification.service.security.CustomerAccountService;
import com.homeification.service.shared.StatusService;
import com.homeification.service.technology.CompanyClock;
import com.homeification.service.technology.EmailService;
import com.homeification.service.technology.HistoryService;
import com.homeification.service.technology.WorkingDays;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * What Sales and Marketing's requests need when days pass, before the customer signs:
 * an email when the first call is late, reminders, and closing a request nobody answered for 30 days.
 */
@Service
public class SalesFollowUps {

    public static final String NO_ANSWER = "no answer";

    private final RequestRepository requests;
    private final StatusService statuses;
    private final EmailService emails;
    private final CustomerAccountService accounts;
    private final HistoryService history;
    private final CompanyClock clock;

    public SalesFollowUps(RequestRepository requests, StatusService statuses, EmailService emails,
            CustomerAccountService accounts, HistoryService history, CompanyClock clock) {
        this.requests = requests;
        this.statuses = statuses;
        this.emails = emails;
        this.accounts = accounts;
        this.history = history;
        this.clock = clock;
    }

    /** Safe to run twice: each email is sent once for a status, and a closed request is not looked at again. */
    @Transactional
    public void run() {
        LocalDate today = clock.today();
        for (RequestRow open : requests.openToHold()) {
            // Someone may be working on this request right now: wait for them, then look at it as it is.
            requests.hold(open.id());
            RequestRow request = requests.byId(open.id()).orElseThrow();
            LocalDate since = request.since().atZoneSameInstant(CompanyClock.ZONE).toLocalDate();
            String once = "status " + request.statusId();

            if (StatusService.NEW.equals(request.status())
                    && WorkingDays.between(since, today) >= SalesToDo.FIRST_CALL_WORKING_DAYS) {
                emails.send(request.customerId(), request.id(), "call-late", once, request.email(), request.firstName(),
                        "We haven't forgotten you",
                        "It's taking us longer than usual to call you, and we're sorry. You're still on our list, "
                                + "and you don't need to do anything.",
                        null);
            }
            boolean photos = StatusService.WAITING_FOR_PHOTOS.equals(request.status());
            boolean pickADay = StatusService.VISIT_REQUESTED.equals(request.status());
            long days = ChronoUnit.DAYS.between(since, today);
            // "The photos never come: we send a reminder on day 3 and call on day 7. On day 30, we close the request."
            if ((photos || pickADay) && days >= SalesToDo.REMINDER_DAY && days < SalesToDo.CLOSE_DAY) {
                emails.send(request.customerId(), request.id(), "photos-reminder", once, request.email(),
                        request.firstName(), photos ? "Your list and photos" : "Pick a day for our visit",
                        photos ? "When you have a minute, please count your outlets and lights, and send us a few "
                                + "photos. If it's too much work, we can do it for you."
                                : "When you have a minute, please pick a day for our visit on your page. If you'd "
                                        + "rather check your home yourself, you can choose that there too.",
                        accounts.pageOf(request.customerId()).orElse(null));
            }
            // "It takes longer than two working days: the sales manager is told, and Maya gets an email."
            if (StatusService.PHOTOS_RECEIVED.equals(request.status())
                    && WorkingDays.between(since, today) >= SalesToDo.QUOTE_WORKING_DAYS) {
                emails.send(request.customerId(), request.id(), "quote-late", once, request.email(), request.firstName(),
                        "Your price is taking longer",
                        "We're still working on your price, and we're sorry it's taking longer than usual. "
                                + "You don't need to do anything.",
                        null);
            }
            // "She doesn't decide: we send a reminder on day 3 and call on day 7. On day 30, we close the request."
            boolean priced = StatusService.QUOTE_SENT.equals(request.status());
            if (priced && days >= SalesToDo.REMINDER_DAY && days < SalesToDo.CLOSE_DAY) {
                emails.send(request.customerId(), request.id(), "quote-reminder", once, request.email(),
                        request.firstName(), "Your price is waiting",
                        "Your price is still on your page. If you have a question, or want to start with fewer "
                                + "rooms, tell us there.",
                        accounts.pageOf(request.customerId()).orElse(null));
            }
            if ((StatusService.CALLED_NO_ANSWER.equals(request.status()) || photos || pickADay || priced)
                    && silentDays(request, days, today) >= SalesToDo.CLOSE_DAY && !waitsForUs(request)) {
                statuses.close(request.id(), NO_ANSWER);
                emails.send(request.customerId(), request.id(), "closed", once, request.email(), request.firstName(),
                        "We've closed your request",
                        "We didn't hear from you, so we closed your request. If you'd still like our help, "
                                + "ask us again on our website.",
                        accounts.pageOf(request.customerId()).orElse(null));
                history.recordUnknown("Homeification", "Closed a request: " + NO_ANSWER, "Request " + request.id());
            }
        }
    }

    /** The days since the customer last told us something, or since the status began if they told us nothing. */
    private static long silentDays(RequestRow request, long daysSinceStatus, LocalDate today) {
        return request.answeredAt() == null ? daysSinceStatus
                : ChronoUnit.DAYS.between(request.answeredAt().atZoneSameInstant(CompanyClock.ZONE).toLocalDate(), today);
    }

    /**
     * The customer did their part, and the next step is ours: they told us when to call and we haven't,
     * or they wait for our answer or for a new price. "We didn't hear from you" would not be true.
     */
    private static boolean waitsForUs(RequestRow request) {
        if (StatusService.CALLED_NO_ANSWER.equals(request.status())) {
            return request.answeredAt() != null
                    && (request.lastCallSince() == null || request.lastCallSince().isBefore(request.answeredAt()));
        }
        return StatusService.QUOTE_SENT.equals(request.status())
                && (request.openQuestion() != null || request.fewerRooms() != null || request.quoteWaitingCents() != null);
    }
}
