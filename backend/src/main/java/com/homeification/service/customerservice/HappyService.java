package com.homeification.service.customerservice;

import com.homeification.config.ApiErrors.Refused;
import com.homeification.model.customerservice.Help;
import com.homeification.model.customerservice.TicketRequests.HappyAnswer;
import com.homeification.model.sales.Customer;
import com.homeification.model.sales.RequestRow;
import com.homeification.model.security.SignedInUser;
import com.homeification.repository.customerservice.HappyRepository;
import com.homeification.repository.sales.CustomerRepository;
import com.homeification.service.product.PriceGuideService;
import com.homeification.service.sales.HomeCheckService;
import com.homeification.service.security.CustomerAccountService;
import com.homeification.service.shared.Words;
import com.homeification.service.technology.CompanyClock;
import com.homeification.service.technology.EmailService;
import com.homeification.service.technology.HistoryService;
import com.homeification.service.technology.WorkingDays;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * "Are you happy with your home?" Most people don't write when something annoys them: they just
 * stop using it. So when the 30 days of free help end, we ask, on the next working day, with one
 * question and what comes next. The customer answers on their own page, yes or no, in their own
 * words, once. A "No" opens a ticket at once.
 */
@Service
public class HappyService {

    public static final String SEE = "service.answers.see";
    public static final String READ = "executive.answers.read";

    public static final String ASKED = "happy";
    /** "She doesn't answer: we ask once more after a week. Then we leave her in peace." */
    public static final int ASK_AGAIN_DAYS = 7;
    public static final String NOT_HAPPY = "I'm not happy with my home.";

    private final HappyRepository answers;
    private final CustomerRepository customers;
    private final HomeCheckService homeCheck;
    private final TicketService tickets;
    private final PackageService packages;
    private final EmailService emails;
    private final CustomerAccountService accounts;
    private final HistoryService history;
    private final CompanyClock clock;

    public HappyService(HappyRepository answers, CustomerRepository customers, HomeCheckService homeCheck,
            TicketService tickets, PackageService packages, EmailService emails, CustomerAccountService accounts,
            HistoryService history, CompanyClock clock) {
        this.answers = answers;
        this.customers = customers;
        this.homeCheck = homeCheck;
        this.tickets = tickets;
        this.packages = packages;
        this.emails = emails;
        this.accounts = accounts;
        this.history = history;
        this.clock = clock;
    }

    /** True once we asked this home's customer if they are happy. */
    public boolean wasAsked(long requestId) {
        return emails.sentAt(ASKED, once(requestId)).isPresent();
    }

    private static String once(long requestId) {
        return "request " + requestId;
    }

    /**
     * Sends the question on a working day after the free help ended, once for a home, and once more a
     * week later if nobody answered. Safe to run twice.
     */
    @Transactional
    public void followUp() {
        LocalDate today = clock.today();
        if (!WorkingDays.isWorkingDay(today)) {
            return;
        }
        for (HappyRepository.Finished home : answers.finished()) {
            if (home.answered() || !today.isAfter(home.freeHelpUntil())) {
                continue;
            }
            String page = accounts.pageOf(home.customerId()).orElse(null);
            Optional<OffsetDateTime> asked = emails.sentAt(ASKED, once(home.requestId()));
            if (asked.isEmpty()) {
                emails.send(home.customerId(), home.requestId(), ASKED, once(home.requestId()), home.email(),
                        home.firstName(), "Are you happy with your home?",
                        "Your 30 days of free help ended on " + Words.day(home.freeHelpUntil()) + ". We have one "
                                + "question: are you happy with your home? Please answer on your page, yes or no, "
                                + "in your own words. What comes next: " + whatComesNext(home.warrantyUntil(), today),
                        page);
                history.recordUnknown("Homeification", "Asked the customer if they are happy with their home",
                        "Request " + home.requestId());
            } else if (ChronoUnit.DAYS.between(asked.get().atZoneSameInstant(CompanyClock.ZONE).toLocalDate(), today)
                    >= ASK_AGAIN_DAYS) {
                emails.send(home.customerId(), home.requestId(), "happy-again", once(home.requestId()), home.email(),
                        home.firstName(), "Are you happy with your home?",
                        "We'd still love to know: are you happy with your home? You can answer on your page, yes "
                                + "or no, in your own words. We won't ask again.",
                        page);
            }
        }
    }

