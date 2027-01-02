package com.homeification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Step 8, refunds from tickets: a customer support specialist approves up to $100 for one customer in
 * all, alone. Above that someone else decides, never the person who asked, and never more than the
 * customer paid. Finance pays.
 */
class TicketRefundTest extends StepEightTestBase {

    private static final String LIMIT = "A customer support specialist approves at most $100 for one customer in all.";

    @Autowired
    private PlatformTransactionManager transactions;

    private Browser amara;
    private long ticket;

    @BeforeEach
    void mayaHasATicketThatSamTook() throws Exception {
        at("finished");
        clock.setTo(on(2, 9, 20, 40));
        amara = as("accounting-associate");
        ticket = mayasTicket();
        assertThat(act(sam, ticket, "take", null).status()).isEqualTo(200);
    }

    private long refundId() {
        return jdbc.sql("select max(id) from refund_requests").query(Long.class).single();
    }

    private Map<String, Object> refundRow(long id) {
        return jdbc.sql("select state, within_limit, by_policy, approved_cents, amount_cents, most_cents, ticket_id, "
                + "decided_by, asked_by from refund_requests where id = :id").param("id", id).query().singleRow();
    }

    private Answer decide(Browser by, long refund, String body) throws Exception {
        return by.post("/api/service/refunds/" + refund + "/decide", body);
    }

    private long samsId() {
        return personId("sam.carter@homeification.example");
    }

    /** One more ticket of Maya's, which Sam takes. */
    private long oneMoreTicket() throws Exception {
        assertThat(open(maya, request, QUESTION, "One more thing: the hallway light.").status()).isEqualTo(200);
        long id = newestTicket();
        assertThat(act(sam, id, "take", null).status()).isEqualTo(200);
        return id;
    }

    /** A second finished home of Maya's, on which she paid, with a ticket that Sam took. */
    private long ticketOnASecondRequest(long paidCents) throws Exception {
        long second = jdbc.sql("""
                insert into requests (customer_id, home_id, picked, asked_at)
                select customer_id, home_id, picked, :at from requests where id = :request returning id
                """).param("at", on(2, 1, 9, 0).toOffsetDateTime()).param("request", request).query(Long.class).single();
        jdbc.sql("insert into statuses (request_id, status, since, department) values (:id, 'Finished', :at, 'Customer Service')")
                .param("id", second).param("at", on(2, 1, 9, 0).toOffsetDateTime()).update();
        jdbc.sql("insert into payments (request_id, what_for, amount_cents, worked, paid_at) values (:id, 'First payment', :cents, true, :at)")
                .param("id", second).param("cents", paidCents).param("at", on(2, 1, 9, 0).toOffsetDateTime()).update();
        long id = ticketFor(mayasCustomerId(), second, "The new plug in the garage.", on(2, 9, 21, 0));
        assertThat(act(sam, id, "take", null).status()).isEqualTo(200);
        return id;
    }

