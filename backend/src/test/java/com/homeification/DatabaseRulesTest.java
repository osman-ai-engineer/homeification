package com.homeification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;

/**
 * Part 8: the rules the database keeps by itself, tried straight against it. Whatever the backend
 * does, or forgets, these rows can't be saved.
 */
class DatabaseRulesTest extends TestBase {

    private long dana() {
        return idOfPerson("dana.brooks@homeification.example");
    }

    /** A person with no employment yet, made for one test and taken away by it. */
    private long someoneNew() throws Exception {
        asPerson("Noor", "Aziz", "sales-analyst");
        return idOfPerson("noor.aziz@homeification.example");
    }

    private void employ(long person, String type, int cents, String from, String to) {
        jdbc.sql("""
                insert into employment (person_id, type, hourly_pay_cents, hours_a_week, from_day, to_day)
                values (:person, :type, :cents, 40, cast(:from as date), cast(:to as date))
                """).param("person", person).param("type", type).param("cents", cents).param("from", from)
                .param("to", to, java.sql.Types.VARCHAR).update();
    }

    @Test
    void ruleFourAPersonHasOneEmploymentAtATime() throws Exception {
        // Everyone seeded has one that is still running: a second one that overlaps is refused.
        assertThatThrownBy(() -> employ(dana(), "Full-time", 3000, "2026-06-01", null))
                .isInstanceOf(DataAccessException.class).hasMessageContaining("employment");
        assertThatThrownBy(() -> employ(dana(), "Part-time", 3000, "2025-01-01", "2026-03-01"))
                .isInstanceOf(DataAccessException.class);

        long noor = someoneNew();
        employ(noor, "Full-time", 2400, "2026-01-05", "2026-07-01");
        // The day one ends is the day the next starts: they don't overlap.
        employ(noor, "Full-time", 2600, "2026-07-01", null);
        assertThatThrownBy(() -> employ(noor, "Full-time", 2700, "2026-12-01", null)).isInstanceOf(DataAccessException.class);
        assertThat(jdbc.sql("select count(*) from employment where person_id = :id").param("id", noor)
                .query(Long.class).single()).isEqualTo(2);
    }

    @Test
    void ruleFourAContractAlwaysHasAnEndDate() throws Exception {
        long noor = someoneNew();
        assertThatThrownBy(() -> employ(noor, "Contract", 2400, "2026-01-05", null)).isInstanceOf(DataAccessException.class);
        employ(noor, "Contract", 2400, "2026-01-05", "2027-06-30");
        // An end before the start is no period at all.
        assertThatThrownBy(() -> employ(noor, "Full-time", 2400, "2028-01-05", "2028-01-01"))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> employ(noor, "Sometimes", 2400, "2028-01-05", null)).isInstanceOf(DataAccessException.class);
    }

    @Test
    void ruleSixNobodyIsPaidLessThanTheLowestPay() throws Exception {
        long noor = someoneNew();
        int lowest = jdbc.sql("select amount_cents from employment_rules where key = 'lowest-hourly-pay'")
                .query(Integer.class).single();
        assertThat(lowest).isEqualTo(1500);
        assertThatThrownBy(() -> employ(noor, "Full-time", lowest - 1, "2026-01-05", null))
                .isInstanceOf(DataAccessException.class).hasMessageContaining("Nobody is paid less");
        employ(noor, "Full-time", lowest, "2026-01-05", null);
        // Nobody seeded is below it either.
        assertThat(jdbc.sql("select count(*) from employment where hourly_pay_cents < :lowest").param("lowest", lowest)
                .query(Long.class).single()).isZero();
    }

    @Test
    void aRaiseIsANewRowBecauseTheOldPayNeverChanges() {
        long row = jdbc.sql("select id from employment where person_id = :id").param("id", dana()).query(Long.class).single();
        assertThatThrownBy(() -> jdbc.sql("update employment set hourly_pay_cents = 9900 where id = :id").param("id", row)
                .update()).isInstanceOf(DataAccessException.class).hasMessageContaining("new row");
        assertThatThrownBy(() -> jdbc.sql("update employment set type = 'Part-time' where id = :id").param("id", row)
                .update()).isInstanceOf(DataAccessException.class);
    }

    @Test
    void aChangeIsNeverAboutWhoProposedItAndNeverDecidedByThem() throws Exception {
        long noor = someoneNew();
        long dana = dana();
        assertThatThrownBy(() -> jdbc.sql("""
                insert into people_changes (kind, person_id, hourly_pay_cents, hours_a_week, employment_type, why, proposed_by, proposed_at, state)
                values ('Raise', :p, 5000, 40, 'Full-time', 'For me', :p, now(), 'Waiting')
                """).param("p", noor).update()).isInstanceOf(DataAccessException.class)
                .hasMessageContaining("people_changes_not_about_yourself");

        long change = jdbc.sql("""
                insert into people_changes (kind, person_id, hourly_pay_cents, hours_a_week, employment_type, why, proposed_by, proposed_at, state)
                values ('Raise', :p, 5000, 40, 'Full-time', 'For her', :by, now(), 'Waiting') returning id
                """).param("p", noor).param("by", dana).query(Long.class).single();
        // One of a kind waits at a time for a person.
        assertThatThrownBy(() -> jdbc.sql("""
                insert into people_changes (kind, person_id, hourly_pay_cents, hours_a_week, employment_type, why, proposed_by, proposed_at, state)
                values ('Raise', :p, 6000, 40, 'Full-time', 'Again', :by, now(), 'Waiting')
                """).param("p", noor).param("by", dana).update()).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.sql("""
                update people_changes set state = 'Approved', decided_by = :by, decided_at = now() where id = :id
                """).param("by", dana).param("id", change).update()).isInstanceOf(DataAccessException.class)
                .hasMessageContaining("people_changes_decided_by_someone_else");
        long grace = idOfPerson("grace.liu@homeification.example");
        jdbc.sql("update people_changes set state = 'Refused', decided_by = :by, decided_at = now() where id = :id")
                .param("by", grace).param("id", change).update();
        // Once decided, it stays as it was decided.
        assertThatThrownBy(() -> jdbc.sql("update people_changes set state = 'Approved' where id = :id").param("id", change)
                .update()).isInstanceOf(DataAccessException.class);
    }

    @Test
    void anIncidentIsClosedOnlyWithWhatWeDidAndAGoalCountsSomethingReal() {
        assertThatThrownBy(() -> jdbc.sql("""
                insert into incidents (what_happened, happened_at, entered_by_name, entered_at, closed_by_name, closed_at)
                values ('A laptop was lost', now(), 'A test', now(), 'A test', now())
                """).update()).isInstanceOf(DataAccessException.class).hasMessageContaining("incidents_closed_say_what_we_did");
        assertThatThrownBy(() -> jdbc.sql("""
                insert into goals (measure, what, today, how_much, by_when) values ('happiness', 'Smiles', 1, 2, date '2028-01-01')
                """).update()).isInstanceOf(DataAccessException.class);
        assertThat(count("incidents")).isZero();
    }
}
