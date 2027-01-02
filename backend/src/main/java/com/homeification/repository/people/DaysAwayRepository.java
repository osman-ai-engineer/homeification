package com.homeification.repository.people;

import com.homeification.model.people.DayAway;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Reads and writes People's days away. */
@Repository
public class DaysAwayRepository {

    private static final String AWAY = """
            select a.id, a.person_id, p.first_name || ' ' || p.last_name as name, a.day, a.reason
            from days_away a join people p on p.id = a.person_id
            """;

    private final JdbcClient jdbc;

    public DaysAwayRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private static DayAway away(java.sql.ResultSet rs, int n) throws java.sql.SQLException {
        return new DayAway(rs.getLong("id"), rs.getLong("person_id"), rs.getString("name"),
                rs.getObject("day", LocalDate.class), rs.getString("reason"));
    }

    /** Saves a day away. The answer is false when this person is away that day already. */
    public boolean add(long personId, LocalDate day, String reason, Long by, OffsetDateTime at) {
        return jdbc.sql("""
                insert into days_away (person_id, day, reason, entered_by, entered_at)
                values (:person, :day, :reason, :by, :at)
                on conflict (person_id, day) do nothing
                """)
                .param("person", personId).param("day", day).param("reason", reason)
                .param("by", by, java.sql.Types.BIGINT).param("at", at).update() == 1;
    }

    public Optional<DayAway> byId(long id) {
        return jdbc.sql(AWAY + "where a.id = :id").param("id", id).query(DaysAwayRepository::away).optional();
    }

    public void remove(long id) {
        jdbc.sql("delete from days_away where id = :id").param("id", id).update();
    }

    /** The days away from one day on, the nearest first. */
    public List<DayAway> from(LocalDate day) {
        return jdbc.sql(AWAY + "where a.day >= :day order by a.day, name").param("day", day)
                .query(DaysAwayRepository::away).list();
    }

    /** Everyone a day away can be entered for today, by name. With `crewsOnly`, only the installation crews. */
    public List<DayAway.Person> people(boolean crewsOnly, LocalDate today) {
        return jdbc.sql("""
                select p.id, p.first_name || ' ' || p.last_name as name, c.name as crew
                from people p
                left join crew_members m on m.person_id = p.id and m.to_day is null
                left join crews c on c.id = m.crew_id
                where (not :crews or c.id is not null)
                  and exists (select 1 from role_assignments a where a.person_id = p.id and""" + PeopleRepository.FILLS_ON + """
                  )
                order by name
                """)
                .param("crews", crewsOnly).param("today", today)
                .query((rs, n) -> new DayAway.Person(rs.getLong("id"), rs.getString("name"), rs.getString("crew")))
                .list();
    }
}
