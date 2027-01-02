package com.homeification.repository.customerservice;

import java.sql.Types;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Reads and writes the answers to "Are you happy with your home?". A request is answered once. */
@Repository
public class HappyRepository {

    /** An answer as it was saved. */
    public record Answer(long requestId, boolean happy, String words, OffsetDateTime answeredAt) {
    }

    /** A finished home we may ask about: its request, its customer, and when its free help ends. */
    public record Finished(long requestId, long customerId, String firstName, String email, LocalDate freeHelpUntil,
            LocalDate warrantyUntil, boolean answered) {
    }

    /** An answer with what "What customers say" shows beside it. */
    public record Said(long requestId, long customerId, String firstName, boolean happy, String words,
            OffsetDateTime answeredAt, OffsetDateTime firstAskedAt, OffsetDateTime signedAt) {
    }

    private final JdbcClient jdbc;

    public HappyRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Answer> ofRequest(long requestId) {
        return jdbc.sql("select request_id, happy, words, answered_at from happy_answers where request_id = :request")
                .param("request", requestId)
                .query((rs, n) -> new Answer(rs.getLong("request_id"), rs.getBoolean("happy"), rs.getString("words"),
                        rs.getObject("answered_at", OffsetDateTime.class)))
                .optional();
    }

    /** Saves the answer. The answer is false when this request was answered already. */
    public boolean add(long requestId, boolean happy, String words, OffsetDateTime at) {
        return jdbc.sql("""
                insert into happy_answers (request_id, happy, words, answered_at)
                values (:request, :happy, :words, :at)
                on conflict (request_id) do nothing
                """)
                .param("request", requestId).param("happy", happy).param("words", words, Types.VARCHAR).param("at", at)
                .update() == 1;
    }

    /** Every finished home whose request is still "Finished", oldest first. */
    public List<Finished> finished() {
        return jdbc.sql("""
                select l.request_id, c.id as customer_id, c.first_name, c.email, l.free_help_until, l.warranty_until,
                       exists (select 1 from happy_answers a where a.request_id = l.request_id) as answered
                from test_lists l
                join requests r on r.id = l.request_id
                join customers c on c.id = r.customer_id
                join statuses s on s.id = (select max(x.id) from statuses x where x.request_id = r.id)
                where s.status = 'Finished'
                order by l.id
                """)
                .query((rs, n) -> new Finished(rs.getLong("request_id"), rs.getLong("customer_id"),
                        rs.getString("first_name"), rs.getString("email"),
                        rs.getObject("free_help_until", LocalDate.class),
                        rs.getObject("warranty_until", LocalDate.class), rs.getBoolean("answered")))
                .list();
    }

    /** A customer's finished homes: the requests whose test list is signed, newest first. */
    public List<Long> finishedOf(long customerId) {
        return jdbc.sql("""
                select l.request_id from test_lists l join requests r on r.id = l.request_id
                where r.customer_id = :customer order by l.signed_at desc, l.id desc
                """)
                .param("customer", customerId).query(Long.class).list();
    }

    /** How many customers we asked so far. */
    public int asked() {
        return jdbc.sql("select count(*) from emails where kind = 'happy'").query(Integer.class).single();
    }

    /** How many of them answered, in all. */
    public int answered() {
        return jdbc.sql("select count(*) from happy_answers").query(Integer.class).single();
    }

    /** The newest 500 answers, newest first. The journey is from the customer's first request to the signed test list. */
    public List<Said> said() {
        return jdbc.sql("""
                select a.request_id, c.id as customer_id, c.first_name, a.happy, a.words, a.answered_at, l.signed_at,
                       (select min(q.asked_at) from requests q where q.customer_id = c.id) as first_asked_at
                from happy_answers a
                join requests r on r.id = a.request_id
                join customers c on c.id = r.customer_id
                join test_lists l on l.request_id = a.request_id
                order by a.answered_at desc, a.id desc
                limit 500
                """)
                .query((rs, n) -> new Said(rs.getLong("request_id"), rs.getLong("customer_id"),
                        rs.getString("first_name"), rs.getBoolean("happy"), rs.getString("words"),
                        rs.getObject("answered_at", OffsetDateTime.class),
                        rs.getObject("first_asked_at", OffsetDateTime.class),
                        rs.getObject("signed_at", OffsetDateTime.class)))
                .list();
    }
}
