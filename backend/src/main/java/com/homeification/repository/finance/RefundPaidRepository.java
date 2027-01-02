package com.homeification.repository.finance;

import java.time.OffsetDateTime;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Adds Finance's paid refunds. The database refuses a second payment of the same refund, a refund
 * that wasn't approved, and any other amount than the approved one. A row is never changed or deleted.
 */
@Repository
public class RefundPaidRepository {

    private final JdbcClient jdbc;

    public RefundPaidRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void add(long refundRequestId, long amountCents, long paidBy, OffsetDateTime at) {
        jdbc.sql("""
                insert into refunds_paid (refund_request_id, amount_cents, paid_by, paid_at)
                values (:refund, :amount, :by, :at)
                """)
                .param("refund", refundRequestId).param("amount", amountCents).param("by", paidBy).param("at", at)
                .update();
    }
}
