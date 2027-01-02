package com.homeification.service.technology;

import com.homeification.config.ApiErrors;
import com.homeification.model.security.SignedInUser;
import com.homeification.model.technology.ClockView;
import com.homeification.model.technology.DemoState;
import com.homeification.repository.customerservice.HappyRepository;
import com.homeification.repository.technology.ClockRepository;
import com.homeification.repository.operations.InstallationRepository;
import com.homeification.repository.technology.DemoStateRepository;
import com.homeification.service.customerservice.HelpService;
import com.homeification.service.legal.AgreementTermsService;
import com.homeification.service.operations.OpenDayService;
import com.homeification.service.product.HomeCheckGuideService;
import com.homeification.service.product.OutletGuideService;
import com.homeification.service.product.PriceGuideService;
import com.homeification.service.security.RateLimiter;
import com.homeification.service.shared.FollowUpService;
import com.homeification.service.shared.StatusService;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The states the demo can start in, for teaching.
 * "brand-new" is an empty company on the first day of the journey. The states after it are points in
 * Maya's journey: they are not kept as data. Each one is reached by playing her journey up to that
 * point with the same services the pages use, with the clock set to the journey's dates, so a state
 * always fits the code.
 */
@Service
public class DemoStateService implements ApplicationRunner {

    public static final String BRAND_NEW = "brand-new";

    /** The journey starts on Tuesday, January 12, 2027. */
    public static final LocalDate FIRST_DAY = LocalDate.of(2027, 1, 12);

    /** In the order of the journey. */
    private static final List<DemoState> STATES = List.of(
            new DemoState(BRAND_NEW, 0, "No customers yet", "Jan 12"),
            new DemoState(MayasJourney.NEW_REQUEST, 3, "She asked for help", "Jan 13"),
            new DemoState(MayasJourney.WAITING_FOR_PHOTOS, 4, "She has the link to check her home", "Jan 14"),
            new DemoState(MayasJourney.PHOTOS_RECEIVED, 4, "Her photos arrived", "Jan 15"),
            new DemoState(MayasJourney.QUOTE_SENT, 5, "She has her price", "Jan 15"),
            new DemoState(MayasJourney.SIGNED_AND_PAID, 6, "She signed and paid the first half", "Jan 15"),
            new DemoState(MayasJourney.ORDERED, 6, "The smart devices are ordered", "Jan 18"),
            new DemoState(MayasJourney.READY_TO_INSTALL, 6, "Everything arrived, and the team is chosen", "Jan 21, 3:00 pm"),
            new DemoState(MayasJourney.INSTALLING, 6, "The team is in her home", "Jan 26, 9:00 am"),
            new DemoState(MayasJourney.TESTING, 7, "Everything is installed, and she has her test list", "Jan 26, 3:00 pm"),
            new DemoState(MayasJourney.SOMETHING_TO_FIX, 7, "The lights in one room stay on", "Jan 26, 10:00 pm"),
            new DemoState(MayasJourney.TESTING_AGAIN, 7, "It is fixed, and she tests again", "Jan 28, 5:30 pm"),
            new DemoState(MayasJourney.FINISHED, 8, "Everything works, and she paid the second half", "Jan 28, 9:30 pm"),
            new DemoState(MayasJourney.NEEDS_HELP, 8, "She wrote under Help", "Feb 9, 8:40 pm"),
            new DemoState(MayasJourney.TICKET_SOLVED, 9, "Her problem is solved", "Feb 11, 9:00 am"),
            new DemoState(MayasJourney.NO_MORE_ROUNDS, 9, "Her free help ended, and she said how it went", "Mar 1, 10:00 pm"),
            new DemoState(BusyWeek.STATE, null, "Fifteen customers at different steps", "Mar 5, 4:00 pm"));

    private final DemoStateRepository repository;
    private final ClockRepository started;
    private final CompanyClock clock;
    private final RateLimiter limiter;
    private final HistoryService history;
    private final MayasJourney journey;
    private final OutletGuideService outletGuide;
    private final HomeCheckGuideService homeCheckGuide;
    private final PriceGuideService priceGuide;
    private final OpenDayService openDays;
    private final FollowUpService followUps;
    private final AgreementTermsService agreementTerms;
    private final HelpService help;
    private final BusyWeek busyWeek;
    private final InstallationRepository installations;
    private final HappyRepository finishedHomes;

