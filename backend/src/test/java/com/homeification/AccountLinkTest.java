package com.homeification;

import static org.assertj.core.api.Assertions.assertThat;

import com.homeification.service.technology.CompanyClock;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;

/** A customer's account and the private link: it works once, for seven days, and only its fingerprint is kept. */
class AccountLinkTest extends TestBase {

    private static final String JORDAN = "jordan.lee@example.com";
    private static final String GOOD_PASSWORD = "a-long-phrase-for-2027";
    private static final String NO_LONGER =
            "This link doesn't work anymore. A link works once, and only for 7 days. Ask for a new one below.";
    private static final String SENT =
            "If we have a page for this email address, we've sent a new link to it. It works once, and for 7 days.";

    @Autowired
    private CompanyClock clock;

    private long request;

    /** Jordan has no account. Requirements are confirmed on the first call, and the link is emailed. */
    @BeforeEach
    void jordanGetsTheLink() throws Exception {
        startOver();
        clock.setTo(january(12, 19, 42));
        ask(browser(), "Jordan", "Lee", "717-555-0199", JORDAN);
        clock.setTo(january(13, 10, 15));
        request = jdbc.sql("select id from requests").query(Long.class).single();
        Browser priya = as("sales-specialist");
        assertThat(confirm(priya, request, mayasAnswers()).status()).isEqualTo(200);
        assertThat(press(priya, request, "link").status()).isEqualTo(200);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> row(Object row) {
        return (Map<String, Object>) row;
    }

    /** The link in the newest email, as Jordan reads it: the address of the page, and the token after the #. */
    private String token() {
        String link = jdbc.sql("select link from emails where link like '/choose-password#%' order by id desc limit 1")
                .query(String.class).single();
        return link.substring(link.indexOf('#') + 1);
    }

    /** Someone who opened the website: their browser has the token that every form sends back. */
    private Browser visitor() throws Exception {
        Browser visitor = browser();
        visitor.get("/api/session");
        return visitor;
    }

    private static String use(String token, String password) {
        return "{\"token\": " + json(token) + ", \"password\": " + json(password) + "}";
    }

    private boolean works(String token) throws Exception {
        return (boolean) visitor().post("/api/account-links/check", "{\"token\": " + json(token) + "}").json().get("valid");
    }

    @Test
    void theCustomerGetsAnAccountAndALinkAndOnlyTheFingerprintIsSaved() {
        Map<String, Object> account = jdbc.sql("select * from accounts where email = :email").param("email", JORDAN)
                .query().singleRow();
        assertThat(account).containsEntry("password_chosen", false).containsEntry("person_id", null);
        Map<String, Object> email = jdbc.sql("select * from emails order by id desc limit 1").query().singleRow();
        assertThat(email).containsEntry("subject", "Check your home yourself").containsEntry("address", JORDAN);
        assertThat((String) email.get("body")).contains("First, choose a password for your own page.");

        String token = token();
        assertThat(token).hasSizeGreaterThan(40);
        Map<String, Object> link = jdbc.sql("select * from account_links").query().singleRow();
        assertThat((String) link.get("token_hash")).hasSize(64).isNotEqualTo(token).doesNotContain(token);
        assertThat(link).containsEntry("used_at", null);
        assertThat(jdbc.sql("select extract(epoch from expires_at - created_at)::bigint from account_links")
                .query(Long.class).single()).isEqualTo(7 * 24 * 3600L);
        assertThat(count("history where what = 'Made an account for a customer'")).isPositive();
    }

    @Test
    void theRecordShowsTheEmailWithoutTheLink() throws Exception {
        long jordan = jdbc.sql("select id from customers where email = :email").param("email", JORDAN).query(Long.class).single();
        String record = as("sales-specialist").get("/api/customers/" + jordan + "/record").body();
        assertThat(record).contains("Check your home yourself").doesNotContain(token()).doesNotContain("choose-password");
        // Technology's test inbox stands in for the customer's mailbox, so the link is read there.
        Browser admin = browser();
        admin.signIn("ines.moreau@homeification.example", ADMIN_PASSWORD);
        assertThat(admin.get("/api/technology/emails").body()).contains(token());
    }

    @Test
    void nobodySignsInBeforeAPasswordIsChosen() throws Exception {
        assertThat(browser().signIn(JORDAN, "").status()).isNotEqualTo(200);
        assertThat(browser().signIn(JORDAN, token()).status()).isNotEqualTo(200);
    }

    @Test
    void choosingAPasswordSignsTheCustomerInOnTheirOwnPage() throws Exception {
        String token = token();
        assertThat(works(token)).isTrue();

        Browser jordan = visitor();
        Answer answer = jordan.post("/api/account-links/use", use(token, GOOD_PASSWORD));
        assertThat(answer.status()).isEqualTo(200);
        assertThat(answer.json()).containsEntry("signedIn", true).containsEntry("kind", "customer")
                .containsEntry("name", "Jordan Lee");
        assertThat(answer.body()).doesNotContain(GOOD_PASSWORD);

        // Signed in: their own page, with their own request, and nobody else's.
        List<Object> mine = jordan.get("/api/my/requests").list();
        assertThat(mine).hasSize(1);
        assertThat(row(mine.get(0))).containsEntry("status", "Waiting for photos");
        assertThat(jordan.get("/api/my/emails").list()).isNotEmpty();
        assertThat(jordan.get("/api/sales/requests").status()).isEqualTo(403);
        assertThat(jordan.get("/api/customers/" + mayasOrAnyOtherCustomer() + "/record").status()).isEqualTo(403);

        // The password is saved scrambled, and it works on the sign-in page from now on.
        Map<String, Object> account = jdbc.sql("select * from accounts where email = :email").param("email", JORDAN)
                .query().singleRow();
        assertThat(account).containsEntry("password_chosen", true);
        assertThat((String) account.get("password_hash")).doesNotContain(GOOD_PASSWORD);
        assertThat(browser().signIn(JORDAN, GOOD_PASSWORD).status()).isEqualTo(200);
        assertThat(count("history where who = 'A customer' and what = 'Chose a password with a private link'")).isPositive();
        assertThat(count("history where what like '%" + GOOD_PASSWORD + "%' or record like '%" + GOOD_PASSWORD + "%'")).isZero();
    }

    /** Another customer's number: Jordan is the only one here, so one that is not theirs. */
    private long mayasOrAnyOtherCustomer() {
        return jdbc.sql("select max(id) + 1 from customers").query(Long.class).single();
    }

    @Test
    void aLinkWorksOnce() throws Exception {
        String token = token();
        assertThat(visitor().post("/api/account-links/use", use(token, GOOD_PASSWORD)).status()).isEqualTo(200);

        assertThat(works(token)).isFalse();
        Browser second = visitor();
        Answer again = second.post("/api/account-links/use", use(token, "another-phrase-for-2027"));
        assertThat(again.status()).isEqualTo(400);
        assertThat(again.json()).containsEntry("message", NO_LONGER);
        assertThat(second.get("/api/my/requests").status()).isEqualTo(401);
        // The first password is still the password.
        assertThat(browser().signIn(JORDAN, GOOD_PASSWORD).status()).isEqualTo(200);
        assertThat(browser().signIn(JORDAN, "another-phrase-for-2027").status()).isNotEqualTo(200);
    }

    @Test
    void aWrongLinkOpensNothingAndTellsNothing() throws Exception {
        for (String wrong : List.of("not-the-link", token() + "x", "", "   ")) {
            assertThat(works(wrong)).as(wrong).isFalse();
            Answer answer = visitor().post("/api/account-links/use", use(wrong, GOOD_PASSWORD));
            assertThat(answer.status()).isEqualTo(400);
            assertThat(answer.json()).containsEntry("message", NO_LONGER);
        }
        // The fingerprint from the database is not the link.
        String fingerprint = jdbc.sql("select token_hash from account_links").query(String.class).single();
        assertThat(works(fingerprint)).isFalse();
        assertThat(visitor().post("/api/account-links/check", "{}").json()).containsEntry("valid", false);
        assertThat(works(token())).isTrue();
    }

    @Test
    void aLinkStopsWorkingAfterSevenDaysOnTheCompanysClock() throws Exception {
        String token = token();
        clock.setTo(january(20, 10, 0));
        assertThat(works(token)).isTrue();
        clock.setTo(january(20, 10, 30));
        assertThat(works(token)).isFalse();
        Answer answer = visitor().post("/api/account-links/use", use(token, GOOD_PASSWORD));
        assertThat(answer.status()).isEqualTo(400);
        assertThat(answer.json()).containsEntry("message", NO_LONGER);
        assertThat(count("accounts where email = '" + JORDAN + "' and password_chosen")).isZero();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "short1 | Please choose a password with at least 12 characters.",
            "onlylettershere | Please use at least one letter and one number in your password.",
            "1234567890123 | Please use at least one letter and one number in your password.",
            "aaaaaaaaaaaa1 | That password is too easy to guess. Please use more different characters.",
            "jordan.lee@example.com1 | Please use at least one letter and one number in your password.",
    })
    void aPasswordHasToBeStrongEnoughAndAWeakOneDoesNotUseTheLinkUp(String password, String message) throws Exception {
        String token = token();
        String typed = "jordan.lee@example.com1".equals(password) ? "Jordan.Lee@example.com" : password;
        String expected = typed.equals(password) ? message : "Please use at least one letter and one number in your password.";
        Answer answer = visitor().post("/api/account-links/use", use(token, typed));
        assertThat(answer.status()).isEqualTo(400);
        assertThat(answer.json()).containsEntry("message", expected);
        assertThat(works(token)).isTrue();
        assertThat(visitor().post("/api/account-links/use", use(token, GOOD_PASSWORD)).status()).isEqualTo(200);
    }

