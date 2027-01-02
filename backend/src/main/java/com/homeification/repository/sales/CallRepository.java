package com.homeification.repository.sales;

import com.homeification.model.sales.Call;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Reads and writes Sales and Marketing's phone calls. */
@Repository
public class CallRepository {

    private final JdbcClient jdbc;

    public CallRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void add(long requestId, long calledBy, OffsetDateTime calledAt, boolean answered, String about) {
        jdbc.sql("""
                insert into calls (request_id, called_by, called_at, answered, about)
                values (:request, :by, :at, :answered, :about)
                """)
                .param("request", requestId).param("by", calledBy).param("at", calledAt)
                .param("answered", answered).param("about", about).update();
    }

    /** A customer's calls, oldest first. */
    public List<Call> ofCustomer(long customerId) {
        return jdbc.sql("""
                select k.id, k.request_id, k.called_at, k.answered, k.about, p.first_name || ' ' || p.last_name as by
                from calls k
                join requests r on r.id = k.request_id
                join people p on p.id = k.called_by
                where r.customer_id = :customer order by k.called_at, k.id
                """)
                .param("customer", customerId)
                .query((rs, n) -> new Call(rs.getLong("id"), rs.getLong("request_id"),
                        rs.getObject("called_at", OffsetDateTime.class), rs.getString("by"),
                        rs.getBoolean("answered"), rs.getString("about")))
                .list();
    }
}
