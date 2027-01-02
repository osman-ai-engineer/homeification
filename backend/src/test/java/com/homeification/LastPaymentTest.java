package com.homeification;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Step 7, after the signature: a last payment that fails and is paid later or in parts, what Finance
 * sees and does, closing the project, the handover to Customer Service, and a new quote.
 */
class LastPaymentTest extends StepSevenTestBase {

    private Map<String, Object> money() throws Exception {
        return row(testing(maya, request).get("money"));
    }

    // ------------------------------------------------------------------ the last payment fails

    @Test
    void aLastPaymentThatFailsStillSignsTheListAndIsPaidLaterOnce() throws Exception {
        at("testing");
        assertThat(send(maya, request).status()).isEqualTo(200);

        Answer signed = signList(maya, request, false);

        // The list is signed, it is "Finished", and her help and her warranty go on.
        assertThat(signed.status()).isEqualTo(200);
        assertThat(nowOf(as("project-specialist"), mayasCustomerId())).isEqualTo("Finished | Customer Service | null");
        assertThat(count("test_lists")).isEqualTo(1);
        assertThat(jdbc.sql("select what_for || ' ' || amount_cents || ' ' || worked from payments order by id")
                .query(String.class).list()).containsExactly("First payment 150000 true", "Last payment 150000 false");
        assertThat(row(testing(maya, request).get("signed"))).containsEntry("freeHelpUntil", "2027-02-25")
                .containsEntry("warrantyUntil", "2028-01-26");
        assertThat(money()).containsEntry("openCents", 150000).containsEntry("paidCents", 0).containsEntry("nextCents", 150000);
        assertThat(myRequest(maya, request).get("forYou")).asString().endsWith("Your last payment is still open.");
        assertThat(email("finished").get("body")).asString().contains("You signed your test list.",
                "Your last payment of $1,500 didn't work. You can try again on your page. Your help and your warranty go on.");
        assertThat(historyOf("Signed the test list. The last payment of $1,500 failed")).isEqualTo(1);

        // What the page showed must still be true, so a double click never pays twice.
        assertThat(payLast(maya, request, 100000, true).json()).containsEntry("message",
                "Your page is out of date. Look at it again before you pay.");
        assertThat(maya.post("/api/my/requests/" + request + "/last-payment", "{\"paymentWorks\": true}").status()).isEqualTo(400);
        // It can fail again.
        assertThat(payLast(maya, request, 150000, false).status()).isEqualTo(200);
        assertThat(money()).containsEntry("openCents", 150000);
        // Then it works, once.
        assertThat(payLast(maya, request, 150000, true).status()).isEqualTo(200);
        assertThat(money()).containsEntry("openCents", 0).containsEntry("paidCents", 150000);
        Answer again = payLast(maya, request, 150000, true);
        assertThat(again.status()).isEqualTo(400);
        assertThat(again.json()).containsEntry("message", "Your last payment is paid. Thank you.");
        assertThat(payLast(maya, request, 0, true).status()).isEqualTo(400);

        assertThat(paid(request, "Last payment")).isEqualTo(150000);
        assertThat(paid(request, "First payment") + paid(request, "Last payment")).isEqualTo(300000);
        assertThat(count("payments where what_for = 'Last payment' and not worked")).isEqualTo(2);
        assertThat(email("last-payment-paid").get("body")).asString().contains("$1,500", "Everything is paid.");
        assertThat(myRequest(maya, request).get("forYou")).asString().doesNotContain("still open");
    }

