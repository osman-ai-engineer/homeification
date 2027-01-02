package com.homeification.repository.sales;

import com.homeification.model.sales.MyRequest;
import com.homeification.model.sales.RequestRecord;
import com.homeification.model.sales.RequestRow;
import com.homeification.repository.shared.StatusRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Reads and writes Sales and Marketing's requests. A request's status is always its newest row in statuses. */
@Repository
public class RequestRepository {

    /** How a customer's question about their price starts on their record. */
    public static final String PRICE_QUESTION = "A question about the price: ";

    /** How "It costs too much" starts on a customer's record. A new quote begins a new status, and so answers it. */
    public static final String FEWER_ROOMS = "Asked for a price with fewer rooms: ";

    /** Joins each request to the status it has now. */
    private static final String NOW = """
            join statuses s on s.id = (select max(x.id) from statuses x where x.request_id = r.id)
            """;

    /**
     * A request as the rules need it: with its customer, its status, and what happened since that status
     * began. The call that begins "Called, no answer" is saved a moment before the status, so a call up
     * to a second earlier counts as made since.
     */
    private static final String ROW = """
            select r.id, r.customer_id, r.home_id, r.picked, r.asked_at, r.owner_id, r.call_at, r.call_words,
                   c.first_name, c.last_name, c.phone, c.email, h.zip_code,
                   s.id as status_id, s.status, s.since, s.waiting_for,
            """ + StatusRepository.whoIs("r.owner_id") + """
                    as owner,
                   (select p.first_name || ' ' || p.last_name from people p where p.id = r.owner_id) as owner_name,
                   (select count(*) from calls k where k.request_id = r.id) as calls,
                   (select count(*) from calls k where k.request_id = r.id and k.called_at >= s.since - interval '1 second') as calls_since,
                   (select max(k.called_at) from calls k where k.request_id = r.id and k.called_at >= s.since - interval '1 second') as last_call_since,
                   (select n.note from notes n
                    where n.customer_id = r.customer_id and n.from_customer and n.written_at >= s.since
                    order by n.id desc limit 1) as answered_since,
                   (select n.written_at from notes n
                    where n.customer_id = r.customer_id and n.from_customer and n.written_at >= s.since
                    order by n.id desc limit 1) as answered_at,
                   (select q.first_check from requirements q where q.request_id = r.id) as first_check,
                   (r.list_checked_at is not null and r.list_checked_at >= s.since) as list_checked,
                   (select q.total_cents from quotes q
                    where q.request_id = r.id and q.sent_at is null and q.sent_back_at is null
                    order by q.id desc limit 1) as quote_waiting_cents,
                   (select n.note from notes n
                    where n.customer_id = r.customer_id and n.from_customer and n.written_at >= s.since
                      and n.note like 'A question about the price: %'
                      and not exists (select 1 from emails e where e.request_id = r.id and e.kind = 'price-answer'
                                      and e.sent_at >= n.written_at)
                    order by n.id desc limit 1) as open_question,
                   (select n.written_at from notes n
                    where n.customer_id = r.customer_id and n.from_customer and n.written_at >= s.since
                      and n.note like 'A question about the price: %'
                      and not exists (select 1 from emails e where e.request_id = r.id and e.kind = 'price-answer'
                                      and e.sent_at >= n.written_at)
                    order by n.id desc limit 1) as open_question_at,
                   (select n.note from notes n
                    where n.customer_id = r.customer_id and n.from_customer and n.written_at >= s.since
                      and n.note like 'Asked for a price with fewer rooms: %'
                    order by n.id desc limit 1) as fewer_rooms,
                   (select n.written_at from notes n
                    where n.customer_id = r.customer_id and n.from_customer and n.written_at >= s.since
                      and n.note like 'Asked for a price with fewer rooms: %'
                    order by n.id desc limit 1) as fewer_rooms_at,
                   (select q.valid_until from quotes q
                    where q.request_id = r.id and q.sent_at is not null
                    order by q.id desc limit 1) as quote_valid_until
            from requests r
            join customers c on c.id = r.customer_id
            join homes h on h.id = r.home_id
            """ + NOW;

