package com.homeification;

import static org.assertj.core.api.Assertions.assertThat;

import com.homeification.model.security.LinkRequests;
import com.homeification.model.security.SignInRequest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Sign-in: the thirteen buttons, a password, the admin, and signing out. */
class SignInTest extends TestBase {

    @Test
    void theSignInPageShowsThirteenAccountsInTheSeedsOrderAndNoPassword() throws Exception {
        List<Object> shown = browser().get("/api/demo-accounts").list();
        assertThat(shown).hasSize(13);
        assertThat(shown.toString()).doesNotContain("password").doesNotContain("@");
        assertThat(shown.stream().map(each -> ((Map<?, ?>) each).get("key").toString()).toList()).containsExactly(
                "maya", "sales-specialist", "sales-manager", "project-specialist", "supply-chain-specialist",
                "installation-specialist", "installation-manager", "accounting-associate", "customer-support-specialist",
                "customer-support-manager", "customer-experience-specialist", "ceo", "admin");
        assertThat(((Map<?, ?>) shown.get(0)).keySet().stream().map(Object::toString).toList())
                .containsExactlyInAnyOrder("key", "label", "opens", "department", "departmentKey");
    }

    @ParameterizedTest
    @CsvSource({
        "sales-specialist, Sales specialist, Sales and Marketing, sales",
        "sales-manager, Sales manager, Sales and Marketing, sales",
        "project-specialist, Project specialist, Project Management, projects",
        "supply-chain-specialist, Supply chain specialist, Operations, operations",
        "installation-specialist, Installation specialist, Operations, operations",
        "installation-manager, Installation manager, Operations, operations",
        "accounting-associate, Accounting associate, Finance, finance",
        "customer-support-specialist, Customer support specialist, Customer Service, service",
        "customer-support-manager, Customer support manager, Customer Service, service",
        "customer-experience-specialist, Customer experience specialist, Customer Service, service",
        "ceo, Chief executive officer, Executive Leadership, executive",
        "admin, Cyber security specialist, Security, security",
    })
    void eachButtonNamesItsRoleAndTheDepartmentOfThatRole(String key, String label, String department, String departmentKey)
            throws Exception {
        Map<?, ?> button = shown(key);
        assertThat(button.get("label")).isEqualTo(label);
        assertThat(button.get("department")).isEqualTo(department);
        assertThat(button.get("departmentKey")).isEqualTo(departmentKey);
        // The key is the one the portals use: the account may open that portal.
        assertThat(browser().signInAs(key).body()).contains("{\"key\":\"" + departmentKey + "\",\"name\":\"" + department + "\"}");
    }

    @Test
    void mayaTheCustomerHasNoDepartment() throws Exception {
        Map<?, ?> maya = shown("maya");
        assertThat(maya.get("label")).isEqualTo("Maya, a customer");
        assertThat(maya.containsKey("department")).isTrue();
        assertThat(maya.get("department")).isNull();
        assertThat(maya.get("departmentKey")).isNull();
    }

    @Test
    void theDepartmentIsTheOneOfTheRoleThePersonFillsToday() throws Exception {
        // Omar moves from Operations to Finance: his button follows, with nothing else changed.
        long omar = idOfPerson("omar.haddad@homeification.example");
        long role = jdbc.sql("select role_id from role_assignments where person_id = :p and ends_on is null")
                .param("p", omar).query(Long.class).single();
        long accounting = jdbc.sql("""
                select role_id from role_assignments
                where person_id = (select id from people where work_email = 'amara.nwosu@homeification.example')
                  and ends_on is null
                """).query(Long.class).single();
        jdbc.sql("update role_assignments set role_id = :to where person_id = :p and ends_on is null")
                .param("to", accounting).param("p", omar).update();
        try {
            assertThat(shown("supply-chain-specialist").get("department")).isEqualTo("Finance");
            assertThat(shown("supply-chain-specialist").get("departmentKey")).isEqualTo("finance");
        } finally {
            jdbc.sql("update role_assignments set role_id = :to where person_id = :p and ends_on is null")
                    .param("to", role).param("p", omar).update();
        }
        assertThat(shown("supply-chain-specialist").get("department")).isEqualTo("Operations");
    }

    private Map<?, ?> shown(String key) throws Exception {
        return browser().get("/api/demo-accounts").list().stream().map(each -> (Map<?, ?>) each)
                .filter(each -> key.equals(each.get("key"))).findFirst().orElseThrow();
    }

