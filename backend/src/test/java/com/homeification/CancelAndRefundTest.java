package com.homeification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Step 5, cancelling: the refund policy, the customer support manager's decision, and Finance paying the refund. */
class CancelAndRefundTest extends StepFiveTestBase {

    private Browser maya;
    private Browser ruth;
    private Browser sam;
    private Browser amara;

    /** Friday, January 15, 9:20 pm: Maya signed, paid $1,500 and picked Tuesday, January 26. */
    @BeforeEach
    void mayaSignedAndPaid() throws Exception {
        startAt("signed-and-paid");
        maya = as("maya");
        ruth = as("customer-support-manager");
        sam = as("customer-support-specialist");
        amara = as("accounting-associate");
    }

    private Map<String, Object> signed() throws Exception {
        return row(myRequest(maya, request).get("signed"));
    }

    private long refundId() {
        return jdbc.sql("select max(id) from refund_requests").query(Long.class).single();
    }

    private Answer decide(Browser by, long refund, String body) throws Exception {
        return by.post("/api/service/refunds/" + refund + "/decide", body);
    }

    private Answer pay(Browser by, long refund) throws Exception {
        return by.post("/api/finance/refunds/" + refund + "/pay", "{}");
    }

    // ------------------------------------------------------------------ two working days or more before

    @Test
    void exactlyTwoWorkingDaysBeforeSheGetsEverythingBackAndOneDayLaterTheManagerDecides() throws Exception {
        // Tuesday the 26th. Friday the 22nd is two working days before: Monday and Tuesday are still to come.
        clock.setTo(january(22, 23, 59));
        assertThat(signed()).containsEntry("fullRefund", true).containsEntry("freeUntil", "2027-01-24");
        // The weekend adds no working day, so Sunday is still in time.
        clock.setTo(january(24, 23, 59));
        assertThat(signed()).containsEntry("fullRefund", true);
        // On Monday only Tuesday itself is left: one working day.
        clock.setTo(january(25, 0, 1));
        assertThat(signed()).containsEntry("fullRefund", false).containsEntry("canCancel", true);

        // The page told her "everything back" on Sunday. On Monday that isn't true any more: nothing is cancelled.
        assertThat(cancel(maya, request, true).json()).containsEntry("message",
                "What you get back changed while you were looking at this page. Look at it again, then decide.");
        assertThat(maya.post("/api/my/requests/" + request + "/cancel", "{}").status()).isEqualTo(400);
        assertThat(statusOf(request)).isEqualTo("Signed and paid");
        assertThat(count("refund_requests")).isZero();
    }

