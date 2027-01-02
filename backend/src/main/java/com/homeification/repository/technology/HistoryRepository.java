package com.homeification.repository.technology;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Adds to Technology's history of who did what. Rows are never changed or deleted. */
@Repository
public class HistoryRepository {

    private final JdbcClient jdbc;

    public HistoryRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void add(Long accountId, String who, String roleTitle, String what, String record) {
        jdbc.sql("""
                insert into history (account_id, who, role_title, what, record)
                values (:account, :who, :role, :what, :record)
                """)
                .param("account", accountId).param("who", who).param("role", roleTitle)
                .param("what", what).param("record", record).update();
    }

    private static final String FILTERS = """
            where (cast(:who as text) is null or h.who ilike :who escape '\\')
              and (cast(:role as text) is null or h.role_title ilike :role escape '\\')
              and (cast(:what as text) is null or h.what ilike :what escape '\\')
              and (cast(:from as timestamptz) is null or (h.happened_at >= :from and h.happened_at < :to))
              and (not :refused or h.what ilike '%refused%')
            """;

    /** How many lines the filters find. Each filter may be empty. */
    public long count(String who, String role, String what, java.time.OffsetDateTime from, java.time.OffsetDateTime to,
            boolean refusedOnly) {
        return jdbc.sql("select count(*) from history h " + FILTERS)
                .param("who", like(who), java.sql.Types.VARCHAR).param("role", like(role), java.sql.Types.VARCHAR)
                .param("what", like(what), java.sql.Types.VARCHAR)
                .param("from", from, java.sql.Types.TIMESTAMP_WITH_TIMEZONE)
                .param("to", to, java.sql.Types.TIMESTAMP_WITH_TIMEZONE)
                .param("refused", refusedOnly)
                .query(Long.class).single();
    }

    /** One page of the lines the filters find, the newest first. */
    public java.util.List<com.homeification.model.security.SecurityViews.HistoryLine> page(String who, String role,
            String what, java.time.OffsetDateTime from, java.time.OffsetDateTime to, boolean refusedOnly, int size,
            long skip) {
        return jdbc.sql("""
                select h.id, h.happened_at, h.who, h.role_title, h.what, h.record, (h.what ilike '%refused%') as refused
                from history h
                """ + FILTERS + " order by h.id desc limit :size offset :skip")
                .param("who", like(who), java.sql.Types.VARCHAR).param("role", like(role), java.sql.Types.VARCHAR)
                .param("what", like(what), java.sql.Types.VARCHAR)
                .param("from", from, java.sql.Types.TIMESTAMP_WITH_TIMEZONE)
                .param("to", to, java.sql.Types.TIMESTAMP_WITH_TIMEZONE)
                .param("refused", refusedOnly).param("size", size).param("skip", skip)
                .query((rs, n) -> new com.homeification.model.security.SecurityViews.HistoryLine(rs.getLong("id"),
                        rs.getObject("happened_at", java.time.OffsetDateTime.class), rs.getString("who"),
                        rs.getString("role_title"), rs.getString("what"), rs.getString("record"),
                        rs.getBoolean("refused")))
                .list();
    }

    /** Typed words as a pattern that finds them anywhere, with nothing in them read as a wildcard. */
    private static String like(String typed) {
        if (typed == null) {
            return null;
        }
        return "%" + typed.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
    }
}
