package com.homeification.repository.sales;

import com.homeification.model.sales.Note;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Reads and writes Sales and Marketing's notes about customers. */
@Repository
public class NoteRepository {

    private final JdbcClient jdbc;

    public NoteRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Adds a note. Without a person, the website wrote it. */
    public void add(long customerId, String note, Long writtenBy, OffsetDateTime writtenAt) {
        jdbc.sql("insert into notes (customer_id, note, written_by, written_at) values (:customer, :note, :by, :at)")
                .param("customer", customerId).param("note", note).param("by", writtenBy).param("at", writtenAt)
                .update();
    }

    /** Adds something the customer told us themselves, on their own page. */
    public void addFromCustomer(long customerId, String note, OffsetDateTime writtenAt) {
        jdbc.sql("""
                insert into notes (customer_id, note, written_at, from_customer)
                values (:customer, :note, :at, true)
                """)
                .param("customer", customerId).param("note", note).param("at", writtenAt).update();
    }

    public List<Note> ofCustomer(long customerId) {
        return jdbc.sql("""
                select n.id, n.note, n.written_at, n.from_customer,
                       case when n.from_customer
                            then (select c.first_name || ' ' || c.last_name from customers c where c.id = n.customer_id)
                            else coalesce((select p.first_name || ' ' || p.last_name from people p where p.id = n.written_by),
                                          'The website')
                       end as written_by
                from notes n where n.customer_id = :customer order by n.written_at, n.id
                """)
                .param("customer", customerId)
                .query((rs, n) -> new Note(rs.getLong("id"), rs.getString("note"), rs.getString("written_by"),
                        rs.getObject("written_at", OffsetDateTime.class), rs.getBoolean("from_customer")))
                .list();
    }

    /** What the customer last told us since a moment, or nothing. */
    public java.util.Optional<String> lastFromCustomerSince(long customerId, OffsetDateTime since) {
        return jdbc.sql("""
                select note from notes
                where customer_id = :customer and from_customer and written_at >= :since
                order by id desc limit 1
                """)
                .param("customer", customerId).param("since", since).query(String.class).optional();
    }
}
