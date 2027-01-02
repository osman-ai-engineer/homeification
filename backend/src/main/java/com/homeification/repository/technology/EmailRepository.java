package com.homeification.repository.technology;

import com.homeification.model.technology.Email;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Reads and writes Technology's test inbox. */
@Repository
public class EmailRepository {

    private static final String EMAIL = """
            select e.id, e.request_id, e.kind, e.address, e.subject, e.body, e.link, e.sent_at,
                   p.first_name || ' ' || p.last_name as picture_of, p.avatar
            from emails e left join people p on p.id = e.photo_of
            """;

    private final JdbcClient jdbc;

    public EmailRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private static Email email(ResultSet rs, int n) throws SQLException {
        String pictureOf = rs.getString("picture_of");
        return new Email(rs.getLong("id"), (Long) rs.getObject("request_id"), rs.getString("kind"),
                rs.getString("address"), rs.getString("subject"), rs.getString("body"), rs.getString("link"),
                rs.getObject("sent_at", OffsetDateTime.class),
                pictureOf == null ? null : new Email.Picture(pictureOf, rs.getString("avatar")));
    }

    /**
     * Saves an email. With `about`, the same kind of email about the same thing is saved only once.
     * `pictureOf` is the person whose drawn picture the email shows, if it shows one.
     */
    public boolean add(Long customerId, Long requestId, String kind, String about, String address,
            String subject, String body, String link, OffsetDateTime sentAt, Long pictureOf) {
        return jdbc.sql("""
                insert into emails (customer_id, request_id, kind, about, address, subject, body, link, sent_at, photo_of)
                values (:customer, :request, :kind, :about, :address, :subject, :body, :link, :sent, :picture)
                on conflict (kind, about) do nothing
                """)
                .param("customer", customerId).param("request", requestId).param("kind", kind)
                .param("about", about).param("address", address).param("subject", subject)
                .param("body", body).param("link", link).param("sent", sentAt).param("picture", pictureOf)
                .update() == 1;
    }

    /** When an email of this kind about this thing went out, or nothing if it never did. */
    public Optional<OffsetDateTime> sentAt(String kind, String about) {
        return jdbc.sql("select sent_at from emails where kind = :kind and about = :about")
                .param("kind", kind).param("about", about).query(OffsetDateTime.class).optional();
    }

    public List<Email> ofCustomer(long customerId) {
        return jdbc.sql(EMAIL + "where e.customer_id = :customer order by e.sent_at, e.id")
                .param("customer", customerId).query(EmailRepository::email).list();
    }

    /** The newest emails first, for the test inbox. */
    public List<Email> newest(int limit) {
        return jdbc.sql(EMAIL + "order by e.sent_at desc, e.id desc limit :limit")
                .param("limit", limit).query(EmailRepository::email).list();
    }
}