    @Test
    void cancelledInTimeThePolicyApprovesTheWholeFirstPaymentAndFinancePaysIt() throws Exception {
        clock.setTo(january(22, 10, 0));
        assertThat(cancel(maya, request, false).status()).isEqualTo(400);
        Answer cancelled = cancel(maya, request, true);
        assertThat(cancelled.status()).isEqualTo(200);

        // "Closed: cancelled", and the day is free for someone else.
        Browser priya = as("sales-specialist");
        assertThat(statusesOf(priya, mayasCustomerId())).endsWith(
                "Signed and paid | Project Management | Project Management",
                "Closed: cancelled | Project Management | null");
        assertThat(jdbc.sql("select freed_at is not null from installations").query(Boolean.class).single()).isTrue();
        assertThat(row(mayasRequest(priya).get("installation"))).containsEntry("state", "Given back");
        assertThat(as("project-specialist").get("/api/projects/new").list()).isEmpty();
        assertThat(jdbc.sql("""
                select state || ' ' || by_policy || ' ' || approved_cents || ' ' || most_cents || ' ' || (decided_by is null)
                       || ' ' || (asked_by is null)
                from refund_requests
                """).query(String.class).list()).containsExactly("Approved true 150000 150000 true true");
        assertThat(email("cancelled")).containsEntry("subject", "We cancelled your installation").containsEntry("body",
                "Hi Maya. Your installation on Tuesday, January 26 is cancelled, and nobody comes to your home. You get "
                        + "back the $1,500 you paid when you signed. Our Finance team pays it, and we email you when it's done.");
        Map<String, Object> mine = myRequest(maya, request);
        assertThat(mine).containsEntry("status", "Closed").containsEntry("reason", "cancelled");
        assertThat((String) mine.get("forYou")).startsWith("You cancelled your installation");
        assertThat(row(mine.get("signed"))).containsEntry("canCancel", false);
        assertThat(row(list(row(mine.get("signed")).get("refunds")).get(0))).containsEntry("state", "Approved")
                .containsEntry("approvedCents", 150000).containsEntry("paidAt", null);
        // Cancelling twice cancels once.
        assertThat(cancel(maya, request, true).json()).containsEntry("message", "This request is closed already.");
        assertThat(count("refund_requests")).isEqualTo(1);

        // Customer Service sees it, with nothing to decide. Finance sees it under "to pay".
        long refund = refundId();
        Map<String, Object> forService = row(ruth.get("/api/service/refunds").list().get(0));
        assertThat(forService).containsEntry("state", "Approved").containsEntry("byPolicy", true)
                .containsEntry("youMayDecide", false).containsEntry("customer", "Maya Okafor");
        assertThat(decide(ruth, refund, "{\"approve\": false, \"why\": \"No\"}").json())
                .containsEntry("message", "This refund is decided already. Look at the list again.");
        Map<String, Object> toPay = row(amara.get("/api/finance/refunds").list().get(0));
        assertThat(toPay).containsEntry("approvedCents", 150000).containsEntry("paidAt", null).containsEntry("youMayPay", true);

        // Only an accounting role pays. Others in Finance read, and everyone else is refused.
        Browser payroll = asPerson("Pia", "Lund", "payroll-specialist");
        assertThat(row(payroll.get("/api/finance/refunds").list().get(0))).containsEntry("youMayPay", false);
        assertThat(pay(payroll, refund).status()).isEqualTo(403);
        assertThat(pay(ruth, refund).status()).isEqualTo(403);
        assertThat(pay(maya, refund).status()).isEqualTo(403);
        assertThat(ruth.get("/api/finance/refunds").status()).isEqualTo(403);
        assertThat(historyOf("Tried to pay a refund, and was refused")).isEqualTo(3);
        assertThat(count("refunds_paid")).isZero();

        assertThat(pay(amara, 999999).status()).isEqualTo(404);
        Answer paid = pay(amara, refund);
        assertThat(paid.status()).isEqualTo(200);
        assertThat(row(paid.list().get(0))).containsEntry("paidBy", "Amara Nwosu").containsEntry("youMayPay", false);
        assertThat(jdbc.sql("select amount_cents from refunds_paid").query(Long.class).list()).containsExactly(150000L);
        assertThat(email("refund-paid")).containsEntry("subject", "We paid your refund")
                .containsEntry("body", "Hi Maya. We paid back $1,500. It's on your receipt, on your page.");
        assertThat(historyOf("Paid a refund of $1,500")).isEqualTo(1);
        // Never twice.
        assertThat(pay(amara, refund).json()).containsEntry("message", "This refund is paid already.");
        assertThat(count("refunds_paid")).isEqualTo(1);

        // Her receipt and the record show it.
        Map<String, Object> receipt = maya.get("/api/my/requests/" + request + "/receipt").json();
        assertThat(list(receipt.get("paidBack")).stream().map(l -> row(l).get("what") + " " + row(l).get("amountCents")))
                .containsExactly("Refund 150000");
        Map<String, Object> onRecord = row(list(mayasRequest(priya).get("refunds")).get(0));
        assertThat(onRecord).containsEntry("state", "Approved").containsEntry("paidBy", "Amara Nwosu");
        // The signed agreement stays on her page and on the record after she cancelled.
        assertThat(maya.get("/api/my/requests/" + request + "/agreement").status()).isEqualTo(200);
        assertThat(mayasRequest(priya).get("agreement")).isNotNull();
    }

