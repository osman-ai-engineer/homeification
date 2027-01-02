package com.homeification;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * Part 8, the weekly results: the funnel and the money of a week, how long customers wait and for
 * whom, and the goals. Counted on Maya's finished journey, where every number is known.
 */
class ResultsTest extends TestBase {

    @AfterEach
    void anEmptyCompanyAgain() {
        startOver();
        jdbc.sql("delete from goals where set_by is not null").update();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Object value) {
        return (Map<String, Object>) value;
    }

    @SuppressWarnings("unchecked")
    private static List<Object> list(Object value) {
        return (List<Object>) value;
    }

    private static Map<String, Object> wait(Map<String, Object> waits, String who) {
        return list(waits.get("by")).stream().map(ResultsTest::map).filter(each -> who.equals(each.get("who")))
                .findFirst().orElseThrow();
    }

    @Test
    void mayasSixteenDaysAndTheFourWaitsExactly() throws Exception {
        demo.startOver("no-more-rounds", null);
        Map<String, Object> page = as("ceo").get("/api/executive/results").json();
        Map<String, Object> waits = map(page.get("waits"));

        // From Tuesday January 12, 7:42 pm to Thursday January 28, 9:30 pm: 16 days and almost 2 hours.
        assertThat(waits).containsEntry("homes", 1).containsEntry("inWords", "16 days").containsEntry("seconds", 1_388_880);
        List<Object> by = list(waits.get("by"));
        assertThat(by.stream().map(each -> map(each).get("who")).toList())
                .containsExactly("Homeification", "The day the customer picked", "The supplier", "The customer");
        assertThat(wait(waits, "Homeification")).containsEntry("seconds", 498_480).containsEntry("inWords", "Almost 6 days");
        assertThat(wait(waits, "The day the customer picked")).containsEntry("seconds", 410_400)
                .containsEntry("inWords", "Almost 5 days");
        assertThat(wait(waits, "The supplier")).containsEntry("seconds", 277_200).containsEntry("inWords", "Just over 3 days");
        assertThat(wait(waits, "The customer")).containsEntry("seconds", 202_800).containsEntry("inWords", "Just over 2 days");
        // The four add up to the whole: no hour is counted twice, and none is lost.
        assertThat(by.stream().mapToInt(each -> (Integer) map(each).get("seconds")).sum()).isEqualTo(1_388_880);

        // Our longest wait: the weekend between signing and the order.
        Map<String, Object> longest = map(waits.get("longest"));
        assertThat(longest).containsEntry("status", "Signed and paid").containsEntry("seconds", 214_800)
                .containsEntry("overAWeekend", true);
        assertThat(longest.get("from").toString()).startsWith("2027-01-16T02:20");
        assertThat(longest.get("to").toString()).startsWith("2027-01-18T14:00");
    }

