package com.homeification.repository.product;

import com.homeification.model.product.PriceQuestion;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Reads and writes the questions Sales and Marketing asks Product and Services about the price guide. */
@Repository
public class PriceQuestionRepository {

    private static final String QUESTION = """
            select k.id, k.request_id, r.customer_id, c.first_name || ' ' || c.last_name as customer, k.question,
                   k.asked_at, k.answer, k.answered_at,
                   (select p.first_name || ' ' || p.last_name from people p where p.id = k.asked_by) as asked_by,
                   (select p.first_name || ' ' || p.last_name from people p where p.id = k.answered_by) as answered_by
            from price_questions k
            join requests r on r.id = k.request_id
            join customers c on c.id = r.customer_id
            """;

    private final JdbcClient jdbc;

    public PriceQuestionRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private static PriceQuestion question(java.sql.ResultSet rs, int n) throws java.sql.SQLException {
        return new PriceQuestion(rs.getLong("id"), rs.getLong("request_id"), rs.getLong("customer_id"),
                rs.getString("customer"), rs.getString("question"), rs.getString("asked_by"),
                rs.getObject("asked_at", OffsetDateTime.class), rs.getString("answer"), rs.getString("answered_by"),
                rs.getObject("answered_at", OffsetDateTime.class));
    }

    public void ask(long requestId, String question, long askedBy, OffsetDateTime askedAt) {
        jdbc.sql("insert into price_questions (request_id, question, asked_by, asked_at) values (:request, :question, :by, :at)")
                .param("request", requestId).param("question", question).param("by", askedBy).param("at", askedAt)
                .update();
    }

    /** Saves the answer, once. The answer is false when the question was answered already. */
    public boolean answer(long id, String answer, long answeredBy, OffsetDateTime answeredAt) {
        return jdbc.sql("""
                update price_questions set answer = :answer, answered_by = :by, answered_at = :at
                where id = :id and answer is null
                """)
                .param("answer", answer).param("by", answeredBy).param("at", answeredAt).param("id", id).update() == 1;
    }

    public Optional<PriceQuestion> byId(long id) {
        return jdbc.sql(QUESTION + "where k.id = :id").param("id", id).query(PriceQuestionRepository::question).optional();
    }

    /** The questions that wait for an answer first, the oldest first, then the answered ones, the newest first. */
    public List<PriceQuestion> all() {
        return jdbc.sql(QUESTION + """
                order by (k.answer is not null), case when k.answer is null then k.asked_at end,
                         k.answered_at desc, k.id
                limit 200
                """).query(PriceQuestionRepository::question).list();
    }

    public List<PriceQuestion> ofRequest(long requestId) {
        return jdbc.sql(QUESTION + "where k.request_id = :request order by k.id").param("request", requestId)
                .query(PriceQuestionRepository::question).list();
    }

    /** The same question, asked for the same request and not answered yet. */
    public boolean isOpen(long requestId, String question) {
        return jdbc.sql("""
                select count(*) from price_questions
                where request_id = :request and answer is null and lower(question) = lower(:question)
                """)
                .param("request", requestId).param("question", question).query(Integer.class).single() > 0;
    }
}