    @ParameterizedTest
    @CsvSource({
        "sales-specialist, Priya Raman, Sales specialist, sales",
        "sales-manager, Grace Liu, Sales manager, sales",
        "project-specialist, Elena Petrova, Project specialist, projects",
        "supply-chain-specialist, Omar Haddad, Supply chain specialist, operations",
        "installation-specialist, Dana Brooks, Installation specialist, operations",
        "installation-manager, Luis Ortega, Installation manager, operations",
        "accounting-associate, Amara Nwosu, Accounting associate, finance",
        "customer-support-specialist, Sam Carter, Customer support specialist, service",
        "customer-support-manager, Ruth Cohen, Customer support manager, service",
        "customer-experience-specialist, Kenji Tanaka, Customer experience specialist, service",
        "ceo, Victor Adeyemi, Chief executive officer, executive",
    })
    void eachStaffButtonSignsInAsItsRole(String key, String name, String title, String portal) throws Exception {
        Browser browser = browser();
        Answer answer = browser.signInAs(key);
        assertThat(answer.status()).isEqualTo(200);
        assertThat(answer.json()).containsEntry("signedIn", true).containsEntry("kind", "staff").containsEntry("name", name);
        assertThat(answer.body()).contains("\"title\":\"" + title + "\"").contains("\"key\":\"" + portal + "\"");
        assertThat(browser.get("/api/session").json()).containsEntry("name", name);
    }

    @Test
    void mayaSignsInAsACustomer() throws Exception {
        Answer answer = browser().signInAs("maya");
        assertThat(answer.json()).containsEntry("kind", "customer").containsEntry("name", "Maya Okafor");
        assertThat(answer.body()).contains("\"key\":\"customer\"").doesNotContain("\"key\":\"sales\"");
    }

    @Test
    void anEmailAndPasswordSignIn() throws Exception {
        String password = (String) demoAccount("sales-specialist").get("password");
        Answer answer = browser().signIn("Priya.Raman@homeification.example", password);
        assertThat(answer.status()).isEqualTo(200);
        assertThat(answer.json()).containsEntry("name", "Priya Raman");
    }

    @Test
    void aWrongPasswordIsRefusedWithoutSayingWhichPartWasWrong() throws Exception {
        Answer wrongPassword = browser().signIn("priya.raman@homeification.example", "not-her-password");
        Answer noSuchAccount = browser().signIn("nobody@homeification.example", "not-her-password");
        assertThat(wrongPassword.status()).isEqualTo(401);
        assertThat(noSuchAccount.status()).isEqualTo(401);
        assertThat(wrongPassword.body()).isEqualTo(noSuchAccount.body());
    }

    @Test
    void aFormThatIsNotFilledInIsRefused() throws Exception {
        Answer answer = browser().signIn("not-an-email", "");
        assertThat(answer.status()).isEqualTo(400);
    }

    @Test
    void theAdminsButtonOpensTheSecurityPortalAndThePrivatePasswordStillWorks() throws Exception {
        Browser button = browser();
        Answer tried = button.signInAs("admin");
        assertThat(tried.status()).isEqualTo(200);
        assertThat(tried.json()).containsEntry("kind", "staff").containsEntry("name", "Ines Moreau");
        assertThat(tried.body()).contains("\"title\":\"Cyber security specialist\"").contains("\"key\":\"security\"")
                .contains("portal.security", "security.accounts.manage", "security.history.read", "technology.demo.run");
        assertThat(button.get("/api/security/accounts").status()).isEqualTo(200);
        assertThat(button.get("/api/technology/clock").status()).isEqualTo(200);

        Answer answer = browser().signIn("ines.moreau@homeification.example", ADMIN_PASSWORD);
        assertThat(answer.status()).isEqualTo(200);
        assertThat(answer.json().get("permissions")).isEqualTo(tried.json().get("permissions"));
        assertThat(browser().signIn("ines.moreau@homeification.example", "not-the-password").status()).isEqualTo(401);
        assertThat(browser().signInAs("nobody-at-all").status()).isEqualTo(404);
    }

