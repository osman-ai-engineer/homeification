package com.homeification;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * Part 8, the demo state "a-busy-week": a dozen invented customers at different steps, and Maya
 * finished, so the weekly results have something to count.
 */
class BusyWeekTest extends TestBase {

    @AfterEach
    void anEmptyCompanyAgain() {
        startOver();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Object value) {
        return (Map<String, Object>) value;
    }

    @SuppressWarnings("unchecked")
    private static List<Object> list(Object value) {
        return (List<Object>) value;
    }

    @Test
    void theBusyWeekCountsWhatItsCustomersDid() throws Exception {
        demo.startOver("a-busy-week", null);
        assertThat(demo.clock().today().toString()).isEqualTo("2027-03-05");

        // Everyone is invented, with an address nobody can own.
        assertThat(count("customers")).isEqualTo(15);
        assertThat(jdbc.sql("select count(*) from customers where email not like '%@example.com'").query(Long.class).single())
                .isZero();

        Map<String, Object> page = as("ceo").get("/api/executive/results").json();
        assertThat(map(page.get("week"))).containsEntry("from", "2027-03-01").containsEntry("asked", 3)
                .containsEntry("gotAPrice", 2).containsEntry("signed", 1).containsEntry("finished", 2).containsEntry("closed", 3);
        assertThat(map(page.get("weekBefore"))).containsEntry("from", "2027-02-22").containsEntry("asked", 3)
                .containsEntry("gotAPrice", 2).containsEntry("signed", 2).containsEntry("finished", 1).containsEntry("closed", 1);
        // Why they were closed: each reason once this week.
        List<Object> why = list(page.get("closedWhy"));
        assertThat(why).hasSize(3).allSatisfy(reason -> assertThat(map(reason).get("howMany")).isEqualTo(1));
        assertThat(list(page.get("closedWhyBefore"))).hasSize(1);

        // The money: one customer signed this week, a refund was paid, and payments came in.
        Map<String, Object> money = map(page.get("money"));
        long signed = ((Number) money.get("salesSignedCents")).longValue();
        assertThat(signed).isEqualTo(jdbc.sql("""
                select coalesce(sum(q.total_cents), 0) from agreements a join quotes q on q.id = a.quote_id
                where a.signed_at >= timestamptz '2027-03-01 00:00 America/New_York'
                """).query(Long.class).single()).isPositive();
        assertThat(((Number) money.get("refundsCents")).longValue()).isPositive();
        assertThat(((Number) money.get("paymentsCents")).longValue()).isPositive();
        assertThat(((Number) money.get("supplierBillsCents")).longValue()).isPositive();

        // Four homes were finished in the eight weeks: Maya's and three more. The waits are their average.
        Map<String, Object> waits = map(page.get("waits"));
        assertThat(waits).containsEntry("homes", 4);
        assertThat(list(waits.get("by")).stream().mapToLong(each -> ((Number) map(each).get("seconds")).longValue()).sum())
                .isCloseTo(((Number) waits.get("seconds")).longValue(), org.assertj.core.data.Offset.offset(4L));
        // The goal of the business plan stands against this week's two homes.
        assertThat(map(list(page.get("goals")).get(0))).containsEntry("thisWeek", 2);

        // Maya's own sixteen days stay exactly as the journey tells them.
        Map<String, Object> record = record(as("sales-specialist"), mayasCustomerId());
        Map<String, Object> hers = map(map(list(record.get("waits")).get(0)).get("waits"));
        assertThat(hers).containsEntry("inWords", "16 days").containsEntry("seconds", 1_388_880);
        assertThat(as("maya").get("/api/my/requests").list()).hasSize(1);
        assertThat(statusOf(mayasRequestId())).isEqualTo("Finished");
    }

    @Test
    void theBusyWeekIsOnTheListOfDemoStatesAndStartsOverCleanly() throws Exception {
        assertThat(demo.states().stream().map(Object::toString).toList().toString()).contains("a-busy-week");
        demo.startOver("a-busy-week", null);
        long requests = count("requests");
        // Played twice, it is the same company.
        demo.startOver("a-busy-week", null);
        assertThat(count("requests")).isEqualTo(requests);
        startOver();
        assertThat(count("requests")).isZero();
        assertThat(as("ceo").get("/api/executive/results").json().get("waits")).isNull();
    }
}
