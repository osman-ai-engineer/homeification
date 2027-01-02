package com.homeification.repository.people;

import com.homeification.model.people.Company;
import com.homeification.model.people.DayAway;
import com.homeification.model.people.Person;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Reads People's records of the people who work here: who fills each role, each person's steps,
 * their private details, their employment and their training. The private parts have their own
 * methods, so nothing private is read by a query that serves everyone.
 */
@Repository
public class PeopleRepository {

    /** A role assignment that counts on one day: it started, and it didn't end yet. `ends_on` is the day it ended. */
    public static final String FILLS_ON = " a.starts_on <= :today and (a.ends_on is null or a.ends_on > :today) ";

    private final JdbcClient jdbc;

    public PeopleRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Every role of the company with who fills it on this day, in the order of the departments. */
    public Company company(LocalDate today) {
        record Line(String departmentKey, String department, String team, String title, String genericRole,
                Long personId, String person) {
        }
        List<Line> lines = jdbc.sql("""
                select d.key as department_key, d.name as department, t.name as team, r.title, g.name as generic_role,
                       p.id as person_id, p.first_name || ' ' || p.last_name as person
                from roles r
                join departments d on d.id = r.department_id
                join generic_roles g on g.id = r.generic_role_id
                left join teams t on t.id = r.team_id
                left join role_assignments a on a.role_id = r.id and""" + FILLS_ON + """
                left join people p on p.id = a.person_id
                order by d.position, t.id nulls first, g.level, r.id, person
                """)
                .param("today", today)
                .query((rs, n) -> new Line(rs.getString("department_key"), rs.getString("department"),
                        rs.getString("team"), rs.getString("title"), rs.getString("generic_role"),
                        (Long) rs.getObject("person_id"), rs.getString("person")))
                .list();

        Map<String, Integer> headcount = new LinkedHashMap<>();
        jdbc.sql("""
                select d.key, count(distinct a.person_id) as people
                from departments d
                left join roles r on r.department_id = d.id
                left join role_assignments a on a.role_id = r.id and""" + FILLS_ON + """
                group by d.key
                """)
                .param("today", today)
                .query(rs -> {
                    headcount.put(rs.getString("key"), rs.getInt("people"));
                });
        int everyone = jdbc.sql("select count(distinct a.person_id) from role_assignments a where" + FILLS_ON)
                .param("today", today).query(Integer.class).single();

        // Department, then team (the leaders have none), then role: each keeps the order of the query.
        Map<String, String> names = new LinkedHashMap<>();
        Map<String, Map<String, Map<String, Company.Seat>>> byDepartment = new LinkedHashMap<>();
        for (Line line : lines) {
            names.put(line.departmentKey(), line.department());
            Company.Seat seat = byDepartment.computeIfAbsent(line.departmentKey(), k -> new LinkedHashMap<>())
                    .computeIfAbsent(line.team() == null ? "" : line.team(), k -> new LinkedHashMap<>())
                    .computeIfAbsent(line.title(), k -> new Company.Seat(line.title(), line.genericRole(), new ArrayList<>()));
            if (line.personId() != null) {
                seat.people().add(new Company.Filler(line.personId(), line.person()));
            }
        }
        List<Company.Department> departments = new ArrayList<>();
        byDepartment.forEach((key, teams) -> {
            List<Company.Seat> leaders = new ArrayList<>();
            List<Company.Team> itsTeams = new ArrayList<>();
            teams.forEach((team, seats) -> {
                if (team.isEmpty()) {
                    leaders.addAll(seats.values());
                } else {
                    itsTeams.add(new Company.Team(team, List.copyOf(seats.values())));
                }
            });
            departments.add(new Company.Department(key, names.get(key), headcount.getOrDefault(key, 0), leaders, itsTeams));
        });
        return new Company(everyone, departments);
    }

    private static final String CARD = """
            select p.id, p.first_name || ' ' || p.last_name as name, p.work_email, p.avatar,
                   string_agg(r.title, ', ' order by g.level, r.title) as roles,
                   string_agg(distinct d.name, ', ') as departments
            from people p
            join role_assignments a on a.person_id = p.id and""" + FILLS_ON + """
            join roles r on r.id = a.role_id
            join generic_roles g on g.id = r.generic_role_id
            join departments d on d.id = r.department_id
            """;

    /** "Who is who": everyone who fills a role on this day, by name. Only what everyone may see. */
    public List<Person.Card> directory(LocalDate today) {
        return jdbc.sql(CARD + "group by p.id order by name, p.id")
                .param("today", today)
                .query((rs, n) -> new Person.Card(rs.getLong("id"), rs.getString("name"), rs.getString("work_email"),
                        rs.getString("roles"), rs.getString("departments"), rs.getString("avatar")))
                .list();
    }