    public DemoStateService(HappyRepository finishedHomes, InstallationRepository installations, BusyWeek busyWeek, DemoStateRepository repository, ClockRepository started, CompanyClock clock,
            RateLimiter limiter, HistoryService history, MayasJourney journey, OutletGuideService outletGuide,
            HomeCheckGuideService homeCheckGuide, PriceGuideService priceGuide, OpenDayService openDays,
            FollowUpService followUps, AgreementTermsService agreementTerms, HelpService help) {
        this.help = help;
        this.finishedHomes = finishedHomes;
        this.installations = installations;
        this.busyWeek = busyWeek;
        this.agreementTerms = agreementTerms;
        this.homeCheckGuide = homeCheckGuide;
        this.priceGuide = priceGuide;
        this.openDays = openDays;
        this.repository = repository;
        this.started = started;
        this.clock = clock;
        this.limiter = limiter;
        this.history = history;
        this.journey = journey;
        this.outletGuide = outletGuide;
        this.followUps = followUps;
    }

    public List<DemoState> states() {
        return STATES;
    }

    public ClockView clock() {
        LocalDate today = clock.today();
        return new ClockView(clock.now(), today, WorkingDays.isWorkingDay(today), started.startedAs().orElse(null),
                nextInstallationDay().orElse(null), next(DayToMoveTo.END_OF_FREE_HELP).orElse(null),
                next(DayToMoveTo.END_OF_WARRANTY).orElse(null));
    }

    /** The nearest installation day after today that is booked, for a request that is still running. */
    public Optional<LocalDate> nextInstallationDay() {
        return installations.nextBookedAfter(clock.today(), List.of(StatusService.FINISHED, StatusService.CLOSED));
    }

    /** The nearest day of this kind after today, or nothing when there is none to move to. */
    public Optional<LocalDate> next(DayToMoveTo kind) {
        return switch (kind) {
            case INSTALLATION_DAY -> nextInstallationDay();
            case END_OF_FREE_HELP -> firstWorkingDayAfter(HappyRepository.Finished::freeHelpUntil);
            case END_OF_WARRANTY -> firstWorkingDayAfter(HappyRepository.Finished::warrantyUntil);
        };
    }

    /**
     * Free help and a warranty still hold on their last day. So the day to move to is the first working
     * day after it: the nearest one after today, among the homes that are finished.
     */
    private Optional<LocalDate> firstWorkingDayAfter(Function<HappyRepository.Finished, LocalDate> lastDay) {
        LocalDate today = clock.today();
        return finishedHomes.finished().stream().map(lastDay).map(WorkingDays::next)
                .filter(day -> day.isAfter(today)).min(Comparator.naturalOrder());
    }

    /** A database that has never started begins on the journey's first day. */
    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (started.startedAs().isEmpty()) {
            clock.startAt(FIRST_DAY);
            started.startedAs(BRAND_NEW);
        }
        openDays.keepOpen();
    }

    /**
     * Empties everything customers created, puts the three guides, the agreement's terms and the help
     * articles back, and
     * starts in one of the states. It is one piece of work: an open page never sees half a journey.
     */
    @Transactional
    public void startOver(String state, SignedInUser by) {
        String key = state == null || state.isBlank() ? BRAND_NEW : state.strip();
        if (STATES.stream().noneMatch(each -> each.key().equals(key))) {
            throw new ApiErrors.Refused("There is no state called " + key + ".");
        }
        repository.emptyWhatCustomersCreated();
        outletGuide.startOver();
        homeCheckGuide.startOver();
        priceGuide.startOver();
        agreementTerms.startOver();
        help.startOver();
        clock.startAt(FIRST_DAY);
        openDays.keepOpen();
        if (BusyWeek.STATE.equals(key)) {
            busyWeek.play();
        } else if (!BRAND_NEW.equals(key)) {
            journey.playTo(key);
        }
        started.startedAs(key);
        limiter.forgetEveryone();
        if (by != null) {
            history.record(by, "Started the demo over", key);
        }
    }

    /** Moves the company to the next working day, and does what the company does by itself that day. */
    @Transactional
    public void moveToNextWorkingDay(SignedInUser by) {
        aWorkingDayPasses();
        history.record(by, "Moved the company to the next working day", clock.today().toString());
    }

    private void aWorkingDayPasses() {
        clock.moveToNextWorkingDay();
        followUps.run();
    }

    /**
     * One step of a move to a day (DayMove): the same as one press of "Move to the next working day",
     * saved on its own. It looks again before it moves, and answers false without changing anything
     * when this day is no longer the next one of its kind (the company is there already, or an
     * installation day was given back on the way), or when the next working day would be past it.
     * The clock is held meanwhile, so two clicks in the same moment can't both move.
     */
    @Transactional
    public boolean oneWorkingDayTowards(DayToMoveTo kind, LocalDate day) {
        started.hold();
        LocalDate today = clock.today();
        Optional<LocalDate> next = next(kind);
        if (next.isEmpty() || !next.get().equals(day) || WorkingDays.next(today).isAfter(day)) {
            return false;
        }
        aWorkingDayPasses();
        return true;
    }
}