    @Test
    void theWeeksOfMayasJourneyCountTheFunnelAndTheMoney() throws Exception {
        demo.startOver("no-more-rounds", null);
        Browser ceo = as("ceo");

        // The state ends on Monday March 1. The week Maya finished, picked by its Thursday:
        assertThat(ceo.get("/api/executive/results").json().get("thisWeek")).isEqualTo("2027-03-01");
        Map<String, Object> last = ceo.get("/api/executive/results?week=2027-01-28").json();
        assertThat(last.get("thisWeek")).isEqualTo("2027-03-01");
        assertThat(map(last.get("week"))).containsEntry("from", "2027-01-25").containsEntry("to", "2027-01-31")
                .containsEntry("asked", 0).containsEntry("gotAPrice", 0).containsEntry("signed", 0)
                .containsEntry("finished", 1).containsEntry("closed", 0);
        assertThat(map(last.get("money"))).containsEntry("salesSignedCents", 0).containsEntry("paymentsCents", 150_000)
                .containsEntry("refundsCents", 0).containsEntry("supplierBillsCents", 0);
        assertThat(map(last.get("weekBefore"))).containsEntry("from", "2027-01-18").containsEntry("finished", 0);
        assertThat(map(last.get("moneyBefore"))).containsEntry("supplierBillsCents", 140_000).containsEntry("paymentsCents", 0);
        assertThat(list(last.get("closedWhy"))).isEmpty();
        // Eight weeks, the newest first.
        List<Object> weeks = list(last.get("weeks"));
        assertThat(weeks).hasSize(8);
        assertThat(map(weeks.get(0)).get("from")).isEqualTo("2027-01-25");
        assertThat(map(weeks.get(7)).get("from")).isEqualTo("2026-12-07");
        assertThat(map(weeks.get(2))).containsEntry("from", "2027-01-11").containsEntry("asked", 1)
                .containsEntry("gotAPrice", 1).containsEntry("signed", 1).containsEntry("finished", 0);

        // The week she asked, picked by any of its days.
        Map<String, Object> first = ceo.get("/api/executive/results?week=2027-01-14").json();
        assertThat(map(first.get("week"))).containsEntry("from", "2027-01-11").containsEntry("asked", 1)
                .containsEntry("gotAPrice", 1).containsEntry("signed", 1).containsEntry("finished", 0);
        assertThat(map(first.get("money"))).containsEntry("salesSignedCents", 300_000).containsEntry("paymentsCents", 150_000)
                .containsEntry("supplierBillsCents", 0);
        assertThat(map(first.get("weekBefore"))).containsEntry("asked", 0);
        // No home was finished in the eight weeks up to that one, so there is nothing to add up.
        assertThat(first.get("waits")).isNull();

        // Nothing in the results says who a customer is.
        assertThat(ceo.get("/api/executive/results").body()).doesNotContain("Maya").doesNotContain("Okafor")
                .doesNotContain("example.com").doesNotContain("717-555");

        assertThat(ceo.get("/api/executive/results?week=2027-03-08").json().get("message")).isEqualTo("That week hasn't come yet.");
        assertThat(ceo.get("/api/executive/results?week=soon").status()).isEqualTo(400);
        assertThat(ceo.get("/api/executive/results?week=1900-01-01").status()).isEqualTo(400);
    }

    @Test
    void aRequestThatWasClosedIsCountedWithItsReason() throws Exception {
        startOver();
        askAsMaya(browser());
        Browser priya = as("sales-specialist");
        long request = mayasRequestId();
        assertThat(press(priya, request, "take").status()).isEqualTo(200);
        assertThat(press(priya, request, "close", "\"reason\": \"changed their mind\", \"said\": \"Not this year.\"").status()).isEqualTo(200);
        Map<String, Object> page = as("ceo").get("/api/executive/results").json();
        assertThat(map(page.get("week"))).containsEntry("asked", 1).containsEntry("closed", 1).containsEntry("finished", 0);
        assertThat(list(page.get("closedWhy"))).hasSize(1);
        assertThat(map(list(page.get("closedWhy")).get(0))).containsEntry("howMany", 1);
        assertThat(map(list(page.get("closedWhy")).get(0)).get("reason").toString()).isNotBlank();
        assertThat(page.get("waits")).isNull();
    }

    @Test
    void oneCustomersWaitsAreOnTheirRecordInTheirName() throws Exception {
        demo.startOver("no-more-rounds", null);
        Map<String, Object> record = record(as("sales-specialist"), mayasCustomerId());
        List<Object> waits = list(record.get("waits"));
        assertThat(waits).hasSize(1);
        Map<String, Object> hers = map(map(waits.get(0)).get("waits"));
        assertThat(hers).containsEntry("inWords", "16 days");
        assertThat(wait(hers, "Maya")).containsEntry("inWords", "Just over 2 days");
        assertThat(wait(hers, "The day Maya picked")).containsEntry("inWords", "Almost 5 days");
        assertThat(wait(hers, "Homeification")).containsEntry("inWords", "Almost 6 days");
        assertThat(wait(hers, "The supplier")).containsEntry("inWords", "Just over 3 days");

        // While a request isn't finished, there is nothing to add up yet.
        demo.startOver("quote-sent", null);
        assertThat(list(record(as("sales-specialist"), mayasCustomerId()).get("waits"))).isEmpty();
    }

