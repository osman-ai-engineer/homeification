package com.homeification.repository.security;

import com.homeification.model.security.SecurityViews.Incident;
import com.homeification.model.security.SecurityViews.RoleAccess;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Reads and writes Security's incidents, and reads what each role may do. */
@Repository
public class IncidentRepository {

    private final JdbcClient jdbc;

    public IncidentRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Every incident: the open ones first, then the newest. */
    public List<Incident> all() {
        return jdbc.sql("""
                select i.id, i.what_happened, i.happened_at, i.what_we_did, i.entered_at, i.closed_at,
                       i.entered_by_name as entered_by, i.closed_by_name as closed_by
                from incidents i
                order by (i.closed_at is not null), i.happened_at desc, i.id desc
                """)
                .query((rs, n) -> new Incident(rs.getLong("id"), rs.getString("what_happened"),
                        rs.getObject("happened_at", OffsetDateTime.class), rs.getString("what_we_did"),
                        rs.getString("entered_by"), rs.getObject("entered_at", OffsetDateTime.class),
                        rs.getString("closed_by"), rs.getObject("closed_at", OffsetDateTime.class)))
                .list();
    }

    /**
     * Holds the list until this piece of work is saved, so of two people who enter an incident in the
     * same moment the second one counts the first one's too. Reading the list goes on meanwhile.
     */
    public void hold() {
        jdbc.sql("lock table incidents in share row exclusive mode").update();
    }

    public long count() {
        return jdbc.sql("select count(*) from incidents").query(Long.class).single();
    }

    public void add(String whatHappened, OffsetDateTime happenedAt, String whatWeDid, Long by, String name,
            OffsetDateTime at) {
        jdbc.sql("""
                insert into incidents (what_happened, happened_at, what_we_did, entered_by, entered_by_name, entered_at)
                values (:what, :happened, :did, :by, :name, :at)
                """)
                .param("what", whatHappened).param("happened", happenedAt)
                .param("did", whatWeDid, java.sql.Types.VARCHAR).param("by", by, java.sql.Types.BIGINT)
                .param("name", name).param("at", at).update();
    }

    /** Closes an open incident with what we did. The answer is false when it was closed already, or doesn't exist. */
    public boolean close(long id, String whatWeDid, Long by, String name, OffsetDateTime at) {
        return jdbc.sql("""
                update incidents set what_we_did = :did, closed_by = :by, closed_by_name = :name, closed_at = :at
                where id = :id and closed_at is null
                """)
                .param("id", id).param("did", whatWeDid).param("by", by, java.sql.Types.BIGINT).param("name", name)
                .param("at", at).update() == 1;
    }

    public boolean exists(long id) {
        return jdbc.sql("select count(*) from incidents where id = :id").param("id", id).query(Long.class).single() == 1;
    }

    /** Every role with its permissions, in the order of the departments. A role with none is listed too. */
    public List<RoleAccess> whoMayDoWhat() {
        Map<String, RoleAccess> roles = new LinkedHashMap<>();
        jdbc.sql("""
                select r.title, d.name as department, t.name as team, x.permission
                from roles r
                join departments d on d.id = r.department_id
                join generic_roles g on g.id = r.generic_role_id
                left join teams t on t.id = r.team_id
                left join role_access x on x.role_id = r.id
                order by d.position, t.id nulls first, g.level, r.id, x.permission
                """)
                .query(rs -> {
                    RoleAccess role = roles.computeIfAbsent(rs.getString("title"), title -> {
                        try {
                            return new RoleAccess(title, rs.getString("department"), rs.getString("team"), new ArrayList<>());
                        } catch (java.sql.SQLException e) {
                            throw new IllegalStateException(e);
                        }
                    });
                    if (rs.getString("permission") != null) {
                        role.permissions().add(rs.getString("permission"));
                    }
                });
        return List.copyOf(roles.values());
    }
}
