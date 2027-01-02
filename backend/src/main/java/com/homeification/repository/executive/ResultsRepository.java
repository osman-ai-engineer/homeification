package com.homeification.repository.executive;

import com.homeification.model.executive.Results;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Counts the results from the other departments' tables. It only reads, and it never reads a name.
 * A week starts on Monday on the office clock (`zone`).
 */
@Repository
public class ResultsRepository {

    private final JdbcClient jdbc;

    public ResultsRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** How many people asked for help, for each week that has any, by the week's Monday. */
    public Map<LocalDate, Integer> asked(OffsetDateTime from, OffsetDateTime to, String zone) {
        Map<LocalDate, Integer> weeks = new HashMap<>();
        jdbc.sql("""
                select date_trunc('week', asked_at at time zone :zone)::date as week, count(*) as how_many
                from requests where asked_at >= :from and asked_at < :to
                group by 1
                """)
                .param("zone", zone).param("from", from).param("to", to)
                .query(rs -> {
                    weeks.put(rs.getObject("week", LocalDate.class), rs.getInt("how_many"));
                });
        return weeks;
    }

    /** How many requests reached a status, for each week that has any. A request counts once in a week. */
    public Map<LocalDate, Integer> reached(String status, OffsetDateTime from, OffsetDateTime to, String zone) {
        Map<LocalDate, Integer> weeks = new HashMap<>();
        jdbc.sql("""
                select date_trunc('week', since at time zone :zone)::date as week, count(distinct request_id) as how_many
                from statuses where status = :status and since >= :from and since < :to
                group by 1
                """)
                .param("zone", zone).param("status", status).param("from", from).param("to", to)
                .query(rs -> {
                    weeks.put(rs.getObject("week", LocalDate.class), rs.getInt("how_many"));
                });
        return weeks;
    }

    /** Why requests were closed between two moments: the saved reasons, the most frequent first. */
    public List<Results.Reason> closedWhy(OffsetDateTime from, OffsetDateTime to) {
        return jdbc.sql("""
                select reason, count(distinct request_id) as how_many
                from statuses where status = 'Closed' and since >= :from and since < :to
                group by reason order by how_many desc, reason
                """)
                .param("from", from).param("to", to)
                .query((rs, n) -> new Results.Reason(rs.getString("reason"), rs.getInt("how_many")))
                .list();
    }

    /** Sales signed, payments received, refunds paid and supplier bills paid between two moments. */
    public Results.Money money(OffsetDateTime from, OffsetDateTime to) {
        return jdbc.sql("""
                select (select coalesce(sum(q.total_cents), 0) from agreements a join quotes q on q.id = a.quote_id
                        where a.signed_at >= :from and a.signed_at < :to) as signed,
                       (select coalesce(sum(amount_cents), 0) from payments
                        where worked and paid_at >= :from and paid_at < :to) as paid,
                       (select coalesce(sum(amount_cents), 0) from refunds_paid
                        where paid_at >= :from and paid_at < :to) as refunds,
                       (select coalesce(sum(amount_cents), 0) from supplier_bills
                        where paid_at >= :from and paid_at < :to) as bills
                """)
                .param("from", from).param("to", to)
                .query((rs, n) -> new Results.Money(rs.getLong("signed"), rs.getLong("paid"), rs.getLong("refunds"),
                        rs.getLong("bills")))
                .single();
    }

    /** One status of a request, as the count of the waits needs it. */
    public record Moment(long requestId, String status, OffsetDateTime since, String waitingFor) {
    }

    /** Every status of the requests that were finished between two moments, request by request, oldest first. */
    public List<Moment> statusesOfFinished(OffsetDateTime from, OffsetDateTime to) {
        return jdbc.sql("""
                select s.request_id, s.status, s.since, s.waiting_for
                from statuses s
                where s.request_id in (select f.request_id from statuses f
                                       where f.status = 'Finished' and f.since >= :from and f.since < :to)
                order by s.request_id, s.id
                """)
                .param("from", from).param("to", to)
                .query((rs, n) -> new Moment(rs.getLong("request_id"), rs.getString("status"),
                        rs.getObject("since", OffsetDateTime.class), rs.getString("waiting_for")))
                .list();
    }

    public List<Moment> statusesOf(long requestId) {
        return jdbc.sql("select request_id, status, since, waiting_for from statuses where request_id = :id order by id")
                .param("id", requestId)
                .query((rs, n) -> new Moment(rs.getLong("request_id"), rs.getString("status"),
                        rs.getObject("since", OffsetDateTime.class), rs.getString("waiting_for")))
                .list();
    }

    /** A goal as the database keeps it. */
    public record SavedGoal(int id, String measure, String what, int today, int howMuch, LocalDate byWhen, String setBy) {
    }

    /** The goal that counts for each measure: the newest one. */
    public List<SavedGoal> goals() {
        List<SavedGoal> goals = new ArrayList<>();
        jdbc.sql("""
                select distinct on (g.measure) g.id, g.measure, g.what, g.today, g.how_much, g.by_when,
                       p.first_name || ' ' || p.last_name as set_by
                from goals g left join people p on p.id = g.set_by
                order by g.measure, g.id desc
                """)
                .query(rs -> {
                    goals.add(new SavedGoal(rs.getInt("id"), rs.getString("measure"), rs.getString("what"),
                            rs.getInt("today"), rs.getInt("how_much"), rs.getObject("by_when", LocalDate.class),
                            rs.getString("set_by")));
                });
        return goals;
    }

    public void setGoal(String measure, String what, int today, int howMuch, LocalDate byWhen, long by, OffsetDateTime at) {
        jdbc.sql("""
                insert into goals (measure, what, today, how_much, by_when, set_by, set_at)
                values (:measure, :what, :today, :much, :by_when, :by, :at)
                """)
                .param("measure", measure).param("what", what).param("today", today).param("much", howMuch)
                .param("by_when", byWhen).param("by", by).param("at", at).update();
    }
}
