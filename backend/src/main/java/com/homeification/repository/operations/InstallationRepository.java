package com.homeification.repository.operations;

import com.homeification.model.operations.Installation.Saved;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Reads and writes Operations' installations: the day a customer picked. A day that was given back
 * keeps its row, with the moment it was given back.
 */
@Repository
public class InstallationRepository {

    private static final String INSTALLATION = """
            select i.id, i.request_id, i.day, i.slot, i.may_move, i.taken_at, i.held_until, i.freed_at, i.move_why,
                   i.money_back
            from installations i
            """;

    private final JdbcClient jdbc;

    public InstallationRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private static Saved saved(java.sql.ResultSet rs, int n) throws java.sql.SQLException {
        return new Saved(rs.getLong("id"), rs.getLong("request_id"), rs.getObject("day", LocalDate.class),
                rs.getInt("slot"), rs.getBoolean("may_move"), rs.getObject("taken_at", OffsetDateTime.class),
                rs.getObject("held_until", OffsetDateTime.class), rs.getObject("freed_at", OffsetDateTime.class),
                rs.getString("move_why"), rs.getBoolean("money_back"));
    }

    /**
     * The customer may pick a new day for free, and the row says why. With `moneyBack`, they may also
     * cancel and get everything back.
     */
    public void mayMove(long installationId, String why, boolean moneyBack) {
        jdbc.sql("update installations set may_move = true, move_why = :why, money_back = :back where id = :id")
                .param("why", why).param("back", moneyBack).param("id", installationId).update();
    }

    /** The booked installations of a stretch of days, the nearest first. Days that were given back are left out. */
    public List<Saved> between(LocalDate from, LocalDate to) {
        return jdbc.sql(INSTALLATION + """
                where i.freed_at is null and i.held_until is null and i.day between :from and :to
                order by i.day, i.slot
                """)
                .param("from", from).param("to", to).query(InstallationRepository::saved).list();
    }

    /**
     * The nearest booked installation day after this day, of a request that is still running: not
     * finished and not closed. A day that is only kept after a failed payment, or was given back,
     * doesn't count.
     */
    public Optional<LocalDate> nextBookedAfter(LocalDate today, List<String> over) {
        return Optional.ofNullable(jdbc.sql("""
                select min(i.day)
                from installations i
                join statuses s on s.id = (select max(x.id) from statuses x where x.request_id = i.request_id)
                where i.freed_at is null and i.held_until is null and i.day > :today
                  and s.status not in (:over)
                """)
                .param("today", today).param("over", over)
                .query((rs, n) -> rs.getObject(1, LocalDate.class)).list().get(0));
    }

    /**
     * Takes the first free place on a day, and keeps it until `heldUntil`. Nothing comes back when the
     * day is full. The caller holds the day first (OpenDayRepository.hold), and the database itself
     * refuses two installations in the same place.
     */
    public Optional<Long> take(long requestId, LocalDate day, OffsetDateTime at, OffsetDateTime heldUntil) {
        return jdbc.sql("""
                insert into installations (request_id, day, slot, taken_at, held_until)
                select :request, d.day, n, :at, :until
                from open_days d, generate_series(1, d.installations) n
                where d.day = :day
                  and not exists (select 1 from installations i where i.day = d.day and i.slot = n and i.freed_at is null)
                order by n limit 1
                returning id
                """)
                .param("request", requestId).param("at", at).param("until", heldUntil).param("day", day)
                .query(Long.class).optional();
    }

    /** The first payment worked: the day is the customer's, and no longer only kept. */
    public void confirm(long installationId) {
        jdbc.sql("update installations set held_until = null where id = :id").param("id", installationId).update();
    }

    /** Gives back the day of a request, if it has one. */
    public void free(long requestId, OffsetDateTime at) {
        jdbc.sql("update installations set freed_at = :at where request_id = :request and freed_at is null")
                .param("at", at).param("request", requestId).update();
    }

    /** Gives back every day that was kept after a failed payment for longer than the 24 hours. */
    public int freeExpired(OffsetDateTime now) {
        return jdbc.sql("""
                update installations set freed_at = :now
                where freed_at is null and held_until is not null and held_until <= :now
                """)
                .param("now", now).update();
    }

    /** The day a request has now: one that is booked, or one we still keep for it. */
    public Optional<Saved> active(long requestId, OffsetDateTime now) {
        return jdbc.sql(INSTALLATION + """
                where i.request_id = :request and i.freed_at is null and (i.held_until is null or i.held_until > :now)
                """)
                .param("request", requestId).param("now", now).query(InstallationRepository::saved).optional();
    }

    /** The newest day of a request, also one that was given back. */
    public Optional<Saved> newest(long requestId) {
        return jdbc.sql(INSTALLATION + "where i.request_id = :request order by i.id desc limit 1")
                .param("request", requestId).query(InstallationRepository::saved).optional();
    }

    public Optional<Saved> byId(long id) {
        return jdbc.sql(INSTALLATION + "where i.id = :id").param("id", id).query(InstallationRepository::saved)
                .optional();
    }

    /**
     * The open days from one day on that still have room for an installation, the nearest first.
     * A day that is kept for someone counts as taken until its 24 hours are over.
     */
    public List<LocalDate> withRoom(LocalDate from, OffsetDateTime now, int limit) {
        return jdbc.sql("""
                select d.day from open_days d
                where d.day >= :from
                  and d.installations > (select count(*) from installations i
                                         where i.day = d.day and i.freed_at is null
                                           and (i.held_until is null or i.held_until > :now))
                order by d.day limit :limit
                """)
                .param("from", from).param("now", now).param("limit", limit)
                .query((rs, n) -> rs.getObject("day", LocalDate.class)).list();
    }

    /** The highest place taken on a day. The room for installations can't go below it. */
    public int highestSlot(LocalDate day) {
        return jdbc.sql("select coalesce(max(slot), 0) from installations where day = :day and freed_at is null")
                .param("day", day).query(Integer.class).single();
    }
}
