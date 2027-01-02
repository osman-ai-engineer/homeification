package com.homeification;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Each role opens only its own pages. The backend checks it, whatever the website shows. */
class AccessTest extends TestBase {

    @Test
    void nobodyOpensAPortalWithoutSigningIn() throws Exception {
        Answer answer = browser().get("/api/portals/sales");
        assertThat(answer.status()).isEqualTo(401);
        assertThat(answer.json()).containsEntry("message", "Sign in first.");
    }

    @Test
    void aSalesSpecialistOpensSalesAndMarketing() throws Exception {
        Browser browser = browser();
        browser.signInAs("sales-specialist");
        Answer answer = browser.get("/api/portals/sales");
        assertThat(answer.status()).isEqualTo(200);
        assertThat(answer.json()).containsEntry("name", "Sales and Marketing")
                .containsEntry("ledBy", "Chief sales and marketing officer");
        assertThat(answer.body()).contains("Marketing", "Sales specialist");
    }

    @Test
    void aSalesSpecialistIsRefusedOnFinancesPages() throws Exception {
        Browser browser = browser();
        browser.signInAs("sales-specialist");
        Answer answer = browser.get("/api/portals/finance");
        assertThat(answer.status()).isEqualTo(403);
        assertThat(answer.json()).containsEntry("message", "Your role can't do this.");
        assertThat(jdbc.sql("""
                select count(*) from history
                where who = 'Priya Raman' and what = 'Tried to open a portal, and was refused' and record = 'Finance'
                """).query(Long.class).single()).isPositive();
    }

    @Test
    void aCustomerOpensOnlyHerOwnPortal() throws Exception {
        Browser browser = browser();
        browser.signInAs("maya");
        assertThat(browser.get("/api/portals/customer").status()).isEqualTo(200);
        assertThat(browser.get("/api/portals/sales").status()).isEqualTo(403);
        assertThat(browser.get("/api/security/accounts").status()).isEqualTo(403);
    }

    @Test
    void staffDoNotOpenTheCustomersPortal() throws Exception {
        Browser browser = browser();
        browser.signInAs("customer-support-specialist");
        assertThat(browser.get("/api/portals/customer").status()).isEqualTo(403);
    }

    @Test
    void aPortalThatDoesNotExistIsNotFound() throws Exception {
        Browser browser = browser();
        browser.signInAs("sales-specialist");
        assertThat(browser.get("/api/portals/moon").status()).isEqualTo(404);
    }

    @Test
    void onlyTheAdminSeesTheAccounts() throws Exception {
        Browser admin = browser();
        admin.signIn("ines.moreau@homeification.example", ADMIN_PASSWORD);
        Answer answer = admin.get("/api/security/accounts");
        assertThat(answer.status()).isEqualTo(200);
        assertThat(answer.list()).hasSize(13);
        assertThat(answer.body()).doesNotContain("password").doesNotContain("$2");

        Browser ceo = browser();
        ceo.signInAs("ceo");
        assertThat(ceo.get("/api/security/accounts").status()).isEqualTo(403);
    }

    @Test
    void theHealthCheckSaysTheBackendIsRunning() throws Exception {
        Answer answer = browser().get("/actuator/health");
        assertThat(answer.status()).isEqualTo(200);
        assertThat(answer.json()).containsEntry("status", "UP");
    }
}