    @Test
    void twoAccountingAssociatesWhoPressPayAtTheSameMomentPayOnce() throws Exception {
        assertThat(cancel(maya, request, true).status()).isEqualTo(200);
        long refund = refundId();
        Browser second = asPerson("Noor", "Aziz", "accounting-associate");
        ExecutorService both = Executors.newFixedThreadPool(2);
        CountDownLatch go = new CountDownLatch(1);
        try {
            Future<Answer> first = both.submit(() -> {
                go.await();
                return pay(amara, refund);
            });
            Future<Answer> other = both.submit(() -> {
                go.await();
                return pay(second, refund);
            });
            go.countDown();
            assertThat(List.of(first.get().status(), other.get().status())).containsExactlyInAnyOrder(200, 400);
        } finally {
            both.shutdownNow();
        }
        assertThat(count("refunds_paid")).isEqualTo(1);
        assertThat(count("emails where kind = 'refund-paid'")).isEqualTo(1);
    }

    // ------------------------------------------------------------------ later than that

    @Test
    void cancelledLaterTheCustomerSupportManagerDecidesAnAmountWithAReason() throws Exception {
        clock.setTo(january(25, 9, 0));
        assertThat(cancel(maya, request, false).status()).isEqualTo(200);
        assertThat(statusOf(request)).isEqualTo("Closed");
        assertThat(jdbc.sql("select freed_at is not null from installations").query(Boolean.class).single()).isTrue();
        assertThat(jdbc.sql("""
                select state || ' ' || by_policy || ' ' || (amount_cents is null) || ' ' || most_cents || ' ' || why
                from refund_requests
                """).query(String.class).list()).containsExactly("Waiting false true 150000 Cancelled less than two working "
                + "days before the installation on Tuesday, January 26. The first payment was $1,500.");
        assertThat((String) email("cancelled").get("body")).contains("our customer support manager decides what you get back");
        assertThat(row(list(signed().get("refunds")).get(0))).containsEntry("state", "Waiting").containsEntry("approvedCents", null);
        long refund = refundId();

        // Nothing is paid before the decision.
        assertThat(amara.get("/api/finance/refunds").list()).isEmpty();
        assertThat(pay(amara, refund).json())
                .containsEntry("message", "This refund isn't approved yet. Customer Service decides it first.");

        // The team sees it. Only the manager decides.
        Map<String, Object> waiting = row(sam.get("/api/service/refunds").list().get(0));
        assertThat(waiting).containsEntry("state", "Waiting").containsEntry("youMayDecide", false).containsEntry("mostCents", 150000);
        assertThat(row(ruth.get("/api/service/refunds").list().get(0))).containsEntry("youMayDecide", true);
        String approve = "{\"approve\": true, \"amountCents\": 100000, \"why\": \"The smart devices were ordered already\"}";
        assertThat(decide(sam, refund, approve).status()).isEqualTo(403);
        assertThat(decide(amara, refund, approve).status()).isEqualTo(403);
        assertThat(decide(maya, refund, approve).status()).isEqualTo(403);
        assertThat(as("sales-specialist").get("/api/service/refunds").status()).isEqualTo(403);
        assertThat(historyOf("Tried to decide a refund, and was refused")).isEqualTo(3);

        // A reason always, and never more than she paid.
        assertThat(decide(ruth, refund, "{\"amountCents\": 100000, \"why\": \"x\"}").json())
                .containsEntry("message", "Choose: approve an amount, or refuse.");
        assertThat(decide(ruth, refund, "{\"approve\": true, \"amountCents\": 100000, \"why\": \"  \"}").json())
                .containsEntry("message", "Write why you approve this amount.");
        assertThat(decide(ruth, refund, "{\"approve\": false, \"why\": \"\"}").json())
                .containsEntry("message", "Write why you refuse. The customer reads it.");
        for (String amount : List.of("150001", "0", "-5", "null", "99999999999")) {
            assertThat(decide(ruth, refund, "{\"approve\": true, \"amountCents\": " + amount + ", \"why\": \"Because\"}").json())
                    .as(amount).containsEntry("message", "Type an amount from $0.01 to $1,500. A refund is never more than "
                            + "what the customer paid.");
        }
        assertThat(decide(ruth, 999999, approve).status()).isEqualTo(404);
        assertThat(count("refund_requests where state = 'Waiting'")).isEqualTo(1);

        assertThat(decide(ruth, refund, approve).status()).isEqualTo(200);
        assertThat(jdbc.sql("""
                select f.state || ' ' || f.approved_cents || ' ' || p.first_name || ' ' || f.decided_why
                from refund_requests f join people p on p.id = f.decided_by
                """).query(String.class).single()).isEqualTo("Approved 100000 Ruth The smart devices were ordered already");
        assertThat(email("refund-decided")).containsEntry("subject", "Your refund is approved").containsEntry("body",
                "Hi Maya. We looked at your cancellation, and you get back $1,000. Our reason: The smart devices were ordered "
                        + "already Our Finance team pays it, and we email you when it's done.");
        assertThat(historyOf("Approved a refund of $1,000")).isEqualTo(1);
        // Decided once.
        assertThat(decide(ruth, refund, "{\"approve\": false, \"why\": \"Changed my mind\"}").status()).isEqualTo(400);

        // Finance pays exactly what was approved.
        assertThat(pay(amara, refund).status()).isEqualTo(200);
        assertThat(jdbc.sql("select amount_cents from refunds_paid").query(Long.class).single()).isEqualTo(100000L);
        assertThat(row(list(signed().get("refunds")).get(0))).containsEntry("state", "Approved")
                .containsEntry("approvedCents", 100000).containsEntry("decidedWhy", "The smart devices were ordered already");
    }