    @Test
    void onlyTheFounderAndTheChiefExecutiveOfficerReadTheResults() throws Exception {
        long mark = historyMark();
        assertThat(asPerson("Nora", "Lindqvist", "founder").get("/api/executive/results").status()).isEqualTo(200);
        assertThat(as("ceo").get("/api/executive/results").status()).isEqualTo(200);
        for (String role : List.of("sales-specialist", "sales-manager", "accounting-associate", "maya")) {
            assertThat(as(role).get("/api/executive/results").status()).isEqualTo(403);
        }
        assertThat(as("sales-manager").post("/api/executive/goals",
                "{\"measure\": \"signed\", \"today\": 1, \"howMuch\": 1000, \"byWhen\": \"2028-01-01\"}").status()).isEqualTo(403);
        assertThat(historySince(mark, "Tried to read the results of a week, and was refused")).isEqualTo(4);
        assertThat(historySince(mark, "Tried to set a goal, and was refused")).isEqualTo(1);
        assertThat(browser().get("/api/executive/results").status()).isEqualTo(401);
        assertThat(count("goals")).isEqualTo(1);
    }

    @Test
    void theGoalOfTheBusinessPlanStandsBesideTheWeeksNumberAndTheCeoSetsANewOne() throws Exception {
        demo.startOver("no-more-rounds", null);
        Browser ceo = as("ceo");
        Map<String, Object> page = ceo.get("/api/executive/results?week=2027-01-28").json();
        assertThat(page).containsEntry("youMaySetGoals", true);
        List<Object> goals = list(page.get("goals"));
        assertThat(goals).hasSize(1);
        // "100 homes a week, up from 80", against the one home of this week.
        assertThat(map(goals.get(0))).containsEntry("measure", "finished").containsEntry("what", "Homes made smart each week")
                .containsEntry("today", 80).containsEntry("howMuch", 100).containsEntry("byWhen", "2027-12-31")
                .containsEntry("thisWeek", 1);

        long mark = historyMark();
        String goal = "{\"measure\": \"signed\", \"today\": 85, \"howMuch\": 110, \"byWhen\": \"2027-12-31\"}";
        Answer set = ceo.post("/api/executive/goals?week=2027-01-14", goal);
        assertThat(set.status()).isEqualTo(200);
        // The answer is the week the page showed, with the new goal against that week's number.
        assertThat(map(set.json().get("week")).get("from")).isEqualTo("2027-01-11");
        Map<String, Object> signed = list(set.json().get("goals")).stream().map(ResultsTest::map)
                .filter(each -> "signed".equals(each.get("measure"))).findFirst().orElseThrow();
        assertThat(signed).containsEntry("what", "Customers who sign each week").containsEntry("howMuch", 110)
                .containsEntry("thisWeek", 1).containsEntry("setBy", "Victor Adeyemi");
        assertThat(historySince(mark, "Set a goal: Customers who sign each week, 110 by")).isEqualTo(1);
        // A double click sets one goal.
        assertThat(ceo.post("/api/executive/goals", goal).json().get("message")).isEqualTo("This is the goal already.");
        assertThat(count("goals")).isEqualTo(2);

        assertThat(ceo.post("/api/executive/goals", "{\"measure\": \"smiles\", \"today\": 1, \"howMuch\": 2, \"byWhen\": \"2027-12-31\"}")
                .json().get("message")).isEqualTo("Choose what the goal counts.");
        assertThat(ceo.post("/api/executive/goals", "{\"measure\": \"signed\", \"today\": 1, \"howMuch\": 0, \"byWhen\": \"2027-12-31\"}")
                .json().get("message").toString()).startsWith("Write how many each week");
        assertThat(ceo.post("/api/executive/goals", "{\"measure\": \"signed\", \"today\": -1, \"howMuch\": 5, \"byWhen\": \"2027-12-31\"}")
                .json().get("message").toString()).startsWith("Write where we stand today");
        assertThat(ceo.post("/api/executive/goals", "{\"measure\": \"signed\", \"today\": 1, \"howMuch\": 5, \"byWhen\": \"2027-01-01\"}")
                .json().get("message").toString()).startsWith("Choose a day after today");
        assertThat(ceo.post("/api/executive/goals", "{\"measure\": \"signed\", \"today\": 1, \"howMuch\": 5, \"byWhen\": \"\"}")
                .json().get("message").toString()).startsWith("Choose the day the goal should be reached by");
        assertThat(count("goals")).isEqualTo(2);

        // Starting the demo over keeps the goal of the business plan, and forgets the ones set in the demo.
        startOver();
        assertThat(count("goals")).isEqualTo(1);
    }
}
