package com.homeification;

import static org.assertj.core.api.Assertions.assertThat;

import com.homeification.service.shared.FollowUpService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Step 5 when days pass: the customer doesn't decide. A reminder on day 3, a call on day 7, closed on day 30. */
class StepFiveFollowUpTest extends StepFiveTestBase {

    @Autowired
    private FollowUpService followUps;

    private List<String> toDo(Browser browser, String list) throws Exception {
        return browser.get("/api/sales/requests" + list).list().stream()
                .map(each -> row(each).get("customer") + ": " + row(each).get("toDo") + (Boolean.TRUE.equals(row(each).get("late")) ? " (late)" : ""))
                .toList();
    }

    @Test
    void sheDoesNotDecideAReminderOnDay3ACallOnDay7AndClosedNoAnswerOnDay30() throws Exception {
        // Maya has her price since Friday, January 15, 11:00 am.
        startAt("quote-sent");
        Browser priya = as("sales-specialist");
        assertThat(toDo(priya, "/with-the-customer")).containsExactly("Maya Okafor: Wait for the customer's answer");

        clock.setTo(january(17, 9, 0));
        followUps.run();
        assertThat(count("emails where kind = 'quote-reminder'")).isZero();

        // Day 3 is Monday: the company sends the reminder by itself, and only once.
        clock.setTo(january(18, 9, 0));
        followUps.run();
        followUps.run();
        assertThat(count("emails where kind = 'quote-reminder'")).isEqualTo(1);
        assertThat(email("quote-reminder")).containsEntry("subject", "Your price is waiting")
                .containsEntry("body", "Hi Maya. Your price is still on your page. If you have a question, or want to "
                        + "start with fewer rooms, tell us there.")
                .containsEntry("link", "/portal/customer");
        assertThat(toDo(priya, "")).isEmpty();

        // Day 7: the call is due, on Priya's list and on the sales manager's.
        clock.setTo(january(22, 9, 0));
        followUps.run();
        assertThat(toDo(priya, "")).containsExactly("Maya Okafor: Call: the customer hasn't answered the price (late)");
        assertThat(toDo(as("sales-manager"), "/late")).containsExactly("Maya Okafor: Call: the customer hasn't answered the price (late)");
        assertThat(mayasRequest(priya)).containsEntry("toDo", "Call: the customer hasn't answered the price").containsEntry("late", true);
        assertThat(press(priya, request, "call", "\"answered\": false, \"about\": \"Her price is waiting\"").status()).isEqualTo(200);
        assertThat(toDo(priya, "")).isEmpty();
        assertThat(count("emails where kind = 'quote-reminder'")).isEqualTo(1);

        // A day we kept for her after a failed payment is given back when the request is closed.
        Browser maya = as("maya");
        clock.setTo(january(31, 9, 0).plusDays(13));
        assertThat(sign(maya, request, "2027-03-01", false).status()).isEqualTo(400);
        assertThat(count("installations where freed_at is null")).isEqualTo(1);
        followUps.run();
        // Day 29: still open.
        assertThat(statusOf(request)).isEqualTo("Quote sent");

        // Day 30: closed, with the reason, and she is told.
        clock.setTo(january(31, 9, 0).plusDays(14));
        followUps.run();
        followUps.run();
        assertThat(jdbc.sql("select status || ': ' || reason from statuses order by id desc limit 1").query(String.class).single())
                .isEqualTo("Closed: no answer");
        assertThat(count("statuses where status = 'Closed'")).isEqualTo(1);
        assertThat(count("emails where kind = 'closed'")).isEqualTo(1);
        assertThat(count("installations where freed_at is null")).isZero();
        assertThat((String) myRequest(maya, request).get("forYou")).startsWith("We didn't hear from you");
        // A closed request can't be signed.
        assertThat(sign(maya, request, "2027-03-01", true).json())
                .containsEntry("message", "There is no price to say yes to right now.");
        assertThat(count("agreements")).isZero();
    }

