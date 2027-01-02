package com.homeification.repository.sales;

import java.time.OffsetDateTime;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Adds and reads Sales and Marketing's signed agreements. The database refuses every change to one. */
@Repository
public class AgreementRepository {

    /** A signed agreement as it was saved. The signature is a typed name, a small PNG picture, or both. */
    public record Saved(long id, long requestId, long quoteId, int termsVersion, String text, String signedName,
            byte[] signatureImage, OffsetDateTime signedAt, long paymentId, long installationId) {
    }

    private final JdbcClient jdbc;

    public AgreementRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public long add(long requestId, long quoteId, int termsId, String text, String signedName, byte[] signatureImage,
            OffsetDateTime signedAt, long paymentId, long installationId) {
        return jdbc.sql("""
                insert into agreements (request_id, quote_id, terms_id, text, signed_name, signature_image, signed_at,
                                        payment_id, installation_id)
                values (:request, :quote, :terms, :text, :name, :image, :at, :payment, :installation)
                returning id
                """)
                .param("request", requestId).param("quote", quoteId).param("terms", termsId).param("text", text)
                .param("name", signedName).param("image", signatureImage, java.sql.Types.BINARY).param("at", signedAt)
                .param("payment", paymentId).param("installation", installationId).query(Long.class).single();
    }

    public Optional<Saved> ofRequest(long requestId) {
        return jdbc.sql("""
                select a.id, a.request_id, a.quote_id, t.version, a.text, a.signed_name, a.signature_image, a.signed_at,
                       a.payment_id, a.installation_id
                from agreements a join agreement_terms t on t.id = a.terms_id
                where a.request_id = :request
                """)
                .param("request", requestId)
                .query((rs, n) -> new Saved(rs.getLong("id"), rs.getLong("request_id"), rs.getLong("quote_id"),
                        rs.getInt("version"), rs.getString("text"), rs.getString("signed_name"),
                        rs.getBytes("signature_image"), rs.getObject("signed_at", OffsetDateTime.class),
                        rs.getLong("payment_id"), rs.getLong("installation_id")))
                .optional();
    }
}
