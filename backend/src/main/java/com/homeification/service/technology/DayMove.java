package com.homeification.service.technology;

import com.homeification.config.ApiErrors.Refused;
import com.homeification.model.security.SignedInUser;
import java.time.LocalDate;
import org.springframework.stereotype.Service;

/**
 * "Move to the installation day", "to the end of the free help" and "to the end of the warranty":
 * the company goes there one working day at a time, exactly as if "Move to the next working day"
 * were pressed that often, so everything the company does by itself on the way still happens, such
 * as the email on the day before an installation.
 *
 * This class has no transaction of its own on purpose. Each working day is one piece of work, saved
 * before the next one starts (DemoStateService.oneWorkingDayTowards). If a day fails, the days before
 * it stay, and the company stands on the last working day it really reached.
 */
@Service
public class DayMove {

    private final DemoStateService demo;
    private final CompanyClock clock;
    private final HistoryService history;

    public DayMove(DemoStateService demo, CompanyClock clock, HistoryService history) {
        this.demo = demo;
        this.clock = clock;
        this.history = history;
    }

    /**
     * `day` is the day the page showed. It must still be the next one of its kind: after a first
     * click got there, a second click finds another day or none, and changes nothing.
     */
    public void run(SignedInUser by, DayToMoveTo kind, LocalDate day) {
        LocalDate next = demo.next(kind).orElseThrow(() -> new Refused(kind.none()));
        if (!next.equals(day)) {
            throw new Refused(kind.changed());
        }
        int moved = 0;
        try {
            while (demo.oneWorkingDayTowards(kind, day)) {
                moved++;
            }
        } catch (RuntimeException e) {
            if (moved > 0) {
                history.record(by, "Moved the company " + workingDays(moved) + " on, and stopped at an error",
                        clock.today().toString());
            }
            throw e;
        }
        if (moved == 0) {
            // Someone else's click moved the company in the same moment.
            throw new Refused(kind.changed());
        }
        LocalDate today = clock.today();
        history.record(by, today.equals(day)
                ? "Moved the company to " + kind.inWords() + ", " + workingDays(moved) + " on"
                : "Moved the company " + workingDays(moved) + " on, and stopped: " + kind.stopped(),
                today.toString());
    }

    private static String workingDays(int count) {
        return count == 1 ? "1 working day" : count + " working days";
    }
}
