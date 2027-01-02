package com.homeification;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

/**
 * "Move to the end of the free help" and "Move to the end of the warranty": one click that goes to
 * the first working day after it, one working day at a time, so it ends exactly where pressing
 * "Move to the next working day" that often ends.
 *
 * Maya signed her test list on Thursday, January 28, 2027. Her 30 days of free help end on Saturday,
 * February 27, and her warranty on Friday, January 28, 2028.
 */
class EndOfHelpAndWarrantyClockTest extends StepEightTestBase {

    private static final String ADMIN = "ines.moreau@homeification.example";
    private static final String CLOCK = "/api/technology/clock";
    private static final String TO_FREE_HELP = "/api/technology/clock/end-of-free-help";
    private static final String TO_WARRANTY = "/api/technology/clock/end-of-warranty";
    private static final String MARCH_1 = "2027-03-01";
    private static final String JANUARY_31 = "2028-01-31";

    private Browser admin() throws Exception {
        Browser admin = browser();
        assertThat(admin.signIn(ADMIN, ADMIN_PASSWORD).status()).isEqualTo(200);
        return admin;
    }

    private static String day(String day) {
        return "{\"day\": \"" + day + "\"}";
    }

    /** What the company holds after the days passed: enough to see that the same things happened. */
    private Map<String, Object> whatHappened() {
        Map<String, Object> all = new TreeMap<>();
        all.put("today", clock.today().toString());
        all.put("status", statusOf(request));
        jdbc.sql("select kind, count(*) as sent from emails group by kind").query()
                .listOfRows().forEach(row -> all.put("emails " + row.get("kind"), row.get("sent")));
        all.put("statuses", count("statuses"));
        all.put("ticket_statuses", count("ticket_statuses"));
        return all;
    }

    @Test
    void theClockNamesTheFirstWorkingDayAfterEach() throws Exception {
        at("finished");
        Map<String, Object> now = admin().get(CLOCK).json();
        // Saturday, February 27 is the last day of her free help: Monday is the first working day after it.
        assertThat(now).containsEntry("afterFreeHelp", MARCH_1).containsEntry("afterWarranty", JANUARY_31);
        assertThat(now.get("nextInstallationDay")).isNull();
    }

    @Test
    void oneClickToTheEndOfTheFreeHelpEndsWherePressingNextWorkingDayThatOftenEnds() throws Exception {
        at("finished");
        Browser admin = admin();
        int presses = 0;
        while (!clock.today().toString().equals(MARCH_1)) {
            assertThat(admin.post("/api/technology/clock/next-working-day", "").status()).isEqualTo(200);
            assertThat(++presses).isLessThan(30);
        }
        Map<String, Object> stepByStep = whatHappened();

        at("finished");
        admin = admin();
        long mark = historyMark();
        Answer moved = admin.post(TO_FREE_HELP, day(MARCH_1));
        assertThat(moved.status()).isEqualTo(200);
        assertThat(moved.json()).containsEntry("today", MARCH_1).containsEntry("workingDay", true)
                .containsEntry("afterWarranty", JANUARY_31);
        assertThat(moved.json().get("afterFreeHelp")).isNull();
        assertThat(whatHappened()).isEqualTo(stepByStep);
        // We asked her on the day we arrived, once.
        assertThat(emails("happy")).isEqualTo(1);
        assertThat(jdbc.sql("""
                select (sent_at at time zone 'America/New_York')::date::text from emails where kind = 'happy'
                """).query(String.class).single()).isEqualTo(MARCH_1);
        // One line for the whole move, with the day, and none for each day on the way.
        assertThat(jdbc.sql("select what || ' | ' || record from history where id > :mark and what like 'Moved the company%'")
                .param("mark", mark).query(String.class).list())
                .containsExactly("Moved the company to the end of the free help, " + presses + " working days on | " + MARCH_1);
    }

    @Test
    void aSecondClickChangesNothingMore() throws Exception {
        at("finished");
        Browser admin = admin();
        assertThat(admin.post(TO_FREE_HELP, day(MARCH_1)).status()).isEqualTo(200);
        long mark = historyMark();
        long emails = count("emails");

        Answer second = admin.post(TO_FREE_HELP, day(MARCH_1));
        assertThat(second.status()).isEqualTo(400);
        assertThat(second.json()).containsEntry("message", "No free help ends after today.");
        assertThat(clock.today()).isEqualTo(LocalDate.of(2027, 3, 1));
        assertThat(count("emails")).isEqualTo(emails);
        assertThat(historySince(mark, "Moved the company")).isZero();
    }