    @Test
    void aSpecialistApprovesExactly100DollarsAloneAndFinancePaysIt() throws Exception {
        Map<String, Object> room = row(page(sam, ticket).get("refundRoom"));
        assertThat(room).containsEntry("limitCents", 10000).containsEntry("hadCents", 0)
                .containsEntry("aloneCents", 10000).containsEntry("mostCents", 300000);

        Answer asked = refund(sam, ticket, 100_00, "The light kept going off for two weeks.");

        assertThat(asked.status()).isEqualTo(200);
        long refund = refundId();
        assertThat(refundRow(refund)).containsEntry("state", "Approved").containsEntry("within_limit", true)
                .containsEntry("by_policy", false).containsEntry("approved_cents", 10000L).containsEntry("ticket_id", ticket)
                .containsEntry("asked_by", samsId());
        assertThat(refundRow(refund).get("decided_by")).isNull();
        Map<String, Object> onPage = row(list(asked.json().get("refunds")).get(0));
        assertThat(onPage).containsEntry("state", "Approved").containsEntry("withinLimit", true)
                .containsEntry("approvedCents", 10000).containsEntry("askedBy", "Sam Carter");
        assertThat(row(asked.json().get("refundRoom"))).containsEntry("hadCents", 10000).containsEntry("aloneCents", 0)
                .containsEntry("mostCents", 290000);
        // She gets an email, and it is on her record.
        assertThat(email("refund-decided")).containsEntry("subject", "Your refund is approved");
        assertThat(String.valueOf(email("refund-decided").get("body")))
                .contains("You get back $100. Our reason: The light kept going off for two weeks.");
        assertThat(count("notes where note = 'A refund of $100 is approved: The light kept going off for two weeks.'")).isEqualTo(1);
        assertThat(historyOf("Approved a refund of $100 alone, within the $100 for one customer")).isEqualTo(1);
        // Nothing waits for the manager. Finance pays it on its own page, and she gets an email.
        assertThat(ruth.get("/api/service/refunds").list().stream().map(each -> row(each))
                .filter(each -> Boolean.TRUE.equals(each.get("youMayDecide"))).toList()).isEmpty();
        assertThat(row(amara.get("/api/finance/refunds").list().get(0))).containsEntry("youMayPay", true)
                .containsEntry("approvedCents", 10000);
        assertThat(amara.post("/api/finance/refunds/" + refund + "/pay", "{}").status()).isEqualTo(200);
        assertThat(count("refunds_paid where amount_cents = 10000")).isEqualTo(1);
        assertThat(emails("refund-paid")).isEqualTo(1);
    }

    @Test
    void oneCentAbove100DollarsWaitsForTheCustomerSupportManager() throws Exception {
        Answer asked = refund(sam, ticket, 100_01, "Two weeks without the light.");

        assertThat(asked.status()).isEqualTo(200);
        long refund = refundId();
        assertThat(refundRow(refund)).containsEntry("state", "Waiting").containsEntry("within_limit", false)
                .containsEntry("amount_cents", 10001L).containsEntry("most_cents", 300000L);
        assertThat(emails("refund-decided")).isZero();
        assertThat(historyOf("Asked for a refund of $100.01. It is above the $100 for one customer, so someone else decides"))
                .isEqualTo(1);
        // The specialist never decides it: not the one who asked, and not another one.
        assertThat(decide(sam, refund, "{\"approve\": true, \"amountCents\": 10001, \"why\": \"Fair\"}").status()).isEqualTo(403);
        assertThat(decide(asPerson("Lee", "Morgan", "customer-support-specialist"), refund,
                "{\"approve\": true, \"amountCents\": 10001, \"why\": \"Fair\"}").status()).isEqualTo(403);
        assertThat(historyOf("Tried to decide a refund, and was refused")).isEqualTo(2);
        // Finance can't pay what nobody approved.
        assertThat(amara.post("/api/finance/refunds/" + refund + "/pay", "{}").status()).isEqualTo(400);

        // It is on the manager's "Refunds to decide".
        Map<String, Object> waiting = row(ruth.get("/api/service/refunds").list().get(0));
        assertThat(waiting).containsEntry("state", "Waiting").containsEntry("youMayDecide", true)
                .containsEntry("amountCents", 10001).containsEntry("ticketId", (int) ticket);
        assertThat(decide(ruth, refund, "{\"approve\": true, \"amountCents\": 10001, \"why\": \"Two weeks is long.\"}").status())
                .isEqualTo(200);
        assertThat(refundRow(refund)).containsEntry("state", "Approved").containsEntry("approved_cents", 10001L);
        assertThat(String.valueOf(email("refund-decided").get("body")))
                .contains("We looked at your refund, and you get back $100.01.");
        assertThat(amara.post("/api/finance/refunds/" + refund + "/pay", "{}").status()).isEqualTo(200);
    }

