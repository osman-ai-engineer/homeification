package com.homeification;

import static org.assertj.core.api.Assertions.assertThat;

import com.homeification.service.technology.CompanyClock;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;

/** What the tests of steps 8 and 9 share: opening a ticket as a customer, working on it as Customer Service, and moving the days. */
abstract class StepEightTestBase extends StepSevenTestBase {

    protected static final String HER_TICKET = "The living room light goes off while I'm reading.";
    protected static final String QUESTION = "Question";
    protected static final String INSTALLED = "Something we installed";

    /** Sam, a customer support specialist, and Ruth, the customer support manager. */
    protected Browser sam;
    protected Browser ruth;

    @Override
    protected void at(String state) throws Exception {
        super.at(state);
        sam = as("customer-support-specialist");
        ruth = as("customer-support-manager");
    }

    protected static ZonedDateTime on(int month, int day, int hour, int minute) {
        return ZonedDateTime.of(2027, month, day, hour, minute, 0, 0, CompanyClock.ZONE);
    }

    /** The company's clock goes to a moment, and the company does what it does by itself that day. */
    protected void arriveAt(ZonedDateTime moment) {
        clock.setTo(moment);
        followUps.run();
    }

    protected Map<String, Object> help(Browser customer) throws Exception {
        Answer answer = customer.get("/api/my/help");
        assertThat(answer.status()).isEqualTo(200);
        return answer.json();
    }

    /** A customer opens a ticket as the page does: with how many tickets it showed. */
    protected Answer open(Browser customer, long requestId, String kind, String text) throws Exception {
        int shown = list(help(customer).get("tickets")).size();
        return customer.post("/api/my/tickets", "{\"requestId\": " + requestId + ", \"kind\": " + json(kind)
                + ", \"text\": " + json(text) + ", \"tickets\": " + shown + "}");
    }

    protected long newestTicket() {
        return jdbc.sql("select max(id) from tickets").query(Long.class).single();
    }

    /** Maya opens the journey's ticket, and its number comes back. */
    protected long mayasTicket() throws Exception {
        assertThat(open(maya, request, QUESTION, HER_TICKET).status()).isEqualTo(200);
        return newestTicket();
    }

    protected Map<String, Object> page(Browser staff, long ticketId) throws Exception {
        Answer answer = staff.get("/api/service/tickets/" + ticketId);
        assertThat(answer.status()).isEqualTo(200);
        return answer.json();
    }

    protected Map<String, Object> conversation(Browser customer, long ticketId) throws Exception {
        Answer answer = customer.get("/api/my/tickets/" + ticketId);
        assertThat(answer.status()).isEqualTo(200);
        return answer.json();
    }

    /** What a ticket's page shows at this moment, as every button sends it back. */
    protected String seenOf(long ticketId) throws Exception {
        return json(page(sam, ticketId).get("seen"));
    }

    /** One of the buttons of the ticket's page for Customer Service. */
    protected Answer act(Browser by, long ticketId, String action, String more) throws Exception {
        return by.post("/api/service/tickets/" + ticketId + "/" + action,
                "{\"seen\": " + seenOf(ticketId) + (more == null ? "" : ", " + more) + "}");
    }

    protected Answer answer(Browser by, long ticketId, String text) throws Exception {
        return act(by, ticketId, "answer", "\"text\": " + json(text));
    }

    /** Sam takes a ticket and answers it. */
    protected void answered(long ticketId, String text) throws Exception {
        assertThat(act(sam, ticketId, "take", null).status()).isEqualTo(200);
        assertThat(answer(sam, ticketId, text).status()).isEqualTo(200);
    }

    protected Answer write(Browser customer, long ticketId, String text) throws Exception {
        return customer.post("/api/my/tickets/" + ticketId + "/messages",
                "{\"seen\": " + seenOf(ticketId) + ", \"text\": " + json(text) + "}");
    }

    protected Answer solved(Browser customer, long ticketId, String text) throws Exception {
        return customer.post("/api/my/tickets/" + ticketId + "/solved",
                "{\"seen\": " + seenOf(ticketId) + ", \"text\": " + json(text) + "}");
    }

    protected Answer refund(Browser by, long ticketId, long cents, String why) throws Exception {
        return act(by, ticketId, "refund", "\"amountCents\": " + cents + ", \"why\": " + json(why));
    }

    /** A ticket's statuses as the journey prints them: status, since, who has it, waiting for. */
    protected List<String> ticketTable(long ticketId) {
        return jdbc.sql("""
                select s.status || coalesce(': ' || s.reason, '') || ' | '
                       || to_char(s.since at time zone 'America/New_York', 'FMDy, FMMon FMDD, FMHH12:MI am')
                       || ' | ' || coalesce((select p.first_name from people p where p.id = s.who_has_it), 'Nobody yet')
                       || ' | ' || coalesce(s.waiting_for, 'Nobody')
                from ticket_statuses s where s.ticket_id = :ticket order by s.id
                """).param("ticket", ticketId).query(String.class).list();
    }

    protected String ticketStatus(long ticketId) {
        return jdbc.sql("select status from ticket_statuses where ticket_id = :ticket order by id desc limit 1")
                .param("ticket", ticketId).query(String.class).single();
    }

    /**
     * A ticket that is put straight into the database, for a customer whose home isn't finished in
     * this test. The page would not let them open one: this only gives the rules something to sort or count.
     */
    protected long ticketFor(long customerId, long requestId, String text, ZonedDateTime openedAt) {
        long id = jdbc.sql("""
                insert into tickets (customer_id, request_id, name, email, department_id, link, opened_at)
                select c.id, :request, c.first_name || ' ' || c.last_name, c.email,
                       (select id from departments where key = 'service'), 'test-' || :request || '-' || :at, :at
                from customers c where c.id = :customer
                returning id
                """).param("customer", customerId).param("request", requestId).param("at", openedAt.toOffsetDateTime())
                .query(Long.class).single();
        jdbc.sql("insert into messages (ticket_id, text, written_at) values (:ticket, :text, :at)").param("ticket", id)
                .param("text", text).param("at", openedAt.toOffsetDateTime()).update();
        jdbc.sql("insert into ticket_statuses (ticket_id, status, since, waiting_for) values (:ticket, 'New', :at, 'Customer Service')")
                .param("ticket", id).param("at", openedAt.toOffsetDateTime()).update();
        return id;
    }
}
