package com.homeification.repository.security;

import java.time.OffsetDateTime;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Reads and writes Security's sessions. Only a fingerprint of each token is stored. */
@Repository
public class SessionRepository {

    private final JdbcClient jdbc;

    public SessionRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void start(long accountId, String tokenHash, OffsetDateTime expiresAt) {
        jdbc.sql("insert into sessions (account_id, token_hash, expires_at) values (:account, :hash, :expires)")
                .param("account", accountId).param("hash", tokenHash).param("expires", expiresAt).update();
    }

    /** The account behind a session that is still running. */
    public Optional<Long> accountOf(String tokenHash) {
        return jdbc.sql("""
                select account_id from sessions
                where token_hash = :hash and ended_at is null and expires_at > now()
                """)
                .param("hash", tokenHash).query(Long.class).optional();
    }

    public void end(String tokenHash) {
        jdbc.sql("update sessions set ended_at = now() where token_hash = :hash and ended_at is null")
                .param("hash", tokenHash).update();
    }

    /** The number of a running session, from its token's fingerprint. */
    public Optional<Long> idOf(String tokenHash) {
        return jdbc.sql("select id from sessions where token_hash = :hash and ended_at is null and expires_at > now()")
                .param("hash", tokenHash).query(Long.class).optional();
    }

    /** Who is signed in now, the newest first, at most `limit` sessions. Never the token or its fingerprint. */
    public java.util.List<com.homeification.model.security.SecurityViews.SignedIn> running(java.time.LocalDate today, int limit) {
        return jdbc.sql("""
                select s.id, s.account_id, a.email, s.created_at, s.expires_at,
                       coalesce(p.first_name || ' ' || p.last_name, c.first_name || ' ' || c.last_name) as name,
                       case when a.customer_id is null then
                           (select string_agg(r.title, ', ' order by r.title)
                            from role_assignments ra join roles r on r.id = ra.role_id
                            where ra.person_id = a.person_id
                              and ra.starts_on <= :today and (ra.ends_on is null or ra.ends_on > :today))
                       else 'Customer' end as roles
                from sessions s
                join accounts a on a.id = s.account_id
                left join people p on p.id = a.person_id
                left join customers c on c.id = a.customer_id
                where s.ended_at is null and s.expires_at > now()
                order by s.created_at desc, s.id desc
                limit :limit
                """)
                .param("today", today).param("limit", limit)
                .query((rs, n) -> new com.homeification.model.security.SecurityViews.SignedIn(rs.getLong("id"),
                        rs.getLong("account_id"), rs.getString("name"), rs.getString("email"), rs.getString("roles"),
                        rs.getObject("created_at", OffsetDateTime.class), rs.getObject("expires_at", OffsetDateTime.class),
                        false))
                .list();
    }

    /** Ends one session. The answer is the account it belonged to, or nothing when it wasn't running. */
    public Optional<Long> endById(long id) {
        return jdbc.sql("""
                update sessions set ended_at = now()
                where id = :id and ended_at is null and expires_at > now()
                returning account_id
                """)
                .param("id", id).query(Long.class).optional();
    }

    /** Ends every session of an account, so its person is signed out at once. The answer is how many. */
    public int endAllOf(long accountId) {
        return jdbc.sql("update sessions set ended_at = now() where account_id = :account and ended_at is null")
                .param("account", accountId).update();
    }

    /**
     * Removes the sessions nobody can use anymore: signed out, ended by Security, or run out.
     * Who signed in and out stays in the history. The answer is how many were removed.
     */
    public int removeEnded() {
        return jdbc.sql("delete from sessions where ended_at is not null or expires_at <= now()").update();
    }
}
