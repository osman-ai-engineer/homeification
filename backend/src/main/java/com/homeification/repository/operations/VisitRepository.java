package com.homeification.repository.operations;

import com.homeification.model.operations.Visit;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Reads and writes Operations' visits: the paid home checks. */
@Repository
public class VisitRepository {

    /** A visit as the rules need it. */
    public record Saved(long id, long requestId, LocalDate day, String part, String state, Long whoGoesId,
            String whoGoes, OffsetDateTime bookedAt, OffsetDateTime doneAt) {
    }

    /** A visit with its customer, for Operations' page. */
    public record Listed(long id, long requestId, long customerId, String customer, String address, String zipCode,
            String phone, LocalDate day, String part, String state, Long whoGoesId, String whoGoes) {
    }

    /** Someone who may go to a visit. */
    public record Person(long id, String name) {
    }

    private static final String VISIT = """
            select v.id, v.request_id, v.day, v.part, v.state, v.who_goes, v.booked_at, v.done_at,
                   (select p.first_name || ' ' || p.last_name from people p where p.id = v.who_goes) as who_goes_name
            from visits v
            """;

    private final JdbcClient jdbc;

    public VisitRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private static Saved saved(java.sql.ResultSet rs, int n) throws java.sql.SQLException {
        return new Saved(rs.getLong("id"), rs.getLong("request_id"), rs.getObject("day", LocalDate.class),
                rs.getString("part"), rs.getString("state"), (Long) rs.getObject("who_goes"),
                rs.getString("who_goes_name"), rs.getObject("booked_at", OffsetDateTime.class),
                rs.getObject("done_at", OffsetDateTime.class));
    }

    /**
     * Takes the first free place in one half of a day, and books the visit there. Nothing comes back
     * when that half of the day is full. The caller holds the day first (OpenDayRepository.hold), and
     * the database itself refuses two visits in the same place.
     */
    public Optional<Long> book(long requestId, LocalDate day, String part, long paymentId, OffsetDateTime at) {
        return jdbc.sql("""
                insert into visits (request_id, day, part, slot, state, payment_id, booked_at)
                select :request, d.day, :part, n, 'Booked', :payment, :at
                from open_days d, generate_series(1, d.visits) n
                where d.day = :day
                  and not exists (select 1 from visits v where v.day = d.day and v.part = :part and v.slot = n)
                order by n limit 1
                returning id
                """)
                .param("request", requestId).param("part", part).param("payment", paymentId).param("at", at)
                .param("day", day).query(Long.class).optional();
    }

    /** How many places are still free in one half of a day. */
    public int free(LocalDate day, String part) {
        return jdbc.sql("""
                select count(*) from open_days d, generate_series(1, d.visits) n
                where d.day = :day
                  and not exists (select 1 from visits v where v.day = d.day and v.part = :part and v.slot = n)
                """)
                .param("day", day).param("part", part).query(Integer.class).single();
    }

    public Optional<Saved> byId(long visitId) {
        return jdbc.sql(VISIT + "where v.id = :id").param("id", visitId).query(VisitRepository::saved).optional();
    }

    /** Holds a visit until this piece of work is saved. */
    public boolean hold(long visitId) {
        return jdbc.sql("select id from visits where id = :id for update").param("id", visitId).query(Long.class)
                .optional().isPresent();
    }

    /** The newest visit of a request: the one that is booked, or the one we made. */
    public Optional<Saved> ofRequest(long requestId) {
        return jdbc.sql(VISIT + "where v.request_id = :request order by v.id desc limit 1").param("request", requestId)
                .query(VisitRepository::saved).optional();
    }

    public Optional<Saved> booked(long requestId) {
        return jdbc.sql(VISIT + "where v.request_id = :request and v.state = 'Booked'").param("request", requestId)
                .query(VisitRepository::saved).optional();
    }

    /** True when we made a visit for this request: its $199 is taken off what the customer pays when they sign. */
    public boolean made(long requestId) {
        return jdbc.sql("select count(*) from visits where request_id = :request and state = 'Done'")
                .param("request", requestId).query(Integer.class).single() > 0;
    }

    /** The payment of the visit we made. When it covers the whole first payment, the agreement points to it. */
    public Optional<Long> paymentOfMade(long requestId) {
        return jdbc.sql("select payment_id from visits where request_id = :request and state = 'Done' order by id desc limit 1")
                .param("request", requestId).query(Long.class).optional();
    }

    public void whoGoes(long visitId, long personId) {
        jdbc.sql("update visits set who_goes = :person where id = :id").param("person", personId).param("id", visitId)
                .update();
    }

    public void done(long visitId, OffsetDateTime at) {
        jdbc.sql("update visits set state = 'Done', done_at = :at where id = :id").param("at", at).param("id", visitId)
                .update();
    }

    /**
     * Who can't go to each booked visit: someone who goes to another home in that half of that day,
     * installs in a home that day, or is away.
     */
    public Map<Long, Set<Long>> busy() {
        Map<Long, Set<Long>> busy = new HashMap<>();
        jdbc.sql("""
                select v.id, o.who_goes as person_id from visits v
                join visits o on o.day = v.day and o.part = v.part and o.state = 'Booked' and o.id <> v.id
                where v.state = 'Booked' and o.who_goes is not null
                union all
                select v.id, t.person_id from visits v
                join project_team t on t.day = v.day and t.removed_at is null
                where v.state = 'Booked'
                union all
                select v.id, a.person_id from visits v
                join days_away a on a.day = v.day
                where v.state = 'Booked'
                """)
                .query(rs -> {
                    busy.computeIfAbsent(rs.getLong(1), visit -> new HashSet<>()).add(rs.getLong(2));
                });
        return busy;
    }

    /** The booked visits, the nearest first, then the newest of the ones that are done. */
    public List<Listed> all() {
        return jdbc.sql("""
                select v.id, v.request_id, r.customer_id, c.first_name || ' ' || c.last_name as customer, h.address,
                       h.zip_code, c.phone, v.day, v.part, v.state, v.who_goes,
                       (select p.first_name || ' ' || p.last_name from people p where p.id = v.who_goes) as who_goes_name
                from visits v
                join requests r on r.id = v.request_id
                join customers c on c.id = r.customer_id
                join homes h on h.id = r.home_id
                order by (v.state = 'Done'), case when v.state = 'Booked' then v.day end,
                         case when v.state = 'Booked' then v.part end desc, v.done_at desc, v.id
                limit 200
                """)
                .query((rs, n) -> new Listed(rs.getLong("id"), rs.getLong("request_id"), rs.getLong("customer_id"),
                        rs.getString("customer"), rs.getString("address"), rs.getString("zip_code"),
                        rs.getString("phone"), rs.getObject("day", LocalDate.class), rs.getString("part"),
                        rs.getString("state"), (Long) rs.getObject("who_goes"), rs.getString("who_goes_name")))
                .list();
    }

    /** Everyone who fills a role that goes to visits today, by name. */
    public List<Person> whoCanGo(String permission, LocalDate today) {
        return jdbc.sql("""
                select distinct p.id, p.first_name || ' ' || p.last_name as name
                from people p
                join role_assignments ra on ra.person_id = p.id
                join role_access x on x.role_id = ra.role_id
                where x.permission = :permission and ra.starts_on <= :today and (ra.ends_on is null or ra.ends_on > :today)
                order by name
                """)
                .param("permission", permission).param("today", today)
                .query((rs, n) -> new Person(rs.getLong("id"), rs.getString("name")))
                .list();
    }
}
