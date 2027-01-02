package com.homeification;

import static org.assertj.core.api.Assertions.assertThat;

import com.homeification.service.shared.FollowUpService;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Step 4 when days pass: the photos never come, and a quote takes longer than two working days. */
class StepFourFollowUpTest extends StepFourTestBase {

    @Autowired
    private FollowUpService followUps;

    private List<String> toDo(Browser browser, String list) throws Exception {
        return browser.get("/api/sales/requests" + list).list().stream()
                .map(each -> row(each).get("customer") + ": " + row(each).get("toDo") + (Boolean.TRUE.equals(row(each).get("late")) ? " (late)" : ""))
                .toList();
    }

    @Test
    void thePhotosNeverComeAReminderOnDay3ACallOnDay7AndClosedOnDay30() throws Exception {
        // Maya has the link since Thursday, January 14, 12:45 pm.
        startAt("waiting-for-photos");
        Browser priya = as("sales-specialist");

        clock.setTo(january(16, 9, 0));
        followUps.run();
        assertThat(count("emails where kind = 'photos-reminder'")).isZero();

        // Day 3 is Sunday: the company sends the reminder by itself, and only once.
        clock.setTo(january(17, 9, 0));
        followUps.run();
        followUps.run();
        assertThat(count("emails where kind = 'photos-reminder'")).isEqualTo(1);
        assertThat(email("photos-reminder")).containsEntry("subject", "Your list and photos")
                .containsEntry("body", "Hi Maya. When you have a minute, please count your outlets and lights, and send us a "
                        + "few photos. If it's too much work, we can do it for you.")
                .containsEntry("link", "/portal/customer");
        assertThat(toDo(priya, "/with-the-customer")).containsExactly("Maya Okafor: Wait for the list and photos");

        // Day 7: the call is due, on Priya's list and on the sales manager's.
        clock.setTo(january(21, 9, 0));
        followUps.run();
        assertThat(toDo(priya, "")).containsExactly("Maya Okafor: Call: the list and photos haven't come (late)");
        assertThat(toDo(as("sales-manager"), "/late")).containsExactly("Maya Okafor: Call: the list and photos haven't come (late)");
        assertThat(press(priya, request, "call", "\"answered\": false, \"about\": \"The list and photos haven't come\"").status())
                .isEqualTo(200);
        assertThat(toDo(priya, "")).isEmpty();
        assertThat(toDo(priya, "/with-the-customer")).containsExactly("Maya Okafor: Wait for the list and photos");
        assertThat(count("emails where kind = 'photos-reminder'")).isEqualTo(1);

        // Day 29: still open. Day 30: closed, with the reason, and she is told.
        clock.setTo(january(31, 9, 0).plusDays(12));
        followUps.run();
        assertThat(statusOf(request)).isEqualTo("Waiting for photos");
        clock.setTo(january(31, 9, 0).plusDays(13));
        followUps.run();
        followUps.run();
        assertThat(jdbc.sql("select status || ': ' || reason from statuses order by id desc limit 1").query(String.class).single())
                .isEqualTo("Closed: no answer");
        assertThat(count("statuses where status = 'Closed'")).isEqualTo(1);
        assertThat(count("emails where kind = 'closed'")).isEqualTo(1);
        assertThat(count("emails where kind = 'photos-reminder'")).isEqualTo(1);
        assertThat((String) myRequest(as("maya"), request).get("forYou")).startsWith("We didn't hear from you");
        // Her list can't be sent to a closed request.
        assertThat(as("maya").post("/api/my/requests/" + request + "/send-list", roomsWith(request, 1, 1)).status()).isEqualTo(400);
    }

    @Test
    void aCustomerWhoNeverPicksADayForTheVisitGetsTheSameFollowUps() throws Exception {
        startAt("waiting-for-photos");
        assertThat(as("maya").post("/api/my/requests/" + request + "/want-visit", "{}").status()).isEqualTo(200);
        clock.setTo(january(17, 13, 0));
        followUps.run();
        followUps.run();
        assertThat(email("photos-reminder")).containsEntry("subject", "Pick a day for our visit");
        assertThat(count("emails where kind = 'photos-reminder'")).isEqualTo(1);
        clock.setTo(january(21, 13, 0));
        assertThat(toDo(as("sales-specialist"), "")).containsExactly("Maya Okafor: Call: no day is picked for the visit (late)");
        clock.setTo(january(31, 13, 0).plusDays(13));
        followUps.run();
        assertThat(statusOf(request)).isEqualTo("Closed");
    }