    @Test
    void theManagerCanRefuseWithAReasonAndThenNothingIsPaid() throws Exception {
        clock.setTo(january(26, 7, 0));
        assertThat(cancel(maya, request, false).status()).isEqualTo(200);
        long refund = refundId();
        assertThat(decide(ruth, refund, "{\"approve\": false, \"amountCents\": 5000, \"why\": \"Our installers were on their way\"}")
                .status()).isEqualTo(200);
        assertThat(jdbc.sql("select state || ' ' || (approved_cents is null) from refund_requests").query(String.class).single())
                .isEqualTo("Refused true");
        assertThat(email("refund-decided")).containsEntry("subject", "About your refund");
        assertThat((String) email("refund-decided").get("body")).contains("Our reason: Our installers were on their way");
        assertThat(pay(amara, refund).json()).containsEntry("message", "This refund was refused, so nothing is paid.");
        assertThat(count("refunds_paid")).isZero();
        assertThat(amara.get("/api/finance/refunds").list()).isEmpty();
    }

    @Test
    void nobodyDecidesARefundTheyAskedForThemselves() throws Exception {
        // Part 7 adds refunds that staff ask for. The rule is here already: the asker never decides.
        long ruthsId = jdbc.sql("select id from people where first_name = 'Ruth' and last_name = 'Cohen'").query(Long.class).single();
        long refund = jdbc.sql("""
                insert into refund_requests (request_id, amount_cents, most_cents, why, asked_by, asked_at, state)
                values (:request, 20000, 150000, 'A late installer', :ruth, now(), 'Waiting') returning id
                """).param("request", request).param("ruth", ruthsId).query(Long.class).single();
        assertThat(decide(ruth, refund, "{\"approve\": true, \"amountCents\": 20000, \"why\": \"Fair\"}").json())
                .containsEntry("message", "You asked for this refund, so someone else has to decide it.");
        assertThat(historyOf("Refused: tried to decide a refund they asked for themselves")).isEqualTo(1);
        assertThat(count("refund_requests where state = 'Waiting'")).isEqualTo(1);
        // The database refuses it too, whatever the code does.
        assertThatThrownBy(() -> jdbc.sql("""
                update refund_requests set state = 'Approved', approved_cents = 20000, decided_by = asked_by, decided_at = now(),
                       decided_why = 'Fair'
                """).update()).hasMessageContaining("refund_requests_decided_by_someone_else");
        // Someone else who may decide does: the chief customer officer.
        Browser chief = asPerson("Hana", "Sato", "chief-service");
        assertThat(decide(chief, refund, "{\"approve\": true, \"amountCents\": 20000, \"why\": \"Fair\"}").status()).isEqualTo(200);
    }

