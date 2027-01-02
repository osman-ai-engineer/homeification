package com.homeification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Step 9 of the journey: when the 30 days of free help end, we ask "Are you happy with your home?". */
class HappyTest extends StepEightTestBase {

    private static final String HER_ANSWER = "Yes. I don't walk around at night anymore.";

    @BeforeEach
    void mayasHomeIsFinished() throws Exception {
        at("finished");
    }

    private Answer say(Browser customer, long requestId, String body) throws Exception {
        return customer.post("/api/my/requests/" + requestId + "/happy", body);
    }

    private Map<String, Object> happy() throws Exception {
        return row(row(list(help(maya).get("homes")).get(0)).get("happy"));
    }

    @Test
    void weAskOnceOnTheNextWorkingDayAfterThe30DaysEnd() throws Exception {
        // Her free help ends on Saturday, February 27. Until then, and on the weekend, nothing is sent.
        for (int day : List.of(25, 26, 27, 28)) {
            arriveAt(on(2, day, 9, 0));
            assertThat(emails("happy")).isZero();
        }
        assertThat(happy()).containsEntry("asked", false);

        arriveAt(on(3, 1, 9, 0));
        followUps.run();

        assertThat(emails("happy")).isEqualTo(1);
        Map<String, Object> email = email("happy");
        assertThat(email).containsEntry("subject", "Are you happy with your home?").containsEntry("link", "/portal/customer")
                .containsEntry("address", "maya.okafor@example.com");
        // The one question, and what comes next.
        assertThat(String.valueOf(email.get("body"))).isEqualTo("Hi Maya. Your 30 days of free help ended on Saturday, "
                + "February 27. We have one question: are you happy with your home? Please answer on your page, yes or "
                + "no, in your own words. What comes next: your warranty goes on until January 28, 2028, and our help "
                + "articles are always free. If you'd like more personal help, you can pay for it each month: Plus is "
                + "$12 a month, and Care is $25 a month. You don't have to.");
        assertThat(happy()).containsEntry("asked", true);
        assertThat(happy().get("happy")).isNull();
        assertThat(historyOf("Asked the customer if they are happy with their home")).isEqualTo(1);
        // Not again the next day.
        arriveAt(on(3, 2, 9, 0));
        assertThat(emails("happy")).isEqualTo(1);
        assertThat(emails("happy-again")).isZero();
    }

    @Test
    void sheDoesNotAnswerSoWeAskOnceMoreAfterAWeekAndThenLeaveHerInPeace() throws Exception {
        arriveAt(on(3, 1, 9, 0));
        arriveAt(on(3, 5, 9, 0));
        assertThat(emails("happy-again")).isZero();

        arriveAt(on(3, 8, 9, 0));
        followUps.run();

        assertThat(emails("happy-again")).isEqualTo(1);
        assertThat(String.valueOf(email("happy-again").get("body"))).contains("We won't ask again.");
        for (int day : List.of(15, 22, 29)) {
            arriveAt(on(3, day, 9, 0));
        }
        assertThat(emails("happy")).isEqualTo(1);
        assertThat(emails("happy-again")).isEqualTo(1);
        // She can still answer whenever she likes.
        assertThat(say(maya, request, "{\"happy\": true}").status()).isEqualTo(200);
    }

