package com.homeification.service.shared;

import com.homeification.service.technology.CompanyClock;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** How the backend says a time in a sentence, as a clock on the office wall shows it. */
public final class Words {

    private static final DateTimeFormatter DAY_AND_TIME = DateTimeFormatter.ofPattern("EEE, MMM d, h:mm", Locale.US);

    private static final DateTimeFormatter WEEKDAY = DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.US);

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.US);

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("h:mm", Locale.US);

    private Words() {
    }

    /** "Thu, Jan 14, 12:30 pm" */
    public static String when(OffsetDateTime moment) {
        ZonedDateTime here = moment.atZoneSameInstant(CompanyClock.ZONE);
        return DAY_AND_TIME.format(here) + (here.getHour() < 12 ? " am" : " pm");
    }

    /** "Tuesday, January 26" */
    public static String day(java.time.LocalDate day) {
        return WEEKDAY.format(day);
    }

    /** "January 28, 2028": a day far enough away that its year matters. */
    public static String date(java.time.LocalDate day) {
        return DATE.format(day);
    }

    /** "5:30 pm" */
    public static String time(java.time.LocalTime time) {
        return TIME.format(time) + (time.getHour() < 12 ? " am" : " pm");
    }

    /** Typed text with the spaces at its ends taken off, or nothing if nothing was typed. */
    public static String tidy(String typed) {
        if (typed == null) {
            return null;
        }
        String text = typed.strip();
        return text.isEmpty() ? null : text;
    }
}
