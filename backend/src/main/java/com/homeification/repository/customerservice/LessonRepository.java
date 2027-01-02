package com.homeification.repository.customerservice;

import com.homeification.model.customerservice.Ticket;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Reads and writes what tickets taught us, and which departments took a lesson up. */
@Repository
public class LessonRepository {

    /** A lesson as it was saved, before its reader is known. */
    public record Saved(long id, long ticketId, String about, String whatHappened, String whatWeDo, String toldBy,
            OffsetDateTime toldAt) {
    }

    private static final String LESSON = """
            select l.id, l.ticket_id, l.what_happened, l.what_we_do, l.told_at,
                   p.first_name || ' ' || p.last_name as told_by,
                   (select m.text from messages m where m.ticket_id = l.ticket_id order by m.id limit 1) as about
            from lessons l join people p on p.id = l.told_by
            """;

    private final JdbcClient jdbc;

    public LessonRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private static Saved saved(java.sql.ResultSet rs, int n) throws java.sql.SQLException {
        return new Saved(rs.getLong("id"), rs.getLong("ticket_id"), rs.getString("about"),
                rs.getString("what_happened"), rs.getString("what_we_do"), rs.getString("told_by"),
                rs.getObject("told_at", OffsetDateTime.class));
    }

    /** Saves a ticket's lesson. The answer is false when the ticket has one already. */
    public boolean add(long ticketId, String whatHappened, String whatWeDo, long toldBy, OffsetDateTime at) {
        return jdbc.sql("""
                insert into lessons (ticket_id, what_happened, what_we_do, told_by, told_at)
                values (:ticket, :happened, :do, :by, :at)
                on conflict (ticket_id) do nothing
                """)
                .param("ticket", ticketId).param("happened", whatHappened).param("do", whatWeDo).param("by", toldBy)
                .param("at", at).update() == 1;
    }

    /** The lessons, newest first. */
    public List<Saved> all() {
        return jdbc.sql(LESSON + "order by l.told_at desc, l.id desc limit 300").query(LessonRepository::saved).list();
    }

    public Optional<Saved> ofTicket(long ticketId) {
        return jdbc.sql(LESSON + "where l.ticket_id = :ticket").param("ticket", ticketId)
                .query(LessonRepository::saved).optional();
    }

    public Optional<Saved> byId(long id) {
        return jdbc.sql(LESSON + "where l.id = :id").param("id", id).query(LessonRepository::saved).optional();
    }

    private static final String TAKEN_UP = """
            select t.lesson_id, d.name, p.first_name || ' ' || p.last_name as by, t.taken_at
            from lesson_taken_up t
            join departments d on d.id = t.department_id
            join people p on p.id = t.taken_by
            """;

    private static Ticket.TakenUp takenUp(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new Ticket.TakenUp(rs.getString("name"), rs.getString("by"), rs.getObject("taken_at", OffsetDateTime.class));
    }

    /** The departments that took a lesson up, in the order they said so. */
    public List<Ticket.TakenUp> takenUp(long lessonId) {
        return jdbc.sql(TAKEN_UP + "where t.lesson_id = :lesson order by t.id").param("lesson", lessonId)
                .query((rs, n) -> takenUp(rs)).list();
    }

    /** The same for every lesson, by the lesson's number. A lesson nobody took up is not in it. */
    public Map<Long, List<Ticket.TakenUp>> takenUpOfAll() {
        Map<Long, List<Ticket.TakenUp>> byLesson = new HashMap<>();
        jdbc.sql(TAKEN_UP + "order by t.id")
                .query(rs -> {
                    byLesson.computeIfAbsent(rs.getLong("lesson_id"), id -> new ArrayList<>()).add(takenUp(rs));
                });
        return byLesson;
    }

    /** A department takes a lesson up. The answer is false when it did already. */
    public boolean takeUp(long lessonId, String departmentKey, long by, OffsetDateTime at) {
        return jdbc.sql("""
                insert into lesson_taken_up (lesson_id, department_id, taken_by, taken_at)
                values (:lesson, (select id from departments where key = :department), :by, :at)
                on conflict (lesson_id, department_id) do nothing
                """)
                .param("lesson", lessonId).param("department", departmentKey).param("by", by).param("at", at)
                .update() == 1;
    }
}