    @Test
    void aPasswordLongerThanWeCanScrambleIsRefusedInPlainWordsAndTheLongestOneWorks() throws Exception {
        String token = token();
        // 72 bytes is the most BCrypt reads. An "é" is two of them.
        for (String tooLong : List.of("a-long-1".repeat(9) + "x", "a-long-1".repeat(8) + "é".repeat(5))) {
            Answer answer = visitor().post("/api/account-links/use", use(token, tooLong));
            assertThat(answer.status()).isEqualTo(400);
            assertThat(answer.json()).containsEntry("message", "That password is too long. Please choose a shorter one.");
        }
        String longest = "a-long-1".repeat(9);
        assertThat(visitor().post("/api/account-links/use", use(token, longest)).status()).isEqualTo(200);
        assertThat(browser().signIn(JORDAN, longest).status()).isEqualTo(200);
    }

    @Test
    void aNewPasswordSignsOutWhoeverWasSignedInWithTheOldOne() throws Exception {
        visitor().post("/api/account-links/use", use(token(), GOOD_PASSWORD));
        Browser before = browser();
        assertThat(before.signIn(JORDAN, GOOD_PASSWORD).status()).isEqualTo(200);
        assertThat(before.get("/api/my/requests").status()).isEqualTo(200);

        visitor().post("/api/account-links/again", "{\"email\": " + json(JORDAN) + "}");
        Browser jordan = visitor();
        assertThat(jordan.post("/api/account-links/use", use(token(), "another-phrase-for-2027")).status()).isEqualTo(200);

        assertThat(before.get("/api/my/requests").status()).isEqualTo(401);
        assertThat(jordan.get("/api/my/requests").status()).isEqualTo(200);
    }

