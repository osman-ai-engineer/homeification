package com.homeification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Support packages: Plus and Care, taken and stopped on the customer's own page, paid month by month. */
class PackageTest extends StepEightTestBase {

    @BeforeEach
    void mayasHomeIsFinished() throws Exception {
        at("finished");
        clock.setTo(on(2, 9, 20, 40));
    }

    private Answer take(Browser customer, String key, Boolean paymentWorks) throws Exception {
        return customer.post("/api/my/package", "{\"packageKey\": " + json(key)
                + (paymentWorks == null ? "" : ", \"paymentWorks\": " + paymentWorks) + "}");
    }

    private Map<String, Object> hers() throws Exception {
        return row(help(maya).get("yourPackage"));
    }

    @Test
    void productAndServicesOffersPlusAndCareExactlyAsTheTableSays() throws Exception {
        Browser product = asPerson("Nora", "Hale", "services-specialist");

        List<Object> offers = product.get("/api/product/package-guide").list();

        assertThat(offers).hasSize(2);
        assertThat(row(offers.get(0))).containsEntry("key", "plus").containsEntry("name", "Plus").containsEntry("priceCents", 1200)
                .containsEntry("answeredFirst", false).containsEntry("yearlyReview", false)
                .containsEntry("whatIsInIt", "Personal help from a Customer Service team member, and help changing a "
                        + "routine, on the ticket's page or by phone");
        assertThat(row(offers.get(1))).containsEntry("key", "care").containsEntry("name", "Care").containsEntry("priceCents", 2500)
                .containsEntry("answeredFirst", true).containsEntry("yearlyReview", true)
                .containsEntry("whatIsInIt", "The same as Plus, answered first, and a yearly review call");
        // Customer Service sells them, and the customer sees them on their page. Nobody else reads the guide.
        assertThat(sam.get("/api/product/package-guide").list()).hasSize(2);
        assertThat(list(help(maya).get("offers"))).hasSize(2);
        assertThat(as("sales-specialist").get("/api/product/package-guide").status()).isEqualTo(403);
        assertThat(maya.get("/api/product/package-guide").status()).isEqualTo(403);
        // She doesn't have to take one.
        assertThat(help(maya).get("yourPackage")).isNull();
    }

    @Test
    void sheTakesPlusAndPaysTheFirstMonthWithThePretendButton() throws Exception {
        Answer taken = take(maya, "plus", null);

        assertThat(taken.status()).isEqualTo(200);
        assertThat(taken.json()).containsEntry("says", "Thank you. Your package starts today.");
        assertThat(hers()).containsEntry("name", "Plus").containsEntry("priceCents", 1200)
                .containsEntry("paidUntil", "2027-03-08").containsEntry("paidNow", true);
        assertThat(hers().get("nextReviewOn")).isNull();
        assertThat(row(list(hers().get("months")).get(0))).containsEntry("from", "2027-02-09").containsEntry("until", "2027-03-08")
                .containsEntry("amountCents", 1200);
        // A pretend payment like every other: on Finance's page, and never a card.
        assertThat(jdbc.sql("select what_for || ' ' || amount_cents || ' ' || worked from payments order by id desc limit 1")
                .query(String.class).single()).isEqualTo("Support package 1200 true");
        assertThat(String.valueOf(email("package-taken").get("body")))
                .contains("You have the Plus package now, for $12 a month. It's paid until March 8, 2027.");
        assertThat(historyOf("Took the Plus package, and paid $12 for the first month")).isEqualTo(1);
        // It is on her record, and on Customer Service's list.
        Map<String, Object> onRecord = row(list(row(record(sam, mayasCustomerId()).get("help")).get("packages")).get(0));
        assertThat(onRecord).containsEntry("name", "Plus").containsEntry("paidNow", true).containsEntry("monthsPaid", 1);
        assertThat(row(sam.get("/api/service/packages").list().get(0))).containsEntry("customer", "Maya Okafor")
                .containsEntry("name", "Plus").containsEntry("reviewDue", false);

        // One package at a time.
        assertThat(take(maya, "care", null).json()).containsEntry("message",
                "You have the Plus package already. To change, stop it first.");
        assertThat(count("packages")).isEqualTo(1);
    }