    @Test
    void theLimitIsForOneCustomerInAllNotForEachTicket() throws Exception {
        assertThat(refund(sam, ticket, 60_00, "A week without the light.").status()).isEqualTo(200);
        assertThat(refundRow(refundId())).containsEntry("state", "Approved").containsEntry("within_limit", true);
        long second = oneMoreTicket();
        assertThat(row(page(sam, second).get("refundRoom"))).containsEntry("hadCents", 6000).containsEntry("aloneCents", 4000);

        // $60 and $40.01 is one cent too much for one customer: it waits, though it is another ticket.
        assertThat(refund(sam, second, 40_01, "And the hallway.").status()).isEqualTo(200);
        assertThat(refundRow(refundId())).containsEntry("state", "Waiting").containsEntry("within_limit", false);
        // $60 and $40 is exactly $100: alone.
        assertThat(refund(sam, second, 40_00, "And the hallway.").status()).isEqualTo(200);
        assertThat(refundRow(refundId())).containsEntry("state", "Approved").containsEntry("within_limit", true);
        // From here on, even one cent waits.
        assertThat(refund(sam, ticket, 1, "One cent.").status()).isEqualTo(200);
        assertThat(refundRow(refundId())).containsEntry("state", "Waiting");
        assertThat(count("refund_requests where within_limit")).isEqualTo(2);
        // A refund that was refused was never had: it doesn't count.
        assertThat(decide(ruth, refundId(), "{\"approve\": false, \"why\": \"She has had $100.\"}").status()).isEqualTo(200);
        assertThat(row(page(sam, ticket).get("refundRoom"))).containsEntry("hadCents", 10000).containsEntry("aloneCents", 0);
    }

    @Test
    void theLimitIsForOneCustomerInAllNotForEachRequest() throws Exception {
        long onTheSecond = ticketOnASecondRequest(500_00);
        assertThat(refund(sam, ticket, 70_00, "For the first home.").status()).isEqualTo(200);
        assertThat(refundRow(refundId())).containsEntry("state", "Approved").containsEntry("within_limit", true);

        // $70 on one request and $30.01 on the other pass $100 for this customer.
        assertThat(refund(sam, onTheSecond, 30_01, "For the second home.").status()).isEqualTo(200);
        assertThat(refundRow(refundId())).containsEntry("state", "Waiting").containsEntry("most_cents", 50000L);
        assertThat(refund(sam, onTheSecond, 30_00, "For the second home.").status()).isEqualTo(200);
        assertThat(refundRow(refundId())).containsEntry("state", "Approved").containsEntry("within_limit", true);
        assertThat(row(page(sam, onTheSecond).get("refundRoom"))).containsEntry("hadCents", 10000)
                .containsEntry("aloneCents", 0).containsEntry("mostCents", 47000);
    }

    @Test
    void aRefundSheHadBeforeCountsTooWhoeverApprovedIt() throws Exception {
        // The manager approved $90 for her earlier, in another way than a ticket.
        jdbc.sql("""
                insert into refund_requests (request_id, amount_cents, most_cents, why, asked_at, state, decided_by,
                                             decided_at, decided_why, approved_cents)
                values (:request, 9000, 9000, 'Earlier', now(), 'Approved', :ruth, now(), 'Fair', 9000)
                """).param("request", request).param("ruth", personId("ruth.cohen@homeification.example")).update();

        assertThat(row(page(sam, ticket).get("refundRoom"))).containsEntry("hadCents", 9000).containsEntry("aloneCents", 1000);
        assertThat(refund(sam, ticket, 10_01, "A little more.").status()).isEqualTo(200);
        assertThat(refundRow(refundId())).containsEntry("state", "Waiting");
        assertThat(refund(sam, ticket, 10_00, "A little more.").status()).isEqualTo(200);
        assertThat(refundRow(refundId())).containsEntry("state", "Approved").containsEntry("within_limit", true);
    }

