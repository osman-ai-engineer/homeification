package com.homeification;

import static org.assertj.core.api.Assertions.assertThat;

import com.homeification.service.technology.CompanyClock;
import com.homeification.service.technology.EmailService;
import com.homeification.service.technology.WorkingDays;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

/** The company's clock, the test inbox, and starting the demo over. */
class DemoTest extends TestBase {

    private static final String ADMIN = "ines.moreau@homeification.example";

    @Autowired
    private CompanyClock clock;

    @Autowired
    private EmailService emails;

    @BeforeEach
    void anEmptyCompany() {
        startOver();
    }

    private Browser admin() throws Exception {
        Browser admin = browser();
        assertThat(admin.signIn(ADMIN, ADMIN_PASSWORD).status()).isEqualTo(200);
        return admin;
    }

    // ------------------------------------------------------------------ the clock

    @Test
    void theCompanysTimeIsTheComputersTimeOfDayOnTheCompanysDate() {
        assertThat(clock.today()).isEqualTo(LocalDate.of(2027, 1, 12));
        ZonedDateTime computer = ZonedDateTime.now(CompanyClock.ZONE);
        Duration apart = Duration.between(computer.toLocalTime(), clock.here().toLocalTime()).abs();
        assertThat(apart).isLessThan(Duration.ofMinutes(1));
    }

    @Test
    void theClockCanGoToOneMomentAndRunsOnFromThere() throws Exception {
        clock.setTo(ZonedDateTime.of(2027, 1, 12, 19, 42, 0, 0, CompanyClock.ZONE));
        OffsetDateTime first = clock.now();
        assertThat(first.atZoneSameInstant(CompanyClock.ZONE).toLocalDateTime().toString()).startsWith("2027-01-12T19:42");
        Thread.sleep(20);
        assertThat(clock.now()).isAfter(first);
    }

    @Test
    void theNextWorkingDayAfterFridayIsMonday() {
        assertThat(WorkingDays.next(LocalDate.of(2027, 1, 12))).isEqualTo(LocalDate.of(2027, 1, 13));
        assertThat(WorkingDays.next(LocalDate.of(2027, 1, 15))).isEqualTo(LocalDate.of(2027, 1, 18));
        assertThat(WorkingDays.next(LocalDate.of(2027, 1, 16))).isEqualTo(LocalDate.of(2027, 1, 18));
        assertThat(WorkingDays.isWorkingDay(LocalDate.of(2027, 1, 17))).isFalse();
    }

    @Test
    void theAdminSeesTheClockAndMovesTheCompanyToTheNextWorkingDay() throws Exception {
        Browser admin = admin();
        Answer before = admin.get("/api/technology/clock");
        assertThat(before.status()).isEqualTo(200);
        assertThat(before.json()).containsEntry("today", "2027-01-12").containsEntry("workingDay", true)
                .containsEntry("startedAs", "brand-new");

        Answer after = admin.post("/api/technology/clock/next-working-day", "");
        assertThat(after.status()).isEqualTo(200);
        assertThat(after.json()).containsEntry("today", "2027-01-13");
        assertThat(count("""
                history where who = 'Ines Moreau' and what = 'Moved the company to the next working day'
                and record = '2027-01-13'
                """)).isPositive();

        // From Friday, the next working day is Monday, at the same time of day.
        clock.setTo(ZonedDateTime.of(2027, 1, 15, 16, 30, 0, 0, CompanyClock.ZONE));
        admin.post("/api/technology/clock/next-working-day", "");
        assertThat(clock.here().toLocalDateTime().toString()).startsWith("2027-01-18T16:30");
    }

    @Test
    void aRequestArrivesAtTheCompanysTime() throws Exception {
        clock.setTo(ZonedDateTime.of(2027, 1, 12, 19, 42, 0, 0, CompanyClock.ZONE));
        askAsMaya(browser());
        assertThat(jdbc.sql("""
                select to_char(s.since at time zone 'America/New_York', 'YYYY-MM-DD HH24:MI') from statuses s
                """).query(String.class).single()).isEqualTo("2027-01-12 19:42");
    }

