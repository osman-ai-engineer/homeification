package com.homeification.service.executive;

import com.homeification.config.ApiErrors.Refused;
import com.homeification.model.executive.Results;
import com.homeification.model.security.SignedInUser;
import com.homeification.repository.executive.ResultsRepository;
import com.homeification.repository.executive.ResultsRepository.SavedGoal;
import com.homeification.service.shared.StatusService;
import com.homeification.service.shared.Words;
import com.homeification.service.technology.CompanyClock;
import com.homeification.service.technology.HistoryService;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The results of each week, for the founder and the chief executive officer. "One happy customer
 * doesn't show that the company works. For that, we need the same numbers for every customer, week
 * after week." Everything is counted from the other departments' data: the results have no table.
 */
@Service
public class ResultsService {

    public static final String READ = "executive.results.read";
    public static final String SET_GOALS = "executive.goals.set";

    /** The page shows the same numbers for the last eight weeks. */
    public static final int WEEKS = 8;

    /** What a goal can count, in the order of the funnel, and how a page says it. */
    private static final Map<String, String> MEASURES = new LinkedHashMap<>();

    static {
        MEASURES.put("asked", "People who ask for help each week");
        MEASURES.put("got-a-price", "Customers who get a price each week");
        MEASURES.put("signed", "Customers who sign each week");
        MEASURES.put("finished", "Homes made smart each week");
    }

    private final ResultsRepository results;
    private final WaitService waits;
    private final HistoryService history;
    private final CompanyClock clock;

    public ResultsService(ResultsRepository results, WaitService waits, HistoryService history, CompanyClock clock) {
        this.results = results;
        this.waits = waits;
        this.history = history;
        this.clock = clock;
    }

    /** The results of the week that holds `typedWeek`, or of the company's current week when it is empty. */
    @Transactional(readOnly = true)
    public Results.Page page(String typedWeek, SignedInUser reader) {
        LocalDate thisWeek = mondayOf(clock.today());
        LocalDate monday = thisWeek;
        String typed = Words.tidy(typedWeek);
        if (typed != null) {
            try {
                monday = mondayOf(LocalDate.parse(typed));
            } catch (DateTimeParseException e) {
                throw new Refused("Choose the week as a date, such as 2027-01-25.");
            }
            if (monday.isAfter(thisWeek)) {
                throw new Refused("That week hasn't come yet.");
            }
            if (monday.isBefore(thisWeek.minusYears(10))) {
                throw new Refused("Choose a week of the last ten years.");
            }
        }
        LocalDate first = monday.minusWeeks(WEEKS - 1L);
        OffsetDateTime from = start(first);
        OffsetDateTime to = start(monday.plusWeeks(1));
        String zone = CompanyClock.ZONE.getId();
        Map<LocalDate, Integer> asked = results.asked(from, to, zone);
        Map<LocalDate, Integer> price = results.reached(StatusService.QUOTE_SENT, from, to, zone);
        Map<LocalDate, Integer> signed = results.reached(StatusService.SIGNED_AND_PAID, from, to, zone);
        Map<LocalDate, Integer> finished = results.reached(StatusService.FINISHED, from, to, zone);
        Map<LocalDate, Integer> closed = results.reached(StatusService.CLOSED, from, to, zone);
        List<Results.Week> weeks = new ArrayList<>();
        for (LocalDate week = monday; !week.isBefore(first); week = week.minusWeeks(1)) {
            weeks.add(new Results.Week(week, week.plusDays(6), asked.getOrDefault(week, 0), price.getOrDefault(week, 0),
                    signed.getOrDefault(week, 0), finished.getOrDefault(week, 0), closed.getOrDefault(week, 0)));
        }
        Results.Week week = weeks.get(0);
        Results.Week before = weeks.get(1);
        OffsetDateTime weekStarts = start(monday);
        OffsetDateTime beforeStarts = start(monday.minusWeeks(1));

        List<Results.Goal> goals = results.goals().stream()
                .sorted(Comparator.comparingInt(goal -> List.copyOf(MEASURES.keySet()).indexOf(goal.measure())))
                .map(goal -> new Results.Goal(goal.id(), goal.measure(), goal.what(), goal.today(), goal.howMuch(),
                        goal.byWhen(), numberOf(goal, week), goal.setBy()))
                .toList();
        return new Results.Page(week, before, results.closedWhy(weekStarts, to), results.closedWhy(beforeStarts, weekStarts),
                results.money(weekStarts, to), results.money(beforeStarts, weekStarts),
                waits.ofAll(results.statusesOfFinished(from, to)).orElse(null), goals, weeks, thisWeek,
                reader.may(SET_GOALS) && reader.personId() != null);
    }

    private static int numberOf(SavedGoal goal, Results.Week week) {
        return switch (goal.measure()) {
            case "asked" -> week.asked();
            case "got-a-price" -> week.gotAPrice();
            case "signed" -> week.signed();
            default -> week.finished();
        };
    }

    /**
     * Sets a goal: what, how much each week, by when, and where we stand today. A new goal for the
     * same measure is a new row: the old one is kept.
     */
    @Transactional
    public void setGoal(SignedInUser by, Results.SetGoal typed) {
        if (by.personId() == null) {
            throw new Refused("Only the founder or the chief executive officer sets a goal.");
        }
        String measure = typed.measure() == null ? "" : typed.measure().strip();
        String what = MEASURES.get(measure);
        if (what == null) {
            throw new Refused("Choose what the goal counts.");
        }
        if (typed.howMuch() == null || typed.howMuch() < 1 || typed.howMuch() > 100_000) {
            throw new Refused("Write how many each week, as a whole number from 1 to 100,000.");
        }
        if (typed.today() == null || typed.today() < 0 || typed.today() > 100_000) {
            throw new Refused("Write where we stand today, as a whole number.");
        }
        LocalDate byWhen;
        try {
            byWhen = LocalDate.parse(typed.byWhen() == null ? "" : typed.byWhen().strip());
        } catch (DateTimeParseException e) {
            throw new Refused("Choose the day the goal should be reached by.");
        }
        LocalDate today = clock.today();
        if (!byWhen.isAfter(today) || byWhen.isAfter(today.plusYears(10))) {
            throw new Refused("Choose a day after today, and within ten years.");
        }
        // A double click sets one goal: the same goal again is refused.
        boolean same = results.goals().stream().anyMatch(goal -> goal.measure().equals(measure)
                && goal.howMuch() == typed.howMuch() && goal.today() == typed.today() && goal.byWhen().equals(byWhen));
        if (same) {
            throw new Refused("This is the goal already.");
        }
        results.setGoal(measure, what, typed.today(), typed.howMuch(), byWhen, by.personId(), clock.now());
        history.record(by, "Set a goal: " + what + ", " + typed.howMuch() + " by " + Words.date(byWhen), null);
    }

    private static LocalDate mondayOf(LocalDate day) {
        return day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    /** The first moment of a day on the office clock. */
    private static OffsetDateTime start(LocalDate day) {
        return day.atStartOfDay(CompanyClock.ZONE).toOffsetDateTime();
    }
}
