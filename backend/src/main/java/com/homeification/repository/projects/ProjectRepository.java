package com.homeification.repository.projects;

import com.homeification.model.projects.NewProject;
import com.homeification.model.projects.Project;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Reads and writes Project Management's projects, their people, and their risks and problems. */
@Repository
public class ProjectRepository {

    /** Someone on a project's team, as the rules need them. `day` is the day they install. */
    public record Member(long teamId, long projectId, long requestId, long personId, String name, String role,
            String avatar, LocalDate day) {
    }

    private static final String PROJECT = """
            select p.id, p.request_id, p.run_by, w.first_name || ' ' || w.last_name as run_by_name, p.started_at,
                   p.closed_at, p.order_asked_at,
                   (select a.first_name || ' ' || a.last_name from people a where a.id = p.order_asked_by) as asked_by,
                   p.team_asked_at,
                   (select a.first_name || ' ' || a.last_name from people a where a.id = p.team_asked_by) as team_asked_by
            from projects p join people w on w.id = p.run_by
            """;

    private static final String MEMBER = """
            select t.id, t.project_id, p.request_id, t.person_id, w.first_name || ' ' || w.last_name as name, t.role,
                   w.avatar, t.day
            from project_team t
            join projects p on p.id = t.project_id
            join people w on w.id = t.person_id
            """;

    private final JdbcClient jdbc;

    public ProjectRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private static Project.Saved saved(ResultSet rs, int n) throws SQLException {
        return new Project.Saved(rs.getLong("id"), rs.getLong("request_id"), rs.getLong("run_by"),
                rs.getString("run_by_name"), rs.getObject("started_at", OffsetDateTime.class),
                rs.getObject("closed_at", OffsetDateTime.class), rs.getObject("order_asked_at", OffsetDateTime.class),
                rs.getString("asked_by"), rs.getObject("team_asked_at", OffsetDateTime.class),
                rs.getString("team_asked_by"));
    }

    private static Member member(ResultSet rs, int n) throws SQLException {
        return new Member(rs.getLong("id"), rs.getLong("project_id"), rs.getLong("request_id"), rs.getLong("person_id"),
                rs.getString("name"), rs.getString("role"), rs.getString("avatar"), rs.getObject("day", LocalDate.class));
    }

    /** The requests in "Signed and paid" that no project specialist has taken yet, the longest wait first. */
    public List<NewProject> newOnes() {
        return jdbc.sql("""
                select r.id, r.customer_id, c.first_name || ' ' || c.last_name as customer, h.address, h.zip_code,
                       s.since, i.day, q.total_cents,
                       (select coalesce(sum(m.amount_cents), 0) from payments m
                        where m.request_id = r.id and m.worked and m.what_for <> 'Visit') as paid_cents
                from requests r
                join customers c on c.id = r.customer_id
                join homes h on h.id = r.home_id
                join statuses s on s.id = (select max(x.id) from statuses x where x.request_id = r.id)
                join agreements a on a.request_id = r.id
                join quotes q on q.id = a.quote_id
                join installations i on i.id = a.installation_id
                where s.status = 'Signed and paid'
                  and not exists (select 1 from projects p where p.request_id = r.id)
                order by s.since, r.id
                """)
                .query((rs, n) -> new NewProject(rs.getLong("id"), rs.getLong("customer_id"), rs.getString("customer"),
                        rs.getString("address"), rs.getString("zip_code"), rs.getObject("since", OffsetDateTime.class),
                        rs.getObject("day", LocalDate.class), rs.getLong("total_cents"), rs.getLong("paid_cents")))
                .list();
    }

    public long add(long requestId, long runBy, OffsetDateTime at) {
        return jdbc.sql("insert into projects (request_id, run_by, started_at) values (:request, :by, :at) returning id")
                .param("request", requestId).param("by", runBy).param("at", at).query(Long.class).single();
    }

    public Optional<Project.Saved> ofRequest(long requestId) {
        return jdbc.sql(PROJECT + "where p.request_id = :request").param("request", requestId)
                .query(ProjectRepository::saved).optional();
    }

    /** The projects that are not closed, the nearest installation first. */
    public List<Project.Saved> open() {
        return jdbc.sql(PROJECT + """
                where p.closed_at is null
                order by (select i.day from installations i where i.request_id = p.request_id and i.freed_at is null), p.id
                """)
                .query(ProjectRepository::saved).list();
    }

    public void runBy(long projectId, long personId) {
        jdbc.sql("update projects set run_by = :person where id = :id").param("person", personId).param("id", projectId)
                .update();
    }

    public void orderAsked(long projectId, long by, OffsetDateTime at) {
        jdbc.sql("update projects set order_asked_at = :at, order_asked_by = :by where id = :id")
                .param("at", at).param("by", by).param("id", projectId).update();
    }

    public void teamAsked(long projectId, long by, OffsetDateTime at) {
        jdbc.sql("update projects set team_asked_at = :at, team_asked_by = :by where id = :id")
                .param("at", at).param("by", by).param("id", projectId).update();
    }

    /** Whether a project ever had a risk or problem with exactly these words, open or solved. */
    public boolean hadIssue(long projectId, String what) {
        return jdbc.sql("select exists (select 1 from project_issues where project_id = :project and what = :what)")
                .param("project", projectId).param("what", what).query(Boolean.class).single();
    }