    /** "Her warranty goes on until January 2028, and she can pay for more help each month if she wants it. She doesn't have to." */
    private String whatComesNext(LocalDate warrantyUntil, LocalDate today) {
        String warranty = today.isAfter(warrantyUntil) ? "Our help articles are always free."
                : "your warranty goes on until " + Words.date(warrantyUntil) + ", and our help articles are always free.";
        List<String> each = packages.offers().stream()
                .map(offer -> offer.name() + " is " + PriceGuideService.dollars(offer.priceCents()) + " a month")
                .toList();
        return warranty + " If you'd like more personal help, you can pay for it each month: "
                + String.join(", and ", each) + ". You don't have to.";
    }

    /** Whether we asked about a home, and what its customer answered. */
    public Help.Happy of(long requestId) {
        Optional<OffsetDateTime> asked = emails.sentAt(ASKED, once(requestId));
        Optional<HappyRepository.Answer> answer = answers.ofRequest(requestId);
        return new Help.Happy(asked.isPresent(), asked.orElse(null), answer.map(HappyRepository.Answer::happy).orElse(null),
                answer.map(HappyRepository.Answer::words).orElse(null),
                answer.map(HappyRepository.Answer::answeredAt).orElse(null));
    }

    /** The customer's answer: yes or no, and their own words if they like. Once, and only after we asked. */
    @Transactional
    public String answer(SignedInUser customer, long requestId, HappyAnswer body) {
        RequestRow request = homeCheck.own(customer, requestId);
        if (emails.sentAt(ASKED, once(requestId)).isEmpty()) {
            throw new Refused("We haven't asked you this yet. If you need help, write to us under Help.");
        }
        if (body.happy() == null) {
            throw new Refused("Choose yes or no.");
        }
        String words = Words.tidy(body.words());
        if (words != null && words.length() > 4000) {
            throw new Refused("Please keep it under 4,000 letters.");
        }
        if (!answers.add(requestId, body.happy(), words, clock.now())) {
            throw new Refused("You've answered already. Thank you.");
        }
        history.record(customer, "Answered \"Are you happy with your home?\": " + (body.happy() ? "yes" : "no"),
                "Request " + requestId);
        if (body.happy()) {
            return "Thank you, " + request.firstName() + ". That's what we hoped to hear.";
        }
        Customer who = customers.byId(request.customerId()).orElseThrow();
        tickets.openNotHappy(who, requestId, words == null ? NOT_HAPPY : words);
        return "Thank you for telling us, " + request.firstName() + ". We're sorry. Your answer is now a ticket, "
                + "under Help on this page, and our customer support manager will call you.";
    }

    /**
     * "What customers say": the answers of this week, newest first, and the ones before. Only a reader
     * who may open a customer's record gets the customer's number with an answer.
     */
    @Transactional(readOnly = true)
    public Help.Week week(boolean withRecord) {
        LocalDate monday = clock.today().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        List<Help.Said> all = answers.said().stream()
                .map(said -> new Help.Said(said.firstName(), said.happy(), said.words(), said.answeredAt(),
                        (int) ChronoUnit.DAYS.between(
                                said.firstAskedAt().atZoneSameInstant(CompanyClock.ZONE).toLocalDate(),
                                said.signedAt().atZoneSameInstant(CompanyClock.ZONE).toLocalDate()),
                        withRecord ? said.customerId() : null))
                .toList();
        List<Help.Said> thisWeek = all.stream()
                .filter(said -> !said.answeredAt().atZoneSameInstant(CompanyClock.ZONE).toLocalDate().isBefore(monday))
                .toList();
        List<Help.Said> earlier = all.stream().filter(said -> !thisWeek.contains(said)).limit(100).toList();
        int asked = answers.asked();
        return new Help.Week(monday, monday.plusDays(6), thisWeek, earlier, asked, Math.max(0, asked - answers.answered()));
    }
}