    @Test
    void weRemindOnDayThreeFinanceCallsOnDaySevenAndAgreesPartsOnDayThirty() throws Exception {
        at("testing");
        finished(false);
        Browser amara = as("accounting-associate");
        String calls = "/api/finance/last-payments/" + request + "/call";
        String parts = "/api/finance/last-payments/" + request + "/parts";

        // Day 2: nothing yet.
        clock.setTo(january(28, 9, 0));
        followUps.run();
        assertThat(emails("last-payment-reminder")).isZero();
        assertThat(lastPayment(amara, request).get("toDo")).asString().startsWith("The customer can try again on their page.");
        // Day 3: the reminder, once.
        clock.setTo(january(29, 9, 0));
        followUps.run();
        followUps.run();
        assertThat(emails("last-payment-reminder")).isEqualTo(1);
        assertThat(email("last-payment-reminder").get("body")).isEqualTo("Hi Maya. Your last payment of $1,500 is still open. "
                + "You can try again on your page. Your help and your warranty go on.");
        assertThat(lastPayment(amara, request)).containsEntry("toDo", "We sent a reminder. Call on day 7").containsEntry("late", false);
        // Day 7: Finance calls.
        clock.setTo(january(31, 9, 0).plusDays(2));
        followUps.run();
        Map<String, Object> due = lastPayment(amara, request);
        assertThat(due).containsEntry("toDo", "Call about the last payment").containsEntry("late", true)
                .containsEntry("daysOpen", 7).containsEntry("mayCall", true).containsEntry("mayAgreeParts", false);
        assertThat(amara.post(calls, "{\"calls\": 0, \"answered\": true, \"about\": \" \"}").status()).isEqualTo(400);
        assertThat(amara.post(calls, "{\"calls\": 0, \"answered\": true, \"about\": \"She pays next week.\"}").status()).isEqualTo(200);
        // A double click saves one call.
        assertThat(amara.post(calls, "{\"calls\": 0, \"answered\": true, \"about\": \"She pays next week.\"}").status()).isEqualTo(400);
        assertThat(jdbc.sql("select about from calls order by id desc limit 1").query(String.class).single())
                .isEqualTo("The last payment: She pays next week.");
        assertThat(lastPayment(amara, request)).containsEntry("toDo", "Called. On day 30, agree on a way to pay in parts")
                .containsEntry("late", false).containsEntry("calls", 1);
        // Not before day 30.
        Answer early = amara.post(parts, "{\"parts\": 3, \"firstDay\": \"2027-02-05\"}");
        assertThat(early.status()).isEqualTo(400);
        assertThat(early.json().get("message")).asString().contains("open for 30 days. This one has been open for 7 days.");
        // Day 30: a way to pay in parts.
        clock.setTo(january(26, 9, 0).plusDays(30));
        followUps.run();
        assertThat(emails("last-payment-reminder")).isEqualTo(1);
        assertThat(lastPayment(amara, request)).containsEntry("toDo", "Agree on a way to pay in parts").containsEntry("late", true)
                .containsEntry("mayAgreeParts", true);
        assertThat(amara.post(parts, "{\"parts\": 1, \"firstDay\": \"2027-03-01\"}").status()).isEqualTo(400);
        assertThat(amara.post(parts, "{\"parts\": 13, \"firstDay\": \"2027-03-01\"}").status()).isEqualTo(400);
        assertThat(amara.post(parts, "{\"parts\": 3, \"firstDay\": \"2027-02-01\"}").status()).isEqualTo(400);
        assertThat(amara.post(parts, "{\"parts\": 3, \"firstDay\": \"never\"}").status()).isEqualTo(400);
        assertThat(count("payment_plans")).isZero();

        Answer agreed = amara.post(parts, "{\"parts\": 3, \"firstDay\": \"2027-03-01\"}");

        assertThat(agreed.status()).isEqualTo(200);
        assertThat(amara.post(parts, "{\"parts\": 2, \"firstDay\": \"2027-03-01\"}").json()).containsEntry("message",
                "A way to pay in parts is agreed already. Look at the page again.");
        assertThat(jdbc.sql("select position || ' ' || due_day || ' ' || amount_cents from payment_parts order by position")
                .query(String.class).list()).containsExactly("1 2027-03-01 50000", "2 2027-04-01 50000", "3 2027-05-01 50000");
        assertThat(email("pay-in-parts").get("body")).asString().contains("$1,500 in 3 parts",
                "$500 by March 1, 2027, $500 by April 1, 2027, $500 by May 1, 2027");
        assertThat(lastPayment(amara, request)).containsEntry("toDo", "Wait for part 1, due on Monday, March 1");

        // Maya pays part by part with the pretend button. A double click pays one part.
        assertThat(money()).containsEntry("openCents", 150000).containsEntry("nextCents", 50000);
        assertThat(payLast(maya, request, 150000, true).status()).isEqualTo(200);
        assertThat(payLast(maya, request, 150000, true).status()).isEqualTo(400);
        assertThat(money()).containsEntry("openCents", 100000).containsEntry("nextCents", 50000);
        assertThat(payLast(maya, request, 100000, false).status()).isEqualTo(200);
        assertThat(money()).containsEntry("openCents", 100000);
        assertThat(payLast(maya, request, 100000, true).status()).isEqualTo(200);
        assertThat(payLast(maya, request, 50000, true).status()).isEqualTo(200);
        assertThat(payLast(maya, request, 0, true).status()).isEqualTo(400);

        assertThat(paid(request, "Last payment")).isEqualTo(150000);
        assertThat(count("payment_parts where payment_id is null")).isZero();
        assertThat(list(row(money().get("plan")).get("parts")).stream().map(p -> row(p).get("paidAt") != null))
                .containsExactly(true, true, true);
        Map<String, Object> done = lastPayment(amara, request);
        assertThat(done.get("toDo")).isNull();
        assertThat(done).containsEntry("mayCall", false).containsEntry("mayAgreeParts", false);
        assertThat(amara.post(calls, "{\"calls\": 1, \"answered\": false}").status()).isEqualTo(400);
        // When a part is late, Finance sees it.
        assertThat(paid(request, "First payment") + paid(request, "Last payment")).isEqualTo(300000);
    }

