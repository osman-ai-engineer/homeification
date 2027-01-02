package com.homeification.repository.security;

import java.time.OffsetDateTime;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Reads and writes Security's links for choosing a password. Only a fingerprint of each link is stored. */
@Repository
public class AccountLinkRepository {

    private final JdbcClient jdbc;

    public AccountLinkRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void add(long accountId, String tokenHash, OffsetDateTime createdAt, OffsetDateTime expiresAt) {
        jdbc.sql("""
                insert into account_links (account_id, token_hash, created_at, expires_at)
                values (:account, :hash, :created, :expires)
                """)
                .param("account", accountId).param("hash", tokenHash).param("created", createdAt)
                .param("expires", expiresAt).update();
    }

    /** A new link replaces the ones before it: those that were never used stop working. */
    public void endUnused(long accountId) {
        jdbc.sql("delete from account_links where account_id = :account and used_at is null")
                .param("account", accountId).update();
    }

    public boolean works(String tokenHash, OffsetDateTime now) {
        return jdbc.sql("""
                select count(*) from account_links
                where token_hash = :hash and used_at is null and expires_at > :now
                """)
                .param("hash", tokenHash).param("now", now).query(Long.class).single() == 1;
    }

    /**
     * Uses a link, and returns its account. One statement, so of two people who press at the same
     * moment only one gets through. Nothing comes back for a link that is wrong, used or too old.
     */
    public Optional<Long> use(String tokenHash, OffsetDateTime now) {
        return jdbc.sql("""
                update account_links set used_at = :now
                where token_hash = :hash and used_at is null and expires_at > :now
                returning account_id
                """)
                .param("hash", tokenHash).param("now", now).query(Long.class).optional();
    }
}