    @Test
    void theManagerApprovesASmallOneAloneTooAndNeverDecidesTheirOwnLargeOne() throws Exception {
        assertThat(act(ruth, ticket, "take-over", null).status()).isEqualTo(200);

        assertThat(refund(ruth, ticket, 100_00, "Two weeks without the light.").status()).isEqualTo(200);
        assertThat(refundRow(refundId())).containsEntry("state", "Approved").containsEntry("within_limit", true);

        // Above the limit, the manager's own request waits for someone else.
        assertThat(refund(ruth, ticket, 50_00, "And the trouble.").status()).isEqualTo(200);
        long refund = refundId();
        assertThat(refundRow(refund)).containsEntry("state", "Waiting");
        Answer own = decide(ruth, refund, "{\"approve\": true, \"amountCents\": 5000, \"why\": \"Fair\"}");
        assertThat(own.status()).isEqualTo(400);
        assertThat(own.json()).containsEntry("message", "You asked for this refund, so someone else has to decide it.");
        assertThat(historyOf("Refused: tried to decide a refund they asked for themselves")).isEqualTo(1);
        assertThatThrownBy(() -> jdbc.sql("""
                update refund_requests set state = 'Approved', approved_cents = 5000, decided_by = asked_by, decided_at = now(),
                       decided_why = 'Fair' where id = :id
                """).param("id", refund).update()).hasMessageContaining("refund_requests_decided_by_someone_else");
        Browser chief = asPerson("Hana", "Sato", "chief-service");
        assertThat(decide(chief, refund, "{\"approve\": true, \"amountCents\": 5000, \"why\": \"Fair\"}").status()).isEqualTo(200);
        assertThat(refundRow(refund)).containsEntry("state", "Approved");
    }

    @Test
    void aRefundIsNeverMoreThanTheCustomerPaid() throws Exception {
        // She paid $3,000 for this home.
        Answer tooMuch = refund(sam, ticket, 3000_01, "Everything and a cent.");
        assertThat(tooMuch.status()).isEqualTo(400);
        assertThat(tooMuch.json()).containsEntry("message",
                "A refund is never more than what the customer paid. For this home, that leaves $3,000.");
        assertThat(count("refund_requests")).isZero();

        // Two large ones wait. Once the first is approved, the second can only be what is left.
        assertThat(refund(sam, ticket, 2900_00, "Almost everything.").status()).isEqualTo(200);
        long first = refundId();
        assertThat(refund(sam, ticket, 200_00, "And more.").status()).isEqualTo(200);
        long second = refundId();
        assertThat(decide(ruth, first, "{\"approve\": true, \"amountCents\": 290000, \"why\": \"Agreed with her.\"}").status()).isEqualTo(200);
        Answer over = decide(ruth, second, "{\"approve\": true, \"amountCents\": 20000, \"why\": \"Agreed.\"}");
        assertThat(over.status()).isEqualTo(400);
        assertThat(over.json()).containsEntry("message",
                "Type an amount from $0.01 to $100. A refund is never more than what the customer paid.");
        assertThat(decide(ruth, second, "{\"approve\": true, \"amountCents\": 10000, \"why\": \"What is left.\"}").status()).isEqualTo(200);
        // Everything is given back: nothing more can be asked for, not even alone.
        Answer nothingLeft = refund(sam, ticket, 1, "One cent.");
        assertThat(nothingLeft.json()).containsEntry("message", "This customer has got back everything they paid for this home.");
        assertThat(jdbc.sql("select sum(approved_cents) from refund_requests").query(Long.class).single()).isEqualTo(300000L);
    }

