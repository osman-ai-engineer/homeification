package com.homeification.service.customerservice;

import com.homeification.config.ApiErrors.NotFound;
import com.homeification.config.ApiErrors.Refused;
import com.homeification.model.customerservice.Ticket;
import com.homeification.model.security.SignedInUser;
import com.homeification.repository.customerservice.LessonRepository;
import com.homeification.service.technology.CompanyClock;
import com.homeification.service.technology.HistoryService;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * "One ticket helps the next customer." What Customer Service told Operations and Product and
 * Services, on both their portals as "What we learned". Each of the two departments can say it took
 * a lesson up, once.
 */
@Service
public class LessonService {

    public static final String READ = "lessons.read";
    public static final String TAKE_UP = "lessons.take-up";

    /** The departments a lesson is told to. */
    private static final List<String> TOLD_TO = List.of("operations", "product");

    private final LessonRepository lessons;
    private final HistoryService history;
    private final CompanyClock clock;

    public LessonService(LessonRepository lessons, HistoryService history, CompanyClock clock) {
        this.lessons = lessons;
        this.history = history;
        this.clock = clock;
    }

    /** The department this reader takes a lesson up for: Operations or Product and Services, if they work there. */
    private static Optional<String> departmentOf(SignedInUser reader) {
        return reader.roles().stream().map(role -> role.departmentKey()).filter(TOLD_TO::contains).findFirst();
    }

    /**
     * The lessons, newest first. Only Customer Service reads which ticket a lesson came from: the
     * other departments read what happened and what we do, not the customer's own words.
     */
    @Transactional(readOnly = true)
    public List<Ticket.Lesson> all(SignedInUser reader) {
        Optional<String> department = departmentOf(reader);
        boolean seesTickets = reader.may(TicketService.SEE);
        Map<Long, List<Ticket.TakenUp>> takenUpOfAll = lessons.takenUpOfAll();
        return lessons.all().stream().map(saved -> {
            List<Ticket.TakenUp> takenUp = takenUpOfAll.getOrDefault(saved.id(), List.of());
            boolean may = reader.may(TAKE_UP) && department.isPresent() && takenUp.stream()
                    .noneMatch(taken -> taken.department().equals(nameOf(reader, department.get())));
            return new Ticket.Lesson(saved.id(), seesTickets ? saved.ticketId() : null, seesTickets ? saved.about() : null,
                    saved.whatHappened(), saved.whatWeDo(), saved.toldBy(), saved.toldAt(), takenUp, may);
        }).toList();
    }

    private static String nameOf(SignedInUser reader, String departmentKey) {
        return reader.roles().stream().filter(role -> departmentKey.equals(role.departmentKey()))
                .map(role -> role.department()).findFirst().orElse("");
    }

    /** "We took this up", for the reader's own department. */
    @Transactional
    public void takeUp(SignedInUser by, long lessonId) {
        lessons.byId(lessonId).orElseThrow(() -> new NotFound("There is no lesson with this number."));
        String department = departmentOf(by)
                .orElseThrow(() -> new Refused("Only Operations and Product and Services take a lesson up."));
        if (!lessons.takeUp(lessonId, department, by.personId(), clock.now())) {
            throw new Refused("Your department took this up already.");
        }
        history.record(by, "Said their department took up what a ticket taught us", "Lesson " + lessonId);
    }
}
