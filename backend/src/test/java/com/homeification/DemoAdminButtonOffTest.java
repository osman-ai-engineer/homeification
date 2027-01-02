package com.homeification;

import static org.assertj.core.api.Assertions.assertThat;

import com.homeification.repository.people.CompanyRepository;
import com.homeification.repository.security.AccountRepository;
import com.homeification.repository.security.SessionRepository;
import com.homeification.service.security.DemoAccountSeeder;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;

/**
 * A public site sets HOMEIFICATION_DEMO_ADMIN_BUTTON=off: the admin has no "Try as" button, and
 * signs in with the password only. This backend starts with the setting off, on the database the
 * other tests share, where the button was on before. The last tests start it again with the button on
 * and no password, as a student does.
 */
@TestPropertySource(properties = "homeification.demo-admin-button=off")
class DemoAdminButtonOffTest extends TestBase {

    private static final String ADMIN = "ines.moreau@homeification.example";

    @Autowired
    private AccountRepository accounts;

    @Autowired
    private SessionRepository sessions;

    @Autowired
    private CompanyRepository company;

    @Autowired
    private PasswordEncoder encoder;

    private static Runnable buttonBack;

    @BeforeEach
    void rememberHowToPutTheButtonBack() {
        buttonBack = () -> startWith(ADMIN_PASSWORD, "on");
    }

    /** What a start of the backend does to the accounts, with these two settings. */
    private void startWith(String adminPassword, String adminButton) {
        try {
            new DemoAccountSeeder(accounts, sessions, company, encoder, "../database", adminPassword, adminButton).run(null);
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The other tests share this database, and their backends started with the button on. */
    @AfterAll
    static void theButtonIsBackForTheOtherTests() {
        if (buttonBack != null) {
            buttonBack.run();
        }
    }

    @Test
    void startingWithTheSettingOffTakesTheAdminsButtonAway() throws Exception {
        List<Object> shown = browser().get("/api/demo-accounts").list();
        assertThat(shown).hasSize(12);
        assertThat(shown.toString()).doesNotContain("admin").doesNotContain("Cyber security specialist");
        assertThat(count("demo_accounts")).isEqualTo(12);
        assertThat(count("accounts")).isEqualTo(13);
    }

    @Test
    void theDemoSignInRefusesTheAdminAsItRefusesAnyUnknownKey() throws Exception {
        Answer admin = browser().signInAs("admin");
        Answer unknown = browser().signInAs("nobody-at-all");
        assertThat(admin.status()).isEqualTo(404);
        assertThat(admin.body()).isEqualTo(unknown.body());
        assertThat(browser().signInAs("sales-specialist").status()).isEqualTo(200);
    }

    @Test
    void theAdminStillSignsInWithThePassword() throws Exception {
        Browser admin = browser();
        Answer answer = admin.signIn(ADMIN, ADMIN_PASSWORD);
        assertThat(answer.status()).isEqualTo(200);
        assertThat(answer.body()).contains("security.accounts.manage");
        // The list of accounts says the admin is not on the sign-in page.
        assertThat(admin.get("/api/security/accounts").body()).contains("\"email\":\"" + ADMIN + "\"");
        assertThat(admin.get("/api/security/accounts").list().stream().map(each -> (java.util.Map<?, ?>) each)
                .filter(each -> ADMIN.equals(each.get("email"))).findFirst().orElseThrow().get("shownOnSignIn"))
                .isEqualTo(false);
    }

    @Test
    void startingWithNoAdminPasswordMeansNobodySignsInAsTheAdminNotEvenWithTheOldOne() throws Exception {
        Browser admin = browser();
        assertThat(admin.signIn(ADMIN, ADMIN_PASSWORD).status()).isEqualTo(200);
        startWith("", "off");
        try {
            assertThat(browser().signIn(ADMIN, ADMIN_PASSWORD).status()).isEqualTo(401);
            assertThat(admin.get("/api/security/accounts").status()).isEqualTo(401);
        } finally {
            startWith(ADMIN_PASSWORD, "off");
        }
        assertThat(browser().signIn(ADMIN, ADMIN_PASSWORD).status()).isEqualTo(200);
    }

    @Test
    void aChangedAdminPasswordSignsOutWhoeverUsedTheOldOne() throws Exception {
        Browser admin = browser();
        assertThat(admin.signIn(ADMIN, ADMIN_PASSWORD).status()).isEqualTo(200);
        // A start with the same password signs nobody out.
        startWith(ADMIN_PASSWORD, "off");
        assertThat(admin.get("/api/security/accounts").status()).isEqualTo(200);
        startWith("another-one-for-these-tests", "off");
        try {
            assertThat(admin.get("/api/security/accounts").status()).isEqualTo(401);
        } finally {
            startWith(ADMIN_PASSWORD, "off");
        }
    }

    @Test
    void withTheButtonOnAndNoPasswordTheButtonOpensSecurityAndTheDemoControls() throws Exception {
        startWith("", "on");
        try {
            assertThat(browser().get("/api/demo-accounts").list()).hasSize(13);
            Browser admin = browser();
            assertThat(admin.signInAs("admin").status()).isEqualTo(200);
            assertThat(admin.get("/api/security/accounts").status()).isEqualTo(200);
            assertThat(admin.get("/api/technology/clock").status()).isEqualTo(200);
            assertThat(admin.post("/api/technology/demo/start-over", "{\"state\":\"brand-new\"}").status()).isEqualTo(200);
        } finally {
            startWith(ADMIN_PASSWORD, "off");
        }
    }

    @Test
    void withTheButtonOnAndNoPasswordTheFormRefusesTheAdminEvenWithTheOldPassword() throws Exception {
        startWith("", "on");
        try {
            assertThat(browser().signIn(ADMIN, ADMIN_PASSWORD).status()).isEqualTo(401);
            assertThat(browser().signIn(ADMIN, "").status()).isNotEqualTo(200);
        } finally {
            startWith(ADMIN_PASSWORD, "off");
        }
    }
}
