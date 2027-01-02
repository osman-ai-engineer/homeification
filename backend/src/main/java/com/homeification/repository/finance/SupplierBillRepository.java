package com.homeification.repository.finance;

import com.homeification.model.finance.SupplierBill;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Reads and writes Finance's supplier bills. A paid bill is never changed. */
@Repository
public class SupplierBillRepository {

    private static final String BILL = """
            select b.id, b.order_id, o.request_id, r.customer_id, c.first_name || ' ' || c.last_name as customer,
                   b.amount_cents, b.created_at, b.paid_at,
                   (select p.first_name || ' ' || p.last_name from people p where p.id = b.paid_by) as paid_by
            from supplier_bills b
            join orders o on o.id = b.order_id
            join requests r on r.id = o.request_id
            join customers c on c.id = r.customer_id
            """;

    private final JdbcClient jdbc;

    public SupplierBillRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private static SupplierBill bill(java.sql.ResultSet rs, int n) throws java.sql.SQLException {
        return new SupplierBill(rs.getLong("id"), rs.getLong("order_id"), rs.getLong("request_id"),
                rs.getLong("customer_id"), rs.getString("customer"), rs.getLong("amount_cents"),
                rs.getObject("created_at", OffsetDateTime.class), rs.getObject("paid_at", OffsetDateTime.class),
                rs.getString("paid_by"), false);
    }

    public void add(long orderId, long amountCents, OffsetDateTime at) {
        jdbc.sql("insert into supplier_bills (order_id, amount_cents, created_at) values (:order, :amount, :at)")
                .param("order", orderId).param("amount", amountCents).param("at", at).update();
    }

    /** Holds a bill until this piece of work is saved, so two people can't pay it at the same moment. */
    public Optional<SupplierBill> hold(long billId) {
        if (jdbc.sql("select id from supplier_bills where id = :id for update").param("id", billId).query(Long.class)
                .optional().isEmpty()) {
            return Optional.empty();
        }
        return jdbc.sql(BILL + "where b.id = :id").param("id", billId).query(SupplierBillRepository::bill).optional();
    }

    public Optional<SupplierBill> ofOrder(long orderId) {
        return jdbc.sql(BILL + "where b.order_id = :order").param("order", orderId)
                .query(SupplierBillRepository::bill).optional();
    }

    public void pay(long billId, long by, OffsetDateTime at) {
        jdbc.sql("update supplier_bills set paid_at = :at, paid_by = :by where id = :id")
                .param("at", at).param("by", by).param("id", billId).update();
    }

    /** The bills still to pay, the oldest first, then the newest of the ones we paid. */
    public List<SupplierBill> all() {
        return jdbc.sql(BILL + """
                order by (b.paid_at is not null), case when b.paid_at is null then b.created_at end, b.paid_at desc, b.id
                limit 500
                """)
                .query(SupplierBillRepository::bill).list();
    }
}
