package com.homeification;

import static org.assertj.core.api.Assertions.assertThat;

import com.homeification.service.shared.StatusService;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * "Move to the next installation day": one click that goes there one working day at a time, so it
 * ends exactly where pressing "Move to the next working day" that often ends.
 */
class InstallationDayClockTest extends StepSixTestBase {

    private static final String ADMIN = "ines.moreau@homeification.example";
    private static final String CLOCK = "/api/technology/clock";
    private static final String MOVE = "/api/technology/clock/installation-day";
    private static final String TO_TUESDAY = "{\"day\": \"" + TUESDAY + "\"}";

    @Autowired
    private StatusService statuses;

    private Browser admin() throws Exception {
        Browser admin = browser();
        assertThat(admin.signIn(ADMIN, ADMIN_PASSWORD).status()).isEqualTo(200);
        return admin;
    }

    /** What the company holds after the days passed: enough to see that the same things happened. */
    private Map<String, Object> whatHappened() {
        Map<String, Object> all = new TreeMap<>();
        all.put("today", clock.today().toString());
        all.put("status", statusOf(request));
        jdbc.sql("select kind, count(*) as sent from emails group by kind").query()
                .listOfRows().forEach(row -> all.put("emails " + row.get("kind"), row.get("sent")));
        for (String table : List.of("emails", "statuses", "notes", "project_issues", "installations where freed_at is null")) {
            all.put(table, count(table));
        }
        return all;
    }

    @ParameterizedTest
    @ValueSource(strings = {"ordered", "ready-to-install"})
    void oneClickEndsExactlyWherePressingNextWorkingDayThatOftenEnds(String state) throws Exception {
        startAt(state);
        Browser admin = admin();
        int presses = 0;
        while (!clock.today().toString().equals(TUESDAY)) {
            assertThat(admin.post("/api/technology/clock/next-working-day", "").status()).isEqualTo(200);
            assertThat(++presses).isLessThan(10);
        }
        Map<String, Object> stepByStep = whatHappened();

        startAt(state);
        long mark = historyMark();
        assertThat(admin.get(CLOCK).json()).containsEntry("nextInstallationDay", TUESDAY);
        Answer moved = admin.post(MOVE, TO_TUESDAY);
        assertThat(moved.status()).isEqualTo(200);
        assertThat(moved.json()).containsEntry("today", TUESDAY).containsEntry("workingDay", true);
        assertThat(moved.json().get("nextInstallationDay")).isNull();
        assertThat(whatHappened()).isEqualTo(stepByStep);
        // One line for the whole move, with the day, and none for each day on the way.
        assertThat(jdbc.sql("select what || ' | ' || record from history where id > :mark and what like 'Moved the company%'")
                .param("mark", mark).query(String.class).list())
                .containsExactly("Moved the company to the installation day, " + presses + " working days on | " + TUESDAY);
    }

    @Test
    void theEmailOfTheDayBeforeGoesOutOnceAndTheInstallationSpecialistCanStart() throws Exception {
        startAt("ready-to-install");
        Browser admin = admin();
        assertThat(emails("who-is-coming")).isZero();
        assertThat(admin.post(MOVE, TO_TUESDAY).status()).isEqualTo(200);

        assertThat(clock.today()).isEqualTo(LocalDate.of(2027, 1, 26));
        assertThat(jdbc.sql("select subject from emails where kind = 'who-is-coming'").query(String.class).list())
                .containsExactly("We'll be with you tomorrow");
        // It went out on Monday, the working day before, not on the day the click was made.
        assertThat(jdbc.sql("""
                select (sent_at at time zone 'America/New_York')::date::text from emails where kind = 'who-is-coming'
                """).query(String.class).single()).isEqualTo("2027-01-25");

        Browser dana = as("installation-specialist");
        assertThat(list(job(dana, request).get("actions"))).contains("start");
        assertThat(onTheJob(dana, request, "start", null).status()).isEqualTo(200);
        assertThat(statusOf(request)).isEqualTo("Installing");
    }

    @Test
    void withNoInstallationPlannedNothingMoves() throws Exception {
        startOver();
        Browser admin = admin();
        long mark = historyMark();
        assertThat(admin.get(CLOCK).json().get("nextInstallationDay")).isNull();

        Answer answer = admin.post(MOVE, TO_TUESDAY);
        assertThat(answer.status()).isEqualTo(400);
        assertThat(answer.json()).containsEntry("message", "No installation is planned after today.");
        assertThat(admin.post(MOVE, "{}").json()).containsEntry("message", "Say which installation day.");
        assertThat(clock.today()).isEqualTo(LocalDate.of(2027, 1, 12));
        assertThat(historySince(mark, "Moved the company")).isZero();
    }

