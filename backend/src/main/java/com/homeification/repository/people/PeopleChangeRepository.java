package com.homeification.repository.people;

import com.homeification.model.people.Change;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Reads and writes the changes to roles and pay that one person proposed and another decides. */
@Repository
public class PeopleChangeRepository {

    private static final String CHANGE = """
            select c.id, c.kind, c.person_id, p.first_name || ' ' || p.last_name as person,
                   c.role_id, r.title as role_title, g.level as role_level, d.key as role_department_key,
                   d.name as role_department, c.assignment_id, c.employment_type, c.hourly_pay_cents,
                   c.hours_a_week, c.to_day, c.why, c.proposed_by as proposed_by_id,
                   b.first_name || ' ' || b.last_name as proposed_by, c.proposed_at, c.state,
                   x.first_name || ' ' || x.last_name as decided_by, c.decided_at
            from people_changes c
            join people p on p.id = c.person_id
            join people b on b.id = c.proposed_by
            left join people x on x.id = c.decided_by
            left join roles r on r.id = c.role_id
            left join generic_roles g on g.id = r.generic_role_id
            left join departments d on d.id = r.department_id
            """;

    private final JdbcClient jdbc;

    public PeopleChangeRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private static Change.Saved change(ResultSet rs, int n) throws SQLException {
        return new Change.Saved(rs.getLong("id"), rs.getString("kind"), rs.getLong("person_id"), rs.getString("person"),
                (Integer) rs.getObject("role_id"), rs.getString("role_title"), (Integer) rs.getObject("role_level"),
                rs.getString("role_department_key"), rs.getString("role_department"),
                (Long) rs.getObject("assignment_id"), rs.getString("employment_type"),
                (Integer) rs.getObject("hourly_pay_cents"),
                rs.getObject("hours_a_week") == null ? null : rs.getInt("hours_a_week"),
                rs.getObject("to_day", LocalDate.class), rs.getString("why"), rs.getLong("proposed_by_id"),
                rs.getString("proposed_by"), rs.getObject("proposed_at", OffsetDateTime.class), rs.getString("state"),
                rs.getString("decided_by"), rs.getObject("decided_at", OffsetDateTime.class));
    }

    /**
     * Saves a proposal. The answer is empty when the same change waits for this person already: the
     * database keeps one of a kind waiting, so a double click proposes one.
     */
    public Optional<Long> propose(String kind, long personId, Integer roleId, Long assignmentId, String employmentType,
            Integer hourlyPayCents, Integer hoursAWeek, LocalDate toDay, String why, long by, OffsetDateTime at) {
        try {
            return Optional.of(jdbc.sql("""
                    insert into people_changes (kind, person_id, role_id, assignment_id, employment_type,
                        hourly_pay_cents, hours_a_week, to_day, why, proposed_by, proposed_at, state)
                    values (:kind, :person, :role, :assignment, :type, :pay, :hours, :to, :why, :by, :at, 'Waiting')
                    returning id
                    """)
                    .param("kind", kind).param("person", personId).param("role", roleId, Types.INTEGER)
                    .param("assignment", assignmentId, Types.BIGINT).param("type", employmentType, Types.VARCHAR)
                    .param("pay", hourlyPayCents, Types.INTEGER).param("hours", hoursAWeek, Types.SMALLINT)
                    .param("to", toDay, Types.DATE).param("why", why).param("by", by).param("at", at)
                    .query(Long.class).single());
        } catch (DuplicateKeyException e) {
            return Optional.empty();
        }
    }

    public Optional<Change.Saved> byId(long id) {
        return jdbc.sql(CHANGE + "where c.id = :id").param("id", id).query(PeopleChangeRepository::change).optional();
    }

    /** Holds a change until the work around it is done, so two people can't decide it at the same moment. */
    public Optional<Change.Saved> hold(long id) {
        if (jdbc.sql("select id from people_changes where id = :id for update").param("id", id)
                .query(Long.class).optional().isEmpty()) {
            return Optional.empty();
        }
        return byId(id);
    }

    public List<Change.Saved> waiting() {
        return jdbc.sql(CHANGE + "where c.state = 'Waiting' order by c.proposed_at, c.id")
                .query(PeopleChangeRepository::change).list();
    }

    public List<Change.Saved> waitingFor(long personId) {
        return jdbc.sql(CHANGE + "where c.state = 'Waiting' and c.person_id = :person order by c.proposed_at, c.id")
                .param("person", personId).query(PeopleChangeRepository::change).list();
    }

    /** The newest decisions. */
    public List<Change.Saved> decided(int limit) {
        return jdbc.sql(CHANGE + "where c.state <> 'Waiting' order by c.decided_at desc, c.id desc limit :limit")
                .param("limit", limit).query(PeopleChangeRepository::change).list();
    }

    public void decide(long id, boolean approved, long by, OffsetDateTime at) {
        jdbc.sql("""
                update people_changes set state = :state, decided_by = :by, decided_at = :at
                where id = :id and state = 'Waiting'
                """)
                .param("id", id).param("state", approved ? Change.APPROVED : Change.REFUSED)
                .param("by", by).param("at", at).update();
    }
}