    /** A person's name, work email and picture. Nothing private. */
    public Optional<Person.Card> card(long personId) {
        return jdbc.sql("""
                select p.id, p.first_name || ' ' || p.last_name as name, p.work_email, p.avatar
                from people p where p.id = :id
                """)
                .param("id", personId)
                .query((rs, n) -> new Person.Card(rs.getLong("id"), rs.getString("name"), rs.getString("work_email"),
                        null, null, rs.getString("avatar")))
                .optional();
    }

    /** Every step of a person's roles, the newest first. The service adds the next step of the ladder. */
    public List<Person.RoleStep> steps(long personId, LocalDate today) {
        return jdbc.sql("""
                select a.id, r.id as role_id, r.title, d.name as department, a.starts_on, a.ends_on,
                       b.first_name || ' ' || b.last_name as approved_by,
                       (""" + FILLS_ON + """
                       ) as now
                from role_assignments a
                join roles r on r.id = a.role_id
                join departments d on d.id = r.department_id
                left join people b on b.id = a.approved_by
                where a.person_id = :person
                order by a.starts_on desc, a.id desc
                """)
                .param("person", personId).param("today", today)
                .query((rs, n) -> new Person.RoleStep(rs.getLong("id"), rs.getInt("role_id"), rs.getString("title"),
                        rs.getString("department"), rs.getObject("starts_on", LocalDate.class),
                        rs.getObject("ends_on", LocalDate.class), rs.getString("approved_by"), rs.getBoolean("now"), null))
                .list();
    }

    public List<Person.Trained> training(long personId) {
        return jdbc.sql("select skill, learned_on from training where person_id = :person order by learned_on, skill")
                .param("person", personId)
                .query((rs, n) -> new Person.Trained(rs.getString("skill"), rs.getObject("learned_on", LocalDate.class)))
                .list();
    }

    /** Private: address, phone and emergency contact. Only for People and the person. */
    public Optional<Person.PrivateData> privateData(long personId) {
        return jdbc.sql("select address, phone, emergency_contact from people where id = :id")
                .param("id", personId)
                .query((rs, n) -> new Person.PrivateData(rs.getString("address"), rs.getString("phone"),
                        rs.getString("emergency_contact")))
                .optional();
    }

    /** Every role a role can be given from, by department. */
    public List<Person.RoleOption> roles() {
        return jdbc.sql("""
                select r.id, r.title, d.name as department
                from roles r
                join departments d on d.id = r.department_id
                join generic_roles g on g.id = r.generic_role_id
                left join teams t on t.id = r.team_id
                order by d.position, t.id nulls first, g.level
                """)
                .query((rs, n) -> new Person.RoleOption(rs.getInt("id"), rs.getString("title"), rs.getString("department")))
                .list();
    }

    /** A role as a rule needs it: its title, its level (3 is a chief) and its department. */
    public record RoleFacts(int id, String key, String title, int level, String departmentKey, String department) {
    }

    public Optional<RoleFacts> role(int roleId) {
        return jdbc.sql("""
                select r.id, r.key as role_key, r.title, g.level, d.key, d.name
                from roles r
                join generic_roles g on g.id = r.generic_role_id
                join departments d on d.id = r.department_id
                where r.id = :id
                """)
                .param("id", roleId)
                .query((rs, n) -> new RoleFacts(rs.getInt("id"), rs.getString("role_key"), rs.getString("title"), rs.getInt("level"),
                        rs.getString("key"), rs.getString("name")))
                .optional();
    }

    /**
     * Where a role stands on the promotion ladder: its level, the role of the next generic step in the
     * same team (a team may have none: Project Management's team has no manager), and the chief of its department.
     */
    public record Ladder(int level, Integer nextInTeam, Integer chiefOfDepartment) {
    }

    public Optional<Ladder> ladder(int roleId) {
        return jdbc.sql("""
                select g.level,
                       (select n.id from roles n where n.team_id = r.team_id and n.generic_role_id = g.promoted_to) as next_in_team,
                       (select c.id from roles c join generic_roles cg on cg.id = c.generic_role_id
                        where c.department_id = r.department_id and c.team_id is null and cg.key = 'chief') as chief
                from roles r
                join generic_roles g on g.id = r.generic_role_id
                where r.id = :role
                """)
                .param("role", roleId)
                .query((rs, n) -> new Ladder(rs.getInt("level"), (Integer) rs.getObject("next_in_team"),
                        (Integer) rs.getObject("chief")))
                .optional();
    }

    /** A step as a change needs it: whose it is, which role, and whether it still goes on. */
    public record Step(long id, long personId, int roleId, boolean now) {
    }

    public Optional<Step> step(long assignmentId, LocalDate today) {
        return jdbc.sql("select a.id, a.person_id, a.role_id, (" + FILLS_ON + ") as now from role_assignments a where a.id = :id")
                .param("id", assignmentId).param("today", today)
                .query((rs, n) -> new Step(rs.getLong("id"), rs.getLong("person_id"), rs.getInt("role_id"),
                        rs.getBoolean("now")))
                .optional();
    }