    @Test
    void partsThatDoNotDivideStillAddUpToExactlyWhatIsOpenAndALatePartShows() throws Exception {
        at("testing");
        finished(false);
        Browser amara = as("accounting-associate");
        clock.setTo(january(26, 9, 0).plusDays(31));

        assertThat(amara.post("/api/finance/last-payments/" + request + "/parts",
                "{\"parts\": 7, \"firstDay\": \"" + clock.today() + "\"}").status()).isEqualTo(200);

        List<Long> amounts = jdbc.sql("select amount_cents from payment_parts order by position").query(Long.class).list();
        assertThat(amounts).containsExactly(21429L, 21429L, 21429L, 21429L, 21429L, 21429L, 21426L);
        assertThat(amounts.stream().mapToLong(Long::longValue).sum()).isEqualTo(150000);
        assertThat(jdbc.sql("select whole_cents from payment_plans").query(Long.class).single()).isEqualTo(150000);
        // With a plan there is no more reminder, and a part that is late is Finance's to call about.
        clock.setTo(january(26, 9, 0).plusDays(40));
        followUps.run();
        assertThat(emails("last-payment-reminder")).isZero();
        Map<String, Object> row = lastPayment(amara, request);
        assertThat(row.get("toDo")).asString().startsWith("Part 1 was due on");
        assertThat(row).containsEntry("late", true);
        // Whatever she pays, part by part, it is never more than she owes.
        for (long open = 150000; open > 0; open -= amounts.get((int) ((150000 - open) / 21429))) {
            assertThat(payLast(maya, request, open, true).status()).isEqualTo(200);
        }
        assertThat(paid(request, "Last payment")).isEqualTo(150000);
        assertThat(payLast(maya, request, 0, true).status()).isEqualTo(400);
    }

    @Test
    void onlyAccountingCallsAndAgreesAndOnlyFinanceSeesTheLastPayments() throws Exception {
        at("testing");
        finished(false);
        clock.setTo(january(26, 9, 0).plusDays(30));
        String call = "{\"calls\": 0, \"answered\": false}";
        String parts = "{\"parts\": 2, \"firstDay\": \"" + clock.today() + "\"}";

        // A Finance role that only reads.
        Browser reader = asPerson("Hugo", "Brandt", "financial-planning-specialist");
        assertThat(reader.get("/api/finance/last-payments").status()).isEqualTo(200);
        assertThat(lastPayment(reader, request)).containsEntry("mayCall", false).containsEntry("mayAgreeParts", false);
        assertThat(reader.post("/api/finance/last-payments/" + request + "/call", call).status()).isEqualTo(403);
        assertThat(reader.post("/api/finance/last-payments/" + request + "/parts", parts).status()).isEqualTo(403);
        for (Browser other : List.of(dana, maya, as("sales-specialist"), as("customer-support-specialist"))) {
            assertThat(other.get("/api/finance/last-payments").status()).isEqualTo(403);
            assertThat(other.post("/api/finance/last-payments/" + request + "/call", call).status()).isEqualTo(403);
            assertThat(other.post("/api/finance/last-payments/" + request + "/parts", parts).status()).isEqualTo(403);
        }
        assertThat(browser().get("/api/finance/last-payments").status()).isEqualTo(401);
        assertThat(historyOf("Tried to save a call about a last payment, and was refused")).isEqualTo(5);
        assertThat(historyOf("Tried to agree on a way to pay in parts, and was refused")).isEqualTo(5);
        assertThat(historyOf("Tried to see the last payments, and was refused")).isEqualTo(4);
        assertThat(count("payment_plans")).isZero();
        // A request that has no signed list has no last payment to call about.
        Browser amara = as("accounting-associate");
        assertThat(amara.post("/api/finance/last-payments/999999/call", call).status()).isEqualTo(404);
        assertThat(amara.post("/api/finance/last-payments/" + request + "/call", call).status()).isEqualTo(200);
    }

