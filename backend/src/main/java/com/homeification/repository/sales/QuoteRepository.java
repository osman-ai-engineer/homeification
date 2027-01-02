package com.homeification.repository.sales;

import com.homeification.model.sales.Quote;
import com.homeification.model.sales.Quote.Line;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Reads and writes Sales and Marketing's quotes. A quote is written with its lines, then sent. The
 * database refuses every change to a quote that was sent, and to its lines.
 */
@Repository
public class QuoteRepository {

    /** A quote as the rules need it. */
    public record Saved(long id, long requestId, long totalCents, long visitCreditCents, String electrician,
            long writtenById, String writtenBy, OffsetDateTime writtenAt, Long checkedById, String checkedBy,
            OffsetDateTime checkedAt, OffsetDateTime sentAt, LocalDate validUntil, OffsetDateTime sentBackAt,
            Long sentBackById, String sentBackWhy) {

        public boolean waits() {
            return sentAt == null && sentBackAt == null;
        }
    }

    private static final String QUOTE = """
            select q.id, q.request_id, q.total_cents, q.visit_credit_cents, q.electrician, q.written_by, q.written_at,
                   q.checked_by, q.checked_at, q.sent_at, q.valid_until, q.sent_back_at, q.sent_back_by, q.sent_back_why,
                   (select p.first_name || ' ' || p.last_name from people p where p.id = q.written_by) as written_by_name,
                   (select p.first_name || ' ' || p.last_name from people p where p.id = q.checked_by) as checked_by_name
            from quotes q
            """;

    private final JdbcClient jdbc;

    public QuoteRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private static Saved saved(java.sql.ResultSet rs, int n) throws java.sql.SQLException {
        return new Saved(rs.getLong("id"), rs.getLong("request_id"), rs.getLong("total_cents"),
                rs.getLong("visit_credit_cents"), rs.getString("electrician"), rs.getLong("written_by"),
                rs.getString("written_by_name"), rs.getObject("written_at", OffsetDateTime.class),
                (Long) rs.getObject("checked_by"), rs.getString("checked_by_name"),
                rs.getObject("checked_at", OffsetDateTime.class), rs.getObject("sent_at", OffsetDateTime.class),
                rs.getObject("valid_until", LocalDate.class), rs.getObject("sent_back_at", OffsetDateTime.class),
                (Long) rs.getObject("sent_back_by"), rs.getString("sent_back_why"));
    }

    /** Writes a quote. It is not sent yet. The three questions of the check were all answered with yes. */
    public long write(long requestId, long totalCents, long visitCreditCents, String electrician, long writtenBy,
            OffsetDateTime writtenAt) {
        return jdbc.sql("""
                insert into quotes (request_id, total_cents, visit_credit_cents, electrician, written_by, written_at,
                                    asked_for, numbers_match, fits_photos)
                values (:request, :total, :credit, :electrician, :by, :at, true, true, true)
                returning id
                """)
                .param("request", requestId).param("total", totalCents).param("credit", visitCreditCents)
                .param("electrician", electrician).param("by", writtenBy).param("at", writtenAt)
                .query(Long.class).single();
    }

    public void line(long quoteId, int position, int pieceId, String piece, String unit, long priceCents, int howMany) {
        jdbc.sql("""
                insert into quote_lines (quote_id, position, piece_id, piece, unit, price_cents, how_many)
                values (:quote, :position, :piece_id, :piece, :unit, :price, :many)
                """)
                .param("quote", quoteId).param("position", position).param("piece_id", pieceId).param("piece", piece)
                .param("unit", unit).param("price", priceCents).param("many", howMany).update();
    }

    /** Sends a quote that nobody had to check. The database refuses it above $5,000. */
    public void send(long quoteId, OffsetDateTime at, LocalDate validUntil) {
        jdbc.sql("update quotes set sent_at = :at, valid_until = :until where id = :id")
                .param("at", at).param("until", validUntil).param("id", quoteId).update();
    }

    /** The check, and the sending that follows it. The database refuses a check by the quote's own writer. */
    public void checkAndSend(long quoteId, long checkedBy, OffsetDateTime at, LocalDate validUntil) {
        jdbc.sql("""
                update quotes set checked_by = :by, checked_at = :at, sent_at = :at, valid_until = :until where id = :id
                """)
                .param("by", checkedBy).param("at", at).param("until", validUntil).param("id", quoteId).update();
    }

    /** A quote that will never be sent: the sales manager sent it back, or its writer took it back. */
    public void sendBack(long quoteId, long by, OffsetDateTime at, String why) {
        jdbc.sql("update quotes set sent_back_at = :at, sent_back_by = :by, sent_back_why = :why where id = :id")
                .param("at", at).param("by", by).param("why", why).param("id", quoteId).update();
    }

    public Optional<Saved> byId(long quoteId) {
        return jdbc.sql(QUOTE + "where q.id = :id").param("id", quoteId).query(QuoteRepository::saved).optional();
    }

    /** Every quote of a request, oldest first. */
    public List<Saved> ofRequest(long requestId) {
        return jdbc.sql(QUOTE + "where q.request_id = :request order by q.id").param("request", requestId)
                .query(QuoteRepository::saved).list();
    }

    /** The newest quote of a request that was sent: the price the customer has now. */
    public Optional<Saved> current(long requestId) {
        return jdbc.sql(QUOTE + "where q.request_id = :request and q.sent_at is not null order by q.id desc limit 1")
                .param("request", requestId).query(QuoteRepository::saved).optional();
    }

    /** The quote of a request that waits for the sales manager's check, if there is one. */
    public Optional<Saved> waiting(long requestId) {
        return jdbc.sql(QUOTE + """
                where q.request_id = :request and q.sent_at is null and q.sent_back_at is null
                order by q.id desc limit 1
                """)
                .param("request", requestId).query(QuoteRepository::saved).optional();
    }

    public List<Line> linesOf(long quoteId) {
        return jdbc.sql("""
                select piece, unit, how_many, price_cents from quote_lines where quote_id = :quote order by position
                """)
                .param("quote", quoteId)
                .query((rs, n) -> new Line(rs.getString("piece"), rs.getString("unit"), rs.getInt("how_many"),
                        rs.getLong("price_cents"), rs.getLong("price_cents") * rs.getInt("how_many")))
                .list();
    }

    /** The quotes that wait for the sales manager's check on requests that are still open, the longest wait first. */
    public List<Quote.ToCheck> toCheck(Long readerId) {
        return jdbc.sql("""
                select q.id, q.request_id, r.customer_id, c.first_name || ' ' || c.last_name as customer, q.total_cents,
                       q.written_by, q.written_at,
                       (select p.first_name || ' ' || p.last_name from people p where p.id = q.written_by) as written_by_name
                from quotes q
                join requests r on r.id = q.request_id
                join customers c on c.id = r.customer_id
                join statuses s on s.id = (select max(x.id) from statuses x where x.request_id = r.id)
                where q.sent_at is null and q.sent_back_at is null and s.status not in ('Finished', 'Closed')
                order by q.written_at, q.id
                """)
                .query((rs, n) -> new Quote.ToCheck(rs.getLong("id"), rs.getLong("request_id"), rs.getLong("customer_id"),
                        rs.getString("customer"), rs.getLong("total_cents"), rs.getString("written_by_name"),
                        rs.getObject("written_at", OffsetDateTime.class),
                        readerId != null && readerId == rs.getLong("written_by")))
                .list();
    }
}
