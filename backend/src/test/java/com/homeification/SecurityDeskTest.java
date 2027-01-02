package com.homeification;

import static org.assertj.core.api.Assertions.assertThat;

import com.homeification.service.security.SessionService;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * Part 8, Security: closing and reopening an account, a new link for a customer, what each role may
 * do, who is signed in, the history with its filters, the incidents, and the pause after five wrong passwords.
 */
class SecurityDeskTest extends StepFourTestBase {

    private static final String ADMIN = "ines.moreau@homeification.example";

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Object value) {
        return (Map<String, Object>) value;
    }

    private Browser admin() throws Exception {
        Browser admin = browser();
        assertThat(admin.signIn(ADMIN, ADMIN_PASSWORD).status()).isEqualTo(200);
        return admin;
    }

    private long accountOf(String email) {
        return jdbc.sql("select id from accounts where lower(email) = lower(:email)").param("email", email)
                .query(Long.class).single();
    }

    private static String q(String text) {
        return URLEncoder.encode(text, StandardCharsets.UTF_8);
    }

    @AfterEach
    void everyAccountOpenAgain() {
        jdbc.sql("update accounts set open = true where not open").update();
    }

    // ------------------------------------------------------------------ accounts

    @Test
    void closingAnAccountSignsThePersonOutAtOnceAndReopeningLetsThemIn() throws Exception {
        Browser marcus = asPerson("Marcus", "Bell", "sales-specialist");
        long account = accountOf("marcus.bell@homeification.example");
        assertThat(marcus.get("/api/sales/requests").status()).isEqualTo(200);
        Browser admin = admin();
        long mark = historyMark();

        Answer closed = admin.post("/api/security/accounts/" + account + "/close", "{}");
        assertThat(closed.status()).isEqualTo(200);
        Map<String, Object> row = closed.list().stream().map(SecurityDeskTest::map)
                .filter(each -> ((Number) each.get("id")).longValue() == account).findFirst().orElseThrow();
        assertThat(row).containsEntry("open", false).containsEntry("signedIn", 0);
        // The very next thing Marcus asks for is refused: his session ended with the account.
        assertThat(marcus.get("/api/sales/requests").status()).isEqualTo(401);
        assertThat(jdbc.sql("select count(*) from sessions where account_id = :id and ended_at is null").param("id", account)
                .query(Long.class).single()).isZero();
        assertThat(browser().signIn("marcus.bell@homeification.example", "only-for-this-test-1").status()).isEqualTo(401);
        assertThat(historySince(mark, "Closed an account, and signed its owner out")).isEqualTo(1);
        // A double click closes once.
        assertThat(admin.post("/api/security/accounts/" + account + "/close", "{}").json().get("message"))
                .isEqualTo("This account is closed already.");

        assertThat(admin.post("/api/security/accounts/" + account + "/reopen", "{}").status()).isEqualTo(200);
        assertThat(admin.post("/api/security/accounts/" + account + "/reopen", "{}").json().get("message"))
                .isEqualTo("This account is open already.");
        assertThat(browser().signIn("marcus.bell@homeification.example", "only-for-this-test-1").status()).isEqualTo(200);
        assertThat(historySince(mark, "Reopened an account")).isEqualTo(1);
    }

    @Test
    void aDemoAccountAndYourOwnAccountStayOpen() throws Exception {
        Browser admin = admin();
        Answer demoAccount = admin.post("/api/security/accounts/" + accountOf("priya.raman@homeification.example") + "/close", "{}");
        assertThat(demoAccount.status()).isEqualTo(400);
        assertThat(demoAccount.json().get("message").toString()).startsWith("This account is on the sign-in page");
        assertThat(admin.post("/api/security/accounts/" + accountOf(ADMIN) + "/close", "{}").json().get("message"))
                .isEqualTo("This is your own account. Someone else has to close it.");
        assertThat(admin.post("/api/security/accounts/999999/close", "{}").status()).isEqualTo(404);
        assertThat(as("sales-specialist").get("/api/session").status()).isEqualTo(200);
    }

    @Test
    void onlySecurityManagesAccountsAndARefusalIsInTheHistory() throws Exception {
        Browser priya = as("sales-specialist");
        long mark = historyMark();
        long account = accountOf("dana.brooks@homeification.example");
        assertThat(priya.get("/api/security/accounts").status()).isEqualTo(403);
        assertThat(priya.post("/api/security/accounts/" + account + "/close", "{}").status()).isEqualTo(403);
        assertThat(priya.post("/api/security/accounts/" + account + "/new-link", "{}").status()).isEqualTo(403);
        assertThat(priya.get("/api/security/role-access").status()).isEqualTo(403);
        assertThat(priya.get("/api/security/sessions").status()).isEqualTo(403);
        assertThat(priya.post("/api/security/sessions/1/end", "{}").status()).isEqualTo(403);
        assertThat(priya.get("/api/security/history").status()).isEqualTo(403);
        assertThat(priya.get("/api/security/incidents").status()).isEqualTo(403);
        assertThat(priya.post("/api/security/incidents", "{\"whatHappened\": \"x\"}").status()).isEqualTo(403);
        assertThat(historySince(mark, "and was refused")).isEqualTo(9);
        assertThat(historySince(mark, "Tried to close an account, and was refused")).isEqualTo(1);
        assertThat(as("maya").get("/api/security/history").status()).isEqualTo(403);
        assertThat(browser().get("/api/security/history").status()).isEqualTo(401);
        assertThat(jdbc.sql("select open from accounts where id = :id").param("id", account).query(Boolean.class).single())
                .isTrue();
    }

    @Test
    void securitySendsACustomerANewLinkToChooseAPassword() throws Exception {
        jordan("Owns", "Customer");
        long account = accountOf(JORDAN);
        Browser admin = admin();
        long linksBefore = jdbc.sql("select count(*) from emails where link like '/choose-password#%'").query(Long.class).single();
        long mark = historyMark();

        Answer sent = admin.post("/api/security/accounts/" + account + "/new-link", "{}");
        assertThat(sent.status()).isEqualTo(200);
        assertThat(jdbc.sql("select count(*) from emails where link like '/choose-password#%'").query(Long.class).single())
                .isEqualTo(linksBefore + 1);
        assertThat(jdbc.sql("select address from emails order by id desc limit 1").query(String.class).single()).isEqualTo(JORDAN);
        assertThat(historySince(mark, "Sent a customer a new link to choose a password")).isEqualTo(1);
        // Whoever sent it never sees the link.
        assertThat(sent.body()).doesNotContain("choose-password");

        // The new link works: Jordan chooses a password with it.
        String link = jdbc.sql("select link from emails where link like '/choose-password#%' order by id desc limit 1")
                .query(String.class).single();
        Browser jordan = browser();
        jordan.get("/api/session");
        assertThat(jordan.post("/api/account-links/use", "{\"token\": \"" + link.substring(link.indexOf('#') + 1)
                + "\", \"password\": \"a-new-password-2\"}").status()).isEqualTo(200);

        // Not for someone who works here, and not for the customer of the sign-in page.
        assertThat(admin.post("/api/security/accounts/" + accountOf("dana.brooks@homeification.example") + "/new-link", "{}")
                .json().get("message")).isEqualTo("Only a customer chooses a password with a link.");
        admin.post("/api/security/accounts/" + account + "/close", "{}");
        assertThat(admin.post("/api/security/accounts/" + account + "/new-link", "{}").json().get("message"))
                .isEqualTo("This account is closed. Reopen it first.");
    }

    // ------------------------------------------------------------------ five wrong passwords

    @Test
    void fiveWrongPasswordsInARowPauseSignInForFifteenMinutes() throws Exception {
        asPerson("Marcus", "Bell", "sales-specialist");
        String email = "marcus.bell@homeification.example";
        long mark = historyMark();
        for (int i = 1; i <= 4; i++) {
            assertThat(browser().signIn(email, "a-wrong-password-" + i).status()).isEqualTo(401);
        }
        Answer fifth = browser().signIn(email, "a-wrong-password-5");
        assertThat(fifth.status()).isEqualTo(429);
        assertThat(fifth.json().get("message")).isEqualTo(SessionService.PAUSED);
        assertThat(historySince(mark, "Paused sign-in for 15 minutes after 5 wrong passwords")).isEqualTo(1);
        // While it is paused, the right password is refused too.
        assertThat(browser().signIn(email, "only-for-this-test-1").status()).isEqualTo(429);
        assertThat(historySince(mark, "Tried to sign in while sign-in was paused, and was refused")).isEqualTo(1);
        Map<String, Object> row = admin().get("/api/security/accounts").list().stream().map(SecurityDeskTest::map)
                .filter(each -> email.equals(each.get("email"))).findFirst().orElseThrow();
        assertThat(row.get("pausedUntil")).isNotNull();

        // Fifteen minutes later it works again.
        jdbc.sql("update accounts set paused_until = now() - interval '1 second' where lower(email) = :email")
                .param("email", email).update();
        assertThat(browser().signIn(email, "only-for-this-test-1").status()).isEqualTo(200);
        assertThat(jdbc.sql("select wrong_passwords from accounts where lower(email) = :email").param("email", email)
                .query(Integer.class).single()).isZero();
    }

    @Test
    void theRightPasswordStartsTheCountAgainAndTheDemoButtonsKeepWorking() throws Exception {
        asPerson("Marcus", "Bell", "sales-specialist");
        String email = "marcus.bell@homeification.example";
        for (int round = 0; round < 2; round++) {
            for (int i = 1; i <= 4; i++) {
                assertThat(browser().signIn(email, "a-wrong-password-" + i).status()).isEqualTo(401);
            }
            assertThat(browser().signIn(email, "only-for-this-test-1").status()).isEqualTo(200);
        }
        // Wrong passwords for an account of the sign-in page pause its password, never its button.
        String priya = "priya.raman@homeification.example";
        for (int i = 1; i <= 5; i++) {
            browser().signIn(priya, "a-wrong-password-" + i);
        }
        assertThat(browser().signIn(priya, "a-wrong-password-6").status()).isEqualTo(429);
        assertThat(as("sales-specialist").get("/api/sales/requests").status()).isEqualTo(200);
        // An address nobody has is refused the same way each time, and pauses nothing.
        for (int i = 1; i <= 6; i++) {
            assertThat(browser().signIn("nobody@homeification.example", "a-wrong-password-" + i).status()).isEqualTo(401);
        }
    }

    // ------------------------------------------------------------------ who is signed in

    @Test
    void securitySeesWhoIsSignedInAndSignsSomeoneOut() throws Exception {
        Browser marcus = asPerson("Marcus", "Bell", "sales-specialist");
        Browser admin = admin();
        List<Object> running = admin.get("/api/security/sessions").list();
        Map<String, Object> his = running.stream().map(SecurityDeskTest::map)
                .filter(each -> "Marcus Bell".equals(each.get("name"))).findFirst().orElseThrow();
        assertThat(his).containsEntry("roles", "Sales specialist").containsEntry("you", false);
        Map<String, Object> own = running.stream().map(SecurityDeskTest::map)
                .filter(each -> Boolean.TRUE.equals(each.get("you"))).findFirst().orElseThrow();
        assertThat(own.get("email")).isEqualTo(ADMIN);
        // Nothing of a session's secret leaves the backend.
        assertThat(admin.get("/api/security/sessions").body()).doesNotContain("token").doesNotContain(admin.cookie("HOMEIFICATION_SESSION") == null
                ? "no-cookie-with-this-name" : admin.cookie("HOMEIFICATION_SESSION"));

        long mark = historyMark();
        assertThat(admin.post("/api/security/sessions/" + own.get("id") + "/end", "{}").json().get("message").toString())
                .startsWith("This is you.");
        Answer ended = admin.post("/api/security/sessions/" + his.get("id") + "/end", "{}");
        assertThat(ended.status()).isEqualTo(200);
        assertThat(ended.body()).doesNotContain("Marcus Bell");
        assertThat(marcus.get("/api/sales/requests").status()).isEqualTo(401);
        assertThat(historySince(mark, "Signed someone out")).isEqualTo(1);
        assertThat(admin.post("/api/security/sessions/" + his.get("id") + "/end", "{}").json().get("message"))
                .isEqualTo("This person isn't signed in any more.");
        // His account stays open: he signs in again.
        assertThat(browser().signIn("marcus.bell@homeification.example", "only-for-this-test-1").status()).isEqualTo(200);
    }

    // ------------------------------------------------------------------ who may do what, and the history

    @Test
    void whoMayDoWhatListsEveryRoleWithItsPermissions() throws Exception {
        List<Object> roles = admin().get("/api/security/role-access").list();
        assertThat(roles).hasSize(count("roles") > 0 ? (int) count("roles") : -1);
        Map<String, Object> specialist = roles.stream().map(SecurityDeskTest::map)
                .filter(each -> "Sales specialist".equals(each.get("title"))).findFirst().orElseThrow();
        assertThat(specialist).containsEntry("department", "Sales and Marketing").containsEntry("team", "Sales");
        assertThat(list(specialist.get("permissions"))).contains("people.directory.read")
                .doesNotContain("people.pay.read", "security.history.read", "executive.results.read");
        Map<String, Object> ceo = roles.stream().map(SecurityDeskTest::map)
                .filter(each -> "Chief executive officer".equals(each.get("title"))).findFirst().orElseThrow();
        assertThat(list(ceo.get("permissions"))).contains("executive.results.read", "executive.goals.set",
                "people.changes.approve");
    }

    @Test
    void theHistoryIsFilteredByPersonRoleActionAndDayAndMarksRefusals() throws Exception {
        Browser admin = admin();
        Browser priya = as("sales-specialist");
        long mark = historyMark();
        priya.get("/api/security/accounts");
        priya.get("/api/people/company");

        Answer refused = admin.get("/api/security/history?who=" + q("priya") + "&refused=true");
        assertThat(refused.status()).isEqualTo(200);
        List<Object> lines = list(refused.json().get("lines"));
        // The newest first.
        assertThat(map(lines.get(0))).containsEntry("who", "Priya Raman").containsEntry("role", "Sales specialist")
                .containsEntry("what", "Tried to see who fills each role, and was refused").containsEntry("refused", true);
        assertThat(map(lines.get(1))).containsEntry("what", "Tried to see the accounts, and was refused");
        assertThat(lines).allSatisfy(line -> assertThat(map(line).get("refused")).isEqualTo(true));

        // By role, by action, by day: each narrows it, and they work together.
        String today = LocalDate.now(com.homeification.service.technology.CompanyClock.ZONE).toString();
        Answer narrowed = admin.get("/api/security/history?role=" + q("sales spec") + "&what=" + q("the accounts")
                + "&day=" + today);
        assertThat(list(narrowed.json().get("lines"))).isNotEmpty()
                .allSatisfy(line -> assertThat(map(line).get("what").toString()).contains("the accounts"));
        assertThat(((Number) admin.get("/api/security/history?day=2020-01-01").json().get("found")).longValue()).isZero();
        assertThat(admin.get("/api/security/history?day=tomorrow").status()).isEqualTo(400);
        // What is typed is searched as it is: a percent sign finds only a percent sign.
        long all = ((Number) admin.get("/api/security/history").json().get("found")).longValue();
        long percent = ((Number) admin.get("/api/security/history?what=" + q("%")).json().get("found")).longValue();
        assertThat(percent).isLessThan(all);
        assertThat(((Number) admin.get("/api/security/history?who=" + q("_____")).json().get("found")).longValue()).isZero();

        // Fifty lines a page, and a page past the end is the last one.
        Map<String, Object> first = admin.get("/api/security/history").json();
        assertThat(list(first.get("lines"))).hasSize(50);
        assertThat(first).containsEntry("page", 1);
        int pages = (Integer) first.get("pages");
        assertThat(pages).isGreaterThan(1);
        Map<String, Object> last = admin.get("/api/security/history?page=99999").json();
        assertThat(last).containsEntry("page", pages);
        Map<String, Object> second = admin.get("/api/security/history?page=2").json();
        assertThat(map(list(second.get("lines")).get(0)).get("id")).isNotEqualTo(map(list(first.get("lines")).get(0)).get("id"));
        // Reading the history changes nothing in it but the reader's own lines: there is no way to write to it.
        assertThat(admin.post("/api/security/history", "{}").status()).isIn(404, 405);
        assertThat(mark).isLessThan(historyMark());
    }

    // ------------------------------------------------------------------ incidents

    @Test
    void anIncidentIsEnteredAndClosedWithWhatWeDid() throws Exception {
        Browser admin = admin();
        long mark = historyMark();
        assertThat(admin.get("/api/security/incidents").list()).isEmpty();
        assertThat(admin.post("/api/security/incidents", "{\"whatHappened\": \"  \", \"incidents\": 0}").json().get("message"))
                .isEqualTo("Write what happened.");
        assertThat(admin.post("/api/security/incidents",
                "{\"whatHappened\": \"x\", \"happenedAt\": \"2099-01-01T10:00\", \"incidents\": 0}").json().get("message")
                .toString()).startsWith("That moment hasn't come yet");

        String incident = "{\"whatHappened\": \"A made-up laptop was left on a made-up train\", \"happenedAt\": \"\", \"incidents\": 0}";
        Answer entered = admin.post("/api/security/incidents", incident);
        assertThat(entered.status()).isEqualTo(200);
        assertThat(entered.list()).hasSize(1);
        Map<String, Object> row = map(entered.list().get(0));
        assertThat(row).containsEntry("whatHappened", "A made-up laptop was left on a made-up train");
        assertThat(row.get("closedAt")).isNull();
        assertThat(row.get("enteredBy").toString()).isNotBlank();
        // A double click enters one: the second press still says the page showed none.
        assertThat(admin.post("/api/security/incidents", incident).json().get("message").toString())
                .startsWith("The list changed while you were writing");
        assertThat(count("incidents")).isEqualTo(1);

        Object id = row.get("id");
        assertThat(admin.post("/api/security/incidents/" + id + "/close", "{\"whatWeDid\": \"\"}").json().get("message"))
                .isEqualTo("Write what we did, then close the incident.");
        Answer closed = admin.post("/api/security/incidents/" + id + "/close",
                "{\"whatWeDid\": \"Closed the laptop's account, and gave a new one\"}");
        assertThat(closed.status()).isEqualTo(200);
        assertThat(map(closed.list().get(0)).get("closedAt")).isNotNull();
        assertThat(map(closed.list().get(0))).containsEntry("whatWeDid", "Closed the laptop's account, and gave a new one");
        assertThat(admin.post("/api/security/incidents/" + id + "/close", "{\"whatWeDid\": \"Again\"}").json().get("message"))
                .isEqualTo("This incident is closed already.");
        assertThat(admin.post("/api/security/incidents/999999/close", "{\"whatWeDid\": \"x\"}").status()).isEqualTo(404);
        assertThat(historySince(mark, "Entered a security incident")).isEqualTo(1);
        assertThat(historySince(mark, "Closed a security incident")).isEqualTo(1);
        // Starting the demo over empties the incidents.
        startOver();
        assertThat(count("incidents")).isZero();
    }

    @Test
    void twoIncidentsEnteredInTheSameMomentFromTheSameListAreNotBothSaved() throws Exception {
        startOver();
        Browser admin = admin();
        try (Connection first = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())) {
            // The first press has written its incident, and is not saved yet.
            first.setAutoCommit(false);
            first.createStatement().executeUpdate("""
                    insert into incidents (what_happened, happened_at, entered_by_name, entered_at)
                    values ('The first press', now(), 'A test', now())
                    """);
            CompletableFuture<Answer> second = CompletableFuture.supplyAsync(() -> {
                try {
                    return admin.post("/api/security/incidents", "{\"whatHappened\": \"The second press\", \"incidents\": 0}");
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            });
            Awaitility.await().until(() -> second.isDone() || count("pg_locks where not granted") > 0);
            first.commit();

            assertThat(second.get().status()).isEqualTo(400);
            assertThat(second.get().json().get("message").toString()).startsWith("The list changed while you were writing");
        }
        assertThat(count("incidents")).isEqualTo(1);
        startOver();
    }
}