    @Test
    void oneClickToTheEndOfTheWarrantyPassesTheWholeYearAndARepairIsThenANewQuote() throws Exception {
        at("finished");
        Browser admin = admin();
        long mark = historyMark();

        Answer moved = admin.post(TO_WARRANTY, day(JANUARY_31));
        assertThat(moved.status()).isEqualTo(200);
        assertThat(moved.json()).containsEntry("today", JANUARY_31).containsEntry("workingDay", true);
        assertThat(moved.json().get("afterFreeHelp")).isNull();
        assertThat(moved.json().get("afterWarranty")).isNull();
        assertThat(jdbc.sql("select what || ' | ' || record from history where id > :mark and what like 'Moved the company%'")
                .param("mark", mark).query(String.class).list())
                .containsExactly("Moved the company to the end of the warranty, 262 working days on | " + JANUARY_31);

        // The year in between happened: we asked if she is happy in March, and once more a week later.
        assertThat(jdbc.sql("""
                select kind || ' ' || (sent_at at time zone 'America/New_York')::date from emails
                where kind like 'happy%' order by id
                """).query(String.class).list()).containsExactly("happy 2027-03-01", "happy-again 2027-03-08");

        Answer repair = open(as("maya"), request, INSTALLED, "The hallway sensor stopped working.");
        assertThat(repair.status()).isEqualTo(400);
        assertThat(repair.json()).containsEntry("message", "Your warranty ended on January 28, 2028. A repair is now a "
                + "new quote: choose \"I want something new\" on your page, and tell us what doesn't work.");

        Answer second = admin.post(TO_WARRANTY, day(JANUARY_31));
        assertThat(second.status()).isEqualTo(400);
        assertThat(second.json()).containsEntry("message", "No warranty ends after today.");
        assertThat(clock.today()).isEqualTo(LocalDate.of(2028, 1, 31));
    }

    @Test
    void aDayThatIsNotTheNextOneIsRefusedAndTheClockStays() throws Exception {
        at("finished");
        Browser admin = admin();

        // A page that is out of date, or one button's day sent to the other button's address.
        Answer wrongHelp = admin.post(TO_FREE_HELP, day(JANUARY_31));
        assertThat(wrongHelp.status()).isEqualTo(400);
        assertThat(wrongHelp.json()).containsEntry("message",
                "The day the free help ends next has changed. Please look at the clock again.");
        Answer wrongWarranty = admin.post(TO_WARRANTY, day(MARCH_1));
        assertThat(wrongWarranty.status()).isEqualTo(400);
        assertThat(wrongWarranty.json()).containsEntry("message",
                "The day the warranty ends next has changed. Please look at the clock again.");
        assertThat(admin.post(TO_FREE_HELP, "{}").json()).containsEntry("message", "Say which day.");
        assertThat(admin.post(TO_WARRANTY, "{}").json()).containsEntry("message", "Say which day.");
        assertThat(clock.today()).isEqualTo(LocalDate.of(2027, 1, 28));
    }

    @Test
    void withNoFinishedHomeThereIsNoDayToMoveTo() throws Exception {
        // Everything is installed, and she has her test list: nothing is signed yet.
        at("testing");
        Browser admin = admin();
        long mark = historyMark();
        Map<String, Object> now = admin.get(CLOCK).json();
        assertThat(now.get("afterFreeHelp")).isNull();
        assertThat(now.get("afterWarranty")).isNull();

        assertThat(admin.post(TO_FREE_HELP, day(MARCH_1)).json()).containsEntry("message", "No free help ends after today.");
        assertThat(admin.post(TO_WARRANTY, day(JANUARY_31)).json()).containsEntry("message", "No warranty ends after today.");
        assertThat(clock.today()).isEqualTo(LocalDate.of(2027, 1, 26));
        assertThat(historySince(mark, "Moved the company")).isZero();
    }

    @Test
    void aRoleThatMayNotRunTheDemoIsRefusedAndTheRefusalIsInTheHistory() throws Exception {
        at("finished");
        long mark = historyMark();
        for (String address : List.of(TO_FREE_HELP, TO_WARRANTY)) {
            assertThat(as("sales-specialist").post(address, day(MARCH_1)).status()).isEqualTo(403);
            assertThat(maya.post(address, day(MARCH_1)).status()).isEqualTo(403);
            Browser nobody = browser();
            nobody.get("/api/session");
            assertThat(nobody.post(address, day(MARCH_1)).status()).isEqualTo(401);
        }

        assertThat(clock.today()).isEqualTo(LocalDate.of(2027, 1, 28));
        assertThat(jdbc.sql("""
                select what from history where id > :mark and who = 'Priya Raman' and what like 'Tried%' order by id
                """).param("mark", mark).query(String.class).list()).containsExactly(
                        "Tried to move the company to the end of the free help, and was refused",
                        "Tried to move the company to the end of the warranty, and was refused");
    }
}
