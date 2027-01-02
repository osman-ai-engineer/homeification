package com.homeification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.homeification.service.technology.CompanyClock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;

/** Step 3 of the journey: a sales specialist takes Maya's row, calls her, and writes down what she wants. */
class CallingTest extends TestBase {

    private static final String CHANGED = "This request changed while you were looking at it. Look at it again, then decide.";

    @Autowired
    private CompanyClock clock;

    private long request;
    /** The history is never emptied, so each test counts what was added after this row. */
    private long mark;

    /** Maya asked on Tuesday evening, and it is Wednesday morning, 10:15. */
    @BeforeEach
    void mayaHasAsked() throws Exception {
        startOver();
        clock.setTo(january(12, 19, 42));
        askAsMaya(browser());
        clock.setTo(january(13, 10, 15));
        request = mayasRequestId();
        mark = jdbc.sql("select coalesce(max(id), 0) from history").query(Long.class).single();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> row(Object row) {
        return (Map<String, Object>) row;
    }

    @SuppressWarnings("unchecked")
    private static List<Object> list(Object list) {
        return (List<Object>) list;
    }

    private String status() {
        return jdbc.sql("select status from statuses where request_id = :id order by id desc limit 1")
                .param("id", request).query(String.class).single();
    }

    private Map<String, Object> newestStatus() {
        return jdbc.sql("""
                select s.status, s.waiting_for, s.reason, p.first_name as who,
                       to_char(s.since at time zone 'America/New_York', 'Dy, HH12:MI am') as since
                from statuses s left join people p on p.id = s.who_has_it
                where s.request_id = :id order by s.id desc limit 1
                """).param("id", request).query().singleRow();
    }

    private List<String> toDo(Browser browser, String list) throws Exception {
        return browser.get("/api/sales/requests" + list).list().stream()
                .map(r -> row(r).get("customer") + ": " + row(r).get("toDo")).toList();
    }

    /** Priya calls, Maya answers, and they go through the twelve questions. */
    private Browser priyaConfirms(Map<String, Object> answers) throws Exception {
        Browser priya = as("sales-specialist");
        assertThat(press(priya, request, "take").status()).isEqualTo(200);
        assertThat(confirm(priya, request, answers).status()).isEqualTo(200);
        return priya;
    }

    // ------------------------------------------------------------------ taking a request

    @Test
    void aSalesSpecialistTakesMayasRowSoTheOthersKnowNotToCall() throws Exception {
        Browser priya = as("sales-specialist");
        assertThat(mayasRequest(priya).get("actions")).isEqualTo(List.of("take"));

        Answer answer = press(priya, request, "take");
        assertThat(answer.status()).isEqualTo(200);
        Map<String, Object> taken = row(list(answer.json().get("requests")).get(0));
        assertThat(taken).containsEntry("whoHasIt", "Priya Raman, Sales specialist").containsEntry("status", "New")
                .containsEntry("toDo", "First call");
        assertThat(taken.get("actions")).isEqualTo(List.of("no-answer", "agree-time", "requirements", "close"));

        // Taking it adds no status: the row "New" still says that nobody had it when she asked.
        assertThat(count("statuses")).isEqualTo(1);
        assertThat(newestStatus().get("who")).isNull();
        // Everyone who works the list sees who has it.
        Map<String, Object> onTheList = row(as("sales-manager").get("/api/sales/requests").list().get(0));
        assertThat(onTheList).containsEntry("customer", "Maya Okafor").containsEntry("whoHasIt", "Priya Raman, Sales specialist")
                .containsEntry("toDo", "First call").containsEntry("late", false);
        assertThat(count("history where id > " + mark + " and who = 'Priya Raman' and role_title = 'Sales specialist' and what = 'Took a request' "
                + "and record = 'Request " + request + "'")).isEqualTo(1);

        // Pressing it again changes nothing.
        assertThat(press(priya, request, "take").status()).isEqualTo(200);
        assertThat(count("history where id > " + mark + " and what = 'Took a request'")).isEqualTo(1);
    }

    @Test
    void onlyOneOfTwoPeopleGetsACustomer() throws Exception {
        Browser priya = as("sales-specialist");
        Browser grace = as("sales-manager");
        press(priya, request, "take");

        Answer second = press(grace, request, "take");
        assertThat(second.status()).isEqualTo(400);
        assertThat(second.json()).containsEntry("message", "Priya Raman already has this customer.");
        assertThat(mayasRequest(grace).get("actions")).isEqualTo(List.of("take-over"));

        // And nothing Sales does to the request works before taking over.
        Answer call = press(grace, request, "no-answer");
        assertThat(call.status()).isEqualTo(400);
        assertThat(call.json()).containsEntry("message", "Priya Raman has this customer. Take over first.");
        assertThat(count("calls")).isZero();
    }

    @Test
    void whenTwoPeoplePressAtTheSameMomentOneGetsTheCustomer() throws Exception {
        Browser priya = as("sales-specialist");
        Browser grace = as("sales-manager");
        Browser marcus = asPerson("Marcus", "Bell", "sales-specialist");
        String body = "{\"seen\": " + seen(request) + "}";
        ExecutorService threads = Executors.newFixedThreadPool(3);
        try {
            CountDownLatch go = new CountDownLatch(1);
            List<Future<Answer>> answers = new ArrayList<>();
            for (Browser each : List.of(priya, grace, marcus)) {
                Callable<Answer> take = () -> {
                    go.await();
                    return each.post("/api/sales/requests/" + request + "/take", body);
                };
                answers.add(threads.submit(take));
            }
            go.countDown();
            int got = 0;
            for (Future<Answer> answer : answers) {
                got += answer.get().status() == 200 ? 1 : 0;
            }
            assertThat(got).isEqualTo(1);
        } finally {
            threads.shutdownNow();
        }
        assertThat(count("history where id > " + mark + " and what = 'Took a request'")).isEqualTo(1);
    }

    // ------------------------------------------------------------------ the calls

    @Test
    void calledNoAnswerSavesTheCallAndEmailsWhenIsAGoodTime() throws Exception {
        Browser priya = as("sales-specialist");
        press(priya, request, "take");
        Answer answer = press(priya, request, "no-answer");
        assertThat(answer.status()).isEqualTo(200);

        assertThat(newestStatus()).containsEntry("status", "Called, no answer").containsEntry("waiting_for", "The customer")
                .containsEntry("who", "Priya").containsEntry("since", "Wed, 10:15 am");
        Map<String, Object> call = jdbc.sql("""
                select k.answered, k.about, p.first_name from calls k join people p on p.id = k.called_by
                """).query().singleRow();
        assertThat(call).containsEntry("answered", false).containsEntry("about", "First call").containsEntry("first_name", "Priya");
        Map<String, Object> email = jdbc.sql("select * from emails").query().singleRow();
        assertThat(email).containsEntry("address", "maya.okafor@example.com").containsEntry("kind", "missed-call")
                .containsEntry("subject", "We tried to call you. When is a good time?")
                .containsEntry("body", "Hi Maya. We called you today about your home. Tell us a day and a time that suit you, "
                        + "and we'll call you then.")
                // Maya has an account already, so the email takes her to her own page.
                .containsEntry("link", "/portal/customer");

        // The record says who we wait for by name, and the row moved to the list of customers we wait for.
        Map<String, Object> onRecord = mayasRequest(priya);
        assertThat(onRecord).containsEntry("status", "Called, no answer").containsEntry("waitingFor", "Maya")
                .containsEntry("toDo", "Wait for an answer to our email");
        assertThat(priya.get("/api/sales/requests").list()).isEmpty();
        assertThat(toDo(priya, "/with-the-customer")).containsExactly("Maya Okafor: Wait for an answer to our email");
        assertThat(row(priya.get("/api/sales/requests/with-the-customer").list().get(0))).containsEntry("waitingFor", "Maya");
        assertThat(count("history where id > " + mark + " and who = 'Priya Raman' and what = 'Called a customer, who did not answer'")).isEqualTo(1);
    }

    @Test
    void aDoubleClickOnNoAnswerSavesOneCallAndOneEmail() throws Exception {
        Browser priya = as("sales-specialist");
        press(priya, request, "take");
        String whatThePageShowed = "{\"seen\": " + seen(request) + "}";
        assertThat(priya.post("/api/sales/requests/" + request + "/no-answer", whatThePageShowed).status()).isEqualTo(200);
        Answer second = priya.post("/api/sales/requests/" + request + "/no-answer", whatThePageShowed);
        assertThat(second.status()).isEqualTo(400);
        assertThat(second.json()).containsEntry("message", CHANGED);
        assertThat(count("calls")).isEqualTo(1);
        assertThat(count("emails")).isEqualTo(1);
        assertThat(count("statuses")).isEqualTo(2);

        // A button pressed without saying what the page showed is refused too.
        assertThat(priya.post("/api/sales/requests/" + request + "/no-answer", "{}").status()).isEqualTo(400);
        assertThat(priya.post("/api/sales/requests/" + request + "/no-answer", "").status()).isEqualTo(400);
        assertThat(count("calls")).isEqualTo(1);
    }

    @Test
    void mayaReadsTheEmailOnHerPageAndAnswersWithAGoodTime() throws Exception {
        Browser priya = as("sales-specialist");
        press(priya, request, "no-answer");
        Browser maya = as("maya");

        Map<String, Object> hers = row(maya.get("/api/my/requests").list().get(0));
        assertThat(hers).containsEntry("status", "Called, no answer").containsEntry("asksForATime", true)
                .containsEntry("yourAnswer", null)
                .containsEntry("forYou", "We tried to call you. When is a good time? Tell us below, and we'll call you then.");
        Map<String, Object> email = row(maya.get("/api/my/emails").list().get(0));
        assertThat(email).containsEntry("subject", "We tried to call you. When is a good time?");

        clock.setTo(january(13, 10, 25));
        Answer answer = maya.post("/api/my/requests/" + request + "/good-time", "{\"text\": \" Tomorrow, at lunchtime \"}");
        assertThat(answer.status()).isEqualTo(200);
        assertThat(row(answer.list().get(0))).containsEntry("yourAnswer", "Tomorrow, at lunchtime")
                .containsEntry("forYou", "Thank you. We have your answer, and a sales specialist will call you then.");

        // Her words are on her record, under her name, and her row is back on the list for today.
        Map<String, Object> record = record(priya, mayasCustomerId());
        assertThat(row(list(record.get("notes")).get(0))).containsEntry("note", "A good time for the call: Tomorrow, at lunchtime")
                .containsEntry("writtenBy", "Maya Okafor").containsEntry("fromCustomer", true);
        assertThat(toDo(priya, "")).containsExactly("Maya Okafor: Agree a time: the customer answered our email");
        // The status didn't change: she is still the one we waited for, for these 25 minutes.
        assertThat(status()).isEqualTo("Called, no answer");
        assertThat(count("statuses")).isEqualTo(2);
    }

    @Test
    void anAnswerNeedsWordsAndARequestThatWaitsForOne() throws Exception {
        Browser maya = as("maya");
        String address = "/api/my/requests/" + request + "/good-time";
        // We haven't called yet, so there is nothing to answer.
        Answer early = maya.post(address, "{\"text\": \"Tomorrow\"}");
        assertThat(early.status()).isEqualTo(400);
        assertThat(early.json()).containsEntry("message", "We aren't waiting for a time from you right now.");

        press(as("sales-specialist"), request, "no-answer");
        assertThat(maya.post(address, "{\"text\": \"  \"}").json())
                .containsEntry("message", "Please tell us a day and a time that suit you.");
        assertThat(maya.post(address, "{\"text\": \"" + "x".repeat(201) + "\"}").json())
                .containsEntry("message", "Please keep your answer under 200 letters.");
        assertThat(maya.post(address, "{\"text\": \"" + "x".repeat(1001) + "\"}").status()).isEqualTo(400);
        assertThat(maya.post("/api/my/requests/999999/good-time", "{\"text\": \"Tomorrow\"}").status()).isEqualTo(404);
        assertThat(count("notes")).isZero();

        // Staff have no customer's page, and nobody answers without signing in.
        assertThat(as("sales-specialist").post(address, "{\"text\": \"Tomorrow\"}").status()).isEqualTo(403);
        Browser nobody = browser();
        nobody.get("/api/session");
        assertThat(nobody.post(address, "{\"text\": \"Tomorrow\"}").status()).isEqualTo(401);
    }

    @Test
    void callAgreedSavesTheTimeInTheCustomersWordsAndAsATime() throws Exception {
        Browser priya = as("sales-specialist");
        press(priya, request, "no-answer");
        clock.setTo(january(13, 10, 40));
        Answer answer = press(priya, request, "call-time", "\"words\": \"Thursday, lunchtime\", \"at\": \"2027-01-14T12:30\"");
        assertThat(answer.status()).isEqualTo(200);

        // Who we wait for is the time she picked: this wait is her choice, not ours.
        assertThat(newestStatus()).containsEntry("status", "Call agreed").containsEntry("waiting_for", "Thursday, lunchtime")
                .containsEntry("who", "Priya").containsEntry("since", "Wed, 10:40 am");
        assertThat(jdbc.sql("""
                select call_words || ' / ' || to_char(call_at at time zone 'America/New_York', 'YYYY-MM-DD HH24:MI') from requests
                """).query(String.class).single()).isEqualTo("Thursday, lunchtime / 2027-01-14 12:30");
        Map<String, Object> onRecord = mayasRequest(priya);
        assertThat(onRecord).containsEntry("callWords", "Thursday, lunchtime")
                .containsEntry("toDo", "Wait for the call: Thu, Jan 14, 12:30 pm");
        assertThat(onRecord.get("callAt").toString()).startsWith("2027-01-14T17:30");

        // Today it waits for her. On Thursday it is on the list of what is due.
        assertThat(priya.get("/api/sales/requests").list()).isEmpty();
        assertThat(toDo(priya, "/with-the-customer")).containsExactly("Maya Okafor: Wait for the call: Thu, Jan 14, 12:30 pm");
        assertThat(row(as("maya").get("/api/my/requests").list().get(0))).containsEntry("status", "Call agreed")
                .containsEntry("forYou", "We'll call you on Thu, Jan 14, 12:30 pm.").containsEntry("callWords", "Thursday, lunchtime");
        clock.setTo(january(14, 9, 0));
        assertThat(toDo(priya, "")).containsExactly("Maya Okafor: Call: Thu, Jan 14, 12:30 pm");
        assertThat(row(priya.get("/api/sales/requests").list().get(0))).containsEntry("late", false);
        // An hour after the agreed time, she is waiting for us, and the sales manager sees it.
        clock.setTo(january(14, 13, 31));
        assertThat(toDo(as("sales-manager"), "/late")).containsExactly("Maya Okafor: Call: Thu, Jan 14, 12:30 pm");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "'' | 2027-01-14T12:30 | Write the time in the customer's words, such as \"Thursday, lunchtime\".",
            "Thursday, lunchtime | '' | Choose a day and a time for the call.",
            "Thursday, lunchtime | next week | Choose a day and a time for the call.",
            "Thursday, lunchtime | 2027-01-13T09:00 | Choose a time that is still to come.",
            "Thursday, lunchtime | 2027-06-01T09:00 | Choose a time within the next 60 days.",
    })
    void aTimeForACallNeedsTheirWordsAndATimeStillToCome(String words, String at, String message) throws Exception {
        Browser priya = as("sales-specialist");
        Answer answer = press(priya, request, "call-time", "\"words\": " + json(words) + ", \"at\": " + json(at));
        assertThat(answer.status()).isEqualTo(400);
        assertThat(answer.json()).containsEntry("message", message);
        assertThat(status()).isEqualTo("New");
        assertThat(count("history where id > " + mark + " and what like 'Agreed a time%'")).isZero();
    }