    @Test
    void aPaymentThatFailsTakesNothing() throws Exception {
        Answer failed = take(maya, "care", false);

        assertThat(failed.status()).isEqualTo(400);
        assertThat(failed.json()).containsEntry("message",
                "The payment didn't work, so nothing was paid and nothing changed. Please try again.");
        assertThat(count("packages")).isZero();
        assertThat(count("payments where what_for = 'Support package' and not worked")).isEqualTo(1);
        assertThat(help(maya).get("yourPackage")).isNull();
        // What is typed is checked.
        assertThat(take(maya, "gold", null).json()).containsEntry("message", "Choose a package: Plus or Care.");
        assertThat(maya.post("/api/my/package", "{}").json()).containsEntry("message", "Choose a package: Plus or Care.");
        // Only for a finished home.
        Browser jordan = jordan("Owns", "Customer");
        assertThat(take(jordan, "plus", null).json()).containsEntry("message", "You can take a package once your home is finished.");
        assertThat(sam.post("/api/my/package", "{\"packageKey\": \"plus\"}").status()).isEqualTo(403);
    }

    @Test
    void shePaysTheNextMonthOnceAndAMonthThatRanOutStartsAgainToday() throws Exception {
        assertThat(take(maya, "plus", null).status()).isEqualTo(200);

        String body = "{\"paidUntil\": \"2027-03-08\"}";
        assertThat(maya.post("/api/my/package/pay", body).status()).isEqualTo(200);
        // The second click still says March 8, so it pays nothing.
        assertThat(maya.post("/api/my/package/pay", body).json()).containsEntry("message",
                "Your page is out of date. Look at it again before you pay.");
        assertThat(hers()).containsEntry("paidUntil", "2027-04-08");
        assertThat(list(hers().get("months"))).hasSize(2);
        assertThat(count("payments where what_for = 'Support package'")).isEqualTo(2);
        assertThat(maya.post("/api/my/package/pay", "{\"paidUntil\": \"2027-04-08\", \"paymentWorks\": false}").status()).isEqualTo(400);
        assertThat(hers()).containsEntry("paidUntil", "2027-04-08");
        // Nobody pays a long way ahead.
        assertThat(maya.post("/api/my/package/pay", "{\"paidUntil\": \"2027-04-08\"}").status()).isEqualTo(200);
        assertThat(maya.post("/api/my/package/pay", "{\"paidUntil\": \"2027-05-08\"}").json()).containsEntry("message",
                "Your package is paid until May 8, 2027. You can pay the next month later.");

        // She forgets for a while: the package gives no personal help, and the next month starts the day she pays.
        clock.setTo(on(6, 20, 10, 0));
        assertThat(hers()).containsEntry("paidNow", false);
        assertThat(maya.post("/api/my/package/pay", "{\"paidUntil\": \"2027-05-08\"}").status()).isEqualTo(200);
        assertThat(hers()).containsEntry("paidUntil", "2027-07-19").containsEntry("paidNow", true);
        List<Object> months = list(hers().get("months"));
        assertThat(row(months.get(months.size() - 1))).containsEntry("from", "2027-06-20").containsEntry("until", "2027-07-19");
    }

    @Test
    void sheStopsItWheneverSheLikesAndCanTakeOneAgain() throws Exception {
        assertThat(maya.post("/api/my/package/stop", "{}").json()).containsEntry("message", "You have no package to stop.");
        assertThat(take(maya, "plus", null).status()).isEqualTo(200);

        Answer stopped = maya.post("/api/my/package/stop", "{}");

        assertThat(stopped.status()).isEqualTo(200);
        assertThat(stopped.json()).containsEntry("says", "Your Plus package is stopped. You pay nothing more.");
        assertThat(stopped.json().get("yourPackage")).isNull();
        assertThat(emails("package-stopped")).isEqualTo(1);
        assertThat(maya.post("/api/my/package/pay", "{\"paidUntil\": \"2027-03-08\"}").json())
                .containsEntry("message", "You have no package to pay for.");
        assertThat(row(sam.get("/api/service/packages").list().get(0)).get("endedAt")).isNotNull();
        // A package that was stopped is kept as it was.
        assertThatThrownBy(() -> jdbc.sql("update packages set ended_at = null").update())
                .hasMessageContaining("A package that was stopped is never changed.");
        assertThatThrownBy(() -> jdbc.sql("delete from packages").update()).hasMessageContaining("never deleted");

        assertThat(take(maya, "care", null).status()).isEqualTo(200);
        assertThat(hers()).containsEntry("name", "Care").containsEntry("nextReviewOn", "2028-02-09");
        assertThat(count("packages")).isEqualTo(2);
    }