    @Test
    void herAnswerIsSavedOnceInHerOwnWords() throws Exception {
        // Before we asked, there is nothing to answer.
        assertThat(say(maya, request, "{\"happy\": true}").json()).containsEntry("message",
                "We haven't asked you this yet. If you need help, write to us under Help.");
        arriveAt(on(3, 1, 9, 0));
        clock.setTo(on(3, 1, 22, 0));
        assertThat(say(maya, request, "{\"words\": \"Hm.\"}").json()).containsEntry("message", "Choose yes or no.");
        assertThat(say(maya, request, "{\"happy\": true, \"words\": " + json("a".repeat(4001)) + "}").json())
                .containsEntry("message", "Please keep it under 4,000 letters.");

        Answer said = say(maya, request, "{\"happy\": true, \"words\": " + json(HER_ANSWER) + "}");

        assertThat(said.status()).isEqualTo(200);
        assertThat(said.json()).containsEntry("says", "Thank you, Maya. That's what we hoped to hear.");
        assertThat(happy()).containsEntry("happy", true).containsEntry("words", HER_ANSWER);
        assertThat(jdbc.sql("select happy || ' | ' || words from happy_answers where request_id = :id").param("id", request)
                .query(String.class).single()).isEqualTo("true | " + HER_ANSWER);
        // A yes opens no ticket.
        assertThat(count("tickets")).isZero();
        // Once: a second answer, or a double click, changes nothing.
        assertThat(say(maya, request, "{\"happy\": false, \"words\": \"No.\"}").json())
                .containsEntry("message", "You've answered already. Thank you.");
        assertThatThrownBy(() -> jdbc.sql("update happy_answers set happy = false").update()).hasMessageContaining("never changed");
        assertThatThrownBy(() -> jdbc.sql("delete from happy_answers").update()).hasMessageContaining("never changed");
        assertThat(count("happy_answers")).isEqualTo(1);
        // It is on her record, in her own words.
        Map<String, Object> onRecord = row(list(row(record(sam, mayasCustomerId()).get("help")).get("answers")).get(0));
        assertThat(row(onRecord.get("happy"))).containsEntry("happy", true).containsEntry("words", HER_ANSWER);
        assertThat(historyOf("Answered \"Are you happy with your home?\": yes")).isEqualTo(1);
        // And we don't ask her again.
        arriveAt(on(3, 8, 9, 0));
        assertThat(emails("happy-again")).isZero();
    }

    @Test
    void aNoOpensATicketAtOnceAndTheCustomerSupportManagerHasIt() throws Exception {
        arriveAt(on(3, 1, 9, 0));
        clock.setTo(on(3, 1, 22, 0));

        Answer said = say(maya, request, "{\"happy\": false, \"words\": \"The lights are slow, and I still check the basement.\"}");

        assertThat(said.status()).isEqualTo(200);
        assertThat(said.json()).containsEntry("says", "Thank you for telling us, Maya. We're sorry. Your answer is now a "
                + "ticket, under Help on this page, and our customer support manager will call you.");
        long ticket = newestTicket();
        assertThat(ticketTable(ticket)).containsExactly("New | Mon, Mar 1, 10:00 pm | Ruth | Customer Service");
        assertThat(jdbc.sql("select kind from tickets where id = :id").param("id", ticket).query(String.class).single())
                .isEqualTo("Not happy");
        // Her request stays "Finished", and the ticket is on her page.
        assertThat(statusOf(request)).isEqualTo("Finished");
        assertThat(row(list(said.json().get("tickets")).get(0))).containsEntry("kind", "Not happy")
                .containsEntry("firstWords", "The lights are slow, and I still check the basement.");
        // The manager has it, and calls her. It needs no package, though her free help is over.
        Map<String, Object> page = page(ruth, ticket);
        assertThat(page).containsEntry("yours", true).containsEntry("whoHasIt", "Ruth Cohen");
        assertThat(list(page.get("actions"))).contains("answer", "call");
        assertThat(act(ruth, ticket, "call", "\"answered\": true, \"about\": \"We send Dana on Thursday.\"").status()).isEqualTo(200);
    }

    @Test
    void aNoWithoutWordsStillOpensATicket() throws Exception {
        arriveAt(on(3, 1, 9, 0));

        assertThat(say(maya, request, "{\"happy\": false, \"words\": \"  \"}").status()).isEqualTo(200);

        assertThat(count("happy_answers where words is null")).isEqualTo(1);
        assertThat(jdbc.sql("select text from messages").query(String.class).single()).isEqualTo("I'm not happy with my home.");
    }