    @Test
    void theAgreedCallThatNobodyAnswersStartsAgainWithAnEmail() throws Exception {
        Browser priya = as("sales-specialist");
        press(priya, request, "call-time", "\"words\": \"Thursday, lunchtime\", \"at\": \"2027-01-14T12:30\"");
        clock.setTo(january(14, 12, 30));
        assertThat(press(priya, request, "no-answer").status()).isEqualTo(200);
        assertThat(status()).isEqualTo("Called, no answer");
        assertThat(jdbc.sql("select about from calls").query(String.class).single()).isEqualTo("The agreed call");
        assertThat(count("emails where kind = 'missed-call'")).isEqualTo(1);
        // The missed time is over.
        assertThat(count("requests where call_at is null and call_words is null")).isEqualTo(1);
    }

    // ------------------------------------------------------------------ a sick colleague

    @Test
    void whenPriyaIsSickMarcusSeesTheAgreedTimeOnMayasRecordAndCallsHer() throws Exception {
        Browser priya = as("sales-specialist");
        press(priya, request, "call-time", "\"words\": \"Thursday, lunchtime\", \"at\": \"2027-01-14T12:30\"");
        clock.setTo(january(14, 12, 30));

        Browser marcus = asPerson("Marcus", "Bell", "sales-specialist");
        Map<String, Object> onRecord = mayasRequest(marcus);
        assertThat(onRecord).containsEntry("callWords", "Thursday, lunchtime").containsEntry("status", "Call agreed")
                .containsEntry("whoHasIt", "Priya Raman, Sales specialist").containsEntry("toDo", "Call: Thu, Jan 14, 12:30 pm");
        assertThat(onRecord.get("actions")).isEqualTo(List.of("take-over"));

        Answer early = confirm(marcus, request, mayasAnswers());
        assertThat(early.status()).isEqualTo(400);
        assertThat(early.json()).containsEntry("message", "Priya Raman has this customer. Take over first.");

        assertThat(press(marcus, request, "take-over").status()).isEqualTo(200);
        // The status is still "Call agreed", as the journey says. Only who has it changed.
        assertThat(status()).isEqualTo("Call agreed");
        assertThat(count("statuses")).isEqualTo(2);
        assertThat(mayasRequest(marcus)).containsEntry("whoHasIt", "Marcus Bell, Sales specialist");
        assertThat(jdbc.sql("select note from notes").query(String.class).single())
                .isEqualTo("Marcus Bell took over from Priya Raman.");
        assertThat(count("history where id > " + mark + " and who = 'Marcus Bell' and what = 'Took a request over from Priya Raman'")).isEqualTo(1);

        assertThat(confirm(marcus, request, mayasAnswers()).status()).isEqualTo(200);
        assertThat(newestStatus()).containsEntry("status", "Requirements confirmed").containsEntry("who", "Marcus");
        // Now it is Marcus's, and Priya would have to take it back.
        assertThat(press(priya, request, "link").json()).containsEntry("message", "Marcus Bell has this customer. Take over first.");
        // Taking over twice changes nothing.
        assertThat(press(marcus, request, "take-over").status()).isEqualTo(200);
        assertThat(count("notes")).isEqualTo(1);
    }

