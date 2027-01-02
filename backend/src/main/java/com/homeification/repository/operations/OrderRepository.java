package com.homeification.repository.operations;

import com.homeification.model.operations.Order;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Reads and writes Operations' orders to the supplier. */
@Repository
public class OrderRepository {

    /** One kind of smart device the customer bought, from the quote they signed. */
    public record Sold(int pieceId, String pieceKey, String piece, int howMany, long priceCents) {
    }

    private static final String ORDER = """
            select o.id, o.request_id, o.ordered_at, o.arrived_at, p.first_name || ' ' || p.last_name as placed_by
            from orders o join people p on p.id = o.placed_by
            """;

    private final JdbcClient jdbc;

    public OrderRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private static Order.Saved saved(ResultSet rs, int n) throws SQLException {
        return new Order.Saved(rs.getLong("id"), rs.getLong("request_id"), rs.getObject("ordered_at", OffsetDateTime.class),
                rs.getString("placed_by"), rs.getObject("arrived_at", OffsetDateTime.class));
    }

    /** The lines of the quote the customer signed, in the quote's order. */
    public List<Sold> sold(long requestId) {
        return jdbc.sql("""
                select l.piece_id, g.key, l.piece, l.how_many, l.price_cents
                from agreements a
                join quote_lines l on l.quote_id = a.quote_id
                join price_guide g on g.id = l.piece_id
                where a.request_id = :request order by l.position
                """)
                .param("request", requestId)
                .query((rs, n) -> new Sold(rs.getInt("piece_id"), rs.getString("key"), rs.getString("piece"),
                        rs.getInt("how_many"), rs.getLong("price_cents")))
                .list();
    }

    public long add(long requestId, long placedBy, OffsetDateTime at) {
        return jdbc.sql("insert into orders (request_id, placed_by, ordered_at) values (:request, :by, :at) returning id")
                .param("request", requestId).param("by", placedBy).param("at", at).query(Long.class).single();
    }

    public void line(long orderId, int position, Integer pieceId, String pieceKey, String piece, int howMany) {
        jdbc.sql("""
                insert into order_lines (order_id, position, piece_id, piece_key, piece, how_many)
                values (:order, :position, :pieceId, :key, :piece, :many)
                """)
                .param("order", orderId).param("position", position).param("pieceId", pieceId, java.sql.Types.INTEGER)
                .param("key", pieceKey).param("piece", piece).param("many", howMany).update();
    }

    public Optional<Order.Saved> ofRequest(long requestId) {
        return jdbc.sql(ORDER + "where o.request_id = :request").param("request", requestId)
                .query(OrderRepository::saved).optional();
    }

    public Optional<Order.Saved> byId(long orderId) {
        return jdbc.sql(ORDER + "where o.id = :id").param("id", orderId).query(OrderRepository::saved).optional();
    }

    /** The orders that have not arrived yet, the oldest first, then the newest of those that have. */
    public List<Order.Saved> all() {
        return jdbc.sql(ORDER + """
                order by (o.arrived_at is not null), case when o.arrived_at is null then o.ordered_at end,
                         o.arrived_at desc, o.id
                limit 200
                """)
                .query(OrderRepository::saved).list();
    }

    public List<Order.Line> linesOf(long orderId) {
        return jdbc.sql("""
                select id, piece_key, piece, how_many, arrived from order_lines where order_id = :order order by position
                """)
                .param("order", orderId)
                .query((rs, n) -> new Order.Line(rs.getLong("id"), rs.getString("piece_key"), rs.getString("piece"),
                        rs.getInt("how_many"), rs.getInt("arrived")))
                .list();
    }

    public void arrived(long lineId, int howMany) {
        jdbc.sql("update order_lines set arrived = :many where id = :id").param("many", howMany).param("id", lineId)
                .update();
    }

    /** Everything arrived. The database refuses this while a smart device is missing. */
    public void allArrived(long orderId, OffsetDateTime at) {
        jdbc.sql("update orders set arrived_at = :at where id = :id and arrived_at is null")
                .param("at", at).param("id", orderId).update();
    }

    /** The requests whose project specialist asked for an order that is not placed yet, the longest wait first. */
    public List<Long> toPlace() {
        return jdbc.sql("""
                select p.request_id from projects p
                where p.order_asked_at is not null and p.closed_at is null
                  and not exists (select 1 from orders o where o.request_id = p.request_id)
                order by p.order_asked_at, p.id
                """)
                .query(Long.class).list();
    }
}