    @Test
    void theDatabaseItselfNeverRefundsMoreThanWasPaidNeverTwiceAndNeverChangesADecision() throws Exception {
        assertThat(cancel(maya, request, true).status()).isEqualTo(200);
        long refund = refundId();
        long amarasId = jdbc.sql("select id from people where first_name = 'Amara'").query(Long.class).single();
        // She paid $1,500, and $1,500 is approved: not one cent more can be approved for this request.
        assertThatThrownBy(() -> jdbc.sql("""
                insert into refund_requests (request_id, amount_cents, most_cents, why, asked_at, state, by_policy, decided_at, approved_cents)
                values (:request, 1, 1, 'One more cent', now(), 'Approved', true, now(), 1)
                """).param("request", request).update()).hasMessageContaining("A refund is never more than what the customer paid.");
        assertThatThrownBy(() -> jdbc.sql("""
                insert into refund_requests (request_id, amount_cents, most_cents, why, asked_at, state)
                values (:request, 200000, 150000, 'Too much', now(), 'Waiting')
                """).param("request", request).update()).hasMessageContaining("check");
        // A decided refund request is never changed or deleted.
        assertThatThrownBy(() -> jdbc.sql("update refund_requests set approved_cents = 1").update())
                .hasMessageContaining("A refund request that was decided is never changed.");
        assertThatThrownBy(() -> jdbc.sql("delete from refund_requests").update()).hasMessageContaining("never deleted");
        // Finance pays only the approved amount, and once.
        assertThatThrownBy(() -> jdbc.sql("""
                insert into refunds_paid (refund_request_id, amount_cents, paid_by, paid_at) values (:refund, 150001, :by, now())
                """).param("refund", refund).param("by", amarasId).update())
                .hasMessageContaining("Only an approved refund is paid, and exactly the amount that was approved.");
        assertThat(pay(amara, refund).status()).isEqualTo(200);
        assertThatThrownBy(() -> jdbc.sql("""
                insert into refunds_paid (refund_request_id, amount_cents, paid_by, paid_at) values (:refund, 150000, :by, now())
                """).param("refund", refund).param("by", amarasId).update())
                .hasMessageContaining("refunds_paid_refund_request_id_key");
        assertThatThrownBy(() -> jdbc.sql("update refunds_paid set amount_cents = 1").update()).hasMessageContaining("never changed");
        assertThatThrownBy(() -> jdbc.sql("delete from refunds_paid").update()).hasMessageContaining("never changed");

        // A refund that waits can't be paid straight in the database either.
        long ruthsId = jdbc.sql("select id from people where first_name = 'Ruth'").query(Long.class).single();
        assertThatThrownBy(() -> jdbc.sql("""
                update refund_requests set state = 'Waiting' where id = :id
                """).param("id", refund).update()).hasMessageContaining("never changed");
        assertThat(ruthsId).isPositive();
    }

    @Test
    void theDayACancelledCustomerGivesBackCanBePickedBySomeoneElse() throws Exception {
        Browser jordan = jordanWithAPrice("9 Sample Road, 17011");
        long jordans = jordansRequestId();
        assertThat(as("installation-manager").post("/api/operations/open-days/" + TUESDAY, "{\"installations\": 1, \"visits\": 2}")
                .status()).isEqualTo(200);
        // The room on a day can't go below the days customers picked.
        assertThat(as("installation-manager").post("/api/operations/open-days/" + TUESDAY, "{\"installations\": 0, \"visits\": 2}")
                .json()).containsEntry("message", "Customers picked this day for their installation already. The room for "
                        + "installations can't go below 1.");
        assertThat(as("installation-manager").get("/api/operations/open-days").list().stream()
                .filter(day -> TUESDAY.equals(row(day).get("day"))).map(day -> row(day).get("installationsTaken")))
                .containsExactly(1);
        assertThat(sign(jordan, jordans, TUESDAY, true).status()).isEqualTo(400);
        assertThat(cancel(maya, request, true).status()).isEqualTo(200);
        assertThat(sign(jordan, jordans, TUESDAY, true).status()).isEqualTo(200);
    }
}