    @Test
    void theSalesManagerCanTakeOverToo() throws Exception {
        press(as("sales-specialist"), request, "no-answer");
        Browser grace = as("sales-manager");
        assertThat(press(grace, request, "take-over").status()).isEqualTo(200);
        assertThat(mayasRequest(grace)).containsEntry("whoHasIt", "Grace Liu, Sales manager");
        assertThat(mayasRequest(grace).get("actions")).isEqualTo(List.of("no-answer", "agree-time", "requirements", "close"));
    }

    // ------------------------------------------------------------------ the requirements

    @Test
    @SuppressWarnings("unchecked")
    void theAnsweredCallSavesTheJourneysTwelveAnswers() throws Exception {
        clock.setTo(january(14, 12, 30));
        Browser priya = priyaConfirms(mayasAnswers());

        assertThat(newestStatus()).containsEntry("status", "Requirements confirmed")
                .containsEntry("waiting_for", "Sales and Marketing").containsEntry("who", "Priya").containsEntry("since", "Thu, 12:30 pm");
        assertThat(jdbc.sql("select owns_or_rents, address, kind from homes").query().singleRow())
                .containsEntry("owns_or_rents", "Owns").containsEntry("address", "123 Example Street, 17011")
                .containsEntry("kind", "A single-family home with four bedrooms and two bathrooms");
        assertThat(jdbc.sql("select heard_from from requests").query(String.class).single()).isEqualTo("Billboard");
        assertThat(count("rooms where not outside")).isEqualTo(12);
        assertThat(jdbc.sql("select name from rooms where outside order by position").query(String.class).list())
                .containsExactly("Front yard", "Backyard");
        // The customer counts the outlets and lights later.
        assertThat(count("rooms where outlets is null and lights is null")).isEqualTo(14);
        assertThat(jdbc.sql("select answered, about from calls").query().singleRow())
                .containsEntry("answered", true).containsEntry("about", "First call: the requirements");

        // Each thing she asks for is a row, with how she tries it at the end: the four of the journey's step 7.
        assertThat(jdbc.sql("select what || ' -> ' || how_to_try from wants order by position").query(String.class).list())
                .containsExactly(
                        "Switch things on and off from her phone -> Turn each plug and light on and off in the app",
                        "Lights off when nobody is in the room -> Leave each room, and wait ten minutes",
                        "The iron, the TV and the lamps go off by themselves -> Leave the iron on in an empty room, and press Goodnight for the rest",
                        "The fridge and the Wi-Fi router never go off -> Press Goodnight, and check them");

        Map<String, Object> saved = row(mayasRequest(priya).get("requirements"));
        assertThat(saved).containsEntry("ownsOrRents", "Owns").containsEntry("address", "123 Example Street, 17011")
                .containsEntry("ownWords", "Switch everything on and off from a phone app, with smart plugs in the outlets she has")
                .containsEntry("whatElse", "Lights that go off by themselves when nobody is in the room")
                .containsEntry("plugsOff", "The iron, the TV and the lamps")
                .containsEntry("neverOff", "The fridge and the Wi-Fi router")
                .containsEntry("kind", "A single-family home with four bedrooms and two bathrooms")
                .containsEntry("counts", "Maya will count them, inside and outside")
                .containsEntry("firstCheck", "Customer").containsEntry("heardFrom", "Billboard")
                .containsEntry("confirmedBy", "Priya Raman");
        assertThat((List<Object>) saved.get("roomsInside")).hasSize(12).contains("Bedroom 1", "Attached garage");
        assertThat(saved.get("outside")).isEqualTo(List.of("Front yard", "Backyard"));
        assertThat((List<Object>) saved.get("wants")).hasSize(4);
        assertThat(mayasRequest(priya)).containsEntry("toDo", "Email the private link");
        assertThat(mayasRequest(priya).get("actions")).isEqualTo(List.of("send-link", "call", "close"));

        // Maya reads the same words on her own page, and everyone who works for her on her record.
        Map<String, Object> hers = row(as("maya").get("/api/my/requests").list().get(0));
        assertThat(row(hers.get("requirements"))).containsEntry("ownWords", saved.get("ownWords"));
        assertThat(hers).containsEntry("forYou", "We wrote down what you want. Next, we email you the link to check your home.");
        assertThat(row(mayasRequest(as("installation-specialist")).get("requirements"))).containsEntry("heardFrom", "Billboard");
        assertThat(count("history where id > " + mark + " and who = 'Priya Raman' and what = 'Confirmed a customer''s requirements'")).isEqualTo(1);
    }

