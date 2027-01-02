package com.homeification.service.executive;

import com.homeification.model.executive.Results;
import com.homeification.repository.executive.ResultsRepository;
import com.homeification.repository.executive.ResultsRepository.Moment;
import com.homeification.service.shared.StatusService;
import com.homeification.service.technology.CompanyClock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * "We kept every status with its time, so now we can add them up." From a customer's first request
 * to their last test, how long did we wait, and for whom: Homeification, the customer, the day the
 * customer picked, or the supplier. If we saved only "16 days", we wouldn't know where to start.
 */
@Service
public class WaitService {

    public static final String US = "Homeification";

    private static final long DAY = 86_400;
    private static final long HOUR = 3_600;

    private final ResultsRepository results;

    public WaitService(ResultsRepository results) {
        this.results = results;
    }

    /**
     * Whose time a status was. The supplier's and the picked day's are named by the status itself.
     * The customer's is every status that waits for the customer, and the call at a time the customer
     * chose. Everything else was ours.
     */
    static String whose(String status, String waitingFor) {
        if (StatusService.SUPPLIER.equals(waitingFor) || StatusService.PICKED_DAY.equals(waitingFor)) {
            return waitingFor;
        }
        if (StatusService.CUSTOMER.equals(waitingFor) || StatusService.CALL_AGREED.equals(status)) {
            return StatusService.CUSTOMER;
        }
        return US;
    }

    /** One finished request's waits, or nothing while it isn't finished. */
    public Optional<Results.Waits> of(long requestId) {
        return together(List.of(results.statusesOf(requestId)));
    }

    /** The average waits of several finished requests: `statuses` holds them request by request. */
    public Optional<Results.Waits> ofAll(List<Moment> statuses) {
        Map<Long, List<Moment>> byRequest = new LinkedHashMap<>();
        for (Moment moment : statuses) {
            byRequest.computeIfAbsent(moment.requestId(), id -> new ArrayList<>()).add(moment);
        }
        return together(List.copyOf(byRequest.values()));
    }

    private static Optional<Results.Waits> together(List<List<Moment>> requests) {
        Map<String, Long> totals = new LinkedHashMap<>();
        for (String who : List.of(US, StatusService.PICKED_DAY, StatusService.SUPPLIER, StatusService.CUSTOMER)) {
            totals.put(who, 0L);
        }
        Results.Longest longest = null;
        int homes = 0;
        for (List<Moment> statuses : requests) {
            int end = -1;
            for (int i = 0; i < statuses.size() && end < 0; i++) {
                if (StatusService.FINISHED.equals(statuses.get(i).status())) {
                    end = i;
                }
            }
            if (end < 1) {
                continue;
            }
            homes++;
            // Each status lasted until the next one began. "Finished" ends the count: it is the last test.
            for (int i = 0; i < end; i++) {
                Moment status = statuses.get(i);
                Moment next = statuses.get(i + 1);
                long seconds = Math.max(0, Duration.between(status.since(), next.since()).getSeconds());
                String who = whose(status.status(), status.waitingFor());
                totals.merge(who, seconds, Long::sum);
                if (US.equals(who) && (longest == null || seconds > longest.seconds())) {
                    longest = new Results.Longest(status.status(), seconds, status.since(), next.since(),
                            overAWeekend(status, next));
                }
            }
        }
        if (homes == 0) {
            return Optional.empty();
        }
        List<Results.Wait> by = new ArrayList<>();
        long whole = 0;
        for (Map.Entry<String, Long> total : totals.entrySet()) {
            long average = total.getValue() / homes;
            whole += average;
            by.add(new Results.Wait(total.getKey(), average, part(average)));
        }
        by.sort(Comparator.comparingLong(Results.Wait::seconds).reversed());
        return Optional.of(new Results.Waits(homes, whole, whole(whole), by, longest));
    }

    /** Whether a Saturday or a Sunday lies between two statuses, on the office clock. */
    private static boolean overAWeekend(Moment status, Moment next) {
        LocalDate day = status.since().atZoneSameInstant(CompanyClock.ZONE).toLocalDate();
        LocalDate last = next.since().atZoneSameInstant(CompanyClock.ZONE).toLocalDate();
        for (LocalDate each = day; !each.isAfter(last); each = each.plusDays(1)) {
            if (each.getDayOfWeek() == DayOfWeek.SATURDAY || each.getDayOfWeek() == DayOfWeek.SUNDAY) {
                return true;
            }
        }
        return false;
    }

    /** The whole time in the journey's words: "16 days". Under a day, the hours. */
    static String whole(long seconds) {
        if (seconds >= DAY) {
            return days(seconds / DAY);
        }
        return underADay(seconds);
    }

    /**
     * One part in the journey's words: "Almost 6 days", "Just over 3 days", "About 2 and a half days".
     * Within an hour of whole days it is "4 days". Under a day, the hours.
     */
    static String part(long seconds) {
        if (seconds < DAY) {
            return underADay(seconds);
        }
        long whole = seconds / DAY;
        long rest = seconds % DAY;
        if (rest < HOUR) {
            return days(whole);
        }
        if (rest > DAY - HOUR) {
            return days(whole + 1);
        }
        if (rest * 10 < DAY * 4) {
            return "Just over " + days(whole);
        }
        if (rest * 10 > DAY * 6) {
            return "Almost " + days(whole + 1);
        }
        return "About " + whole + " and a half days";
    }

    private static String days(long days) {
        return days + (days == 1 ? " day" : " days");
    }

    private static String underADay(long seconds) {
        long hours = seconds / HOUR;
        long minutes = (seconds % HOUR) / 60;
        if (hours >= 1) {
            return hours + (hours == 1 ? " hour" : " hours");
        }
        if (minutes >= 1) {
            return minutes + (minutes == 1 ? " minute" : " minutes");
        }
        return "No time";
    }
}