    @Test
    void thePasswordCanNotBeTheEmailAddress() throws Exception {
        // An address with a number in it passes the other checks, so this one has to catch it.
        jdbc.sql("update accounts set email = 'jordan.lee27@example.com' where email = :email").param("email", JORDAN).update();
        String token = token();
        Answer answer = visitor().post("/api/account-links/use", use(token, "Jordan.Lee27@example.com"));
        assertThat(answer.status()).isEqualTo(400);
        assertThat(answer.json()).containsEntry("message", "Please choose a password that isn't your email address.");
        // Refused, so the link is not used up.
        assertThat(works(token)).isTrue();
        jdbc.sql("update accounts set email = :email where email = 'jordan.lee27@example.com'").param("email", JORDAN).update();
    }

    @Test
    void aNewLinkReplacesTheOldOneAndThePageAnswersTheSameForEveryAddress() throws Exception {
        String old = token();
        long emails = count("emails");

        Answer known = visitor().post("/api/account-links/again", "{\"email\": \" Jordan.Lee@Example.com \"}");
        assertThat(known.status()).isEqualTo(200);
        assertThat(known.json()).containsEntry("says", SENT);
        assertThat(count("emails")).isEqualTo(emails + 1);
        String fresh = token();
        assertThat(fresh).isNotEqualTo(old);
        assertThat(works(old)).isFalse();
        assertThat(works(fresh)).isTrue();

        // An address we don't know, staff, and a "Try as" account: the same words, and no email.
        for (String other : List.of("nobody@example.com", "priya.raman@homeification.example", "maya.okafor@example.com",
                "not an email")) {
            Answer answer = visitor().post("/api/account-links/again", "{\"email\": " + json(other) + "}");
            assertThat(answer.status()).as(other).isIn(200, 400);
            if (answer.status() == 200) {
                assertThat(answer.json()).as(other).containsEntry("says", SENT);
            }
        }
        assertThat(count("emails")).isEqualTo(emails + 1);
        // The old link is gone: one link for an account at a time.
        assertThat(count("account_links")).isEqualTo(1);

        assertThat(visitor().post("/api/account-links/use", use(fresh, GOOD_PASSWORD)).status()).isEqualTo(200);
        // Once a password is chosen, a later email carries the address of the page, not a new link.
        assertThat(jdbc.sql("select count(*) from account_links where used_at is null and expires_at > now()")
                .query(Long.class).single()).isZero();
    }

    @Test
    void askingForLinksTooOftenIsRefused() throws Exception {
        Browser someone = visitor();
        int refused = 0;
        for (int i = 0; i < 8; i++) {
            if (someone.post("/api/account-links/again", "{\"email\": \"nobody@example.com\"}").status() == 429) {
                refused++;
            }
        }
        assertThat(refused).isEqualTo(3);
    }

    @Test
    void startingTheDemoOverRemovesTheAccountsItMade() {
        assertThat(count("accounts where email = '" + JORDAN + "'")).isEqualTo(1);
        long demoAccounts = count("demo_accounts");
        startOver();
        assertThat(count("accounts where email = '" + JORDAN + "'")).isZero();
        assertThat(count("customers where email = '" + JORDAN + "'")).isZero();
        assertThat(count("account_links")).isZero();
        assertThat(count("demo_accounts")).isEqualTo(demoAccounts);
        assertThat(count("accounts where email = 'maya.okafor@example.com'")).isEqualTo(1);
    }
}