    @Test
    void theRequirementsAreSavedOnlyWhenTheCustomerSaidYesToTheReadBack() throws Exception {
        Browser priya = as("sales-specialist");
        for (Object notYes : new Object[] {false, null}) {
            Map<String, Object> answers = mayasAnswers();
            answers.put("saidYes", notYes);
            Answer answer = confirm(priya, request, answers);
            assertThat(answer.status()).isEqualTo(400);
            assertThat(answer.json()).containsEntry("message", "Read everything back first. We save it only when the customer says yes.");
        }
        assertThat(status()).isEqualTo("New");
        assertThat(count("requirements") + count("wants") + count("rooms") + count("calls")).isZero();
        assertThat(count("homes where owns_or_rents is not null")).isZero();

        // The database keeps this rule by itself, even if the code had a mistake.
        assertThatThrownBy(() -> jdbc.sql("""
                insert into requirements (request_id, own_words, counts, first_check, said_yes, confirmed_by, confirmed_at)
                select :request, 'words', 'counts', 'Customer', false, id, now() from people limit 1
                """).param("request", request).update()).isInstanceOf(DataAccessException.class);
    }

    @Test
    void requirementsCanBeConfirmedOnlyOnce() throws Exception {
        Browser priya = as("sales-specialist");
        String whatThePageShowed = seen(request);
        String fields = json(mayasAnswers());
        String body = "{\"seen\": " + whatThePageShowed + ", " + fields.substring(1);
        assertThat(priya.post("/api/sales/requests/" + request + "/requirements", body).status()).isEqualTo(200);
        // A second click sends what the page showed before, and is refused.
        Answer second = priya.post("/api/sales/requests/" + request + "/requirements", body);
        assertThat(second.status()).isEqualTo(400);
        assertThat(second.json()).containsEntry("message", CHANGED);
        // And with the page loaded again, the status says no.
        Answer third = confirm(priya, request, mayasAnswers());
        assertThat(third.status()).isEqualTo(400);
        assertThat(third.json()).containsEntry("message", "This can't be done while the status is \"Requirements confirmed\".");
        assertThat(count("requirements")).isEqualTo(1);
        assertThat(count("wants")).isEqualTo(4);
        assertThat(count("calls")).isEqualTo(1);
    }

