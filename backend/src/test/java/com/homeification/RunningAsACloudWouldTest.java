package com.homeification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.homeification.service.security.RateLimiter;
import com.homeification.service.technology.DemoStateService;
import com.homeification.service.technology.MayasJourney;
import com.homeification.service.technology.NightlyReset;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;

/** Part 9: watching and safety. What every answer carries, what an error shows, the limits, and the night. */
class RunningAsACloudWouldTest extends TestBase {

    @Autowired
    private NightlyReset night;

    @Value("${local.server.port}")
    private int port;

    // ------------------------------------------------------------------ safety: the headers

    @ParameterizedTest
    @ValueSource(strings = {"/api/session", "/api/demo-accounts", "/actuator/health", "/api/help/articles"})
    void everyAnswerCarriesTheSafetyHeaders(String path) throws Exception {
        Opened answer = browser().send("GET", path, null);
        assertThat(answer.status()).isEqualTo(200);
        assertThat(answer.header("Content-Security-Policy")).contains("default-src 'self'").contains("frame-ancestors 'none'")
                .contains("object-src 'none'").doesNotContain("unsafe");
        assertThat(answer.header("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(answer.header("X-Frame-Options")).isEqualTo("DENY");
        assertThat(answer.header("Referrer-Policy")).isEqualTo("no-referrer");
        assertThat(answer.header("Permissions-Policy")).contains("camera=()").contains("geolocation=()");
        // What a signed-in person reads is never kept by a browser or anything between.
        assertThat(answer.header("Cache-Control")).contains("no-store");
    }

    @Test
    void overPlainHttpNothingPromisesAnEncryptedConnection() throws Exception {
        Browser browser = browser();
        Opened answer = browser.send("GET", "/api/session", null);
        assertThat(answer.header("Strict-Transport-Security")).isNull();
        assertThat(answer.header("Set-Cookie")).contains("XSRF-TOKEN").doesNotContain("Secure");
        // A header anyone can write doesn't change that: no balancer is trusted unless the setting says so.
        Opened forged = browser().with("X-Forwarded-Proto", "https").send("GET", "/api/session", null);
        assertThat(forged.header("Strict-Transport-Security")).isNull();
    }

    // ------------------------------------------------------------------ safety: the anti-forgery token

    @Test
    void theTokenStaysTheSameSoTwoRequestsAtOnceNeverRefuseEachOther() throws Exception {
        Browser maya = as("maya");
        String token = maya.cookie("XSRF-TOKEN");
        for (int i = 0; i < 3; i++) {
            Opened read = maya.send("GET", "/api/my/requests", null);
            assertThat(read.status()).isEqualTo(200);
            assertThat(read.header("Set-Cookie")).as("no new token with an answer").isNull();
        }
        assertThat(maya.cookie("XSRF-TOKEN")).isEqualTo(token);
        // Signing out with the token the page read before those answers came works.
        assertThat(maya.delete("/api/session").status()).isEqualTo(200);
        assertThat(maya.get("/api/session").json()).containsEntry("signedIn", false);
    }

    @Test
    void aChangeWithoutTheTokenIsStillRefused() throws Exception {
        Browser maya = as("maya");
        assertThat(maya.withoutToken().delete("/api/session").status()).isEqualTo(403);
        assertThat(maya.get("/api/session").json()).containsEntry("signedIn", true);
    }

    // ------------------------------------------------------------------ watching: errors and the health check

    @Test
    void anErrorNobodyExpectedShowsOneSentenceAndTheRequestsNumberNeverTheError() throws Exception {
        Opened answer = browser().send("GET", "/api/help/broken-for-tests", null);
        assertThat(answer.status()).isEqualTo(500);
        Map<String, Object> said = new Answer(500, answer.text()).json();
        assertThat(said.get("message")).isEqualTo("Something went wrong on our side. Please try again in a moment.");
        assertThat(said.get("requestId")).isEqualTo(answer.header("X-Request-Id"));
        assertThat(answer.text()).doesNotContain(BrokenForTests.SECRET).doesNotContain("Exception").doesNotContain("at com.");
    }

    @Test
    void everyAnswerHasANumberOfItsOwnAndAVisitorCannotChooseIt() throws Exception {
        Opened first = browser().send("GET", "/api/session", null);
        Opened second = browser().with("X-Request-Id", "chosen-by-the-visitor").send("GET", "/api/session", null);
        assertThat(first.header("X-Request-Id")).isNotBlank();
        assertThat(second.header("X-Request-Id")).isNotBlank().isNotEqualTo(first.header("X-Request-Id"))
                .isNotEqualTo("chosen-by-the-visitor");
    }

    @Test
    void anAddressThatDoesNotExistAnswersInPlainWords() throws Exception {
        Browser maya = as("maya");
        Opened missing = maya.send("GET", "/api/no-such-thing", null);
        assertThat(missing.status()).isEqualTo(404);
        assertThat(missing.text()).isEqualTo("{\"message\":\"That address doesn't exist.\"}");
        Opened wrongWay = maya.send("PUT", "/api/session", "{}");
        assertThat(wrongWay.status()).isEqualTo(405);
        assertThat(wrongWay.text()).doesNotContain("Exception").doesNotContain("trace");
    }

    @Test
    void aSignInThatIsFarTooLongIsRefusedInPlainWords() throws Exception {
        Answer longPassword = browser().signIn("priya.raman@homeification.example", "p".repeat(300));
        assertThat(longPassword.status()).isEqualTo(400);
        assertThat(longPassword.json()).containsEntry("message", "That password is too long.");
        Answer longEmail = browser().signIn("p".repeat(300) + "@homeification.example", "a-password");
        assertThat(longEmail.status()).isEqualTo(400);
        assertThat(longEmail.body()).doesNotContain("size must be").doesNotContain("must not be");
        Browser visitor = browser();
        visitor.get("/api/session");
        Answer longKey = visitor.post("/api/session/demo", "{\"key\":\"" + "k".repeat(100) + "\"}");
        assertThat(longKey.status()).isEqualTo(400);
        assertThat(longKey.json()).containsEntry("message", "There is no demo account with that name.");
        assertThat(visitor.post("/api/session/demo", "{}").json()).containsEntry("message", "Say which demo account.");
    }

    @Test
    void theHealthCheckSaysOnlyUpAndTheRestOfTheActuatorIsClosed() throws Exception {
        Answer health = browser().get("/actuator/health");
        assertThat(health.status()).isEqualTo(200);
        assertThat(health.json()).containsEntry("status", "UP").doesNotContainKey("components").doesNotContainKey("details");
        for (String closed : List.of("env", "beans", "metrics", "loggers", "heapdump", "configprops", "mappings", "info", "shutdown")) {
            assertThat(browser().get("/actuator/" + closed).status()).as(closed).isEqualTo(404);
        }
        // Also for someone who is signed in, the admin included.
        Browser admin = browser();
        admin.signIn("ines.moreau@homeification.example", ADMIN_PASSWORD);
        assertThat(admin.get("/actuator/env").status()).isEqualTo(404);
    }

    // ------------------------------------------------------------------ safety: the limits

    @Test
    void aBodyThatIsFarTooBigIsRefusedBeforeAnythingReadsIt() throws Exception {
        long before = count("tickets");
        Browser visitor = browser();
        visitor.get("/api/session");
        String big = "x".repeat(1_100_000);
        Answer answer = visitor.post("/api/contact", "{\"name\":\"A\",\"email\":\"a@example.com\",\"text\":\"" + big + "\"}");
        assertThat(answer.status()).isEqualTo(413);
        assertThat(answer.json()).containsEntry("message", "That is too much to send at once.");
        assertThat(count("tickets")).isEqualTo(before);
    }

    /** Only the two addresses that take photos read a big form. Any other address refuses it like any other body. */
    @Test
    void aBigFormWithFilesIsRefusedWhereNoFilesAreTaken() throws Exception {
        Browser visitor = browser();
        visitor.get("/api/session");
        List<Upload> big = List.of(new Upload("big.png", "image/png", new byte[1_100_000]));
        for (String path : List.of("/api/contact", "/api/session", "/api/chatbot/chats")) {
            Answer refused = visitor.upload(path, Map.of(), big);
            assertThat(refused.status()).as(path).isEqualTo(413);
            assertThat(refused.json()).containsEntry("message", "That is too much to send at once.");
        }
        // These take files: the form is read, and answered by their own rules.
        assertThat(as("maya").upload("/api/my/requests/0/photos", Map.of("kind", "Outlet"), big).status()).isIn(400, 404);
        assertThat(as("sales-specialist").upload("/api/operations/visits/0/photos", Map.of("kind", "Outlet"), big).status())
                .isIn(400, 403, 404);
    }

    /** A form that is sent in pieces says no length, so where no files are taken it isn't read at all. */
    @Test
    void aFormWithFilesThatDoesNotSayItsLengthIsRefusedWhereNoFilesAreTaken() throws Exception {
        HttpRequest inPieces = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/contact"))
                .header("Content-Type", "multipart/form-data; boundary=edge")
                .POST(HttpRequest.BodyPublishers.ofInputStream(() -> new ByteArrayInputStream("--edge--\r\n".getBytes())))
                .build();
        HttpResponse<String> refused = HttpClient.newHttpClient().send(inPieces, HttpResponse.BodyHandlers.ofString());
        assertThat(refused.statusCode()).isEqualTo(413);
    }

    @Test
    void manyWrongSignInsFromOneAddressStopThatAddressWhateverTheAccount() throws Exception {
        long mark = historyMark();
        Browser someone = browser();
        for (int i = 0; i < RateLimiter.WRONG_SIGN_INS.times(); i++) {
            assertThat(someone.signIn("nobody" + i + "@homeification.example", "a-guess").status()).isEqualTo(401);
        }
        // The next one is refused before the password is looked at, even the right one.
        String password = (String) demoAccount("sales-specialist").get("password");
        Answer stopped = someone.signIn("priya.raman@homeification.example", password);
        assertThat(stopped.status()).isEqualTo(429);
        assertThat(stopped.json().get("message")).isEqualTo("That's too many tries. Please wait a few minutes, and try again.");
        assertThat(historySince(mark, "too many wrong sign-ins from one address, and was refused")).isEqualTo(1);
        // No account was paused by it: these were not five wrong passwords for one account.
        assertThat(jdbc.sql("select count(*) from accounts where paused_until is not null").query(Long.class).single()).isZero();
        // The "Try as" buttons keep working.
        assertThat(browser().signInAs("sales-specialist").status()).isEqualTo(200);
    }

    @Test
    void signingInRightAnyNumberOfTimesNeverReachesTheLimit() throws Exception {
        String password = (String) demoAccount("sales-specialist").get("password");
        for (int i = 0; i < RateLimiter.WRONG_SIGN_INS.times() + 5; i++) {
            assertThat(browser().signIn("priya.raman@homeification.example", password).status()).isEqualTo(200);
        }
    }

    @Test
    void anAddressWrittenInAHeaderIsNotBelievedSoTheLimitHolds() throws Exception {
        // Five questions in ten minutes for one address. A forged X-Forwarded-For doesn't give a fresh start.
        for (int i = 0; i < RateLimiter.QUESTIONS.times(); i++) {
            Browser visitor = browser().with("X-Forwarded-For", "203.0.113." + i);
            visitor.get("/api/session");
            assertThat(visitor.post("/api/contact", question()).status()).isEqualTo(200);
        }
        Browser oneMore = browser().with("X-Forwarded-For", "203.0.113.99");
        oneMore.get("/api/session");
        assertThat(oneMore.post("/api/contact", question()).status()).isEqualTo(429);
    }

    private static String question() {
        return "{\"name\":\"Alex\",\"email\":\"alex@example.com\",\"text\":\"Do you work in apartments?\"}";
    }

    // ------------------------------------------------------------------ the night

    @Test
    void atNightTheDemoStartsOverAndEndedSessionsAreRemovedButTheHistoryStays() throws Exception {
        demo.startOver(MayasJourney.QUOTE_SENT, null);
        assertThat(count("requests")).isEqualTo(1);
        Browser stays = as("sales-specialist");
        Browser signedOut = as("maya");
        signedOut.delete("/api/session");
        Browser ranOut = as("ceo");
        jdbc.sql("""
                update sessions set expires_at = now() - interval '1 minute'
                where id = (select max(id) from sessions)
                """).update();
        long sessionsBefore = count("sessions");
        long historyBefore = count("history");

        night.run();

        assertThat(count("requests")).isZero();
        assertThat(count("customers")).isEqualTo(1);
        assertThat(jdbc.sql("select started_as from company_day where id = 1").query(String.class).single())
                .isEqualTo(DemoStateService.BRAND_NEW);
        assertThat(count("sessions")).isLessThanOrEqualTo(sessionsBefore - 2);
        assertThat(jdbc.sql("select count(*) from sessions where ended_at is not null or expires_at <= now()")
                .query(Long.class).single()).isZero();
        // Whoever is signed in stays signed in; the others have to sign in again.
        assertThat(stays.get("/api/session").json()).containsEntry("signedIn", true);
        assertThat(ranOut.get("/api/session").json()).containsEntry("signedIn", false);
        assertThat(count("history")).isGreaterThan(historyBefore);
        assertThat(jdbc.sql("select what from history order by id desc limit 1").query(String.class).single())
                .startsWith("Started the demo over for the night, and removed ");

        // Twice is as good as once.
        night.run();
        assertThat(count("requests")).isZero();
    }

    // ------------------------------------------------------------------ the test results

    @Test
    void technologyKeepsTheResultOfEachTestRunAndNeverChangesOne() throws Exception {
        long before = count("test_results");
        Browser admin = browser();
        admin.signIn("ines.moreau@homeification.example", ADMIN_PASSWORD);
        long mark = historyMark();
        Answer added = admin.post("/api/technology/test-results",
                "{\"suite\":\"Browser\",\"version\":\"0.1.0 (abc1234)\",\"passed\":36,\"failed\":1}");
        assertThat(added.status()).isEqualTo(200);
        @SuppressWarnings("unchecked")
        Map<String, Object> newest = (Map<String, Object>) admin.get("/api/technology/test-results").list().get(0);
        assertThat(newest).containsEntry("suite", "Browser").containsEntry("version", "0.1.0 (abc1234)")
                .containsEntry("passed", 36).containsEntry("failed", 1);
        assertThat(newest.get("ranAt")).isNotNull();
        assertThat(count("test_results")).isEqualTo(before + 1);
        assertThat(historySince(mark, "Added the result of a test run: Browser, 36 passed, 1 failed")).isEqualTo(1);

        // A result is never changed or deleted, also not in the database.
        assertThatThrownBy(() -> jdbc.sql("update test_results set failed = 0").update())
                .hasMessageContaining("never changed or deleted");
        assertThatThrownBy(() -> jdbc.sql("delete from test_results").update())
                .hasMessageContaining("never changed or deleted");
        // And starting the demo over keeps them.
        startOver();
        assertThat(count("test_results")).isEqualTo(before + 1);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"suite\":\"Something else\",\"version\":\"1\",\"passed\":1,\"failed\":0}",
        "{\"suite\":\"Backend\",\"version\":\"1\",\"passed\":0,\"failed\":0}",
        "{\"suite\":\"Backend\",\"version\":\"\",\"passed\":1,\"failed\":0}",
        "{\"suite\":\"Backend\",\"version\":\"1\",\"passed\":-1,\"failed\":0}",
        "{\"suite\":\"Backend\",\"version\":\"1\",\"passed\":1.5,\"failed\":0}",
        "{\"suite\":\"Backend\",\"version\":\"1\",\"failed\":0}",
        "{}",
    })
    void aResultThatMakesNoSenseIsRefused(String body) throws Exception {
        long before = count("test_results");
        Browser admin = browser();
        admin.signIn("ines.moreau@homeification.example", ADMIN_PASSWORD);
        assertThat(admin.post("/api/technology/test-results", body).status()).isEqualTo(400);
        assertThat(count("test_results")).isEqualTo(before);
    }

    @Test
    void onlyTechnologyAndTheAdminReadOrAddTestResults() throws Exception {
        long before = count("test_results");
        long mark = historyMark();
        Browser priya = as("sales-specialist");
        assertThat(priya.get("/api/technology/test-results").status()).isEqualTo(403);
        assertThat(priya.post("/api/technology/test-results",
                "{\"suite\":\"Backend\",\"version\":\"1\",\"passed\":1,\"failed\":0}").status()).isEqualTo(403);
        assertThat(browser().get("/api/technology/test-results").status()).isEqualTo(401);
        assertThat(count("test_results")).isEqualTo(before);
        assertThat(historySince(mark, "refused")).isEqualTo(2);
        Browser technology = asPerson("Tess", "Technologist", "chief-technology");
        assertThat(technology.get("/api/technology/test-results").status()).isEqualTo(200);
    }
}
