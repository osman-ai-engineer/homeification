package com.homeification.service.people;

import com.homeification.config.ApiErrors.NotFound;
import com.homeification.config.ApiErrors.Refused;
import com.homeification.model.people.DayAway;
import com.homeification.model.security.SignedInUser;
import com.homeification.repository.people.DaysAwayRepository;
import com.homeification.service.operations.TeamService;
import com.homeification.service.shared.Words;
import com.homeification.service.technology.CompanyClock;
import com.homeification.service.technology.HistoryService;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * People's days away. Employee services enters them for anyone. The installation manager enters a
 * day for someone of the installation crews, who calls in sick. Someone who is away is never chosen
 * for an installation that day, and leaves the ones they were on.
 */
@Service
public class DaysAwayService {

    public static final String SEE = "people.days-away.see";
    public static final String ENTER = "people.days-away.enter";

    private static final int FURTHEST_DAYS = 365;

    private final DaysAwayRepository daysAway;
    private final TeamService team;
    private final HistoryService history;
    private final CompanyClock clock;

    public DaysAwayService(DaysAwayRepository daysAway, TeamService team, HistoryService history, CompanyClock clock) {
        this.daysAway = daysAway;
        this.team = team;
        this.history = history;
        this.clock = clock;
    }

    public DayAway.Page page(SignedInUser reader) {
        LocalDate today = clock.today();
        return new DayAway.Page(daysAway.from(today), daysAway.people(crewsOnly(reader), today), reader.may(ENTER));
    }

    /** Only People's own roles enter a day for everyone. The installation manager enters one for the crews. */
    private static boolean crewsOnly(SignedInUser person) {
        return person.roles().stream().noneMatch(role -> "people".equals(role.departmentKey()));
    }

    @Transactional
    public void enter(SignedInUser by, Long personId, String typedDay, String typedReason) {
        LocalDate today = clock.today();
        DayAway.Person person = daysAway.people(crewsOnly(by), today).stream()
                .filter(each -> personId != null && each.id() == personId).findFirst()
                .orElseThrow(() -> new Refused("Choose a person from the list."));
        LocalDate day;
        try {
            day = LocalDate.parse(typedDay == null ? "" : typedDay.strip());
        } catch (DateTimeParseException e) {
            throw new Refused("Choose the day.");
        }
        if (day.isBefore(today) || day.isAfter(today.plusDays(FURTHEST_DAYS))) {
            throw new Refused("Choose a day from today, and within a year.");
        }
        String reason = Words.tidy(typedReason);
        if (reason == null) {
            throw new Refused("Write a reason, such as \"Sick\".");
        }
        if (reason.length() > 100) {
            throw new Refused("Please keep the reason under 100 letters.");
        }
        if (!daysAway.add(person.id(), day, reason, by.personId(), clock.now())) {
            throw new Refused(person.name() + " is away on " + Words.day(day) + " already.");
        }
        team.isAway(by, person.id(), day, reason);
        history.record(by, "Entered a day away: " + person.name() + ", " + day, null);
    }

    /** Takes a day away back, when it was entered by mistake. */
    @Transactional
    public void remove(SignedInUser by, long id) {
        DayAway away = daysAway.byId(id).orElseThrow(() -> new NotFound("There is no day away with this number."));
        if (crewsOnly(by) && daysAway.people(true, clock.today()).stream()
                .noneMatch(person -> person.id() == away.personId())) {
            throw new Refused("Only People takes back this day away.");
        }
        daysAway.remove(id);
        history.record(by, "Took back a day away: " + away.name() + ", " + away.day(), null);
    }
}