    @Test
    void technologyAndTheRolesThatManageAccountsMayRunTheDemo() {
        List<String> titles = jdbc.sql("""
                select r.title from role_access x join roles r on r.id = x.role_id
                where x.permission = 'technology.demo.run' order by r.title
                """).query(String.class).list();
        assertThat(titles).hasSize(22).contains("Chief technology officer", "Development specialist", "Testing analyst",
                "Cyber security specialist", "Chief security officer")
                .doesNotContain("Sales specialist", "Chief executive officer", "Physical security specialist");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/technology/clock", "/api/technology/demo/states"})
    void otherRolesAreRefusedOnTheDemoControls(String path) throws Exception {
        assertThat(browser().get(path).status()).isEqualTo(401);
        Browser priya = browser();
        priya.signInAs("sales-specialist");
        assertThat(priya.get(path).status()).isEqualTo(403);
        Browser maya = browser();
        maya.signInAs("maya");
        assertThat(maya.get(path).status()).isEqualTo(403);
    }

    @Test
    void aSalesSpecialistCannotMoveTheClockOrStartOverAndTheRefusalsAreInTheHistory() throws Exception {
        askAsMaya(browser());
        Browser priya = browser();
        priya.signInAs("sales-specialist");
        assertThat(priya.post("/api/technology/clock/next-working-day", "").status()).isEqualTo(403);
        assertThat(priya.post("/api/technology/demo/start-over", "{}").status()).isEqualTo(403);
        assertThat(clock.today()).isEqualTo(LocalDate.of(2027, 1, 12));
        assertThat(count("requests")).isEqualTo(1);
        assertThat(count("history where who = 'Priya Raman' and what = 'Tried to start the demo over, and was refused'")).isPositive();
        assertThat(count("""
                history where who = 'Priya Raman'
                and what = 'Tried to move the company to the next working day, and was refused'
                """)).isPositive();

        Browser nobody = browser();
        nobody.get("/api/session");
        assertThat(nobody.post("/api/technology/demo/start-over", "{}").status()).isEqualTo(401);
    }

    // ------------------------------------------------------------------ starting over

    @Test
    void theDemoListsItsStates() throws Exception {
        Answer answer = admin().get("/api/technology/demo/states");
        assertThat(answer.list()).hasSize(17);
        assertThat(answer.body()).contains("brand-new", "No customers yet",
                "new-request", "waiting-for-photos", "photos-received", "quote-sent", "signed-and-paid", "something-to-fix",
                "testing-again", "finished", "needs-help", "ticket-solved", "no-more-rounds");
    }

    @Test
    void startingOverEmptiesWhatCustomersCreatedAndKeepsTheCompany() throws Exception {
        Browser visitor = browser();
        askAsMaya(visitor);
        askAsMaya(visitor);
        ask(visitor, "Jordan", "Lee", "717-555-0199", "jordan.lee@example.com");
        visitor.post("/api/chatbot/zip-code", "{\"zipCode\":\"90210\"}");
        visitor.post("/api/contact", "{\"name\":\"Ana Silva\",\"email\":\"ana.silva@example.com\",\"text\":\"A question\"}");
        emails.send(mayasCustomerId(), 1L, "test", null, "maya.okafor@example.com", "Maya", "A subject", "A text.", null);
        Browser admin = admin();
        admin.post("/api/technology/clock/next-working-day", "");
        long history = count("history");
        long people = count("people");
        long roles = count("role_assignments");
        long sessions = count("sessions");
        for (String table : List.of("requests", "statuses", "homes", "notes", "chats", "outside_area", "tickets",
                "ticket_statuses", "messages", "emails")) {
            assertThat(count(table)).as(table).isPositive();
        }

        Answer answer = admin.post("/api/technology/demo/start-over", "{\"state\":\"brand-new\"}");
        assertThat(answer.status()).isEqualTo(200);
        assertThat(answer.json()).containsEntry("today", "2027-01-12").containsEntry("startedAs", "brand-new");

        for (String table : List.of("requests", "statuses", "homes", "notes", "chats", "outside_area", "tickets",
                "ticket_statuses", "messages", "emails")) {
            assertThat(count(table)).as(table).isZero();
        }
        // The company, its people, the accounts and Maya stay. So does the history, with one more line.
        assertThat(jdbc.sql("select email from customers").query(String.class).list()).containsExactly("maya.okafor@example.com");
        assertThat(count("accounts")).isEqualTo(13);
        assertThat(count("demo_accounts")).isEqualTo(13);
        assertThat(count("people")).isEqualTo(people);
        assertThat(count("role_assignments")).isEqualTo(roles);
        assertThat(count("sessions")).isEqualTo(sessions);
        assertThat(count("help_articles")).isEqualTo(29);
        assertThat(count("service_area")).isEqualTo(800);
        assertThat(count("history")).isEqualTo(history + 1);
        assertThat(count("history where who = 'Ines Moreau' and what = 'Started the demo over' and record = 'brand-new'"))
                .isPositive();

        // Everyone can still sign in, and the journey can start again from its first number.
        assertThat(admin.get("/api/session").json()).containsEntry("signedIn", true);
        assertThat(browser().signInAs("maya").status()).isEqualTo(200);
        askAsMaya(browser());
        assertThat(jdbc.sql("select id from requests").query(Long.class).single()).isEqualTo(1);
    }

    @Test
    void startingOverWithNothingSaidStartsBrandNewAndAStateThatDoesNotExistIsRefused() throws Exception {
        Browser admin = admin();
        assertThat(admin.post("/api/technology/demo/start-over", "").status()).isEqualTo(200);
        Answer answer = admin.post("/api/technology/demo/start-over", "{\"state\":\"step-99\"}");
        assertThat(answer.status()).isEqualTo(400);
        assertThat(answer.json()).containsEntry("message", "There is no state called step-99.");
    }

    // ------------------------------------------------------------------ the test inbox

    @Test
    void anEmailIsSavedInTheTestInboxAndAFollowUpIsSentOnlyOnce() throws Exception {
        askAsMaya(browser());
        long maya = mayasCustomerId();
        assertThat(emails.send(maya, 1L, "late call", "request 1", "maya.okafor@example.com", "Maya",
                "We haven't called you yet", "We're sorry. We'll call you as soon as we can.", null)).isTrue();
        assertThat(emails.send(maya, 1L, "late call", "request 1", "maya.okafor@example.com", "Maya",
                "We haven't called you yet", "We're sorry. We'll call you as soon as we can.", null)).isFalse();
        Map<String, Object> email = jdbc.sql("select * from emails").query().singleRow();
        assertThat(email).containsEntry("address", "maya.okafor@example.com")
                .containsEntry("body", "Hi Maya. We're sorry. We'll call you as soon as we can.");

        // It is on her record, in the order it happened.
        Browser priya = browser();
        priya.signInAs("sales-specialist");
        assertThat(priya.get("/api/customers/" + maya + "/record").body())
                .contains("We emailed: We haven't called you yet");
    }
}