    @Test
    void aBookedVisitIsNotClosedForSilence() throws Exception {
        startAt("waiting-for-photos");
        Browser maya = as("maya");
        maya.post("/api/my/requests/" + request + "/want-visit", "{}");
        assertThat(maya.post("/api/my/requests/" + request + "/visit", "{\"day\": \"2027-01-19\", \"part\": \"Morning\", \"paymentWorks\": true}")
                .status()).isEqualTo(200);
        clock.setTo(january(31, 13, 0).plusDays(40));
        followUps.run();
        assertThat(statusOf(request)).isEqualTo("Visit booked");
        assertThat(count("emails where kind in ('photos-reminder', 'closed')")).isZero();
    }

    @Test
    void aQuoteThatTakesLongerThanTwoWorkingDaysTellsTheSalesManagerAndTheCustomer() throws Exception {
        // Her list and photos arrived on Thursday, January 14, at 9:30 pm.
        startAt("photos-received");
        Browser priya = as("sales-specialist");
        Browser grace = as("sales-manager");
        followUps.run();
        assertThat(count("emails where kind = 'quote-late'")).isZero();
        assertThat(toDo(priya, "")).containsExactly("Maya Okafor: Go through the list and photos");
        assertThat(grace.get("/api/sales/quotes/late").list()).isEmpty();

        // Saturday and Sunday are not working days: on Sunday it is one working day, and not late.
        clock.setTo(january(17, 9, 0));
        followUps.run();
        assertThat(count("emails where kind = 'quote-late'")).isZero();

        // Monday is the second working day.
        clock.setTo(january(18, 9, 0));
        followUps.run();
        followUps.run();
        assertThat(count("emails where kind = 'quote-late'")).isEqualTo(1);
        assertThat(email("quote-late")).containsEntry("subject", "Your price is taking longer").containsEntry("body",
                "Hi Maya. We're still working on your price, and we're sorry it's taking longer than usual. "
                        + "You don't need to do anything.");
        assertThat(toDo(priya, "")).containsExactly(
                "Maya Okafor: Go through the list and photos. It is late: the sales manager is told (late)");
        List<Object> late = grace.get("/api/sales/quotes/late").list();
        assertThat(late).hasSize(1);
        Map<String, Object> row = row(late.get(0));
        assertThat(row).containsEntry("customer", "Maya Okafor").containsEntry("status", "Photos received").containsEntry("late", true);
        // A sales specialist doesn't open the manager's list.
        assertThat(priya.get("/api/sales/quotes/late").status()).isEqualTo(403);
        assertThat(as("maya").get("/api/sales/quotes/late").status()).isEqualTo(403);

        // Once the quote is sent, nothing is late any more.
        listComplete(priya, request);
        assertThat(press(priya, request, "quote", quoteOf(Map.of("hub", 1))).status()).isEqualTo(200);
        assertThat(grace.get("/api/sales/quotes/late").list()).isEmpty();
        clock.setTo(january(25, 9, 0));
        followUps.run();
        assertThat(count("emails where kind = 'quote-late'")).isEqualTo(1);
        assertThat(statusOf(request)).isEqualTo("Quote sent");
    }

    @Test
    void aQuoteThatWaitsForTheCheckIsStillLateWhenTheTwoWorkingDaysPass() throws Exception {
        startAt("photos-received");
        Browser priya = as("sales-specialist");
        listComplete(priya, request);
        assertThat(press(priya, request, "quote", quoteOf(Map.of("hub", 30))).status()).isEqualTo(200);
        clock.setTo(january(18, 9, 0));
        followUps.run();
        assertThat(count("emails where kind = 'quote-late'")).isEqualTo(1);
        assertThat(toDo(as("sales-manager"), "/late")).containsExactly(
                "Maya Okafor: The sales manager checks the quote: $6,000. It is late: the sales manager is told (late)");
    }
}
