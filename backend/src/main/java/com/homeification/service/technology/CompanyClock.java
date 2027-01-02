package com.homeification.service.technology;

import com.homeification.repository.technology.ClockRepository;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Service;

/**
 * The company's idea of "now". Every rule asks this clock, never the computer.
 * The company's time is the computer's time plus a number of seconds kept in the database,
 * so a class can move to the next working day, and the demo can replay the journey's dates.
 */
@Service
public class CompanyClock {

    /** Homeification is in central Pennsylvania. Days and working days are counted there. */
    public static final ZoneId ZONE = ZoneId.of("America/New_York");

    private final ClockRepository repository;

    public CompanyClock(ClockRepository repository) {
        this.repository = repository;
    }

    /** The one place that reads the computer's time. The database keeps millionths of a second, so we do too. */
    private static Instant computerTime() {
        return Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    /**
     * Only while the demo replays the journey: the moment this piece of work happens at.
     * A replayed step then has exactly the journey's time, however long the computer takes over it.
     */
    private final ThreadLocal<Instant> replayed = new ThreadLocal<>();

    public OffsetDateTime now() {
        Instant moment = replayed.get();
        if (moment != null) {
            return moment.atOffset(ZoneOffset.UTC);
        }
        return computerTime().plusSeconds(repository.aheadSeconds()).atOffset(ZoneOffset.UTC);
    }

    /** Does one piece of work at exactly this moment. Used only to replay the journey for a demo state. */
    public void at(ZonedDateTime moment, Runnable work) {
        replayed.set(moment.toInstant());
        try {
            work.run();
        } finally {
            replayed.remove();
        }
    }

    /** Now, as a clock on the office wall shows it. */
    public ZonedDateTime here() {
        return now().atZoneSameInstant(ZONE);
    }

    public LocalDate today() {
        return here().toLocalDate();
    }

    /** Goes to the same time of day on the next working day. */
    public void moveToNextWorkingDay() {
        ZonedDateTime here = here();
        setTo(ZonedDateTime.of(WorkingDays.next(here.toLocalDate()), here.toLocalTime(), ZONE));
    }

    /** Goes to a day, and keeps the computer's time of day. */
    public void startAt(LocalDate day) {
        setTo(ZonedDateTime.of(day, computerTime().atZone(ZONE).toLocalTime(), ZONE));
    }

    /**
     * Goes to one moment, such as Tuesday, January 12, 7:42 pm. From there, time runs on as usual.
     * The difference is kept in whole seconds, rounded up, so the clock is never earlier than the moment asked for.
     */
    public void setTo(ZonedDateTime moment) {
        long millis = Duration.between(computerTime(), moment.toInstant()).toMillis();
        repository.aheadSeconds(Math.floorDiv(millis + 999, 1000));
    }
}