    @Test
    void theDatabaseItselfKeepsOnePackageAndOnlyPaidMonths() throws Exception {
        assertThat(take(maya, "plus", null).status()).isEqualTo(200);
        long id = jdbc.sql("select id from packages").query(Long.class).single();

        // A second package that runs is refused, whatever the code does.
        assertThatThrownBy(() -> jdbc.sql("""
                insert into packages (customer_id, package_id, name, price_cents, started_at, paid_until)
                select customer_id, package_id, name, price_cents, now(), paid_until from packages
                """).update()).hasMessageContaining("packages_one_at_a_time");
        // What she took, and a month that is paid, are never changed.
        assertThatThrownBy(() -> jdbc.sql("update packages set price_cents = 1").update())
                .hasMessageContaining("What a customer took is never changed.");
        assertThatThrownBy(() -> jdbc.sql("update packages set paid_until = paid_until - 1").update())
                .hasMessageContaining("A month that is paid stays paid.");
        assertThatThrownBy(() -> jdbc.sql("delete from package_payments").update()).hasMessageContaining("never changed");
        // A month counts only with a payment that worked, for exactly the price, for a support package.
        long first = jdbc.sql("select id from payments where what_for = 'First payment'").query(Long.class).single();
        assertThatThrownBy(() -> jdbc.sql("""
                insert into package_payments (package_id, payment_id, from_day, until_day)
                values (:package, :payment, date '2027-03-09', date '2027-04-08')
                """).param("package", id).param("payment", first).update())
                .hasMessageContaining("A month of a package is paid by its own customer's payment that worked");
        long failed = jdbc.sql("""
                insert into payments (request_id, what_for, amount_cents, worked, paid_at)
                values (:request, 'Support package', 1200, false, now()) returning id
                """).param("request", request).query(Long.class).single();
        assertThatThrownBy(() -> jdbc.sql("""
                insert into package_payments (package_id, payment_id, from_day, until_day)
                values (:package, :payment, date '2027-03-09', date '2027-04-08')
                """).param("package", id).param("payment", failed).update())
                .hasMessageContaining("A month of a package is paid by its own customer's payment that worked");
        assertThat(count("package_payments")).isEqualTo(1);
    }

    @Test
    void careHasAReviewCallOnceAYear() throws Exception {
        assertThat(take(maya, "care", null).status()).isEqualTo(200);
        long id = jdbc.sql("select id from packages").query(Long.class).single();
        Map<String, Object> row = row(sam.get("/api/service/packages").list().get(0));
        assertThat(row).containsEntry("name", "Care").containsEntry("nextReviewOn", "2028-02-09")
                .containsEntry("reviewDue", false).containsEntry("youMayCall", false);
        String call = "{\"nextReviewOn\": \"2028-02-09\", \"answered\": true, \"about\": \"She is happy. She'd like a routine for the porch.\"}";
        assertThat(sam.post("/api/service/packages/" + id + "/review-call", call).json())
                .containsEntry("message", "The review call is due on February 9, 2028.");

        clock.setTo(on(2, 9, 10, 0).plusYears(1));

        assertThat(row(sam.get("/api/service/packages").list().get(0))).containsEntry("reviewDue", true)
                .containsEntry("youMayCall", true);
        // The Customer experience team reads the list, and doesn't call.
        Browser kenji = as("customer-experience-specialist");
        assertThat(row(kenji.get("/api/service/packages").list().get(0))).containsEntry("reviewDue", true)
                .containsEntry("youMayCall", false);
        assertThat(kenji.post("/api/service/packages/" + id + "/review-call", call).status()).isEqualTo(403);
        assertThat(sam.post("/api/service/packages/" + id + "/review-call", "{\"nextReviewOn\": \"2028-02-09\", \"answered\": true}")
                .json()).containsEntry("message", "Write what you talked about.");
        // Nobody answered: the call is saved, and the review is still due.
        assertThat(sam.post("/api/service/packages/" + id + "/review-call", "{\"nextReviewOn\": \"2028-02-09\", \"answered\": false}")
                .status()).isEqualTo(200);
        assertThat(row(sam.get("/api/service/packages").list().get(0))).containsEntry("reviewDue", true);

        Answer called = sam.post("/api/service/packages/" + id + "/review-call", call);

        assertThat(called.status()).isEqualTo(200);
        assertThat(row(called.list().get(0))).containsEntry("nextReviewOn", "2029-02-09").containsEntry("reviewDue", false);
        assertThat(jdbc.sql("select about from calls order by id desc limit 1").query(String.class).single())
                .isEqualTo("The yearly review: She is happy. She'd like a routine for the porch.");
        // The same click again says the old date, and saves nothing.
        assertThat(sam.post("/api/service/packages/" + id + "/review-call", call).status()).isEqualTo(400);
        assertThat(count("calls where about like 'The yearly review:%'")).isEqualTo(2);
        assertThat(sam.post("/api/service/packages/999/review-call", call).status()).isEqualTo(404);
    }
}
