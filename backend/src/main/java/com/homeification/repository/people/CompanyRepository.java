package com.homeification.repository.people;

import com.homeification.model.people.DepartmentView;
import com.homeification.model.people.RoleView;
import com.homeification.model.people.TeamView;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Reads People's tables: departments, teams, roles, and who fills which role. */
@Repository
public class CompanyRepository {

    private final JdbcClient jdbc;

    public CompanyRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<DepartmentView> departments() {
        return jdbc.sql("select key, name, position from departments order by position")
                .query((rs, n) -> new DepartmentView(rs.getString("key"), rs.getString("name"), rs.getInt("position")))
                .list();
    }

    public Optional<DepartmentView> department(String key) {
        return jdbc.sql("select key, name, position from departments where key = :key")
                .param("key", key)
                .query((rs, n) -> new DepartmentView(rs.getString("key"), rs.getString("name"), rs.getInt("position")))
                .optional();
    }

    /** The title of the role that leads a department: its chief, or the founder and the CEO. */
    public String ledBy(String departmentKey) {
        List<String> titles = jdbc.sql("""
                select r.title
                from roles r
                join departments d on d.id = r.department_id
                join generic_roles g on g.id = r.generic_role_id
                where d.key = :key and r.team_id is null
                order by g.level
                """)
                .param("key", departmentKey)
                .query(String.class)
                .list();
        return String.join(", and ", titles);
    }

    public List<TeamView> teams(String departmentKey) {
        Map<String, List<String>> byTeam = new LinkedHashMap<>();
        jdbc.sql("""
                select t.name as team, r.title
                from teams t
                join departments d on d.id = t.department_id
                join roles r on r.team_id = t.id
                join generic_roles g on g.id = r.generic_role_id
                where d.key = :key
                order by t.id, g.level
                """)
                .param("key", departmentKey)
                .query(rs -> {
                    byTeam.computeIfAbsent(rs.getString("team"), k -> new ArrayList<>()).add(rs.getString("title"));
                });
        return byTeam.entrySet().stream().map(e -> new TeamView(e.getKey(), e.getValue())).toList();
    }

    /** The roles a person fills today. */
    public List<RoleView> rolesOf(long personId, java.time.LocalDate today) {
        return jdbc.sql("""
                select r.key, r.title, g.name as generic_role, t.name as team, d.name as department, d.key as department_key
                from role_assignments a
                join roles r on r.id = a.role_id
                join generic_roles g on g.id = r.generic_role_id
                join departments d on d.id = r.department_id
                left join teams t on t.id = r.team_id
                where a.person_id = :person
                  and a.starts_on <= :today
                  and (a.ends_on is null or a.ends_on > :today)
                order by g.level, r.title
                """)
                .param("person", personId).param("today", today)
                .query((rs, n) -> new RoleView(
                        rs.getString("key"), rs.getString("title"), rs.getString("generic_role"),
                        rs.getString("team"), rs.getString("department"), rs.getString("department_key")))
                .list();
    }

    public Optional<String> personName(long personId) {
        return jdbc.sql("select first_name || ' ' || last_name from people where id = :id")
                .param("id", personId).query(String.class).optional();
    }

    public Optional<Long> personIdByEmail(String workEmail) {
        return jdbc.sql("select id from people where lower(work_email) = lower(:email)")
                .param("email", workEmail).query(Long.class).optional();
    }

    public Optional<String> customerName(long customerId) {
        return jdbc.sql("select first_name || ' ' || last_name from customers where id = :id")
                .param("id", customerId).query(String.class).optional();
    }

    public Optional<Long> customerIdByEmail(String email) {
        return jdbc.sql("select id from customers where lower(email) = lower(:email)")
                .param("email", email).query(Long.class).optional();
    }
}
