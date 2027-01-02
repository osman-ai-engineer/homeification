package com.homeification;

import static org.assertj.core.api.Assertions.assertThat;

import com.homeification.service.shared.FollowUpService;
import com.homeification.service.technology.CompanyClock;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** What the company does by itself when days pass, on the company's clock: step 3's follow-ups. */
class FollowUpTest extends TestBase {

    private static final String ADMIN = "ines.moreau@homeification.example";

    @Autowired
    private CompanyClock clock;

    @Autowired
    private FollowUpService followUps;

    @BeforeEach
    void anEmptyCompany() {
        startOver();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> row(Object row) {
        return (Map<String, Object>) row;
    }

    /** The company goes to a day, at nine in the morning, and does that day's follow-ups. */
    private void goTo(int month, int day) {
        clock.setTo(ZonedDateTime.of(2027, month, day, 9, 0, 0, 0, CompanyClock.ZONE));
        followUps.run();
    }

    private List<String> toDo(Browser browser, String list) throws Exception {
        return browser.get("/api/sales/requests" + list).list().stream()
                .map(r -> row(r).get("customer") + ": " + row(r).get("toDo")).toList();
    }

    private String status() {
        return jdbc.sql("""
                select status || coalesce(': ' || reason, '') from statuses order by id desc limit 1
                """).query(String.class).single();
    }

    // ------------------------------------------------------------------ a new request nobody called

    @Test
    void aNewRequestNobodyCalledWithinTwoWorkingDaysGetsAnEmailAndTheSalesManagerIsTold() throws Exception {
        clock.setTo(january(12, 19, 42));
        askAsMaya(browser());
        Browser grace = as("sales-manager");

        goTo(1, 13);
        assertThat(count("emails")).isZero();
        assertThat(grace.get("/api/sales/requests/late").list()).isEmpty();
        assertThat(toDo(grace, "")).containsExactly("Maya Okafor: First call");

        goTo(1, 14);
        Map<String, Object> email = jdbc.sql("select * from emails").query().singleRow();
        assertThat(email).containsEntry("kind", "call-late").containsEntry("address", "maya.okafor@example.com")
                .containsEntry("subject", "We haven't forgotten you")
                .containsEntry("body", "Hi Maya. It's taking us longer than usual to call you, and we're sorry. "
                        + "You're still on our list, and you don't need to do anything.");
        // The sales manager's page shows it, and so does the list of everyone who calls.
        Map<String, Object> late = row(grace.get("/api/sales/requests/late").list().get(0));
        assertThat(late).containsEntry("customer", "Maya Okafor").containsEntry("status", "New")
                .containsEntry("toDo", "First call. It is late: the sales manager is told").containsEntry("late", true)
                .containsEntry("whoHasIt", "Nobody yet");
        assertThat(row(as("sales-specialist").get("/api/sales/requests").list().get(0))).containsEntry("late", true);
        // Maya reads the email on her own page.
        assertThat(row(as("maya").get("/api/my/emails").list().get(0))).containsEntry("subject", "We haven't forgotten you");

        // Running it twice, or on the days after, sends nothing more.
        followUps.run();
        goTo(1, 15);
        goTo(1, 18);
        assertThat(count("emails")).isEqualTo(1);
        assertThat(status()).isEqualTo("New");
    }

    @Test
    void aWeekendIsNotAWorkingDay() throws Exception {
        clock.setTo(january(15, 16, 0));
        askAsMaya(browser());
        goTo(1, 16);
        goTo(1, 17);
        goTo(1, 18);
        assertThat(count("emails")).isZero();
        goTo(1, 19);
        assertThat(count("emails where kind = 'call-late'")).isEqualTo(1);
    }

    @Test
    void aRequestThatWasCalledInTimeGetsNoLateEmail() throws Exception {
        clock.setTo(january(12, 19, 42));
        askAsMaya(browser());
        clock.setTo(january(13, 10, 15));
        press(as("sales-specialist"), mayasRequestId(), "call-time", "\"words\": \"Friday\", \"at\": \"2027-01-15T09:00\"");
        goTo(1, 14);
        goTo(1, 15);
        assertThat(count("emails")).isZero();
        assertThat(as("sales-manager").get("/api/sales/requests/late").list()).isEmpty();
    }

    // ------------------------------------------------------------------ no answer

    @Test
    void noAnswerWeCallAgainTheNextWorkingDayAndOnDay7AndCloseOnDay30() throws Exception {
        // The history is never emptied, so this counts what is written from here on.
        long mark = historyMark();
        clock.setTo(january(12, 19, 42));
        askAsMaya(browser());
        long request = mayasRequestId();
        clock.setTo(january(13, 10, 15));
        Browser priya = as("sales-specialist");
        press(priya, request, "no-answer");
        assertThat(toDo(priya, "/with-the-customer")).containsExactly("Maya Okafor: Wait for an answer to our email");

        // The next working day, the call is due again.
        goTo(1, 14);
        assertThat(toDo(priya, "")).containsExactly("Maya Okafor: Call again");
        assertThat(press(priya, request, "no-answer").status()).isEqualTo(200);
        assertThat(jdbc.sql("select about from calls order by id").query(String.class).list())
                .containsExactly("First call", "Called again");
        // The second call changes no status and sends no second email.
        assertThat(count("statuses")).isEqualTo(2);
        assertThat(count("emails")).isEqualTo(1);
        assertThat(toDo(priya, "")).isEmpty();

        goTo(1, 19);
        assertThat(toDo(priya, "")).isEmpty();
        assertThat(toDo(priya, "/with-the-customer")).containsExactly("Maya Okafor: Wait for an answer to our email");

        // Day 7.
        goTo(1, 20);
        assertThat(toDo(priya, "")).containsExactly("Maya Okafor: Call again");
        assertThat(toDo(as("sales-manager"), "/late")).containsExactly("Maya Okafor: Call again");
        press(priya, request, "no-answer");
        assertThat(toDo(priya, "")).isEmpty();

        // Day 29: still open. Day 30: closed, with the reason, and an email.
        goTo(2, 11);
        assertThat(status()).isEqualTo("Called, no answer");
        goTo(2, 12);
        assertThat(status()).isEqualTo("Closed: no answer");
        assertThat(count("statuses")).isEqualTo(3);
        assertThat(jdbc.sql("select subject || ' / ' || body from emails where kind = 'closed'").query(String.class).single())
                .isEqualTo("We've closed your request / Hi Maya. We didn't hear from you, so we closed your request. "
                        + "If you'd still like our help, ask us again on our website.");
        assertThat(count("history where id > " + mark + " and who = 'Homeification' and what = 'Closed a request: no answer'"))
                .isEqualTo(1);
        assertThat(row(as("maya").get("/api/my/requests").list().get(0))).containsEntry("status", "Closed")
                .containsEntry("reason", "no answer").containsEntry("forYou",
                        "We didn't hear from you, so we closed this request. If you'd still like our help, ask us again.");
        assertThat(priya.get("/api/sales/requests/with-the-customer").list()).isEmpty();

        // Safe to run twice, and on the days after.
        followUps.run();
        goTo(2, 15);
        assertThat(count("statuses")).isEqualTo(3);
        assertThat(count("emails")).isEqualTo(2);
    }

    @Test
    void aCustomerWhoAnsweredIsNotClosedForSilenceWhileTheCallIsOurs() throws Exception {
        clock.setTo(january(12, 19, 42));
        askAsMaya(browser());
        long request = mayasRequestId();
        clock.setTo(january(13, 10, 15));
        Browser priya = as("sales-specialist");
        press(priya, request, "no-answer");
        clock.setTo(january(15, 9, 0));
        assertThat(as("maya").post("/api/my/requests/" + request + "/good-time", "{\"text\": \"Any evening\"}").status())
                .isEqualTo(200);

        // Day 30 passes, and nobody called her: she did answer, so it is not closed as "no answer".
        goTo(2, 16);
        assertThat(status()).isEqualTo("Called, no answer");
        assertThat(count("emails where kind = 'closed'")).isZero();

        // We call, and she doesn't answer. Her 30 days of silence are over now.
        assertThat(press(priya, request, "no-answer").status()).isEqualTo(200);
        goTo(2, 17);
        assertThat(status()).isEqualTo("Closed: no answer");
    }

    @Test
    void afterACallOnFridayTheNextCallIsDueOnMonday() throws Exception {
        clock.setTo(january(14, 19, 0));
        askAsMaya(browser());
        clock.setTo(january(15, 10, 0));
        Browser priya = as("sales-specialist");
        press(priya, mayasRequestId(), "no-answer");
        goTo(1, 16);
        assertThat(toDo(priya, "")).isEmpty();
        goTo(1, 18);
        assertThat(toDo(priya, "")).containsExactly("Maya Okafor: Call again");
    }

    @Test
    void aRequestWithAnAgreedTimeIsNotClosedForSilence() throws Exception {
        clock.setTo(january(12, 19, 42));
        askAsMaya(browser());
        clock.setTo(january(13, 10, 15));
        press(as("sales-specialist"), mayasRequestId(), "call-time", "\"words\": \"In March\", \"at\": \"2027-03-01T09:00\"");
        goTo(2, 26);
        assertThat(status()).isEqualTo("Call agreed");
        assertThat(count("emails")).isZero();
    }

    // ------------------------------------------------------------------ when they run

    @Test
    void movingTheCompanyToTheNextWorkingDayRunsTheFollowUps() throws Exception {
        clock.setTo(january(12, 19, 42));
        askAsMaya(browser());
        Browser admin = browser();
        assertThat(admin.signIn(ADMIN, ADMIN_PASSWORD).status()).isEqualTo(200);

        admin.post("/api/technology/clock/next-working-day", "");
        assertThat(count("emails")).isZero();
        admin.post("/api/technology/clock/next-working-day", "");
        assertThat(clock.today().toString()).isEqualTo("2027-01-14");
        assertThat(count("emails where kind = 'call-late'")).isEqualTo(1);
        admin.post("/api/technology/clock/next-working-day", "");
        assertThat(count("emails")).isEqualTo(1);
    }

    // ------------------------------------------------------------------ the test inbox

    @Test
    void technologyAndTheAdminReadTheEmailsSent() throws Exception {
        clock.setTo(january(12, 19, 42));
        askAsMaya(browser());
        ask(browser(), "Jordan", "Lee", "717-555-0199", "jordan.lee@example.com");
        goTo(1, 14);

        Browser admin = browser();
        admin.signIn(ADMIN, ADMIN_PASSWORD);
        Answer answer = admin.get("/api/technology/emails");
        assertThat(answer.status()).isEqualTo(200);
        assertThat(answer.list()).hasSize(2);
        assertThat(answer.list().stream().map(e -> row(e).get("address")))
                .containsExactlyInAnyOrder("maya.okafor@example.com", "jordan.lee@example.com");
        assertThat(row(answer.list().get(0))).containsEntry("subject", "We haven't forgotten you").containsKey("sentAt");

        assertThat(titlesWith("technology.emails.read")).hasSize(22)
                .contains("Chief technology officer", "Testing analyst", "Cyber security specialist")
                .doesNotContain("Sales specialist", "Chief executive officer");
        assertThat(browser().get("/api/technology/emails").status()).isEqualTo(401);
        assertThat(as("sales-specialist").get("/api/technology/emails").status()).isEqualTo(403);
        assertThat(as("maya").get("/api/technology/emails").status()).isEqualTo(403);
        assertThat(count("history where who = 'Priya Raman' and what = 'Tried to read the emails sent, and was refused'"))
                .isPositive();
        // A customer reads only their own, and staff have no customer's page.
        assertThat(as("maya").get("/api/my/emails").list()).hasSize(1);
        assertThat(as("sales-specialist").get("/api/my/emails").status()).isEqualTo(403);
    }

    private List<String> titlesWith(String permission) {
        return jdbc.sql("""
                select r.title from role_access x join roles r on r.id = x.role_id
                where x.permission = :permission order by r.title
                """).param("permission", permission).query(String.class).list();
    }
}