    @Test
    void financeSeesBothPaymentsThreeThousandDollarsInAll() throws Exception {
        at("testing");
        finished(true);
        Browser amara = as("accounting-associate");

        List<Object> payments = amara.get("/api/finance/payments").list();
        assertThat(payments.stream().map(p -> row(p).get("whatFor") + " " + row(p).get("amountCents") + " " + row(p).get("worked")))
                .containsExactly("Last payment 150000 true", "First payment 150000 true");
        assertThat(payments.stream().mapToLong(p -> cents(row(p).get("amountCents"))).sum()).isEqualTo(300000);
        Map<String, Object> row = lastPayment(amara, request);
        assertThat(row).containsEntry("customer", "Maya Okafor").containsEntry("mayCall", false);
        assertThat(row(row.get("money"))).containsEntry("lastPaymentCents", 150000).containsEntry("paidCents", 150000)
                .containsEntry("openCents", 0);
        assertThat(row.get("toDo")).isNull();
        // Nothing is open, so there is nothing to call about or to split.
        assertThat(amara.post("/api/finance/last-payments/" + request + "/call", "{\"calls\": 0, \"answered\": false}").json())
                .containsEntry("message", "This last payment is paid. Nothing is open.");
        clock.setTo(january(26, 9, 0).plusDays(30));
        followUps.run();
        assertThat(emails("last-payment-reminder")).isZero();
        assertThat(amara.post("/api/finance/last-payments/" + request + "/parts", "{\"parts\": 2, \"firstDay\": \""
                + clock.today() + "\"}").status()).isEqualTo(400);
    }

    @Test
    void anExtraIsPartOfTheLastPaymentExactly() throws Exception {
        // Maya says yes in writing to one more sensor during the installation: $50 more.
        at("installing");
        assertThat(mark(dana, request, "Living room", "hub", 1, null).status()).isEqualTo(200);
        assertThat(onTheJob(dana, request, "extras", "\"pieceId\": " + piece("sensor") + ", \"howMany\": 1").status())
                .isEqualTo(200);
        long extra = jdbc.sql("select max(id) from extras").query(Long.class).single();
        assertThat(maya.post("/api/my/requests/" + request + "/extras/" + extra + "/answer",
                "{\"yes\": true, \"typedName\": \"Maya Okafor\"}").status()).isEqualTo(200);
        for (Object each : list(job(dana, request).get("rooms"))) {
            StringBuilder pieces = new StringBuilder();
            for (Object piece : list(row(each).get("suggested"))) {
                pieces.append(pieces.isEmpty() ? "" : ", ").append("{\"piece\": \"").append(row(piece).get("pieceKey"))
                        .append("\", \"howMany\": ").append(row(piece).get("howMany")).append(", \"controls\": ")
                        .append(json(row(piece).get("controls"))).append("}");
            }
            if (!pieces.isEmpty()) {
                assertThat(onTheJob(dana, request, "pieces", "\"roomId\": " + row(each).get("id") + ", \"pieces\": ["
                        + pieces + "]").status()).isEqualTo(200);
            }
        }
        assertThat(mark(dana, request, "Living room", "sensor", 1, "The hallway light").status()).isEqualTo(200);
        assertThat(mark(dana, request, "Living room", "switch-cover", 1, "The hallway light, by hand").status()).isEqualTo(200);
        assertThat(onTheJob(dana, request, "finish", null).status()).isEqualTo(200);

        assertThat(testing(maya, request)).containsEntry("lastPaymentCents", 155000);
        finished(true);

        assertThat(paid(request, "Last payment")).isEqualTo(155000);
        assertThat(paid(request, "First payment") + paid(request, "Last payment")).isEqualTo(305000);
        assertThat(money()).containsEntry("lastPaymentCents", 155000).containsEntry("openCents", 0);
    }