    @Test
    void twoRefundsDecidedAtTheSameMomentNeverGiveBackMoreThanTheCustomerPaid() throws Exception {
        // She paid $3,000. Two refunds of $2,900 wait, and two people approve one each at the same moment.
        assertThat(refund(sam, ticket, 2900_00, "Almost everything.").status()).isEqualTo(200);
        long first = refundId();
        assertThat(refund(sam, ticket, 2900_00, "The same again.").status()).isEqualTo(200);
        long second = refundId();
        Browser chief = asPerson("Hana", "Sato", "chief-service");
        String yes = "{\"approve\": true, \"amountCents\": 290000, \"why\": \"Agreed with her.\"}";
        long customer = mayasCustomerId();
        List<Future<Answer>> decisions = new ArrayList<>();
        ExecutorService two = Executors.newFixedThreadPool(2);
        try {
            // While the customer is held here, both decisions go as far as they can, and then wait.
            new TransactionTemplate(transactions).executeWithoutResult(held -> {
                jdbc.sql("select id from customers where id = :id for update").param("id", customer).query(Long.class).single();
                decisions.add(two.submit(() -> decide(ruth, first, yes)));
                decisions.add(two.submit(() -> decide(chief, second, yes)));
                Awaitility.await().until(() -> jdbc.sql("select count(distinct pid) from pg_locks where not granted")
                        .query(Integer.class).single() == 2);
            });
            assertThat(List.of(decisions.get(0).get().status(), decisions.get(1).get().status()))
                    .containsExactlyInAnyOrder(200, 400);
        } finally {
            two.shutdown();
        }
        assertThat(jdbc.sql("select sum(approved_cents) from refund_requests").query(Long.class).single()).isEqualTo(290000L);
    }

    @Test
    void whatIsTypedIsCheckedAndADoubleClickAsksOnce() throws Exception {
        assertThat(refund(sam, ticket, 0, "Nothing.").json()).containsEntry("message", "Type the amount to give back.");
        assertThat(refund(sam, ticket, -500, "Less than nothing.").json()).containsEntry("message", "Type the amount to give back.");
        assertThat(refund(sam, ticket, 50_00, "  ").json()).containsEntry("message", "Write why. The customer reads it.");
        assertThat(refund(sam, ticket, 50_00, "a".repeat(501)).json()).containsEntry("message", "Please keep the reason under 500 letters.");
        assertThat(act(sam, ticket, "refund", "\"why\": \"No amount\"").json()).containsEntry("message", "Type the amount to give back.");
        // Only whoever has the ticket asks.
        Browser lee = asPerson("Lee", "Morgan", "customer-support-specialist");
        assertThat(refund(lee, ticket, 50_00, "Not mine.").json()).containsEntry("message",
                "Sam Carter has this ticket. Take it over first, if they are away.");
        assertThat(count("refund_requests")).isZero();

        String body = "{\"seen\": " + seenOf(ticket) + ", \"amountCents\": 5000, \"why\": \"A week without the light.\"}";
        assertThat(sam.post("/api/service/tickets/" + ticket + "/refund", body).status()).isEqualTo(200);
        assertThat(sam.post("/api/service/tickets/" + ticket + "/refund", body).json())
                .containsEntry("message", "This ticket changed while you were looking at it. Look at it again.");
        assertThat(count("refund_requests")).isEqualTo(1);
        assertThat(emails("refund-decided")).isEqualTo(1);
    }