    private final JdbcClient jdbc;

    public RequestRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private static RequestRow row(ResultSet rs, int n) throws SQLException {
        return new RequestRow(rs.getLong("id"), rs.getLong("customer_id"), rs.getLong("home_id"),
                rs.getString("first_name"), rs.getString("last_name"), rs.getString("phone"), rs.getString("email"),
                rs.getString("zip_code"), rs.getString("picked"), rs.getObject("asked_at", OffsetDateTime.class),
                (Long) rs.getObject("owner_id"), rs.getString("owner"), rs.getString("owner_name"),
                rs.getObject("call_at", OffsetDateTime.class), rs.getString("call_words"), rs.getLong("status_id"),
                rs.getString("status"), rs.getObject("since", OffsetDateTime.class), rs.getString("waiting_for"),
                rs.getInt("calls"), rs.getInt("calls_since"), rs.getObject("last_call_since", OffsetDateTime.class),
                rs.getString("answered_since"), rs.getObject("answered_at", OffsetDateTime.class),
                rs.getString("first_check"), rs.getBoolean("list_checked"),
                (Long) rs.getObject("quote_waiting_cents"), rs.getString("open_question"),
                rs.getObject("open_question_at", OffsetDateTime.class), rs.getString("fewer_rooms"),
                rs.getObject("fewer_rooms_at", OffsetDateTime.class),
                rs.getObject("quote_valid_until", java.time.LocalDate.class));
    }

    public long add(long customerId, long homeId, String picked, OffsetDateTime askedAt) {
        return jdbc.sql("""
                insert into requests (customer_id, home_id, picked, asked_at)
                values (:customer, :home, :picked, :asked)
                returning id
                """)
                .param("customer", customerId).param("home", homeId).param("picked", picked).param("asked", askedAt)
                .query(Long.class).single();
    }

    /** The person who has a request now, or nothing if nobody took it yet. */
    public Optional<Long> ownerOf(long requestId) {
        return jdbc.sql("select owner_id from requests where id = :id").param("id", requestId)
                .query((rs, n) -> Optional.ofNullable((Long) rs.getObject("owner_id"))).single();
    }

    /**
     * Holds a request until this piece of work is saved, so two people can't change it at the same
     * moment. The answer is false when there is no such request.
     */
    public boolean hold(long requestId) {
        return jdbc.sql("select id from requests where id = :id for no key update").param("id", requestId)
                .query(Long.class).optional().isPresent();
    }

    public Optional<RequestRow> byId(long requestId) {
        return jdbc.sql(ROW + "where r.id = :id").param("id", requestId).query(RequestRepository::row).optional();
    }

    /** Every request that is not finished or closed, the longest wait first. */
    public List<RequestRow> open() {
        return jdbc.sql(ROW + "where s.status not in ('Finished', 'Closed') order by s.since, r.id")
                .query(RequestRepository::row).list();
    }

    /**
     * The same requests by their number, for work that holds several of them one after the other. All
     * such work holds them in this order, so no two pieces of work ever wait for each other.
     */
    public List<RequestRow> openToHold() {
        return open().stream().sorted(Comparator.comparingLong(RequestRow::id)).toList();
    }

    /** After a handover to a department, no single person has the request until someone there takes it. */
    public void giveToNobody(long requestId) {
        jdbc.sql("update requests set owner_id = null where id = :id").param("id", requestId).update();
    }

    public void giveTo(long requestId, long personId) {
        jdbc.sql("update requests set owner_id = :person where id = :id")
                .param("person", personId).param("id", requestId).update();
    }

    /** The agreed time for a call, as a time and in the customer's words. Both empty takes it away. */
    public void callAt(long requestId, OffsetDateTime at, String words) {
        jdbc.sql("update requests set call_at = :at, call_words = :words where id = :id")
                .param("at", at).param("words", words).param("id", requestId).update();
    }

    public void heardFrom(long requestId, String heardFrom) {
        jdbc.sql("update requests set heard_from = :heard where id = :id")
                .param("heard", heardFrom).param("id", requestId).update();
    }

