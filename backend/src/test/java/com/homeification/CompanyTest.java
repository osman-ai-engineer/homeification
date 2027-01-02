package com.homeification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;

/** The company in the database is the company on the company page, and the database keeps its own rules. */
class CompanyTest extends TestBase {

    @Test
    void theCompanyHasTenDepartmentsUnderExecutiveLeadership() {
        assertThat(count("departments")).isEqualTo(11);
        assertThat(jdbc.sql("select name from departments where position = 0").query(String.class).single())
                .isEqualTo("Executive Leadership");
        assertThat(jdbc.sql("select name from departments where position between 1 and 10 order by position")
                .query(String.class).list())
                .containsExactly("Legal and Compliance", "People", "Finance", "Product and Services",
                        "Sales and Marketing", "Operations", "Customer Service", "Technology",
                        "Project Management", "Security");
    }

    @Test
    void theCompanyHas26TeamsSevenGenericRolesAnd115Roles() {
        assertThat(count("teams")).isEqualTo(26);
        assertThat(count("generic_roles")).isEqualTo(7);
        assertThat(count("roles")).isEqualTo(115);
    }

    @Test
    void aTitleIsTheTeamAndTheRole() {
        assertThat(jdbc.sql("""
                select r.title from roles r join teams t on t.id = r.team_id
                join generic_roles g on g.id = r.generic_role_id
                where t.key = 'sales' order by g.level
                """).query(String.class).list())
                .containsExactly("Sales manager", "Sales specialist", "Sales analyst", "Sales associate");
        assertThat(jdbc.sql("select title from roles where key = 'it-support-associate'").query(String.class).single())
                .isEqualTo("IT support associate");
    }

    @Test
    void projectManagementHasNoManager() {
        assertThat(jdbc.sql("select title from roles where key like 'project-%' order by id").query(String.class).list())
                .containsExactly("Project specialist", "Project analyst", "Project associate");
    }

    @Test
    void everyDepartmentHasOneChief() {
        assertThat(jdbc.sql("""
                select count(*) from departments d
                where d.position > 0 and 1 = (
                    select count(*) from roles r join generic_roles g on g.id = r.generic_role_id
                    where r.department_id = d.id and g.key = 'chief')
                """).query(Long.class).single()).isEqualTo(10);
    }

    @Test
    void thePromotionLadderGoesFromAssociateToManager() {
        assertThat(jdbc.sql("""
                with recursive ladder as (
                    select id, name, promoted_to, 1 as step from generic_roles where key = 'associate'
                    union all
                    select g.id, g.name, g.promoted_to, l.step + 1 from generic_roles g join ladder l on g.id = l.promoted_to
                )
                select name from ladder order by step
                """).query(String.class).list())
                .containsExactly("Associate", "Analyst", "Specialist", "Manager", "Chief");
    }

    @Test
    void thereIsOneCustomerForEachEmailAddress() {
        assertThatThrownBy(() -> jdbc.sql("""
                insert into customers (first_name, last_name, phone, email)
                values ('Maya', 'Okafor', '717-555-0101', 'MAYA.OKAFOR@example.com')
                """).update()).isInstanceOf(DataAccessException.class);
    }

    @Test
    void theHistoryIsNeverChangedOrDeleted() {
        jdbc.sql("insert into history (who, what) values ('A test', 'Added a row')").update();
        assertThatThrownBy(() -> jdbc.sql("update history set what = 'Something else'").update())
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.sql("delete from history").update())
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void nobodyApprovesTheirOwnRole() {
        assertThatThrownBy(() -> jdbc.sql("""
                insert into role_assignments (person_id, role_id, starts_on, approved_by)
                select p.id, r.id, current_date, p.id
                from people p, roles r
                where p.work_email = 'priya.raman@homeification.example' and r.key = 'sales-manager'
                """).update()).isInstanceOf(DataAccessException.class);
    }

    @Test
    void anAccountBelongsToAPersonOrACustomerNeverBoth() {
        assertThatThrownBy(() -> jdbc.sql("""
                insert into accounts (person_id, customer_id, email, password_hash)
                values (null, null, 'nobody@example.com', 'x')
                """).update()).isInstanceOf(DataAccessException.class);
    }
}