    @Test
    void moneyInCentsIsNeverANumberWithAFraction() throws Exception {
        at("testing");
        finished(false);

        Answer fraction = maya.post("/api/my/requests/" + request + "/last-payment",
                "{\"openCents\": 150000.5, \"paymentWorks\": true}");

        assertThat(fraction.status()).isEqualTo(400);
        assertThat(count("payments where what_for = 'Last payment'")).isEqualTo(1);
        // The same for every amount a page sends: a supplier's bill, a price, a refund.
        Browser tess = asPerson("Tess", "Proudfoot", "tangible-products-specialist");
        long before = count("price_guide");
        assertThat(tess.post("/api/product/price-guide", "{\"name\": \"Smart doorbell\", \"unit\": \"each\", "
                + "\"priceCents\": 4999.9}").status()).isEqualTo(400);
        assertThat(tess.post("/api/product/price-guide", "{\"name\": \"Smart doorbell\", \"unit\": \"each\", "
                + "\"priceCents\": 49.99}").status()).isEqualTo(400);
        assertThat(count("price_guide")).isEqualTo(before);
    }

    // ------------------------------------------------------------------ closing, and the handover

    @Test
    void theProjectSpecialistClosesTheProjectOnlyOnceItIsFinished() throws Exception {
        at("testing");
        Browser elena = as("project-specialist");

        assertThat(list(project(elena, request).get("actions"))).doesNotContain("close");
        Answer early = act(elena, request, "close", null);
        assertThat(early.status()).isEqualTo(400);
        assertThat(early.json()).containsEntry("message",
                "A project closes once the customer has signed the test list. This request is \"Testing\".");
        assertThat(send(maya, request, 2).status()).isEqualTo(200);
        assertThat(project(elena, request)).containsEntry("due", "The installation specialist goes back to fix something");
        assertThat(act(elena, request, "close", null).status()).isEqualTo(400);
        assertThat(call(dana, request, true, "Tomorrow is fine.").status()).isEqualTo(200);
        assertThat(plan(dana, request, clock.today().toString(), "17:30", DANA).status()).isEqualTo(200);
        assertThat(fix(dana, request, "Moved the sensor.", "Fixed", null).status()).isEqualTo(200);
        // A last payment that fails doesn't hold the project up.
        finished(false);

        Map<String, Object> listed = row(elena.get("/api/projects").list().get(0));
        assertThat(listed).containsEntry("status", "Finished").containsEntry("due", "Close the project").containsEntry("yours", true);
        assertThat(list(project(elena, request).get("actions"))).contains("close");
        // Only the one who runs it, and only a role that runs projects.
        Browser another = asPerson("Nora", "Quist", "project-specialist");
        assertThat(act(another, request, "close", null).json().get("message")).asString().contains("runs this project");
        assertThat(act(as("installation-manager"), request, "close", null).status()).isEqualTo(403);
        assertThat(act(maya, request, "close", null).status()).isEqualTo(403);
        assertThat(historyOf("Tried to close a project, and was refused")).isEqualTo(2);
        assertThat(count("projects where closed_at is not null")).isZero();

        List<Object> planBefore = list(project(elena, request).get("plan"));
        Answer closed = act(elena, request, "close", null);

        assertThat(closed.status()).isEqualTo(200);
        assertThat(closed.json().get("closedAt")).isNotNull();
        assertThat(list(closed.json().get("actions"))).isEmpty();
        // Closing changes nothing in the plan: the email that said who is coming still shows as sent.
        List<Object> plan = list(closed.json().get("plan"));
        assertThat(plan).isEqualTo(planBefore);
        assertThat(row(plan.get(4)).get("what") + ": " + row(plan.get(4)).get("state"))
                .startsWith("The email to the customer: Sent on ");
        assertThat(jdbc.sql("select p.first_name from projects j join people p on p.id = j.closed_by").query(String.class)
                .single()).isEqualTo("Elena");
        assertThat(elena.get("/api/projects").list()).isEmpty();
        assertThat(act(elena, request, "close", null).status()).isEqualTo(400);
        assertThat(historyOf("Closed a project")).isEqualTo(1);
        // The request stays "Finished", and the job is off the installation specialist's list.
        assertThat(statusOf(request)).isEqualTo("Finished");
        assertThat(dana.get("/api/operations/jobs").list()).isEmpty();
        // The people who installed the home stay on the closed project, so the record and the job still name them.
        assertThat(jdbc.sql("select count(*) from project_team where day is not null and removed_at is null")
                .query(Long.class).single()).isEqualTo(2);
        Map<String, Object> job = dana.get("/api/operations/jobs/" + request).json();
        assertThat(job).containsEntry("yours", true);
        assertThat(list(job.get("team"))).hasSize(2);
        assertThat(list(job.get("actions"))).isEmpty();
    }