    /** Closes the project of a request, if it has one, and lets its team go. Safe to do twice. */
    public void close(long requestId, OffsetDateTime at) {
        jdbc.sql("""
                update project_team set removed_at = :at
                where removed_at is null and day is not null
                  and project_id in (select id from projects where request_id = :request)
                """)
                .param("at", at).param("request", requestId).update();
        jdbc.sql("update projects set closed_at = :at where request_id = :request and closed_at is null")
                .param("at", at).param("request", requestId).update();
    }

    /**
     * The project specialist closes a finished project. Its team stays on it: they are the people who
     * installed the home, and the record keeps saying so.
     */
    public void closeFinished(long requestId, OffsetDateTime at, long by) {
        jdbc.sql("update projects set closed_at = :at, closed_by = :by where request_id = :request and closed_at is null")
                .param("at", at).param("by", by).param("request", requestId).update();
    }

    // ------------------------------------------------------------------ the people of a project

    /** Everyone on a project now: the project specialist first, then the installation specialist, then the installer. */
    public List<Member> team(long projectId) {
        return jdbc.sql(MEMBER + """
                where t.project_id = :project and t.removed_at is null
                order by case t.role when 'Project specialist' then 1 when 'Installation specialist' then 2 else 3 end, t.id
                """)
                .param("project", projectId).query(ProjectRepository::member).list();
    }

    /** The installations a person is on, on one day. */
    public List<Member> installingOn(long personId, LocalDate day) {
        return jdbc.sql(MEMBER + "where t.person_id = :person and t.day = :day and t.removed_at is null")
                .param("person", personId).param("day", day).query(ProjectRepository::member).list();
    }

    /** The installations a person is on, from one day on, the nearest first. */
    public List<Member> installingFrom(long personId, LocalDate from) {
        return jdbc.sql(MEMBER + """
                where t.person_id = :person and t.day >= :from and t.removed_at is null and p.closed_at is null
                order by t.day, t.id
                """)
                .param("person", personId).param("from", from).query(ProjectRepository::member).list();
    }

    /** The installations a person was on before a day, in projects that are still open. */
    public List<Member> installedBefore(long personId, LocalDate before) {
        return jdbc.sql(MEMBER + """
                where t.person_id = :person and t.day < :before and t.removed_at is null and p.closed_at is null
                order by t.day, t.id
                """)
                .param("person", personId).param("before", before).query(ProjectRepository::member).list();
    }

    /**
     * The homes a person installed where a ticket's fix is still open. The project is closed by then,
     * so the job would be on nobody's list.
     */
    public List<Member> withTicketFix(long personId) {
        return jdbc.sql(MEMBER + """
                where t.person_id = :person and t.day is not null and t.removed_at is null
                  and exists (select 1 from fixes f
                              where f.request_id = p.request_id and f.ticket_id is not null and f.done_at is null)
                order by t.day, t.id
                """)
                .param("person", personId).query(ProjectRepository::member).list();
    }

    public void addToTeam(long projectId, long personId, String role, LocalDate day, Long by, OffsetDateTime at) {
        jdbc.sql("""
                insert into project_team (project_id, person_id, role, day, added_by, added_at)
                values (:project, :person, :role, :day, :by, :at)
                """)
                .param("project", projectId).param("person", personId).param("role", role)
                .param("day", day, java.sql.Types.DATE).param("by", by, java.sql.Types.BIGINT).param("at", at).update();
    }

    public void removeFromTeam(long teamId, OffsetDateTime at) {
        jdbc.sql("update project_team set removed_at = :at where id = :id and removed_at is null")
                .param("at", at).param("id", teamId).update();
    }

    // ------------------------------------------------------------------ risks and problems

    public List<Project.Issue> issues(long projectId) {
        return jdbc.sql("""
                select i.id, i.kind, i.what, i.what_we_do, i.state, i.added_at, i.solved_at,
                       coalesce((select a.first_name || ' ' || a.last_name from people a where a.id = i.added_by),
                                'Homeification') as added_by,
                       (select a.first_name || ' ' || a.last_name from people a where a.id = i.solved_by) as solved_by
                from project_issues i where i.project_id = :project
                order by (i.state = 'Solved'), i.id
                """)
                .param("project", projectId)
                .query((rs, n) -> new Project.Issue(rs.getLong("id"), rs.getString("kind"), rs.getString("what"),
                        rs.getString("what_we_do"), rs.getString("state"), rs.getString("added_by"),
                        rs.getObject("added_at", OffsetDateTime.class), rs.getString("solved_by"),
                        rs.getObject("solved_at", OffsetDateTime.class)))
                .list();
    }

    public void addIssue(long projectId, String kind, String what, String whatWeDo, Long by, OffsetDateTime at) {
        jdbc.sql("""
                insert into project_issues (project_id, kind, what, what_we_do, added_by, added_at)
                values (:project, :kind, :what, :do, :by, :at)
                """)
                .param("project", projectId).param("kind", kind).param("what", what).param("do", whatWeDo)
                .param("by", by, java.sql.Types.BIGINT).param("at", at).update();
    }

    /** Marks an open risk or problem of this project as solved. The answer is false when there was none to solve. */
    public boolean solveIssue(long projectId, long issueId, long by, OffsetDateTime at) {
        return jdbc.sql("""
                update project_issues set state = 'Solved', solved_by = :by, solved_at = :at
                where id = :id and project_id = :project and state = 'Open'
                """)
                .param("by", by).param("at", at).param("id", issueId).param("project", projectId).update() == 1;
    }
}