    @Test
    void sheDoesNotWantToGiveHerAddressYetAndThatIsFine() throws Exception {
        Map<String, Object> answers = mayasAnswers();
        answers.put("address", "   ");
        Browser priya = priyaConfirms(answers);
        assertThat(status()).isEqualTo("Requirements confirmed");
        assertThat(count("homes where address is null and owns_or_rents = 'Owns'")).isEqualTo(1);
        assertThat(row(mayasRequest(priya).get("requirements"))).containsEntry("address", null);
        // No change to the journey: the link goes out as for anyone.
        assertThat(press(priya, request, "link").status()).isEqualTo(200);
        assertThat(status()).isEqualTo("Waiting for photos");
    }

    @Test
    void aRenterIsWelcomeAndIsAskedForADocumentSuchAsALease() throws Exception {
        Map<String, Object> answers = mayasAnswers();
        answers.put("ownsOrRents", "Rents");
        Browser priya = priyaConfirms(answers);
        assertThat(count("homes where owns_or_rents = 'Rents'")).isEqualTo(1);
        assertThat(status()).isEqualTo("Requirements confirmed");
        press(priya, request, "link");
        assertThat(status()).isEqualTo("Waiting for photos");
        assertThat(jdbc.sql("select body from emails where kind = 'check-guide'").query(String.class).single())
                .endsWith("You rent your home, so please also send us a document such as your lease.");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "ownsOrRents | '' | Do they own or rent their home?",
            "ownsOrRents | Borrows | Do they own or rent their home?",
            "ownWords | '' | What do they want? Write it in their own words.",
            "kind | '' | What kind of home is it?",
            "firstCheck | '' | Who does the first check: the customer with our guide, or our visit?",
            "firstCheck | Nobody | Who does the first check: the customer with our guide, or our visit?",
            "heardFrom | ' ' | How did they hear about us?",
    })
    void everyAnswerThatIsNeededIsAskedForInPlainWords(String field, String value, String message) throws Exception {
        Map<String, Object> answers = mayasAnswers();
        answers.put(field, value);
        Answer answer = confirm(as("sales-specialist"), request, answers);
        assertThat(answer.status()).isEqualTo(400);
        assertThat(answer.json()).containsEntry("message", message);
        assertThat(count("requirements")).isZero();
        assertThat(status()).isEqualTo("New");
    }

    @Test
    void theRoomsAndTheThingsTheyAskForAreChecked() throws Exception {
        Browser priya = as("sales-specialist");
        Map<String, Object> answers = mayasAnswers();
        answers.put("roomsInside", List.of(" ", ""));
        assertThat(confirm(priya, request, answers).json())
                .containsEntry("message", "Which rooms are inside? Write one on each line.");

        answers = mayasAnswers();
        answers.put("roomsInside", List.of("Bedroom", "Kitchen", "bedroom"));
        assertThat(confirm(priya, request, answers).json()).containsEntry("message",
                "\"bedroom\" is on the list twice. Give each room its own name, such as Bedroom 2.");

        answers = mayasAnswers();
        answers.put("roomsInside", List.of("x".repeat(81)));
        assertThat(confirm(priya, request, answers).json())
                .containsEntry("message", "Please keep the name of each room under 80 letters.");

        answers = mayasAnswers();
        answers.put("wants", List.of());
        assertThat(confirm(priya, request, answers).json())
                .containsEntry("message", "What do they ask for? Choose at least one thing.");

        answers = mayasAnswers();
        answers.put("wants", List.of(Map.of("what", "A light in the garden", "howToTry", " ")));
        assertThat(confirm(priya, request, answers).json()).containsEntry("message",
                "How do they try \"A light in the garden\" at the end? Each thing they ask for needs a way to try it.");

        answers = mayasAnswers();
        answers.put("ownWords", "x".repeat(2001));
        assertThat(confirm(priya, request, answers).json())
                .containsEntry("message", "Please keep their own words under 2,000 letters.");
        answers.put("ownWords", "x".repeat(5001));
        assertThat(confirm(priya, request, answers).json()).containsEntry("message", "That is too long.");

        assertThat(count("requirements") + count("rooms") + count("wants")).isZero();
        assertThat(status()).isEqualTo("New");

        // The database refuses a want without a way to try it, too.
        assertThatThrownBy(() -> jdbc.sql("insert into wants (request_id, position, what, how_to_try) values (:r, 1, 'A light', ' ')")
                .param("r", request).update()).isInstanceOf(DataAccessException.class);
    }

    @Test
    void theRoomsOfTheFirstCallCanBeWrittenWithSpacesAndEmptyLines() throws Exception {
        Map<String, Object> answers = mayasAnswers();
        answers.put("roomsInside", List.of("  Living   room ", "", "Kitchen"));
        answers.put("outside", List.of());
        answers.put("counts", "");
        priyaConfirms(answers);
        assertThat(jdbc.sql("select name from rooms order by position").query(String.class).list())
                .containsExactly("Living room", "Kitchen");
        // When nothing was typed for the counts, the first check says who counts.
        assertThat(jdbc.sql("select counts from requirements").query(String.class).single())
                .isEqualTo("The customer will count them, inside and outside");
    }

    // ------------------------------------------------------------------ the private link

    @Test
    void theEmailWithThePrivateLinkMakesTheRequestWaitForPhotos() throws Exception {
        clock.setTo(january(14, 12, 30));
        Browser priya = priyaConfirms(mayasAnswers());
        clock.setTo(january(14, 12, 45));
        assertThat(press(priya, request, "link").status()).isEqualTo(200);

        assertThat(newestStatus()).containsEntry("status", "Waiting for photos").containsEntry("waiting_for", "The customer")
                .containsEntry("who", "Priya").containsEntry("since", "Thu, 12:45 pm");
        Map<String, Object> email = jdbc.sql("select * from emails").query().singleRow();
        assertThat(email).containsEntry("kind", "check-guide").containsEntry("subject", "Check your home yourself")
                .containsEntry("address", "maya.okafor@example.com").containsEntry("link", "/portal/customer")
                .containsEntry("body", "Hi Maya. Here is your private link. The guide is on the page. Go from room to room, "
                        + "count your outlets and lights, and take a few photos. If an outlet is burnt, broken or hot, "
                        + "stop using it and call us.");
        // Maya has a demo account, so no link to choose a password is made for her.
        assertThat(count("account_links")).isZero();

        Map<String, Object> onRecord = mayasRequest(priya);
        assertThat(onRecord).containsEntry("waitingFor", "Maya").containsEntry("toDo", "Wait for the list and photos");
        assertThat(onRecord.get("actions")).isEqualTo(List.of("ask-again", "unsafe-outlet", "call", "close"));
        assertThat(toDo(priya, "/with-the-customer")).containsExactly("Maya Okafor: Wait for the list and photos");
        assertThat(row(as("maya").get("/api/my/requests").list().get(0)).get("forYou").toString())
                .startsWith("It's your turn: check your home yourself.");
        assertThat(count("history where id > " + mark + " and who = 'Priya Raman' and what = 'Emailed the private link'")).isEqualTo(1);

        // It is sent once.
        Answer again = press(priya, request, "link");
        assertThat(again.status()).isEqualTo(400);
        assertThat(again.json()).containsEntry("message", "This can't be done while the status is \"Waiting for photos\".");
        assertThat(count("emails")).isEqualTo(1);
    }

    @Test
    void aCustomerWhoChoseTheVisitGetsTheStatusVisitRequested() throws Exception {
        Map<String, Object> answers = mayasAnswers();
        answers.put("firstCheck", "Visit");
        answers.put("counts", "");
        Browser priya = priyaConfirms(answers);
        assertThat(mayasRequest(priya)).containsEntry("toDo", "Email the link to pick a day for the visit");
        assertThat(jdbc.sql("select counts from requirements").query(String.class).single()).isEqualTo("We count them at the visit");

        press(priya, request, "link");
        assertThat(newestStatus()).containsEntry("status", "Visit requested").containsEntry("waiting_for", "The customer");
        assertThat(jdbc.sql("select subject || ' / ' || body from emails").query(String.class).single())
                .isEqualTo("Pick a day for your home visit / Hi Maya. Here is your private link. Then pick a day for our visit. "
                        + "It costs $199, and we take it off the price if you go ahead.");
        assertThat(mayasRequest(priya)).containsEntry("toDo", "Wait for the customer to pick a day");
        assertThat(row(as("maya").get("/api/my/requests").list().get(0)).get("forYou").toString())
                .isEqualTo("You chose our visit. It costs $199, and we take it off the price if you go ahead. Next, you pick a day.");
    }

    @Test
    void theLinkIsSentOnlyAfterTheRequirementsAreConfirmed() throws Exception {
        Answer answer = press(as("sales-specialist"), request, "link");
        assertThat(answer.status()).isEqualTo(400);
        assertThat(answer.json()).containsEntry("message", "This can't be done while the status is \"New\".");
        assertThat(count("emails")).isZero();
    }

    // ------------------------------------------------------------------ closing

    @Test
    void whenSheChangesHerMindWeCloseTheRequestAndSaveHerReason() throws Exception {
        Browser priya = priyaConfirms(mayasAnswers());
        Answer answer = press(priya, request, "close",
                "\"reason\": \"changed their mind\", \"said\": \"We are moving next year.\"");
        assertThat(answer.status()).isEqualTo(200);

        assertThat(newestStatus()).containsEntry("status", "Closed").containsEntry("reason", "changed their mind")
                .containsEntry("waiting_for", null).containsEntry("who", "Priya");
        assertThat(jdbc.sql("select note from notes").query(String.class).single())
                .isEqualTo("Closed: changed their mind. They said: \"We are moving next year.\"");
        Map<String, Object> onRecord = mayasRequest(priya);
        assertThat(onRecord).containsEntry("status", "Closed").containsEntry("toDo", null);
        assertThat(onRecord.get("actions")).isEqualTo(List.of());
        Map<String, Object> last = row(list(onRecord.get("statuses")).get(2));
        assertThat(last).containsEntry("status", "Closed").containsEntry("reason", "changed their mind")
                .containsEntry("lastedSeconds", null);
        assertThat(record(priya, mayasCustomerId()).get("timeline").toString()).contains("Status: Closed: changed their mind");

        // It is on no list, her page says so, and nothing more can be done with it.
        assertThat(priya.get("/api/sales/requests").list()).isEmpty();
        assertThat(priya.get("/api/sales/requests/with-the-customer").list()).isEmpty();
        assertThat(row(as("maya").get("/api/my/requests").list().get(0))).containsEntry("status", "Closed")
                .containsEntry("reason", "changed their mind")
                .containsEntry("forYou", "This request is closed. If you'd like our help again, ask us any time.");
        Answer more = press(priya, request, "link");
        assertThat(more.status()).isEqualTo(400);
        assertThat(more.json()).containsEntry("message", "This request is closed. Nothing more can be done with it.");
        assertThat(count("history where id > " + mark + " and who = 'Priya Raman' and what = 'Closed a request: changed their mind'")).isEqualTo(1);

        // She can ask again, and that is a new request.
        askAsMaya(browser());
        assertThat(count("requests")).isEqualTo(2);
    }

    @Test
    void closedAlwaysComesWithAReason() throws Exception {
        Browser priya = as("sales-specialist");
        assertThat(press(priya, request, "close", "\"reason\": \"  \"").json())
                .containsEntry("message", "Closed always comes with a reason.");
        assertThat(press(priya, request, "close", "\"reason\": \"changed their mind\", \"said\": \"\"").json())
                .containsEntry("message", "What did they say? We save their reason, so later we can count why people leave.");
        assertThat(press(priya, request, "close", "\"reason\": \"" + "x".repeat(81) + "\"").json())
                .containsEntry("message", "Please keep the reason under 80 letters. Their own words go in the box below it.");
        assertThat(status()).isEqualTo("New");

        // The database enforces it: "Closed" without a reason is refused, and so is a reason on another status.
        assertThatThrownBy(() -> jdbc.sql("insert into statuses (request_id, status, since) values (:r, 'Closed', now())")
                .param("r", request).update()).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.sql("insert into statuses (request_id, status, since, reason) values (:r, 'Closed', now(), ' ')")
                .param("r", request).update()).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.sql("insert into statuses (request_id, status, since, reason) values (:r, 'New', now(), 'why')")
                .param("r", request).update()).isInstanceOf(DataAccessException.class);

        // Another reason needs no words of theirs.
        assertThat(press(priya, request, "close", "\"reason\": \"asked twice by mistake\"").status()).isEqualTo(200);
        assertThat(newestStatus()).containsEntry("status", "Closed").containsEntry("reason", "asked twice by mistake");
        assertThat(count("notes")).isZero();
    }

    // ------------------------------------------------------------------ who may do it

    @Test
    void theRolesThatCallCustomersAreTheSalesSpecialistAndTheSalesManager() {
        assertThat(titlesWith("sales.calls.make")).containsExactly("Sales manager", "Sales specialist");
        assertThat(titlesWith("sales.requests.oversee"))
                .containsExactly("Chief sales and marketing officer", "Sales analyst", "Sales manager");
        // The whole Sales team sees the list, as in part 1.
        assertThat(titlesWith("sales.requests.work")).containsExactly("Chief sales and marketing officer", "Sales analyst",
                "Sales associate", "Sales manager", "Sales specialist");
    }

    private List<String> titlesWith(String permission) {
        return jdbc.sql("""
                select r.title from role_access x join roles r on r.id = x.role_id
                where x.permission = :permission order by r.title
                """).param("permission", permission).query(String.class).list();
    }

    @ParameterizedTest
    @ValueSource(strings = {"take", "take-over", "no-answer", "call-time", "requirements", "link", "close"})
    void otherDepartmentsReadTheRecordButCannotChangeSalesPart(String action) throws Exception {
        String address = "/api/sales/requests/" + request + "/" + action;
        String body = "{\"seen\": " + seen(request) + ", \"reason\": \"changed their mind\", \"said\": \"No\"}";
        long before = count("history where id > " + mark + " and what like 'Tried to%'");

        for (String role : List.of("installation-specialist", "customer-support-specialist", "accounting-associate",
                "project-specialist", "ceo")) {
            Browser other = as(role);
            Answer answer = other.post(address, body);
            assertThat(answer.status()).as(role).isEqualTo(403);
            assertThat(answer.json()).containsEntry("message", "Your role can't do this.");
        }
        // A sales analyst sees the list, and doesn't call customers.
        Browser analyst = asPerson("Noor", "Aziz", "sales-analyst");
        assertThat(analyst.get("/api/sales/requests").status()).isEqualTo(200);
        assertThat(analyst.post(address, body).status()).isEqualTo(403);
        assertThat(mayasRequest(analyst).get("actions")).isEqualTo(List.of());

        assertThat(as("maya").post(address, body).status()).isEqualTo(403);
        Browser nobody = browser();
        nobody.get("/api/session");
        assertThat(nobody.post(address, body).status()).isEqualTo(401);
        // Without the anti-forgery token, even the sales specialist is refused.
        Browser forged = as("sales-specialist").withoutToken();
        assertThat(forged.post(address, body).status()).isEqualTo(403);

        // Every refusal of a signed-in role is in the history, with the role and the request.
        assertThat(count("history where id > " + mark + " and what like 'Tried to%'")).isEqualTo(before + 7);
        assertThat(count("history where id > " + mark + " and who = 'Dana Brooks' and role_title = 'Installation specialist' "
                + "and what like 'Tried to %, and was refused' and record = 'Request " + request + "'")).isPositive();
        // Nothing changed, and they read the record without anything to do on it.
        assertThat(status()).isEqualTo("New");
        assertThat(count("requests where owner_id is not null") + count("calls")).isZero();
        Map<String, Object> asDana = mayasRequest(as("installation-specialist"));
        assertThat(asDana.get("actions")).isEqualTo(List.of());
        assertThat(asDana).containsEntry("status", "New");
    }

    @Test
    void aRequestThatDoesNotExistIsNotFound() throws Exception {
        Browser priya = as("sales-specialist");
        Answer answer = priya.post("/api/sales/requests/999999/take", "{\"seen\": {\"statusId\": 1, \"calls\": 0}}");
        assertThat(answer.status()).isEqualTo(404);
        assertThat(answer.json()).containsEntry("message", "There is no request with this number.");
        assertThat(priya.post("/api/sales/requests/abc/take", "{}").status()).isEqualTo(400);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/sales/requests/with-the-customer", "/api/sales/requests/late"})
    void theListsOfSalesAreOnlyForSales(String path) throws Exception {
        assertThat(browser().get(path).status()).isEqualTo(401);
        assertThat(as("installation-specialist").get(path).status()).isEqualTo(403);
        assertThat(as("maya").get(path).status()).isEqualTo(403);
        assertThat(as("sales-manager").get(path).status()).isEqualTo(200);
        assertThat(count("history where id > " + mark + " and who = 'Dana Brooks' and what like 'Tried to see the requests that%'")).isPositive();
    }

    @Test
    void aSalesSpecialistDoesNotSeeTheManagersList() throws Exception {
        assertThat(as("sales-specialist").get("/api/sales/requests/late").status()).isEqualTo(403);
        assertThat(count("history where id > " + mark + " and who = 'Priya Raman' "
                + "and what = 'Tried to see the requests that have waited too long, and was refused'")).isPositive();
    }

    // ------------------------------------------------------------------ the record's timeline

    @Test
    void theTimelineShowsTheCallsTheEmailsAndEveryStatusWithHowLongItLasted() throws Exception {
        Browser priya = as("sales-specialist");
        press(priya, request, "no-answer");
        clock.setTo(january(13, 10, 40));
        press(priya, request, "call-time", "\"words\": \"Thursday, lunchtime\", \"at\": \"2027-01-14T12:30\"");
        clock.setTo(january(13, 11, 0));

        List<Object> timeline = list(record(priya, mayasCustomerId()).get("timeline"));
        assertThat(timeline.stream().map(e -> row(e).get("what") + " [" + row(e).get("who") + "]")).containsExactly(
                "Asked for help: I want to automate my home [Maya Okafor]",
                "Status: New. Waiting for Sales and Marketing [Nobody yet]",
                "Called: no answer. First call [Priya Raman]",
                "Status: Called, no answer. Waiting for Maya [Priya Raman, Sales specialist]",
                "We emailed: We tried to call you. When is a good time? [Homeification]",
                "Status: Call agreed. Waiting for Thursday, lunchtime [Priya Raman, Sales specialist]");
        // Only a status says how long it lasted: New from Tuesday 7:42 pm to Wednesday 10:15 am, give or take a second.
        assertThat(row(timeline.get(0)).get("lastedSeconds")).isNull();
        assertThat(((Number) row(timeline.get(1)).get("lastedSeconds")).longValue()).isBetween(52370L, 52390L);
        assertThat(((Number) row(timeline.get(3)).get("lastedSeconds")).longValue()).isBetween(1490L, 1510L);
        assertThat(((Number) row(timeline.get(5)).get("lastedSeconds")).longValue()).isBetween(1190L, 1260L);
        assertThat(list(mayasRequest(priya).get("calls"))).hasSize(1);
    }
}