    /** A customer's newest request, finished and closed ones too. */
    public Optional<RequestRow> newestOf(long customerId) {
        return jdbc.sql(ROW + "where r.customer_id = :customer order by r.id desc limit 1").param("customer", customerId)
                .query(RequestRepository::row).optional();
    }

    /** The status of a customer's newest request, or nothing if they never asked. */
    public Optional<String> statusOfNewest(long customerId) {
        return jdbc.sql("select s.status from requests r " + NOW + """
                where r.customer_id = :customer order by r.id desc limit 1
                """)
                .param("customer", customerId).query(String.class).optional();
    }

    /** A customer's requests, oldest first, without what each part of the company adds to them. */
    public List<RequestRecord> ofCustomer(long customerId) {
        return jdbc.sql("select r.id, r.home_id, r.picked, r.asked_at, r.heard_from, r.call_at, r.call_words, "
                + "s.status, s.waiting_for, " + StatusRepository.whoIs("r.owner_id") + " as who from requests r "
                + NOW + """
                where r.customer_id = :customer order by r.id
                """)
                .param("customer", customerId)
                .query((rs, n) -> new RequestRecord(rs.getLong("id"), rs.getLong("home_id"), rs.getString("picked"),
                        rs.getObject("asked_at", OffsetDateTime.class), rs.getString("heard_from"),
                        rs.getString("status"), rs.getString("who"), rs.getString("waiting_for"), List.of(),
                        rs.getObject("call_at", OffsetDateTime.class), rs.getString("call_words"), null, false, null,
                        List.of(), null, List.of(), null, null, null, List.of(), null, List.of(), null,
                        null, null, null, List.of(), List.of(), null, null))
                .list();
    }

    /** A customer's requests as they see them, newest first. What happens next is filled in by the service. */
    public List<MyRequest> mine(long customerId) {
        return jdbc.sql("""
                select r.id, r.picked, r.asked_at, h.zip_code, s.status, s.reason, r.call_at, r.call_words
                from requests r
                join homes h on h.id = r.home_id
                """ + NOW + """
                where r.customer_id = :customer order by r.id desc
                """)
                .param("customer", customerId)
                .query((rs, n) -> new MyRequest(rs.getLong("id"), rs.getString("picked"),
                        rs.getObject("asked_at", OffsetDateTime.class), rs.getString("zip_code"),
                        rs.getString("status"), rs.getString("reason"), null,
                        rs.getObject("call_at", OffsetDateTime.class), rs.getString("call_words"), false, null, null,
                        null, null, null, null, false, null, null, null, null))
                .list();
    }

    /** A sales specialist found the list and photos complete. */
    public void listChecked(long requestId, long personId, OffsetDateTime at) {
        jdbc.sql("update requests set list_checked_at = :at, list_checked_by = :person where id = :id")
                .param("at", at).param("person", personId).param("id", requestId).update();
    }

    /** Who found the list and photos complete, and when. */
    public record ListCheck(String by, OffsetDateTime at) {
    }

    /** The check of the list that counts now: the one made since the request got the status it has. */
    public Optional<ListCheck> listCheck(long requestId) {
        return jdbc.sql("select r.list_checked_at, "
                + "(select p.first_name || ' ' || p.last_name from people p where p.id = r.list_checked_by) as by_name "
                + "from requests r " + NOW + "where r.id = :id and r.list_checked_at >= s.since")
                .param("id", requestId)
                .query((rs, n) -> new ListCheck(rs.getString("by_name"), rs.getObject("list_checked_at", OffsetDateTime.class)))
                .optional();
    }

    /** The address of the home of a request, or nothing while we don't have it. */
    public String addressOf(long requestId) {
        return jdbc.sql("select h.address from requests r join homes h on h.id = r.home_id where r.id = :id")
                .param("id", requestId).query((rs, n) -> Optional.ofNullable(rs.getString(1))).optional()
                .flatMap(found -> found).orElse(null);
    }

    /** The customer a request belongs to, or nothing if there is no such request. */
    public Optional<Long> customerOf(long requestId) {
        return jdbc.sql("select customer_id from requests where id = :id").param("id", requestId)
                .query(Long.class).optional();
    }
}
