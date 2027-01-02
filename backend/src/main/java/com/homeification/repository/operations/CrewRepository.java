package com.homeification.repository.operations;

import java.time.LocalDate;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Reads Operations' crews, and who of them is free on a day. */
@Repository
public class CrewRepository {

    /** Someone in a crew on a day. `roleKey` is the role they fill, such as "installation-specialist". */
    public record Member(long id, String name, String roleKey, String role, String crew, boolean leads, String avatar) {
    }

    private final JdbcClient jdbc;

    public CrewRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Everyone who is in a crew on this day, crew by crew, the leader first. */
    public List<Member> members(LocalDate day) {
        return jdbc.sql("""
                select p.id, p.first_name || ' ' || p.last_name as name, r.key, r.title, c.name as crew,
                       (c.led_by = p.id) as leads, p.avatar
                from crew_members m
                join crews c on c.id = m.crew_id
                join people p on p.id = m.person_id
                join role_assignments ra on ra.person_id = p.id and ra.starts_on <= :day
                     and (ra.ends_on is null or ra.ends_on > :day)
                join roles r on r.id = ra.role_id
                join teams t on t.id = r.team_id and t.key = 'installation'
                where m.from_day <= :day and (m.to_day is null or m.to_day >= :day)
                order by c.id, (c.led_by = p.id) desc, (r.key = 'installation-specialist') desc, name
                """)
                .param("day", day)
                .query((rs, n) -> new Member(rs.getLong("id"), rs.getString("name"), rs.getString("key"),
                        rs.getString("title"), rs.getString("crew"), rs.getBoolean("leads"), rs.getString("avatar")))
                .list();
    }

    /**
     * Holds these people until this piece of work is saved. Choosing a team, choosing who goes to a visit
     * and entering a day away all hold the people first, and only then a request or a visit. One waits for
     * the other, and nobody goes to an installation or a visit on a day they just lost.
     */
    public void holdPeople(Collection<Long> people) {
        if (!people.isEmpty()) {
            jdbc.sql("select id from people where id in (:people) order by id for no key update")
                    .param("people", people).query(Long.class).list();
        }
    }

    /**
     * Why each person can't be chosen for an installation on this day: they are away, in another home,
     * or on a visit. The installation of `exceptProject` doesn't count: it is the one being planned.
     */
    public Map<Long, String> notFree(LocalDate day, long exceptProject) {
        Map<Long, String> why = new LinkedHashMap<>();
        jdbc.sql("""
                select a.person_id, 'Away: ' || a.reason as why from days_away a where a.day = :day
                union all
                select t.person_id, 'In another home that day' from project_team t
                where t.day = :day and t.removed_at is null and t.project_id <> :project
                union all
                select v.who_goes, 'Goes to a visit that day' from visits v
                where v.day = :day and v.state = 'Booked' and v.who_goes is not null
                """)
                .param("day", day).param("project", exceptProject)
                .query(rs -> {
                    why.putIfAbsent(rs.getLong(1), rs.getString(2));
                });
        return why;
    }

    /**
     * In how many homes each person installs from one day to another. The installation of
     * `exceptProject` doesn't count: it is the one being planned.
     */
    public Map<Long, Integer> homes(LocalDate from, LocalDate to, long exceptProject) {
        Map<Long, Integer> homes = new LinkedHashMap<>();
        jdbc.sql("""
                select t.person_id, count(*) from project_team t
                where t.day between :from and :to and t.removed_at is null and t.project_id <> :project
                group by t.person_id
                """)
                .param("from", from).param("to", to).param("project", exceptProject)
                .query(rs -> {
                    homes.put(rs.getLong(1), rs.getInt(2));
                });
        return homes;
    }
}
