package com.homeification.service.operations;

import com.homeification.config.ApiErrors.Refused;
import com.homeification.model.operations.Installation;
import com.homeification.model.operations.Installation.Saved;
import com.homeification.repository.operations.InstallationRepository;
import com.homeification.repository.operations.OpenDayRepository;
import com.homeification.service.technology.CompanyClock;
import com.homeification.service.technology.WorkingDays;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The day of an installation. A customer can pick only a day when Operations has someone free, and
 * that is far enough away for the smart devices to arrive. Looking for a free place and taking it is one
 * step in the database, so two customers never get the same place.
 */
@Service
public class InstallationService {

    /** The smart devices take five working days to arrive, so the first day a customer can pick is five working days away. */
    public static final int LEAD_WORKING_DAYS = 5;

    /** "Her payment fails: nothing is ordered, and we keep her day for 24 hours." */
    public static final Duration KEPT_FOR = Duration.ofHours(24);

    public static final String TAKEN = "Someone has just taken this day. Please pick another one.";

    private static final int DAYS_TO_PICK_FROM = 15;

    private final InstallationRepository installations;
    private final OpenDayRepository days;
    private final CompanyClock clock;

    public InstallationService(InstallationRepository installations, OpenDayRepository days, CompanyClock clock) {
        this.installations = installations;
        this.days = days;
        this.clock = clock;
    }

    /** The first day a customer who signs today can pick. */
    public LocalDate firstDay() {
        LocalDate day = clock.today();
        for (int n = 0; n < LEAD_WORKING_DAYS; n++) {
            day = WorkingDays.next(day);
        }
        return day;
    }

    /** The next days a customer can pick: open, far enough away, and with room. */
    public List<LocalDate> daysToPickFrom() {
        return installations.withRoom(firstDay(), clock.now(), DAYS_TO_PICK_FROM);
    }

    /** The day a request has now: booked, or still kept after a payment that failed. */
    public Optional<Saved> of(long requestId) {
        return installations.active(requestId, clock.now());
    }

    /**
     * Takes a place on this day for a request, and keeps it for 24 hours. A request that already has
     * this day keeps it as it is: trying to pay again doesn't make the 24 hours longer. A request that
     * had another day gives that one back.
     */
    @Transactional
    public Saved take(long requestId, LocalDate day) {
        OffsetDateTime now = clock.now();
        boolean isOpen = days.hold(day).isPresent();
        installations.freeExpired(now);
        Optional<Saved> has = installations.active(requestId, now);
        // The day we keep stays theirs for the whole 24 hours, also when a new customer could no longer pick it.
        if (has.isPresent() && has.get().day().equals(day)) {
            return has.get();
        }
        if (!isOpen || day.isBefore(firstDay())) {
            throw new Refused("We can't come on that day. Please pick one of the days on the list.");
        }
        installations.free(requestId, now);
        long id = installations.take(requestId, day, now, now.plus(KEPT_FOR))
                .orElseThrow(() -> new Refused(TAKEN));
        return installations.byId(id).orElseThrow();
    }

    /** The next days with room, from one day on. Used when a day moves. */
    public List<LocalDate> daysFrom(LocalDate from) {
        return installations.withRoom(from, clock.now(), DAYS_TO_PICK_FROM);
    }

    /**
     * Moves a request to a new day: the old day is given back, and the new one is theirs at once,
     * because they paid already. The new day is checked and taken in one step, like the first one.
     */
    @Transactional
    public Saved move(long requestId, LocalDate day, LocalDate earliest) {
        OffsetDateTime now = clock.now();
        if (day.isBefore(earliest) || days.hold(day).isEmpty()) {
            throw new Refused("We can't come on that day. Please pick one of the days on the list.");
        }
        installations.freeExpired(now);
        installations.free(requestId, now);
        long id = installations.take(requestId, day, now, null).orElseThrow(() -> new Refused(TAKEN));
        return installations.byId(id).orElseThrow();
    }

    /** The customer may pick a new day for free: we are the reason the day can't stay. */
    public void mayMove(Saved installation, String why, boolean moneyBack) {
        installations.mayMove(installation.id(), why, moneyBack);
    }

    /** The booked installations of a stretch of days, the nearest first. */
    public List<Saved> between(LocalDate from, LocalDate to) {
        return installations.between(from, to);
    }

    /** The newest day of a request, also after it was given back. */
    public LocalDate newestDay(long requestId) {
        return installations.newest(requestId).map(Saved::day).orElse(null);
    }

    /** "Once she pays, the day is hers, and nobody else can pick it." */
    public void confirm(Saved installation) {
        installations.confirm(installation.id());
    }

    /** Gives a request's day back, so someone else can pick it. */
    public void free(long requestId) {
        installations.free(requestId, clock.now());
    }

    /** Gives back the days we kept for longer than 24 hours. Safe to run twice. */
    @Transactional
    public void freeWhatWeKeptTooLong() {
        installations.freeExpired(clock.now());
    }

    /** The newest day of a request, for the customer's record. */
    public Optional<Installation.OnRecord> onRecord(long requestId) {
        OffsetDateTime now = clock.now();
        return installations.newest(requestId).map(day -> {
            boolean gone = day.freedAt() != null || (day.heldUntil() != null && !day.heldUntil().isAfter(now));
            String state = gone ? Installation.GIVEN_BACK : day.heldUntil() != null ? Installation.KEPT : Installation.BOOKED;
            return new Installation.OnRecord(day.day(), state, day.mayMove(), day.takenAt(), day.heldUntil(),
                    day.freedAt(), day.moveWhy());
        });
    }
}
