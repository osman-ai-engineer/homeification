package com.homeification.service.operations;

import com.homeification.config.ApiErrors.NotFound;
import com.homeification.config.ApiErrors.Refused;
import com.homeification.model.operations.OpenDay;
import com.homeification.model.security.SignedInUser;
import com.homeification.repository.operations.InstallationRepository;
import com.homeification.repository.operations.OpenDayRepository;
import com.homeification.service.technology.CompanyClock;
import com.homeification.service.technology.HistoryService;
import com.homeification.service.technology.WorkingDays;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Operations' open days: the working days we have room on. Every working day in the next 60 days
 * is open with the usual room, and the installation manager changes a day when a crew is away.
 */
@Service
public class OpenDayService {

    public static final int DAYS_AHEAD = 60;
    public static final int USUAL_INSTALLATIONS = 4;
    /** The usual room for visits in each half of a day. */
    public static final int USUAL_VISITS = 2;

    private static final int MOST_INSTALLATIONS = 20;
    private static final int MOST_VISITS = 20;

    private final OpenDayRepository days;
    private final InstallationRepository installed;
    private final HistoryService history;
    private final CompanyClock clock;

    public OpenDayService(OpenDayRepository days, InstallationRepository installed, HistoryService history,
            CompanyClock clock) {
        this.days = days;
        this.installed = installed;
        this.history = history;
        this.clock = clock;
    }

    /** Opens the working days ahead that aren't open yet. A day someone already changed stays as it is. */
    @Transactional
    public void keepOpen() {
        LocalDate today = clock.today();
        for (int n = 1; n <= DAYS_AHEAD; n++) {
            LocalDate day = today.plusDays(n);
            if (WorkingDays.isWorkingDay(day)) {
                days.open(day, USUAL_INSTALLATIONS, USUAL_VISITS);
            }
        }
    }

    /** The open days still to come, the nearest first. */
    public List<OpenDay> ahead() {
        return days.after(clock.today(), DAYS_AHEAD);
    }

    /** Changes the room on one day. It can't go below the visits booked and the installations picked then. */
    @Transactional
    public void change(SignedInUser by, String typedDay, Integer installations, Integer visits) {
        LocalDate day;
        try {
            day = LocalDate.parse(typedDay == null ? "" : typedDay.strip());
        } catch (DateTimeParseException e) {
            throw new NotFound("There is no such day.");
        }
        if (!day.isAfter(clock.today())) {
            throw new Refused("Only a day that is still to come can be changed.");
        }
        OpenDay open = days.hold(day).orElseThrow(() -> new NotFound("This day isn't one of our open days."));
        if (installations == null || installations < 0 || installations > MOST_INSTALLATIONS) {
            throw new Refused("How many installations do we have room for? Type a number from 0 to " + MOST_INSTALLATIONS + ".");
        }
        if (visits == null || visits < 0 || visits > MOST_VISITS) {
            throw new Refused("How many visits do we have room for in each half of the day? Type a number from 0 to "
                    + MOST_VISITS + ".");
        }
        int taken = days.highestSlot(day);
        if (visits < taken) {
            throw new Refused("Visits are booked on this day already. The room for visits can't go below " + taken + ".");
        }
        int installationsTaken = installed.highestSlot(day);
        if (installations < installationsTaken) {
            throw new Refused("Customers picked this day for their installation already. The room for installations "
                    + "can't go below " + installationsTaken + ".");
        }
        if (open.installations() == installations && open.visits() == visits) {
            return;
        }
        days.change(day, installations, visits);
        history.record(by, "Changed the room on an open day: " + installations + " installations, " + visits
                + " visits in each half of the day", day.toString());
    }
}