    @Test
    void aCustomerWhoWaitsForOurAnswerIsNotClosedForSilence() throws Exception {
        startAt("quote-sent");
        Browser maya = as("maya");
        // On day 28 she asks about the price, and nobody answers her.
        clock.setTo(january(31, 9, 0).plusDays(12));
        assertThat(maya.post("/api/my/requests/" + request + "/question", "{\"text\": \"Is the hub included?\"}").status())
                .isEqualTo(200);
        clock.setTo(january(31, 9, 0).plusDays(14));
        followUps.run();
        assertThat(statusOf(request)).isEqualTo("Quote sent");
        assertThat(count("emails where kind = 'closed'")).isZero();

        // Once we answered, her 30 days count from the last thing she told us.
        assertThat(press(as("sales-specialist"), request, "answer-question", "\"text\": \"Yes, it is.\"").status()).isEqualTo(200);
        followUps.run();
        assertThat(statusOf(request)).isEqualTo("Quote sent");
        clock.setTo(january(31, 9, 0).plusDays(42));
        followUps.run();
        assertThat(statusOf(request)).isEqualTo("Closed");
    }

    @Test
    void aNewQuoteStartsTheDaysAgainAndASignedRequestGetsNoReminder() throws Exception {
        startAt("quote-sent");
        Browser priya = as("sales-specialist");
        clock.setTo(january(18, 9, 0));
        followUps.run();
        assertThat(count("emails where kind = 'quote-reminder'")).isEqualTo(1);
        // A new quote on day 4: its own three days begin.
        clock.setTo(january(19, 9, 0));
        // A new quote is written only when she asks for a change.
        assertThat(as("maya").post("/api/my/requests/" + request + "/fewer-rooms", "{\"text\": \"Only the hub, please.\"}").status()).isEqualTo(200);
        assertThat(press(priya, request, "quote", quoteOf(java.util.Map.of("hub", 1))).status()).isEqualTo(200);
        clock.setTo(january(21, 9, 0));
        followUps.run();
        assertThat(count("emails where kind = 'quote-reminder'")).isEqualTo(1);
        clock.setTo(january(22, 9, 0));
        followUps.run();
        assertThat(count("emails where kind = 'quote-reminder'")).isEqualTo(2);

        // She signs. From then on the company never reminds her or closes her request for silence.
        assertThat(sign(as("maya"), request, "2027-02-01", true).status()).isEqualTo(200);
        clock.setTo(january(31, 9, 0).plusDays(60));
        followUps.run();
        assertThat(statusOf(request)).isEqualTo("Signed and paid");
        assertThat(count("emails where kind = 'quote-reminder'")).isEqualTo(2);
        assertThat(count("emails where kind = 'closed'")).isZero();
        assertThat(count("installations where freed_at is null")).isEqualTo(1);
    }

    @Test
    void sheSaysNoOrSalesClosesTheRequestAndAKeptDayIsGivenBack() throws Exception {
        startAt("quote-sent");
        Browser maya = as("maya");
        assertThat(sign(maya, request, TUESDAY, false).status()).isEqualTo(400);
        assertThat(count("installations where freed_at is null")).isEqualTo(1);
        assertThat(maya.post("/api/my/requests/" + request + "/say-no", "{\"reason\": \"Too expensive for now\"}").status())
                .isEqualTo(200);
        assertThat(count("installations where freed_at is null")).isZero();
        assertThat(jdbc.sql("select status || ': ' || reason from statuses order by id desc limit 1").query(String.class).single())
                .isEqualTo("Closed: said no");
    }

    @Test
    void theProjectTeamSeesNewProjectsAndOtherDepartmentsDoNot() throws Exception {
        startAt("signed-and-paid");
        assertThat(as("project-specialist").get("/api/projects/new").list()).hasSize(1);
        assertThat(asPerson("Mira", "Costa", "chief-projects").get("/api/projects/new").list()).hasSize(1);
        for (String other : List.of("sales-specialist", "accounting-associate", "customer-support-manager", "maya")) {
            assertThat(as(other).get("/api/projects/new").status()).as(other).isEqualTo(403);
        }
        assertThat(browser().get("/api/projects/new").status()).isEqualTo(401);
        assertThat(historyOf("Tried to see the new projects, and was refused")).isEqualTo(4);
        // The departments that work for customers read the record, with the agreement and the payment.
        for (String reader : List.of("project-specialist", "accounting-associate", "customer-support-manager", "installation-manager")) {
            assertThat(mayasRequest(as(reader)).get("agreement")).as(reader).isNotNull();
        }
    }
}