    @Test
    void aSecondClickChangesNothingMore() throws Exception {
        startAt("ready-to-install");
        Browser admin = admin();
        assertThat(admin.post(MOVE, TO_TUESDAY).status()).isEqualTo(200);
        long mark = historyMark();
        long emails = count("emails");

        Answer second = admin.post(MOVE, TO_TUESDAY);
        assertThat(second.status()).isEqualTo(400);
        assertThat(second.json()).containsEntry("message", "No installation is planned after today.");
        assertThat(clock.today()).isEqualTo(LocalDate.of(2027, 1, 26));
        assertThat(count("emails")).isEqualTo(emails);
        assertThat(historySince(mark, "Moved the company")).isZero();
    }

    @Test
    void twoClicksInTheSameMomentNeverGoPastTheInstallationDay() throws Exception {
        startAt("ready-to-install");
        Browser one = admin();
        Browser two = admin();
        java.util.concurrent.ExecutorService both = java.util.concurrent.Executors.newFixedThreadPool(2);
        java.util.concurrent.CountDownLatch go = new java.util.concurrent.CountDownLatch(1);
        try {
            java.util.concurrent.Future<Answer> first = both.submit(() -> {
                go.await();
                return one.post(MOVE, TO_TUESDAY);
            });
            java.util.concurrent.Future<Answer> second = both.submit(() -> {
                go.await();
                return two.post(MOVE, TO_TUESDAY);
            });
            go.countDown();
            // Each working day is taken by one of the two, so both may have moved, or one was refused.
            assertThat(List.of(first.get().status(), second.get().status())).contains(200).isSubsetOf(200, 400);
        } finally {
            both.shutdown();
        }
        assertThat(clock.today()).isEqualTo(LocalDate.of(2027, 1, 26));
        assertThat(emails("who-is-coming")).isEqualTo(1);
    }

    @Test
    void aSecondClickNeverGoesOnToAnotherCustomersLaterDay() throws Exception {
        startAt("ready-to-install");
        Browser jordan = jordanWithAPrice("9 Sample Road, 17011");
        long jordans = jordansRequestId();
        String later = list(row(myRequest(jordan, jordans).get("signing")).get("days")).stream().map(Object::toString)
                .filter(day -> day.compareTo(TUESDAY) > 0).findFirst().orElseThrow();
        assertThat(sign(jordan, jordans, later, true).status()).isEqualTo(200);
        Browser admin = admin();

        // A page that is out of date asks for a day that is not the next one.
        Answer wrongDay = admin.post(MOVE, "{\"day\": \"" + later + "\"}");
        assertThat(wrongDay.status()).isEqualTo(400);
        assertThat(wrongDay.json()).containsEntry("message", "The next installation day has changed. Please look at the clock again.");
        assertThat(clock.today()).isEqualTo(LocalDate.of(2027, 1, 21));

        Answer first = admin.post(MOVE, TO_TUESDAY);
        assertThat(first.json()).containsEntry("today", TUESDAY).containsEntry("nextInstallationDay", later);
        Answer second = admin.post(MOVE, TO_TUESDAY);
        assertThat(second.status()).isEqualTo(400);
        assertThat(second.json()).containsEntry("message", "The next installation day has changed. Please look at the clock again.");
        assertThat(clock.today()).isEqualTo(LocalDate.of(2027, 1, 26));
    }

    @Test
    void aDayThatWasGivenBackOrARequestThatIsOverIsNotTheNextInstallationDay() throws Exception {
        startAt("ready-to-install");
        Browser admin = admin();
        assertThat(admin.get(CLOCK).json()).containsEntry("nextInstallationDay", TUESDAY);
        // Her request is closed, which gives her day back.
        statuses.close(request, "The customer cancelled");
        assertThat(admin.get(CLOCK).json().get("nextInstallationDay")).isNull();
        assertThat(admin.post(MOVE, TO_TUESDAY).json()).containsEntry("message", "No installation is planned after today.");
        assertThat(clock.today()).isEqualTo(LocalDate.of(2027, 1, 21));
    }

    @Test
    void aRoleThatMayNotRunTheDemoIsRefusedAndTheRefusalIsInTheHistory() throws Exception {
        startAt("ready-to-install");
        long mark = historyMark();
        Answer refused = as("sales-specialist").post(MOVE, TO_TUESDAY);
        assertThat(refused.status()).isEqualTo(403);
        assertThat(as("maya").post(MOVE, TO_TUESDAY).status()).isEqualTo(403);
        Browser nobody = browser();
        nobody.get("/api/session");
        assertThat(nobody.post(MOVE, TO_TUESDAY).status()).isEqualTo(401);

        assertThat(clock.today()).isEqualTo(LocalDate.of(2027, 1, 21));
        assertThat(jdbc.sql("""
                select count(*) from history where id > :mark and who = 'Priya Raman'
                and what = 'Tried to move the company to the next installation day, and was refused'
                """).param("mark", mark).query(Long.class).single()).isEqualTo(1);
    }
}