    @Test
    void operationsHandsTheCustomerOverToCustomerServiceWithWhatIsInTheirHome() throws Exception {
        at("testing");
        Browser sam = as("customer-support-specialist");
        assertThat(sam.get("/api/service/customers").list()).isEmpty();

        finished(true);

        Map<String, Object> row = row(sam.get("/api/service/customers").list().get(0));
        assertThat(row).containsEntry("customer", "Maya Okafor").containsEntry("address", "123 Example Street, 17011")
                .containsEntry("freeHelpUntil", "2027-02-25").containsEntry("warrantyUntil", "2028-01-26")
                .containsEntry("freeHelpNow", true).containsEntry("warrantyNow", true).containsEntry("pieces", 87)
                .containsEntry("openCents", 0);
        assertThat(cents(row.get("rooms"))).isGreaterThan(10);
        assertThat(jdbc.sql("select note from notes where note like 'Operations handed%'").query(String.class).single())
                .isEqualTo("Operations handed the customer over to Customer Service, with the list of the 87 smart devices in "
                        + "the home and where each is. Free help until February 25, 2027, and the warranty until January 26, 2028.");
        // The record has the full list of what is in her home, and where.
        Map<String, Object> request = mayasRequest(sam);
        assertThat(request).containsEntry("status", "Finished").containsEntry("whoHasIt", "Customer Service");
        assertThat(request.get("waitingFor")).isNull();
        List<Object> pieces = list(row(request.get("project")).get("pieces"));
        assertThat(pieces.stream().mapToInt(p -> ((Number) row(p).get("howMany")).intValue()).sum()).isEqualTo(87);
        assertThat(pieces.stream().map(p -> row(p).get("room")).distinct().count()).isGreaterThan(10);
        // The free help ends, and the warranty goes on.
        clock.setTo(january(26, 9, 0).plusDays(31));
        assertThat(row(sam.get("/api/service/customers").list().get(0))).containsEntry("freeHelpNow", false)
                .containsEntry("warrantyNow", true);
        // Only Customer Service has this list.
        for (Browser other : List.of(dana, maya, as("sales-specialist"), as("accounting-associate"))) {
            assertThat(other.get("/api/service/customers").status()).isEqualTo(403);
        }
        assertThat(historyOf("Tried to see the customers handed over to Customer Service, and was refused")).isEqualTo(4);
        assertThat(as("customer-support-manager").get("/api/service/customers").list()).hasSize(1);
    }

    @Test
    void theInstallationStaysOnHerPageWhenItIsFinished() throws Exception {
        at("testing");
        finished(true);

        Map<String, Object> hers = installing(maya, request);
        assertThat(list(hers.get("pieces")).stream().mapToInt(p -> ((Number) row(p).get("howMany")).intValue()).sum())
                .isEqualTo(87);
        assertThat(myRequest(maya, request)).containsEntry("status", "Finished");
        assertThat(maya.get("/api/my/requests/" + request + "/agreement").status()).isEqualTo(200);
        // Nothing can be cancelled or changed any more.
        assertThat(row(myRequest(maya, request).get("signed"))).containsEntry("canCancel", false);
        assertThat(cancel(maya, request, false).status()).isEqualTo(400);
    }

    // ------------------------------------------------------------------ she wants something new