    /**
     * Holds a person until this piece of work is saved, so two changes to their roles or pay go one
     * after the other. Other work may still point to the person meanwhile.
     */
    public void hold(long personId) {
        jdbc.sql("select id from people where id = :id for no key update").param("id", personId).query(Long.class).single();
    }

    public boolean fills(long personId, int roleId, LocalDate today) {
        return jdbc.sql("select count(*) from role_assignments a where a.person_id = :person and a.role_id = :role and"
                        + FILLS_ON)
                .param("person", personId).param("role", roleId).param("today", today)
                .query(Long.class).single() > 0;
    }

    /** The roles a person fills on this day, as a rule needs them. */
    public List<RoleFacts> rolesOf(long personId, LocalDate today) {
        return jdbc.sql("""
                select r.id, r.key as role_key, r.title, g.level, d.key, d.name
                from role_assignments a
                join roles r on r.id = a.role_id
                join generic_roles g on g.id = r.generic_role_id
                join departments d on d.id = r.department_id
                where a.person_id = :person and""" + FILLS_ON)
                .param("person", personId).param("today", today)
                .query((rs, n) -> new RoleFacts(rs.getInt("id"), rs.getString("role_key"), rs.getString("title"), rs.getInt("level"),
                        rs.getString("key"), rs.getString("name")))
                .list();
    }

    /** Gives a role from this day on. A promotion is a new row, approved by someone else. */
    public long give(long personId, int roleId, LocalDate from, long approvedBy) {
        return jdbc.sql("""
                insert into role_assignments (person_id, role_id, starts_on, approved_by)
                values (:person, :role, :from, :by)
                returning id
                """)
                .param("person", personId).param("role", roleId).param("from", from).param("by", approvedBy)
                .query(Long.class).single();
    }

    /** Ends a step on this day. The answer is false when it had ended already. */
    public boolean end(long assignmentId, LocalDate day) {
        return jdbc.sql("""
                update role_assignments set ends_on = greatest(:day, starts_on)
                where id = :id and (ends_on is null or ends_on > :day)
                """)
                .param("id", assignmentId).param("day", day).update() == 1;
    }

    /**
     * The people one person leads on this day, and their days away from then on: a manager's team,
     * a chief's department, and the whole company for the founder and the chief executive officer.
     */
    public List<DayAway> daysAwayOfThoseLedBy(long leaderId, LocalDate today) {
        return jdbc.sql("""
                select distinct w.id, w.person_id, p.first_name || ' ' || p.last_name as name, w.day, w.reason
                from days_away w
                join people p on p.id = w.person_id
                join role_assignments a on a.person_id = p.id and""" + FILLS_ON + """
                join roles r on r.id = a.role_id
                where w.day >= :today and w.person_id <> :leader
                  and exists (
                      select 1
                      from role_assignments la
                      join roles lr on lr.id = la.role_id
                      join generic_roles lg on lg.id = lr.generic_role_id
                      where la.person_id = :leader
                        and la.starts_on <= :today and (la.ends_on is null or la.ends_on > :today)
                        and (lg.level <= 2
                             or (lg.level = 3 and lr.department_id = r.department_id)
                             or (lg.level = 4 and lr.team_id = r.team_id)))
                order by w.day, name
                """)
                .param("leader", leaderId).param("today", today)
                .query((rs, n) -> new DayAway(rs.getLong("id"), rs.getLong("person_id"), rs.getString("name"),
                        rs.getObject("day", LocalDate.class), rs.getString("reason")))
                .list();
    }

    /** What one person leads, in words: "the Sales team", "Operations", or nothing for someone who leads nobody. */
    public Optional<String> leads(long personId, LocalDate today) {
        return jdbc.sql("""
                select case when g.level <= 2 then 'the company'
                            when g.level = 3 then d.name
                            else 'the ' || t.name || ' team' end
                from role_assignments a
                join roles r on r.id = a.role_id
                join generic_roles g on g.id = r.generic_role_id
                join departments d on d.id = r.department_id
                left join teams t on t.id = r.team_id
                where a.person_id = :person and g.level <= 4 and""" + FILLS_ON + """
                order by g.level
                limit 1
                """)
                .param("person", personId).param("today", today).query(String.class).optional();
    }

    public List<DayAway> daysAwayOf(long personId, LocalDate from) {
        return jdbc.sql("""
                select w.id, w.person_id, p.first_name || ' ' || p.last_name as name, w.day, w.reason
                from days_away w join people p on p.id = w.person_id
                where w.person_id = :person and w.day >= :from
                order by w.day
                """)
                .param("person", personId).param("from", from)
                .query((rs, n) -> new DayAway(rs.getLong("id"), rs.getLong("person_id"), rs.getString("name"),
                        rs.getObject("day", LocalDate.class), rs.getString("reason")))
                .list();
    }
}
