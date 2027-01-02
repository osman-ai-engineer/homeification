package com.homeification.repository.people;

import com.homeification.model.people.Person;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Reads and writes People's employment: each period of a person's work here, with its pay. Private. */
@Repository
public class EmploymentRepository {

    private final JdbcClient jdbc;

    public EmploymentRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Every period of a person's work, the newest first. */
    public List<Person.Employment> of(long personId, LocalDate today) {
        return jdbc.sql("""
                select e.id, e.type, e.hourly_pay_cents, e.hours_a_week, e.from_day, e.to_day,
                       b.first_name || ' ' || b.last_name as approved_by,
                       (e.from_day <= :today and (e.to_day is null or e.to_day > :today)) as now
                from employment e
                left join people b on b.id = e.approved_by
                where e.person_id = :person
                order by e.from_day desc, e.id desc
                """)
                .param("person", personId).param("today", today)
                .query((rs, n) -> new Person.Employment(rs.getLong("id"), rs.getString("type"),
                        rs.getInt("hourly_pay_cents"), rs.getInt("hours_a_week"), rs.getObject("from_day", LocalDate.class),
                        rs.getObject("to_day", LocalDate.class), rs.getString("approved_by"), rs.getBoolean("now")))
                .list();
    }

    /** The lowest hourly pay the law allows on a day, from Legal and Compliance's employment rules. */
    public int lowestPayCents(LocalDate day) {
        return jdbc.sql("""
                select amount_cents from employment_rules
                where key = 'lowest-hourly-pay' and valid_from <= :day
                order by valid_from desc limit 1
                """)
                .param("day", day).query(Integer.class).optional().orElse(0);
    }

    /** The range of pay of the roles a person fills on a day: the lowest "from" and the highest "to". */
    public Optional<int[]> rangeOfRoles(long personId, LocalDate today) {
        return jdbc.sql("""
                select min(r.hourly_pay_from_cents) as pay_from, max(r.hourly_pay_to_cents) as pay_to
                from role_assignments a join roles r on r.id = a.role_id
                where a.person_id = :person and""" + PeopleRepository.FILLS_ON)
                .param("person", personId).param("today", today)
                .query((rs, n) -> rs.getObject("pay_from") == null ? Optional.<int[]>empty()
                        : Optional.of(new int[] {rs.getInt("pay_from"), rs.getInt("pay_to")}))
                .single();
    }

    /** Ends the period that goes on, on this day, so the next one can start the same day. */
    public void endCurrent(long personId, LocalDate day) {
        jdbc.sql("""
                update employment set to_day = greatest(:day, from_day)
                where person_id = :person and (to_day is null or to_day > :day)
                """)
                .param("person", personId).param("day", day).update();
    }

    /** Starts a period. A raise is a new row, so the old pay is never lost. */
    public void start(long personId, String type, int hourlyPayCents, int hoursAWeek, LocalDate from, LocalDate to,
            long approvedBy) {
        jdbc.sql("""
                insert into employment (person_id, type, hourly_pay_cents, hours_a_week, from_day, to_day, approved_by)
                values (:person, :type, :pay, :hours, :from, :to, :by)
                """)
                .param("person", personId).param("type", type).param("pay", hourlyPayCents).param("hours", hoursAWeek)
                .param("from", from).param("to", to, java.sql.Types.DATE).param("by", approvedBy).update();
    }
}