    @Test
    void nobodyAnswersForAnotherCustomerAndOnlyAFinishedHomeIsAsked() throws Exception {
        arriveAt(on(3, 1, 9, 0));
        Browser jordan = jordan("Owns", "Customer");

        Answer theirs = say(jordan, request, "{\"happy\": false, \"words\": \"Not mine.\"}");
        assertThat(theirs.status()).isEqualTo(404);
        assertThat(theirs.json()).containsEntry("message", "You have no request with this number.");
        assertThat(say(sam, request, "{\"happy\": true}").status()).isEqualTo(403);
        assertThat(count("happy_answers")).isZero();
        // Jordan's home isn't finished: nobody asked, and the database takes no answer.
        assertThat(say(jordan, jordansRequestId(), "{\"happy\": true}").status()).isEqualTo(400);
        assertThatThrownBy(() -> jdbc.sql("insert into happy_answers (request_id, happy, answered_at) values (:id, true, now())")
                .param("id", jordansRequestId()).update())
                .hasMessageContaining("Only a customer whose home is finished is asked if they are happy.");
        assertThat(count("emails where kind = 'happy'")).isEqualTo(1);
    }

    @Test
    void theFounderAndTheChiefExecutiveReadWhatCustomersSay() throws Exception {
        arriveAt(on(3, 1, 9, 0));
        clock.setTo(on(3, 1, 22, 0));
        Browser ceo = as("ceo");
        Map<String, Object> before = ceo.get("/api/executive/what-customers-say").json();
        assertThat(list(before.get("thisWeek"))).isEmpty();
        assertThat(before).containsEntry("asked", 1).containsEntry("notAnswered", 1);
        assertThat(say(maya, request, "{\"happy\": true, \"words\": " + json(HER_ANSWER) + "}").status()).isEqualTo(200);

        Answer week = ceo.get("/api/executive/what-customers-say");

        assertThat(week.status()).isEqualTo(200);
        assertThat(week.json()).containsEntry("weekStarts", "2027-03-01").containsEntry("weekEnds", "2027-03-07")
                .containsEntry("asked", 1).containsEntry("notAnswered", 0);
        Map<String, Object> said = row(list(week.json().get("thisWeek")).get(0));
        // A first name, her own words, and how long her journey took: 16 days.
        assertThat(said).containsEntry("firstName", "Maya").containsEntry("happy", true).containsEntry("words", HER_ANSWER)
                .containsEntry("journeyDays", 16);
        assertThat(said.get("customerId")).isNull();
        assertThat(week.body()).doesNotContain("Okafor").doesNotContain("717-555").doesNotContain("example.com");
        assertThat(asPerson("Nora", "Lindqvist", "founder").get("/api/executive/what-customers-say").status()).isEqualTo(200);
        // Customer Service reads the answers with the record. Nobody else reads either page.
        Map<String, Object> forService = row(list(sam.get("/api/service/happy-answers").json().get("thisWeek")).get(0));
        assertThat(((Number) forService.get("customerId")).longValue()).isEqualTo(mayasCustomerId());
        for (Browser other : List.of(sam, maya, as("sales-manager"), as("accounting-associate"))) {
            assertThat(other.get("/api/executive/what-customers-say").status()).isEqualTo(403);
        }
        assertThat(ceo.get("/api/service/happy-answers").status()).isEqualTo(403);
        assertThat(historyOf("Tried to read what customers say, and was refused")).isEqualTo(4);

        // The week after, it is among the earlier answers.
        clock.setTo(on(3, 8, 9, 0));
        Map<String, Object> next = ceo.get("/api/executive/what-customers-say").json();
        assertThat(list(next.get("thisWeek"))).isEmpty();
        assertThat(list(next.get("earlier"))).hasSize(1);
    }

