package com.homeification.repository.customerservice;

import com.homeification.model.customerservice.Refund;
import com.homeification.model.customerservice.Refund.Row;
import com.homeification.model.customerservice.Refund.Saved;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Adds to and reads Customer Service's refund requests. A request is decided once. The database
 * refuses every later change, a decision by the person who asked, and more than the customer paid.
 */
@Repository
public class RefundRepository {

    private static final String ROW = """
            select f.id, f.request_id, r.customer_id, c.first_name || ' ' || c.last_name as customer, f.amount_cents,
                   f.most_cents, f.why, f.asked_at, f.state, f.by_policy, f.decided_at, f.decided_why, f.approved_cents,
                   f.ticket_id, f.within_limit,
                   (select p.first_name || ' ' || p.last_name from people p where p.id = f.asked_by) as asked_by_name,
                   (select p.first_name || ' ' || p.last_name from people p where p.id = f.decided_by) as decided_by_name,
                   d.paid_at,
                   (select p.first_name || ' ' || p.last_name from people p where p.id = d.paid_by) as paid_by_name
            from refund_requests f
            join requests r on r.id = f.request_id
            join customers c on c.id = r.customer_id
            left join refunds_paid d on d.refund_request_id = f.id
            """;

    private final JdbcClient jdbc;

    public RefundRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private static Row row(java.sql.ResultSet rs, int n) throws java.sql.SQLException {
        return new Row(rs.getLong("id"), rs.getLong("request_id"), rs.getLong("customer_id"), rs.getString("customer"),
                (Long) rs.getObject("amount_cents"), rs.getLong("most_cents"), rs.getString("why"),
                rs.getString("asked_by_name"), rs.getObject("asked_at", OffsetDateTime.class), rs.getString("state"),
                rs.getBoolean("by_policy"), rs.getString("decided_by_name"),
                rs.getObject("decided_at", OffsetDateTime.class), rs.getString("decided_why"),
                (Long) rs.getObject("approved_cents"), rs.getObject("paid_at", OffsetDateTime.class),
                rs.getString("paid_by_name"), false, false, (Long) rs.getObject("ticket_id"),
                rs.getBoolean("within_limit"));
    }

    /** A refund our policy approves by itself: nobody has to decide, and Finance can pay it. */
    public long addApprovedByPolicy(long requestId, Long ticketId, long amountCents, String why, Long askedBy,
            OffsetDateTime at) {
        return jdbc.sql("""
                insert into refund_requests (request_id, ticket_id, amount_cents, most_cents, why, asked_by, asked_at,
                                             state, by_policy, decided_at, approved_cents)
                values (:request, :ticket, :amount, :amount, :why, :by, :at, 'Approved', true, :at, :amount)
                returning id
                """)
                .param("request", requestId).param("ticket", ticketId, java.sql.Types.BIGINT)
                .param("amount", amountCents).param("why", why).param("by", askedBy, java.sql.Types.BIGINT)
                .param("at", at).query(Long.class).single();
    }

    /**
     * A refund a customer support role approves alone, from a ticket: at most $100 for one customer
     * in all. The database counts what the customer has had, and refuses one that would pass the limit.
     */
    public long addApprovedAlone(long requestId, long ticketId, long amountCents, String why, long askedBy,
            OffsetDateTime at) {
        return jdbc.sql("""
                insert into refund_requests (request_id, ticket_id, amount_cents, most_cents, why, asked_by, asked_at,
                                             state, within_limit, decided_at, approved_cents)
                values (:request, :ticket, :amount, :amount, :why, :by, :at, 'Approved', true, :at, :amount)
                returning id
                """)
                .param("request", requestId).param("ticket", ticketId).param("amount", amountCents).param("why", why)
                .param("by", askedBy).param("at", at).query(Long.class).single();
    }

    /** Every refund a customer has had so far, on all their requests: what is approved, paid or not yet. */
    public long hadOfCustomer(long customerId) {
        return jdbc.sql("""
                select coalesce(sum(f.approved_cents), 0)
                from refund_requests f join requests r on r.id = f.request_id
                where r.customer_id = :customer
                """)
                .param("customer", customerId).query(Long.class).single();
    }

