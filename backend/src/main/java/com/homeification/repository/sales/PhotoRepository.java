package com.homeification.repository.sales;

import com.homeification.model.sales.HomeCheck.CheckPhoto;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Reads and writes Sales and Marketing's photos and documents. The files themselves are kept in the database. */
@Repository
public class PhotoRepository {

    /** A file as it is served: whose it is, what it is, and its bytes. */
    public record Stored(long id, long requestId, long customerId, String fileName, String contentType, byte[] content) {
    }

    private static final String PHOTO = """
            select f.id, f.kind, f.room_id, f.file_name, f.content_type, octet_length(f.content) as size_bytes,
                   f.sent_at, f.asked_again, f.unsafe,
                   (select m.name from rooms m where m.id = f.room_id) as room,
                   coalesce((select p.first_name || ' ' || p.last_name from people p where p.id = f.sent_by),
                            'The customer') as sent_by
            from photos f
            """;

    private final JdbcClient jdbc;

    public PhotoRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public long add(long requestId, Long roomId, String kind, String fileName, String contentType, byte[] content,
            OffsetDateTime sentAt, Long sentBy) {
        return jdbc.sql("""
                insert into photos (request_id, room_id, kind, file_name, content_type, content, sent_at, sent_by)
                values (:request, :room, :kind, :name, :type, :content, :at, :by)
                returning id
                """)
                .param("request", requestId).param("room", roomId, java.sql.Types.BIGINT).param("kind", kind)
                .param("name", fileName).param("type", contentType).param("content", content).param("at", sentAt)
                .param("by", sentBy, java.sql.Types.BIGINT).query(Long.class).single();
    }

    /** A request's photos and documents, oldest first, without their files. The address is filled in by the service. */
    public List<CheckPhoto> ofRequest(long requestId) {
        return jdbc.sql(PHOTO + "where f.request_id = :request order by f.id")
                .param("request", requestId)
                .query((rs, n) -> new CheckPhoto(rs.getLong("id"), rs.getString("kind"), (Long) rs.getObject("room_id"),
                        rs.getString("room"), rs.getString("file_name"), rs.getString("content_type"),
                        rs.getLong("size_bytes"), rs.getObject("sent_at", OffsetDateTime.class),
                        rs.getString("sent_by"), rs.getString("asked_again"), rs.getBoolean("unsafe"), null))
                .list();
    }

    public int count(long requestId) {
        return jdbc.sql("select count(*) from photos where request_id = :request").param("request", requestId)
                .query(Integer.class).single();
    }

    /** How many photos of one kind a request has that we did not ask for again. */
    public int countGood(long requestId, String kind) {
        return jdbc.sql("""
                select count(*) from photos
                where request_id = :request and kind = :kind and asked_again is null and not unsafe
                """)
                .param("request", requestId).param("kind", kind).query(Integer.class).single();
    }

    /** The request a photo belongs to, or nothing if there is no such photo. */
    public Optional<Long> requestOf(long photoId) {
        return jdbc.sql("select request_id from photos where id = :id").param("id", photoId).query(Long.class).optional();
    }

    /** The file itself, with the customer it belongs to. */
    public Optional<Stored> file(long photoId) {
        return jdbc.sql("""
                select f.id, f.request_id, r.customer_id, f.file_name, f.content_type, f.content
                from photos f join requests r on r.id = f.request_id
                where f.id = :id
                """)
                .param("id", photoId)
                .query((rs, n) -> new Stored(rs.getLong("id"), rs.getLong("request_id"), rs.getLong("customer_id"),
                        rs.getString("file_name"), rs.getString("content_type"), rs.getBytes("content")))
                .optional();
    }

    public boolean remove(long requestId, long photoId) {
        return jdbc.sql("delete from photos where id = :id and request_id = :request")
                .param("id", photoId).param("request", requestId).update() == 1;
    }

    public void askAgain(long photoId, String what) {
        jdbc.sql("update photos set asked_again = :what where id = :id").param("what", what).param("id", photoId).update();
    }

    public void unsafe(long photoId) {
        jdbc.sql("update photos set unsafe = true where id = :id").param("id", photoId).update();
    }
}