    @Test
    void aPasswordOrALinkIsNeverPrintedWithItsRequest() {
        assertThat(new SignInRequest("priya.raman@homeification.example", "her-password").toString())
                .doesNotContain("her-password").doesNotContain("priya");
        assertThat(new LinkRequests.Check("the-token").toString()).doesNotContain("the-token");
        assertThat(new LinkRequests.Choose("the-token", "her-password").toString())
                .doesNotContain("the-token").doesNotContain("her-password");
    }

    @Test
    void passwordsAreStoredScrambled() {
        List<String> hashes = jdbc.sql("select password_hash from accounts").query(String.class).list();
        assertThat(hashes).hasSize(13).allMatch(hash -> hash.startsWith("$2") && hash.length() == 60);
    }

    @Test
    void theSessionTokenIsNotStoredAsItIs() throws Exception {
        Browser browser = browser();
        browser.signInAs("sales-specialist");
        String token = browser.cookie("HOMEIFICATION_SESSION");
        assertThat(token).isNotBlank();
        assertThat(jdbc.sql("select count(*) from sessions where token_hash = :t").param("t", token).query(Long.class).single())
                .isZero();
    }

    @Test
    void signingOutEndsTheSession() throws Exception {
        Browser browser = browser();
        browser.signInAs("sales-specialist");
        String token = browser.cookie("HOMEIFICATION_SESSION");
        assertThat(browser.delete("/api/session").status()).isEqualTo(200);
        assertThat(browser.get("/api/session").json()).containsEntry("signedIn", false);

        // Even someone who kept the old cookie can't use it again.
        java.net.http.HttpResponse<String> replay = java.net.http.HttpClient.newHttpClient().send(
                java.net.http.HttpRequest.newBuilder(java.net.URI.create(
                        "http://localhost:" + portOf(browser) + "/api/portals/sales"))
                        .header("Cookie", "HOMEIFICATION_SESSION=" + token).build(),
                java.net.http.HttpResponse.BodyHandlers.ofString());
        assertThat(replay.statusCode()).isEqualTo(401);
    }

    @Test
    void changingToAnotherRoleInTheSameBrowserSignsTheFirstOneOut() throws Exception {
        long before = running("supply-chain-specialist");
        Browser browser = browser();
        browser.signInAs("supply-chain-specialist");
        assertThat(running("supply-chain-specialist")).isEqualTo(before + 1);

        // A sign-in that is refused changes nothing.
        assertThat(browser.signIn("priya.raman@homeification.example", "not-the-password").status()).isEqualTo(401);
        assertThat(running("supply-chain-specialist")).isEqualTo(before + 1);

        // The same person in another browser stays signed in.
        Browser another = browser();
        another.signInAs("supply-chain-specialist");
        browser.signInAs("ceo");
        assertThat(running("supply-chain-specialist")).isEqualTo(before + 1);
        assertThat(another.get("/api/session").json()).containsEntry("name", "Omar Haddad");
        assertThat(browser.get("/api/session").json()).containsEntry("name", "Victor Adeyemi");

        // With a password too.
        browser.signIn("ines.moreau@homeification.example", ADMIN_PASSWORD);
        assertThat(browser.get("/api/session").json()).containsEntry("name", "Ines Moreau");
        another.signIn("ines.moreau@homeification.example", ADMIN_PASSWORD);
        assertThat(running("supply-chain-specialist")).isEqualTo(before);
    }

    private long running(String key) {
        return jdbc.sql("""
                select count(*) from sessions s join demo_accounts d on d.account_id = s.account_id
                where d.key = :key and s.ended_at is null and s.expires_at > now()
                """).param("key", key).query(Long.class).single();
    }

    @Test
    void aRequestForgedByAnotherWebsiteIsRefused() throws Exception {
        Browser forged = browser().withoutToken();
        forged.get("/api/session");
        assertThat(forged.post("/api/session/demo", "{\"key\":\"sales-specialist\"}").status()).isEqualTo(403);
    }

    @Test
    void signingInIsWrittenInTheHistory() throws Exception {
        browser().signInAs("customer-support-specialist");
        assertThat(jdbc.sql("""
                select count(*) from history
                where who = 'Sam Carter' and role_title = 'Customer support specialist' and what = 'Signed in'
                """).query(Long.class).single()).isPositive();
    }

    private static String portOf(Browser browser) throws Exception {
        java.lang.reflect.Field base = Browser.class.getDeclaredField("base");
        base.setAccessible(true);
        return ((String) base.get(browser)).replaceAll(".*:", "");
    }
}
