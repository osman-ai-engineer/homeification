package com.homeification.repository.operations;

import com.homeification.model.operations.Job;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Reads and writes Operations' installed smart devices, and the extras of an installation. */
@Repository
public class PieceRepository {

    private static final String PIECE = """
            select i.id, i.room_id, r.name as room, i.piece_key, i.piece, i.how_many, i.controls,
                   p.first_name || ' ' || p.last_name as installed_by, i.installed_at, i.removed_at, i.removed_why
            from pieces i
            join rooms r on r.id = i.room_id
            join people p on p.id = i.installed_by
            """;

    private static final String EXTRA = """
            select e.id, e.kind, g.key, e.piece, e.how_many, e.price_cents, e.why,
                   p.first_name || ' ' || p.last_name as offered_by, e.offered_at, e.answer, e.signed_name,
                   e.signature_image, e.answered_at
            from extras e
            join price_guide g on g.id = e.piece_id
            join people p on p.id = e.offered_by
            """;

    private final JdbcClient jdbc;

    public PieceRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private static Job.Piece piece(ResultSet rs, int n) throws SQLException {
        return new Job.Piece(rs.getLong("id"), rs.getLong("room_id"), rs.getString("room"), rs.getString("piece_key"),
                rs.getString("piece"), rs.getInt("how_many"), rs.getString("controls"), rs.getString("installed_by"),
                rs.getObject("installed_at", OffsetDateTime.class), rs.getObject("removed_at", OffsetDateTime.class),
                rs.getString("removed_why"));
    }

    private static Job.Extra extra(ResultSet rs, int n) throws SQLException {
        byte[] image = rs.getBytes("signature_image");
        int howMany = rs.getInt("how_many");
        long price = rs.getLong("price_cents");
        return new Job.Extra(rs.getLong("id"), rs.getString("kind"), rs.getString("key"), rs.getString("piece"),
                howMany, price, howMany * price, rs.getString("why"), rs.getString("offered_by"),
                rs.getObject("offered_at", OffsetDateTime.class), rs.getString("answer"), rs.getString("signed_name"),
                image == null ? null : "data:image/png;base64," + Base64.getEncoder().encodeToString(image),
                rs.getObject("answered_at", OffsetDateTime.class));
    }

    // ------------------------------------------------------------------ smart devices

    public void add(long homeId, long requestId, long roomId, String pieceKey, String piece, int howMany,
            String controls, long by, OffsetDateTime at) {
        jdbc.sql("""
                insert into pieces (home_id, request_id, room_id, piece_key, piece, how_many, controls, installed_by, installed_at)
                values (:home, :request, :room, :key, :piece, :many, :controls, :by, :at)
                """)
                .param("home", homeId).param("request", requestId).param("room", roomId).param("key", pieceKey)
                .param("piece", piece).param("many", howMany).param("controls", controls).param("by", by)
                .param("at", at).update();
    }

    /** Every smart device of a request, room by room, also the ones that were taken out again. */
    public List<Job.Piece> ofRequest(long requestId) {
        return jdbc.sql(PIECE + "where i.request_id = :request order by r.outside, r.position, i.id")
                .param("request", requestId).query(PieceRepository::piece).list();
    }

    /** Takes a smart device of this request out again. The answer is false when there was none to take out. */
    public boolean remove(long requestId, long pieceId, OffsetDateTime at, String why) {
        return jdbc.sql("""
                update pieces set removed_at = :at, removed_why = :why
                where id = :id and request_id = :request and removed_at is null
                """)
                .param("at", at).param("why", why).param("id", pieceId).param("request", requestId).update() == 1;
    }

    /**
     * How many things were marked on a job so far: smart devices, smart devices taken out again, extras, calls,
     * fixes with their plans, answers on the test list, and the notes of its installation specialist.
     * The Job page sends it back with every action, so nothing is done twice.
     */
    public int changes(long requestId) {
        return jdbc.sql("""
                select (select count(*) + count(removed_at) from pieces where request_id = :request)
                     + (select count(*) from extras where request_id = :request)
                     + (select count(*) from calls where request_id = :request)
                     + (select count(*) + count(planned_at) + count(done_at) from fixes where request_id = :request)
                     + (select count(*) from test_answers a join wants w on w.id = a.want_id where w.request_id = :request)
                     + (select count(*) from notes n join requests r on r.customer_id = n.customer_id
                        where r.id = :request and n.written_by in (
                            select t.person_id from project_team t join projects p on p.id = t.project_id
                            where p.request_id = :request and t.role = 'Installation specialist'))
                """)
                .param("request", requestId).query(Integer.class).single();
    }

    // ------------------------------------------------------------------ extras

    public long addExtra(long requestId, int pieceId, String piece, long priceCents, int howMany, String kind,
            String why, Long roomId, String controls, long by, OffsetDateTime at) {
        return jdbc.sql("""
                insert into extras (request_id, piece_id, piece, price_cents, how_many, kind, why, room_id, controls,
                                    offered_by, offered_at)
                values (:request, :pieceId, :piece, :price, :many, :kind, :why, :room, :controls, :by, :at)
                returning id
                """)
                .param("room", roomId, java.sql.Types.BIGINT).param("controls", controls, java.sql.Types.VARCHAR)
                .param("request", requestId).param("pieceId", pieceId).param("piece", piece).param("price", priceCents)
                .param("many", howMany).param("kind", kind).param("why", why).param("by", by).param("at", at)
                .query(Long.class).single();
    }

    /** What the plugs we took out were for, in this room: the outlets we did not use. */
    public List<String> notUsedIn(long requestId, long roomId) {
        return jdbc.sql("""
                select controls from extras
                where request_id = :request and room_id = :room and kind = 'Taken out' and controls is not null
                """).param("request", requestId).param("room", roomId).query(String.class).list();
    }

    public List<Job.Extra> extrasOf(long requestId) {
        return jdbc.sql(EXTRA + "where e.request_id = :request order by e.id").param("request", requestId)
                .query(PieceRepository::extra).list();
    }

    /** An extra of this request, held until this piece of work is saved. */
    public Optional<Job.Extra> holdExtra(long requestId, long extraId) {
        if (jdbc.sql("select id from extras where id = :id and request_id = :request for update")
                .param("id", extraId).param("request", requestId).query(Long.class).optional().isEmpty()) {
            return Optional.empty();
        }
        return jdbc.sql(EXTRA + "where e.id = :id").param("id", extraId).query(PieceRepository::extra).optional();
    }

    public void answer(long extraId, String answer, String signedName, byte[] signature, OffsetDateTime at) {
        jdbc.sql("""
                update extras set answer = :answer, signed_name = :name, signature_image = :image, answered_at = :at
                where id = :id
                """)
                .param("answer", answer).param("name", signedName).param("image", signature, java.sql.Types.BINARY)
                .param("at", at).param("id", extraId).update();
    }
}