    /** The refunds asked for in one ticket, oldest first. */
    public List<Row> ofTicket(long ticketId) {
        return jdbc.sql(ROW + "where f.ticket_id = :ticket order by f.id").param("ticket", ticketId)
                .query(RefundRepository::row).list();
    }

    /** A refund someone has to decide. `amountCents` stays empty when nobody named an amount. */
    public long addToDecide(long requestId, Long ticketId, Long amountCents, long mostCents, String why, Long askedBy,
            OffsetDateTime at) {
        return jdbc.sql("""
                insert into refund_requests (request_id, ticket_id, amount_cents, most_cents, why, asked_by, asked_at, state)
                values (:request, :ticket, :amount, :most, :why, :by, :at, 'Waiting')
                returning id
                """)
                .param("request", requestId).param("ticket", ticketId, java.sql.Types.BIGINT)
                .param("amount", amountCents, java.sql.Types.BIGINT).param("most", mostCents).param("why", why)
                .param("by", askedBy, java.sql.Types.BIGINT).param("at", at).query(Long.class).single();
    }

    /**
     * Holds a refund request until this piece of work is saved, so it is decided once and paid once.
     * It is read only after it is held: whoever waited here sees what the one before them saved.
     */
    public Optional<Saved> hold(long id) {
        if (jdbc.sql("select id from refund_requests where id = :id for update").param("id", id).query(Long.class)
                .optional().isEmpty()) {
            return Optional.empty();
        }
        return byId(id);
    }

    /** A refund request as the rules need it. */
    public Optional<Saved> byId(long id) {
        return jdbc.sql("""
                select f.id, f.request_id, r.customer_id, f.state, f.asked_by, f.most_cents, f.approved_cents, f.ticket_id,
                       exists (select 1 from refunds_paid d where d.refund_request_id = f.id) as paid
                from refund_requests f join requests r on r.id = f.request_id
                where f.id = :id
                """)
                .param("id", id)
                .query((rs, n) -> new Saved(rs.getLong("id"), rs.getLong("request_id"), rs.getLong("customer_id"),
                        rs.getString("state"), (Long) rs.getObject("asked_by"), rs.getLong("most_cents"),
                        (Long) rs.getObject("approved_cents"), rs.getBoolean("paid"), (Long) rs.getObject("ticket_id")))
                .optional();
    }

    public void decide(long id, boolean approve, Long approvedCents, long decidedBy, OffsetDateTime at, String why) {
        jdbc.sql("""
                update refund_requests
                set state = :state, approved_cents = :cents, decided_by = :by, decided_at = :at, decided_why = :why
                where id = :id
                """)
                .param("state", approve ? Refund.APPROVED : Refund.REFUSED)
                .param("cents", approve ? approvedCents : null, java.sql.Types.BIGINT).param("by", decidedBy)
                .param("at", at).param("why", why).param("id", id).update();
    }

    /** What is approved for a request so far, whether it is paid yet or not. */
    public long approvedOf(long requestId) {
        return jdbc.sql("select coalesce(sum(approved_cents), 0) from refund_requests where request_id = :request")
                .param("request", requestId).query(Long.class).single();
    }

    /** True while a refund of this request still waits for a decision. */
    public boolean waits(long requestId) {
        return jdbc.sql("select count(*) from refund_requests where request_id = :request and state = 'Waiting'")
                .param("request", requestId).query(Integer.class).single() > 0;
    }

    /** The refunds of one request, oldest first. */
    public List<Row> ofRequest(long requestId) {
        return jdbc.sql(ROW + "where f.request_id = :request order by f.id").param("request", requestId)
                .query(RefundRepository::row).list();
    }

    /** For Customer Service: the ones that wait for a decision first, the longest wait on top, then the newest decided. */
    public List<Row> forService() {
        return jdbc.sql(ROW + """
                order by (f.state <> 'Waiting'), case when f.state = 'Waiting' then f.asked_at end,
                         f.decided_at desc, f.id desc
                limit 300
                """).query(RefundRepository::row).list();
    }

    /** For Finance: the approved ones, those still to pay first, then the newest paid. */
    public List<Row> forFinance() {
        return jdbc.sql(ROW + """
                where f.state = 'Approved'
                order by (d.id is not null), case when d.id is null then f.decided_at end, d.paid_at desc, f.id desc
                limit 300
                """).query(RefundRepository::row).list();
    }
}