    @Test
    void somethingNewIsANewRequestForANewQuoteAndHoldsNothingUp() throws Exception {
        at("testing");
        String path = "/api/my/requests/" + request + "/something-new";

        assertThat(maya.post(path, "{\"text\": \"  \"}").status()).isEqualTo(400);
        assertThat(maya.post(path, "{\"text\": \"" + "x".repeat(1001) + "\"}").status()).isEqualTo(400);
        assertThat(count("requests")).isEqualTo(1);
        assertThat(testing(maya, request)).containsEntry("askedForSomethingNew", false);

        Answer asked = maya.post(path, "{\"text\": \"A smart doorbell at the front door\"}");

        assertThat(asked.status()).isEqualTo(200);
        assertThat(asked.list()).hasSize(2);
        long added = jdbc.sql("select max(id) from requests").query(Long.class).single();
        assertThat(added).isNotEqualTo(request);
        // The same customer and home, and it starts with Sales and Marketing.
        assertThat(jdbc.sql("select count(distinct customer_id) + count(distinct home_id) from requests").query(Long.class)
                .single()).isEqualTo(2);
        assertThat(statusOf(added)).isEqualTo("New");
        Map<String, Object> waiting = row(as("sales-specialist").get("/api/sales/requests").list().get(0));
        assertThat(waiting).containsEntry("customer", "Maya Okafor").containsEntry("status", "New")
                .containsEntry("picked", "I want something new for my home").containsEntry("waitingFor", "Sales and Marketing");
        assertThat(jdbc.sql("select note from notes where from_customer order by id desc limit 1").query(String.class).single())
                .isEqualTo("Wants something new: A smart doorbell at the front door");
        assertThat(email("something-new").get("body")).asString().contains("That is a new quote.");
        // Asked once: Sales calls her about it.
        assertThat(maya.post(path, "{\"text\": \"And a camera\"}").json()).containsEntry("message",
                "We have your new request already. A sales specialist will call you.");
        assertThat(count("requests")).isEqualTo(2);
        // This request goes on as it was: she answers, signs and pays.
        assertThat(statusOf(request)).isEqualTo("Testing");
        assertThat(testing(maya, request)).containsEntry("askedForSomethingNew", true);
        finished(true);
        assertThat(statusOf(request)).isEqualTo("Finished");
        assertThat(statusOf(added)).isEqualTo("New");
        assertThat(paid(added, "Last payment")).isZero();
        // A sales specialist takes the new one like any other.
        assertThat(press(as("sales-specialist"), added, "take").status()).isEqualTo(200);
    }

    @Test
    void somethingNewIsOnlyAskedFromTestingOn() throws Exception {
        at("ready-to-install");

        Answer early = as("maya").post("/api/my/requests/" + request + "/something-new", "{\"text\": \"A doorbell\"}");

        assertThat(early.status()).isEqualTo(400);
        assertThat(count("requests")).isEqualTo(1);
    }

    @Test
    void aCallAboutTheMoneyIsNotACallAboutTheFixAndTheOtherWayRound() throws Exception {
        at("testing");
        finished(false);
        Browser sam = as("customer-support-specialist");
        Browser amara = as("accounting-associate");
        assertThat(maya.post("/api/my/tickets", "{\"requestId\": " + request
                + ", \"kind\": \"Something we installed\", \"text\": \"A plug stopped working.\", \"tickets\": 0}").status())
                .isEqualTo(200);
        String ticket = "/api/service/tickets/" + jdbc.sql("select max(id) from tickets").query(Long.class).single();
        sam.post(ticket + "/take", "{\"seen\": " + json(sam.get(ticket).json().get("seen")) + "}");
        assertThat(sam.post(ticket + "/to-operations", "{\"seen\": " + json(sam.get(ticket).json().get("seen"))
                + ", \"why\": \"A plug stopped working\"}").status()).isEqualTo(200);
        clock.setTo(january(26, 9, 0).plusDays(7));
        String day = clock.today().toString();

        assertThat(amara.post("/api/finance/last-payments/" + request + "/call",
                "{\"calls\": 0, \"answered\": true, \"about\": \"Pays next week.\"}").status()).isEqualTo(200);

        // Finance agreed on no time to go back: the installation specialist calls first.
        assertThat(plan(dana, request, day, "17:30", DANA).json()).containsEntry("message",
                "First call the customer, and agree on a time. Then plan the fix.");
        assertThat(call(dana, request, true, "Today at 5:30 is fine.").status()).isEqualTo(200);
        assertThat(plan(dana, request, day, "17:30", DANA).status()).isEqualTo(200);
        // And the call about the fix is not one about the last payment.
        assertThat(lastPayment(amara, request)).containsEntry("calls", 1);
    }
}
