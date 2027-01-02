package com.homeification.repository.shared;

import com.homeification.model.shared.StatusRow;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Adds to and reads the statuses of a request. Rows are never changed or deleted. */
@Repository
public class StatusRepository {

    /** Who had a request at one status, as a name and the roles that person fills. */
    public static final String WHO_HAS_IT = whoIs("s.who_has_it");

    private final JdbcClient jdbc;

    public StatusRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * A person as a name and the roles they fill. `column` holds the person's number. When no single
     * person has the request, it is the department that has it (from the status `s`), or "Nobody yet".
     * Used wherever a page shows who has something.
     */
    public static String whoIs(String column) {
        return """
                coalesce((select p.first_name || ' ' || p.last_name || coalesce(', ' || (
                              select string_agg(r.title, ', ' order by r.title)
                              from role_assignments ra join roles r on r.id = ra.role_id
                              where ra.person_id = p.id and ra.ends_on is null), '')
                          from people p where p.id = %s), s.department, 'Nobody yet')
                """.formatted(column);
    }

    /** Adds a status. `department` is the department that has the request while no single person has it. */
    public void add(long requestId, String status, OffsetDateTime since, Long whoHasIt, String department,
            String waitingFor, String reason) {
        jdbc.sql("""
                insert into statuses (request_id, status, since, who_has_it, department, waiting_for, reason)
                values (:request, :status, :since, :who, :department, :waiting, :reason)
                """)
                .param("request", requestId).param("status", status).param("since", since)
                .param("who", whoHasIt).param("department", whoHasIt == null ? department : null)
                .param("waiting", waitingFor).param("reason", reason)
                .update();
    }

    /** The department that has a request now, when its newest status says so. */
    public java.util.Optional<String> departmentOf(long requestId) {
        return jdbc.sql("select department from statuses where request_id = :request order by id desc limit 1")
                .param("request", requestId)
                .query((rs, n) -> java.util.Optional.ofNullable(rs.getString("department"))).optional()
                .flatMap(found -> found);
    }

    public List<StatusRow> ofRequest(long requestId) {
        return jdbc.sql("select s.id, s.status, s.since, s.waiting_for, s.reason, " + WHO_HAS_IT + """
                 as who
                from statuses s where s.request_id = :request order by s.id
                """)
                .param("request", requestId)
                .query((rs, n) -> new StatusRow(rs.getLong("id"), rs.getString("status"),
                        rs.getObject("since", OffsetDateTime.class), rs.getString("who"),
                        rs.getString("waiting_for"), rs.getString("reason"), null))
                .list();
    }
}
