package com.homeification.repository.legal;

import com.homeification.model.legal.AgreementTerms.Version;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Adds to and reads Legal and Compliance's agreement terms. A version is never changed or deleted. */
@Repository
public class AgreementTermsRepository {

    private final JdbcClient jdbc;

    public AgreementTermsRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Every version, the newest first. The one that is valid on `today` is marked. */
    public List<Version> all(LocalDate today) {
        return jdbc.sql("""
                select t.id, t.version, t.text, t.valid_from, t.written_at,
                       (select p.first_name || ' ' || p.last_name from people p where p.id = t.written_by) as written_by,
                       t.id = (select x.id from agreement_terms x where x.valid_from <= :today
                               order by x.valid_from desc limit 1) as current
                from agreement_terms t order by t.version desc
                """)
                .param("today", today)
                .query((rs, n) -> new Version(rs.getInt("id"), rs.getInt("version"), rs.getString("text"),
                        rs.getObject("valid_from", LocalDate.class), rs.getString("written_by"),
                        rs.getObject("written_at", OffsetDateTime.class), rs.getBoolean("current")))
                .list();
    }

    /** The version a customer signs on this day: the newest one that is valid by then. */
    public Optional<Version> validOn(LocalDate today) {
        return all(today).stream().filter(Version::current).findFirst();
    }

    /** Makes everyone who adds a version go one after the other, so two can never get the same number. */
    public void holdAll() {
        jdbc.sql("lock table agreement_terms in share row exclusive mode").update();
    }

    public void add(int version, String text, LocalDate validFrom, Long writtenBy, OffsetDateTime writtenAt) {
        jdbc.sql("""
                insert into agreement_terms (version, text, valid_from, written_by, written_at)
                values (:version, :text, :from, :by, :at)
                """)
                .param("version", version).param("text", text).param("from", validFrom)
                .param("by", writtenBy, java.sql.Types.BIGINT).param("at", writtenAt).update();
    }

    public boolean isEmpty() {
        return jdbc.sql("select count(*) from agreement_terms").query(Integer.class).single() == 0;
    }
}
