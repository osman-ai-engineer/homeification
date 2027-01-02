package com.homeification.repository.finance;

import com.homeification.model.finance.Payment;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Adds to and reads Finance's pretend payments. Rows are never changed or deleted. */
@Repository
public class PaymentRepository {

    private final JdbcClient jdbc;

    public PaymentRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public long add(long requestId, String whatFor, long amountCents, boolean worked, OffsetDateTime paidAt) {
        return jdbc.sql("""
                insert into payments (request_id, what_for, amount_cents, worked, paid_at)
                values (:request, :what, :amount, :worked, :at)
                returning id
                """)
                .param("request", requestId).param("what", whatFor).param("amount", amountCents)
                .param("worked", worked).param("at", paidAt).query(Long.class).single();
    }

    private static final String PAYMENT = """
            select m.id, m.request_id, r.customer_id, c.first_name || ' ' || c.last_name as customer, m.what_for,
                   m.amount_cents, m.worked, m.paid_at
            from payments m
            join requests r on r.id = m.request_id
            join customers c on c.id = r.customer_id
            """;

    private static Payment payment(java.sql.ResultSet rs, int n) throws java.sql.SQLException {
        return new Payment(rs.getLong("id"), rs.getLong("request_id"), rs.getLong("customer_id"),
                rs.getString("customer"), rs.getString("what_for"), rs.getLong("amount_cents"),
                rs.getBoolean("worked"), rs.getObject("paid_at", OffsetDateTime.class));
    }

    /** Every payment, the newest first. */
    public List<Payment> newest(int limit) {
        return jdbc.sql(PAYMENT + "order by m.paid_at desc, m.id desc limit :limit").param("limit", limit)
                .query(PaymentRepository::payment).list();
    }

    /** The payments of one request, oldest first, also the ones that failed. */
    public List<Payment> ofRequest(long requestId) {
        return jdbc.sql(PAYMENT + "where m.request_id = :request order by m.id").param("request", requestId)
                .query(PaymentRepository::payment).list();
    }

    /** Everything a request's customer paid on it, counting only the payments that worked. */
    public long paidInAll(long requestId) {
        return jdbc.sql("select coalesce(sum(amount_cents), 0) from payments where request_id = :request and worked")
                .param("request", requestId).query(Long.class).single();
    }

    /** What a request's customer paid for one thing, counting only the payments that worked. */
    public long paid(long requestId, String whatFor) {
        return jdbc.sql("""
                select coalesce(sum(amount_cents), 0) from payments
                where request_id = :request and what_for = :what and worked
                """)
                .param("request", requestId).param("what", whatFor).query(Long.class).single();
    }
}