    @Test
    void theDatabaseItselfKeepsTheLimitForOneCustomer() throws Exception {
        long sam = samsId();
        long onTheSecond = ticketOnASecondRequest(500_00);
        long secondRequest = jdbc.sql("select request_id from tickets where id = :id").param("id", onTheSecond)
                .query(Long.class).single();
        String alone = """
                insert into refund_requests (request_id, ticket_id, amount_cents, most_cents, why, asked_by, asked_at, state,
                                             within_limit, decided_at, approved_cents)
                values (:request, :ticket, :cents, :cents, 'Straight into the database', :sam, now(), 'Approved', true, now(), :cents)
                """;
        // $100.01 alone is refused, whatever the code does.
        assertThatThrownBy(() -> jdbc.sql(alone).param("request", request).param("ticket", ticket).param("cents", 10001)
                .param("sam", sam).update()).hasMessageContaining(LIMIT);
        // "Alone" is always someone of ours, in a ticket, and nobody else decided it.
        assertThatThrownBy(() -> jdbc.sql("""
                insert into refund_requests (request_id, amount_cents, most_cents, why, asked_by, asked_at, state,
                                             within_limit, decided_at, approved_cents)
                values (:request, 1, 1, 'No ticket', :sam, now(), 'Approved', true, now(), 1)
                """).param("request", secondRequest).param("sam", sam).update())
                .hasMessageContaining("refund_requests_alone_is_small");
        assertThatThrownBy(() -> jdbc.sql("""
                insert into refund_requests (request_id, ticket_id, amount_cents, most_cents, why, asked_by, asked_at, state,
                                             within_limit, by_policy, decided_at, approved_cents)
                values (:request, :ticket, 1, 1, 'Both', :sam, now(), 'Approved', true, true, now(), 1)
                """).param("request", secondRequest).param("ticket", onTheSecond).param("sam", sam).update())
                .hasMessageContaining("refund_requests_alone_is_alone");
        // $100.00 is the most.
        jdbc.sql(alone).param("request", request).param("ticket", ticket).param("cents", 6000).param("sam", sam).update();
        jdbc.sql(alone).param("request", request).param("ticket", ticket).param("cents", 4000).param("sam", sam).update();
        assertThatThrownBy(() -> jdbc.sql(alone).param("request", request).param("ticket", ticket).param("cents", 1)
                .param("sam", sam).update()).hasMessageContaining(LIMIT);
        // Also on another request of the same customer.
        assertThatThrownBy(() -> jdbc.sql(alone).param("request", secondRequest).param("ticket", onTheSecond).param("cents", 1)
                .param("sam", sam).update()).hasMessageContaining(LIMIT);
        // A refund from a ticket is for that ticket's own request.
        assertThatThrownBy(() -> jdbc.sql("""
                insert into refund_requests (request_id, ticket_id, amount_cents, most_cents, why, asked_by, asked_at, state)
                values (:request, :ticket, 100, 100, 'Another home', :sam, now(), 'Waiting')
                """).param("request", secondRequest).param("ticket", ticket).param("sam", sam).update())
                .hasMessageContaining("A refund from a ticket is for that ticket's own request.");
        // A waiting refund can't be turned into one that was approved alone.
        jdbc.sql("""
                insert into refund_requests (request_id, ticket_id, amount_cents, most_cents, why, asked_by, asked_at, state)
                values (:request, :ticket, 100, 100, 'Waits', :sam, now(), 'Waiting')
                """).param("request", secondRequest).param("ticket", onTheSecond).param("sam", sam).update();
        assertThatThrownBy(() -> jdbc.sql("""
                update refund_requests set within_limit = true, state = 'Approved', approved_cents = 100, decided_at = now()
                where state = 'Waiting'
                """).update()).hasMessageContaining("What a refund request asks for is never changed.");
        // The manager's decision is not held to the specialist's limit.
        assertThat(jdbc.sql("""
                update refund_requests set state = 'Approved', approved_cents = 100, decided_at = now(), decided_by = :ruth,
                       decided_why = 'Fair' where state = 'Waiting'
                """).param("ruth", personId("ruth.cohen@homeification.example")).update()).isEqualTo(1);
        assertThat(count("refund_requests where within_limit")).isEqualTo(2);
    }

    @Test
    void theRecordShowsTheRefundsOfHerTickets() throws Exception {
        assertThat(refund(sam, ticket, 50_00, "A week without the light.").status()).isEqualTo(200);

        Map<String, Object> onRecord = row(list(row(record(sam, mayasCustomerId()).get("help")).get("tickets")).get(0));
        assertThat(row(list(onRecord.get("refunds")).get(0))).containsEntry("state", "Approved").containsEntry("approvedCents", 5000);
        // On her own page too, with the receipt's other refunds.
        List<Object> hers = list(row(myRequest(maya, request).get("signed")).get("refunds"));
        assertThat(row(hers.get(0))).containsEntry("state", "Approved").containsEntry("approvedCents", 5000);
    }
}
