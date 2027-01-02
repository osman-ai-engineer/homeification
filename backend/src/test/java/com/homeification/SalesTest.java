package com.homeification;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import com.homeification.service.technology.CompanyClock;

/** Sales and Marketing's list of customers waiting, the customer's record, and the customer's own page. */
class SalesTest extends TestBase {

    @Autowired
    private CompanyClock clock;

    @BeforeEach
    void anEmptyCompany() {
        startOver();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> row(Object row) {
        return (Map<String, Object>) row;
    }

    @Test
    void nobodySeesTheListOrARecordWithoutSigningIn() throws Exception {
        assertThat(browser().get("/api/sales/requests").status()).isEqualTo(401);
        assertThat(browser().get("/api/customers/1/record").status()).isEqualTo(401);
        assertThat(browser().get("/api/my/requests").status()).isEqualTo(401);
    }

    @Test
    void aSalesSpecialistSeesMayasRowWithTheJourneysColumns() throws Exception {
        askAsMaya(browser());
        Browser priya = browser();
        priya.signInAs("sales-specialist");
        Answer answer = priya.get("/api/sales/requests");
        assertThat(answer.status()).isEqualTo(200);
        assertThat(answer.list()).hasSize(1);
        Map<String, Object> maya = row(answer.list().get(0));
        assertThat(maya).containsEntry("customer", "Maya Okafor").containsEntry("status", "New")
                .containsEntry("picked", "I want to automate my home").containsEntry("zipCode", "17011")
                .containsEntry("phone", "717-555-0101").containsEntry("email", "maya.okafor@example.com")
                .containsEntry("waitingFor", "Sales and Marketing").containsEntry("whoHasIt", "Nobody yet");
        assertThat(maya.get("arrived").toString()).startsWith("2027-01-1");
        assertThat(((Number) maya.get("customerId")).longValue()).isEqualTo(mayasCustomerId());
    }

    @Test
    void theLongestWaitComesFirst() throws Exception {
        clock.setTo(ZonedDateTime.of(2027, 1, 12, 19, 42, 0, 0, CompanyClock.ZONE));
        ask(browser(), "Jordan", "Lee", "717-555-0199", "jordan.lee@example.com");
        clock.setTo(ZonedDateTime.of(2027, 1, 12, 9, 0, 0, 0, CompanyClock.ZONE));
        askAsMaya(browser());
        clock.setTo(ZonedDateTime.of(2027, 1, 12, 20, 0, 0, 0, CompanyClock.ZONE));
        ask(browser(), "Ana", "Silva", "717-555-0155", "ana.silva@example.com");

        Browser manager = browser();
        manager.signInAs("sales-manager");
        List<Object> rows = manager.get("/api/sales/requests").list();
        assertThat(rows.stream().map(r -> row(r).get("customer")))
                .containsExactly("Maya Okafor", "Jordan Lee", "Ana Silva");
    }

    @Test
    void aRequestThatWaitsForSomeoneElseIsNotOnTheList() throws Exception {
        askAsMaya(browser());
        jdbc.sql("""
                insert into statuses (request_id, status, since, waiting_for)
                select id, 'Called, no answer', asked_at + interval '1 hour', 'The customer' from requests
                """).update();
        Browser priya = browser();
        priya.signInAs("sales-specialist");
        assertThat(priya.get("/api/sales/requests").list()).isEmpty();
    }

    @Test
    void anotherDepartmentIsRefusedOnTheListAndTheRefusalIsInTheHistory() throws Exception {
        Browser dana = browser();
        dana.signInAs("installation-specialist");
        Answer answer = dana.get("/api/sales/requests");
        assertThat(answer.status()).isEqualTo(403);
        assertThat(answer.json()).containsEntry("message", "Your role can't do this.");
        assertThat(count("""
                history where who = 'Dana Brooks' and role_title = 'Installation specialist'
                and what = 'Tried to see the customers waiting, and was refused'
                """)).isPositive();

        Browser maya = browser();
        maya.signInAs("maya");
        assertThat(maya.get("/api/sales/requests").status()).isEqualTo(403);
    }

    @Test
    void theCustomersRecordTellsEverythingInTheOrderItHappened() throws Exception {
        clock.setTo(ZonedDateTime.of(2027, 1, 12, 19, 42, 0, 0, CompanyClock.ZONE));
        Browser visitor = browser();
        askAsMaya(visitor);
        clock.setTo(ZonedDateTime.of(2027, 1, 12, 19, 44, 0, 0, CompanyClock.ZONE));
        askAsMaya(visitor);
        clock.setTo(ZonedDateTime.of(2027, 1, 13, 10, 12, 0, 0, CompanyClock.ZONE));

        Browser priya = browser();
        priya.signInAs("sales-specialist");
        Answer answer = priya.get("/api/customers/" + mayasCustomerId() + "/record");
        assertThat(answer.status()).isEqualTo(200);
        Map<String, Object> record = answer.json();
        assertThat(row(record.get("customer"))).containsEntry("firstName", "Maya").containsEntry("lastName", "Okafor")
                .containsEntry("phone", "717-555-0101").containsEntry("email", "maya.okafor@example.com");
        assertThat(row(((List<Object>) record.get("homes")).get(0))).containsEntry("zipCode", "17011")
                .containsEntry("address", null);

        Map<String, Object> request = row(((List<Object>) record.get("requests")).get(0));
        assertThat(request).containsEntry("picked", "I want to automate my home").containsEntry("status", "New")
                .containsEntry("whoHasIt", "Nobody yet").containsEntry("waitingFor", "Sales and Marketing");
        Map<String, Object> status = row(((List<Object>) request.get("statuses")).get(0));
        assertThat(status).containsEntry("status", "New").containsEntry("whoHasIt", "Nobody yet");
        // From Tuesday 7:42 pm to Wednesday 10:12 am: fourteen and a half hours, so far.
        // The clock runs while the test does, so it can be a few seconds more or less.
        assertThat(((Number) status.get("lastedSeconds")).longValue()).isBetween(14 * 3600 + 29 * 60L, 14 * 3600 + 31 * 60L);

        assertThat(row(((List<Object>) record.get("notes")).get(0)))
                .containsEntry("note", "Sent their details again, Tue, 7:44 pm.").containsEntry("writtenBy", "The website");
        List<Object> timeline = (List<Object>) record.get("timeline");
        assertThat(timeline.stream().map(e -> row(e).get("what"))).containsExactly(
                "Asked for help: I want to automate my home",
                "Status: New. Waiting for Sales and Marketing",
                "Sent their details again, Tue, 7:44 pm.");
    }

    @Test
    void everyDepartmentThatWorksForCustomersReadsTheRecord() throws Exception {
        askAsMaya(browser());
        String record = "/api/customers/" + mayasCustomerId() + "/record";
        for (String role : List.of("sales-manager", "project-specialist", "supply-chain-specialist",
                "installation-specialist", "accounting-associate", "customer-support-specialist")) {
            Browser browser = browser();
            browser.signInAs(role);
            assertThat(browser.get(record).status()).as(role).isEqualTo(200);
        }
    }

    @Test
    void aRoleThatDoesNotWorkForCustomersIsRefusedOnTheRecordAndItIsInTheHistory() throws Exception {
        Browser ceo = browser();
        ceo.signInAs("ceo");
        long id = mayasCustomerId();
        assertThat(ceo.get("/api/customers/" + id + "/record").status()).isEqualTo(403);
        assertThat(jdbc.sql("""
                select count(*) from history
                where who = 'Victor Adeyemi' and what = 'Tried to read a customer''s record, and was refused'
                  and record = :record
                """).param("record", "Customer " + id).query(Long.class).single()).isPositive();

        // A customer reads their own page, never the record the company keeps.
        Browser maya = browser();
        maya.signInAs("maya");
        assertThat(maya.get("/api/customers/" + id + "/record").status()).isEqualTo(403);
    }

    @Test
    void aRecordThatDoesNotExistIsNotFound() throws Exception {
        Browser priya = browser();
        priya.signInAs("sales-specialist");
        Answer answer = priya.get("/api/customers/999999/record");
        assertThat(answer.status()).isEqualTo(404);
        assertThat(answer.json()).containsEntry("message", "There is no customer with this number.");
        assertThat(priya.get("/api/customers/abc/record").status()).isEqualTo(400);
    }

    @Test
    void mayaSeesHerOwnRequestOnHerPage() throws Exception {
        Browser maya = browser();
        maya.signInAs("maya");
        assertThat(maya.get("/api/my/requests").list()).isEmpty();

        ask(browser(), "Jordan", "Lee", "717-555-0199", "jordan.lee@example.com");
        askAsMaya(browser());
        List<Object> mine = maya.get("/api/my/requests").list();
        assertThat(mine).hasSize(1);
        assertThat(row(mine.get(0))).containsEntry("picked", "I want to automate my home")
                .containsEntry("status", "New").containsEntry("zipCode", "17011")
                .containsEntry("forYou", "We have your request. Our sales team will call you, usually within two working days.");
    }

    @Test
    void staffHaveNoCustomersPage() throws Exception {
        Browser priya = browser();
        priya.signInAs("sales-specialist");
        assertThat(priya.get("/api/my/requests").status()).isEqualTo(403);
    }
}