    /** The page lists the newest 500 answers. Who didn't answer is counted from all of them. */
    @Test
    void whoDidNotAnswerIsCountedFromEveryAnswerNotOnlyTheOnesOnTheList() throws Exception {
        arriveAt(on(3, 1, 9, 0));
        long last = jdbc.sql("select max(id) from requests").query(Long.class).single();
        // 501 more finished homes that were asked, and answered. Maya was asked, and didn't answer.
        for (String insert : List.of("""
                insert into requests (customer_id, home_id, picked, asked_at)
                select customer_id, home_id, picked, asked_at from requests, generate_series(1, 501) where id = :mayas
                """, """
                insert into wants (request_id, position, what, how_to_try)
                select id, 1, 'A light', 'Turn it on' from requests where id > :last
                """, """
                insert into test_answers (want_id, round, works, answered_at)
                select w.id, 1, true, now() from wants w where w.request_id > :last
                """, """
                insert into test_lists (request_id, round, signed_name, signed_at, last_payment_cents, free_help_until, warranty_until)
                select id, 1, 'Maya Okafor', asked_at, 0, date '2027-02-27', date '2028-01-28' from requests where id > :last
                """, """
                insert into emails (request_id, kind, about, address, subject, body, sent_at)
                select id, 'happy', 'request ' || id, 'maya.okafor@example.com', 'Happy?', 'Happy?', now()
                from requests where id > :last
                """, """
                insert into happy_answers (request_id, happy, answered_at)
                select id, true, now() from requests where id > :last
                """)) {
            jdbc.sql(insert).params(Map.of("last", last, "mayas", request)).update();
        }

        assertThat(as("ceo").get("/api/executive/what-customers-say").json())
                .containsEntry("asked", 502).containsEntry("notAnswered", 1);
        startOver();
    }

    /** A role counts from its first day to its last, on the company's day, as it does for what a person may do. */
    @Test
    void theManagerHasTheTicketUntilTheDayTheirRoleEnds() throws Exception {
        arriveAt(on(3, 1, 9, 0));
        long ruths = idOfPerson("ruth.cohen@homeification.example");
        try {
            endsOn(ruths, "2027-03-02");

            assertThat(say(maya, request, "{\"happy\": false}").status()).isEqualTo(200);

            long ticket = newestTicket();
            assertThat(answer(ruth, ticket, "I'm sorry. I call you today.").status()).isEqualTo(200);
            Map<String, Object> page = page(ruth, ticket);
            assertThat(page).containsEntry("whoHasIt", "Ruth Cohen");
            assertThat(String.valueOf(page.get("statuses"))).contains("Ruth Cohen, Customer support manager");
            assertThat(String.valueOf(page.get("messages"))).contains("role=Customer support manager");

            // The day it ends, the title is no longer hers.
            endsOn(ruths, "2027-03-01");
            Map<String, Object> after = page(sam, ticket);
            assertThat(String.valueOf(after.get("statuses"))).contains("Ruth Cohen").doesNotContain("Customer support manager");
            assertThat(String.valueOf(after.get("messages"))).doesNotContain("Customer support manager");
        } finally {
            endsOn(ruths, null);
        }
    }

    private void endsOn(long personId, String day) {
        jdbc.sql("update role_assignments set ends_on = :day::date where person_id = :person")
                .param("day", day, java.sql.Types.VARCHAR).param("person", personId).update();
    }

    @Test
    void whenSheMovesANewRequestIsOnTheSameRecord() throws Exception {
        arriveAt(on(3, 1, 9, 0));
        long requests = count("requests");

        Browser visitor = browser();
        visitor.get("/api/chatbot");
        Answer opened = visitor.post("/api/chatbot/chats", "{\"picked\":\"I want to automate my home\"}");
        visitor.post("/api/chatbot/zip-code", "{\"zipCode\":\"17055\"}");
        Answer asked = visitor.post("/api/chatbot/details", details(opened.json().get("chatId"),
                "I want to automate my home", "17055", "Maya", "Okafor", "717-555-0101", "maya.okafor@example.com"));

        assertThat(asked.status()).isEqualTo(200);
        assertThat(count("requests")).isEqualTo(requests + 1);
        assertThat(count("customers where email = 'maya.okafor@example.com'")).isEqualTo(1);
        assertThat(count("requests where customer_id = " + mayasCustomerId())).isEqualTo(2);
        assertThat(count("homes where customer_id = " + mayasCustomerId())).isEqualTo(2);
        // Her finished home keeps its help, its warranty and its answer.
        assertThat(list(help(maya).get("homes"))).hasSize(1);
        assertThat(statusOf(request)).isEqualTo("Finished");
    }
}
