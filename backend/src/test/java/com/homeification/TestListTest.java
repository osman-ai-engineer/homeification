package com.homeification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Step 7: the test list, a No and its fix, and signing only when every answer is Yes. */
class TestListTest extends StepSevenTestBase {

    private static final String THEIR_JOB = "Tried to work on the job of another installation specialist, and was refused";

    // ------------------------------------------------------------------ the list

    @Test
    void theListIsWhatSheAskedForAndSheAnswersIt() throws Exception {
        at("testing");

        Map<String, Object> hers = testing(maya, request);
        assertThat(list(hers.get("lines")).stream().map(l -> row(l).get("what") + " | " + row(l).get("howToTry")))
                .containsExactly(
                        "Switch things on and off from her phone | Turn each plug and light on and off in the app",
                        "Lights off when nobody is in the room | Leave each room, and wait ten minutes",
                        "The iron, the TV and the lamps go off by themselves | Leave the iron on in an empty room, and press Goodnight for the rest",
                        "The fridge and the Wi-Fi router never go off | Press Goodnight, and check them");
        assertThat(hers).containsEntry("canAnswer", true).containsEntry("canSign", false).containsEntry("nextRound", 1)
                .containsEntry("lastPaymentCents", 150000);
        assertThat(hers.get("signed")).isNull();
        assertThat(list(hers.get("rounds"))).isEmpty();
        assertThat(myRequest(maya, request).get("forYou")).asString().contains("try the things on your list this evening");
    }

    @Test
    void everyLineNeedsAnAnswerAndANoNeedsHerOwnWords() throws Exception {
        at("testing");
        List<Long> lines = lines(request);
        String path = "/api/my/requests/" + request + "/test-list";

        // A line is missing.
        Answer missing = maya.post(path, "{\"round\": 1, \"answers\": [{\"wantId\": " + lines.get(0) + ", \"works\": true}]}");
        assertThat(missing.status()).isEqualTo(400);
        assertThat(missing.json().get("message")).asString().startsWith("Answer Yes or No for every line.");
        assertThat(maya.post(path, "{\"round\": 1, \"answers\": []}").status()).isEqualTo(400);
        assertThat(maya.post(path, "{\"round\": 1}").status()).isEqualTo(400);
        // A No without her words.
        String noWords = answers(request, 2).replace(json(HER_WORDS), "\"   \"");
        Answer silent = maya.post(path, "{\"round\": 1, \"answers\": " + noWords + "}");
        assertThat(silent.status()).isEqualTo(400);
        assertThat(silent.json()).containsEntry("message",
                "Tell us in your own words what doesn't work: \"Lights off when nobody is in the room\".");
        // Words that are far too long.
        assertThat(maya.post(path, "{\"round\": 1, \"answers\": " + answers(request, 2).replace(json(HER_WORDS),
                json("x".repeat(501))) + "}").status()).isEqualTo(400);
        // An answer to a line that isn't on her list, and the same line twice.
        String extra = answers(request).replace("]", ", {\"wantId\": 999999, \"works\": true}]");
        assertThat(maya.post(path, "{\"round\": 1, \"answers\": " + extra + "}").status()).isEqualTo(400);
        String twice = answers(request).replace("]", ", {\"wantId\": " + lines.get(0) + ", \"works\": false, \"comment\": \"No\"}]");
        assertThat(maya.post(path, "{\"round\": 1, \"answers\": " + twice + "}").status()).isEqualTo(400);
        // Not a round the page could have shown.
        assertThat(maya.post(path, "{\"round\": 2, \"answers\": " + answers(request) + "}").status()).isEqualTo(400);
        assertThat(maya.post(path, "{\"answers\": " + answers(request) + "}").status()).isEqualTo(400);

        assertThat(count("test_answers")).isZero();
        assertThat(count("fixes")).isZero();
        assertThat(statusOf(request)).isEqualTo("Testing");
    }

    @Test
    void aDoubleClickSendsARoundOnce() throws Exception {
        at("testing");
        String body = "{\"round\": 1, \"answers\": " + answers(request) + "}";

        assertThat(maya.post("/api/my/requests/" + request + "/test-list", body).status()).isEqualTo(200);
        Answer again = maya.post("/api/my/requests/" + request + "/test-list", body);

        assertThat(again.status()).isEqualTo(400);
        assertThat(again.json()).containsEntry("message", "We have these answers already. Look at your page again.");
        assertThat(count("test_answers")).isEqualTo(4);
    }

    @Test
    void aNoMakesItSomethingToFixAndNobodyAsksForMoney() throws Exception {
        at("testing");

        Answer sent = send(maya, request, 2);

        assertThat(sent.status()).isEqualTo(200);
        assertThat(nowOf(as("project-specialist"), mayasCustomerId()))
                .isEqualTo("Something to fix | Dana Brooks, Installation specialist | Operations");
        Map<String, Object> hers = testing(maya, request);
        assertThat(hers).containsEntry("canAnswer", false).containsEntry("canSign", false);
        Map<String, Object> round = row(list(hers.get("rounds")).get(0));
        assertThat(list(round.get("answers")).stream().map(a -> row(a).get("works"))).containsExactly(true, false, true, true);
        assertThat(row(list(round.get("answers")).get(1))).containsEntry("comment", HER_WORDS);
        assertThat(round.get("enteredBy")).isNull();
        // One fix, with why in her own words.
        Map<String, Object> fix = row(list(hers.get("fixes")).get(0));
        assertThat(fix).containsEntry("why", "Lights off when nobody is in the room: " + HER_WORDS);
        assertThat(fix.get("day")).isNull();
        assertThat(email("something-to-fix").get("body")).asString()
                .contains("Lights off when nobody is in the room", "It costs nothing", "you don't pay until everything works");
        assertThat(myRequest(maya, request).get("forYou")).asString().contains("You don't pay until everything works.");

        // While an answer is No she can't sign, can't pay, and can't answer again.
        assertThat(signList(maya, request, true).status()).isEqualTo(400);
        assertThat(signList(maya, request, true).json()).containsEntry("message",
                "We are still fixing something. You sign and pay only when everything works.");
        assertThat(payLast(maya, request, 150000, true).status()).isEqualTo(400);
        assertThat(send(maya, request).status()).isEqualTo(400);
        assertThat(count("payments where what_for = 'Last payment'")).isZero();
        assertThat(count("test_lists")).isZero();
        assertThat(count("emails where subject ilike '%payment%' and kind <> 'signed'")).isZero();
        // The installation specialist sees it on Jobs.
        Map<String, Object> job = row(dana.get("/api/operations/jobs").list().get(0));
        assertThat(job).containsEntry("status", "Something to fix").containsEntry("toDo", "Call Maya, and plan the fix")
                .containsEntry("yours", true);
    }

    // ------------------------------------------------------------------ the fix

    @Test
    void theInstallationSpecialistCallsPlansAndFixesForFree() throws Exception {
        at("testing");
        assertThat(send(maya, request, 2).status()).isEqualTo(200);

        // The time is agreed on the phone: no plan before a call she answered.
        assertThat(plan(dana, request, "2027-01-28", "17:30", DANA).json()).containsEntry("message",
                "First call the customer, and agree on a time. Then plan the fix.");
        assertThat(call(dana, request, false, null).status()).isEqualTo(200);
        assertThat(plan(dana, request, "2027-01-28", "17:30", DANA).status()).isEqualTo(400);
        assertThat(call(dana, request, true, "  ").json()).containsEntry("message", "Write what the customer said.");
        assertThat(call(dana, request, true, "Only the curtain moves. It's above the heater.").status()).isEqualTo(200);
        assertThat(jdbc.sql("select about from calls where request_id = :id order by id desc limit 2").param("id", request)
                .query(String.class).list()).containsExactly("The fix: Only the curtain moves. It's above the heater.",
                        "The fix: no answer.");
        assertThat(job(dana, request)).containsEntry("toDo", "Plan the fix");

        // The plan: a day that isn't over, a time, and someone of this job's team who isn't away.
        assertThat(plan(dana, request, "2027-01-25", "17:30", DANA).status()).isEqualTo(400);
        assertThat(plan(dana, request, "soon", "17:30", DANA).status()).isEqualTo(400);
        assertThat(plan(dana, request, "2027-01-28", "half past five", DANA).status()).isEqualTo(400);
        assertThat(plan(dana, request, "2027-01-28", "17:30", ALDER).json()).containsEntry("message",
                "Choose who goes: someone of this job's team.");
        jdbc.sql("insert into days_away (person_id, day, reason, entered_at) values (:p, date '2027-01-28', 'Sick', now())")
                .param("p", personId(BIRCH)).update();
        assertThat(plan(dana, request, "2027-01-28", "17:30", BIRCH).json()).containsEntry("message",
                "Birch Dunmore is away on Thursday, January 28. Choose another day, or someone else.");
        assertThat(count("fixes where day is not null")).isZero();

        Answer planned = plan(dana, request, "2027-01-28", "17:30", DANA);
        assertThat(planned.status()).isEqualTo(200);
        assertThat(planned.json()).containsEntry("toDo", "Go back on Thursday, January 28, at 5:30 pm");
        assertThat(email("fix-planned").get("subject")).isEqualTo("We come back on Thursday, January 28, at 5:30 pm");
        assertThat(email("fix-planned").get("body")).asString().isEqualTo("Hi Maya. Dana comes back on Thursday, January 28, at "
                + "5:30 pm, to fix this: Lights off when nobody is in the room: " + HER_WORDS + " It costs nothing.");
        Map<String, Object> hers = row(list(testing(maya, request).get("fixes")).get(0));
        assertThat(hers).containsEntry("day", "2027-01-28").containsEntry("time", "17:30").containsEntry("whoGoes", "Dana Brooks");

        // Not done before its day, and not without saying what was done.
        assertThat(fix(dana, request, "Moved the sensor.", "Fixed", null).json().get("message")).asString()
                .startsWith("This fix is planned for Thursday, January 28.");
        clock.setTo(january(28, 17, 30));
        assertThat(job(dana, request)).containsEntry("toDo", "Fix today, at 5:30 pm");
        assertThat(fix(dana, request, " ", "Fixed", null).status()).isEqualTo(400);
        assertThat(fix(dana, request, "Moved the sensor.", "Polished", null).status()).isEqualTo(400);
        String seen = jobSeen(request);
        Answer done = fix(dana, request, "Moved the sensor to another wall", "Fixed", null);
        assertThat(done.status()).isEqualTo(200);
        // A double click does nothing more.
        assertThat(dana.post("/api/operations/jobs/" + request + "/do-fix", "{\"seen\": " + seen + ", \"fixId\": "
                + fixId(request) + ", \"whatWeDid\": \"Again\", \"outcome\": \"Fixed\"}").status()).isEqualTo(400);

        assertThat(nowOf(as("project-specialist"), mayasCustomerId()))
                .isEqualTo("Testing | Dana Brooks, Installation specialist | Maya");
        assertThat(email("try-again").get("body")).asString()
                .startsWith("Hi Maya. What we did: Moved the sensor to another wall. It cost nothing.");
        // A fix costs nothing: no payment, and the last payment is what it was.
        assertThat(count("payments")).isEqualTo(1);
        assertThat(testing(maya, request)).containsEntry("lastPaymentCents", 150000).containsEntry("canAnswer", true)
                .containsEntry("canSign", false).containsEntry("nextRound", 2);
        assertThat(myRequest(maya, request).get("forYou")).isEqualTo("We did the fix. Please try the things on your list again.");
    }

    @Test
    void aPlanCanChangeUntilTheFixIsDone() throws Exception {
        at("testing");
        aNoThatIsPlanned();

        assertThat(plan(dana, request, "2027-01-27", "09:15", BIRCH).status()).isEqualTo(200);

        Map<String, Object> fix = row(list(testing(maya, request).get("fixes")).get(0));
        assertThat(fix).containsEntry("day", "2027-01-27").containsEntry("time", "09:15").containsEntry("whoGoes", "Birch Dunmore");
        assertThat(count("fixes")).isEqualTo(1);
        // Once it is done, nothing about it changes, whatever the code does.
        clock.setTo(january(27, 9, 15));
        assertThat(fix(dana, request, "Moved the sensor.", "Fixed", null).status()).isEqualTo(200);
        assertThatThrownBy(() -> jdbc.sql("update fixes set what_we_did = 'Nothing'").update())
                .hasMessageContaining("A fix that is done is never changed.");
        assertThatThrownBy(() -> jdbc.sql("delete from fixes").update()).hasMessageContaining("never deleted");
        assertThatThrownBy(() -> jdbc.sql("update test_answers set works = true").update()).hasMessageContaining("never");
    }

    @Test
    void onlyTheInstallationSpecialistOfTheJobWorksOnTheListAndTheFix() throws Exception {
        at("testing");
        Browser alder = asPerson("Alder", "Ashdown", "installation-specialist");
        Browser priya = as("sales-specialist");

        assertThat(call(alder, request, true, "Hello").status()).isEqualTo(403);
        assertThat(onTheJob(alder, request, "answers", "\"answers\": " + answers(request)).status()).isEqualTo(403);
        assertThat(send(maya, request, 2).status()).isEqualTo(200);
        assertThat(plan(alder, request, "2027-01-28", "17:30", DANA).status()).isEqualTo(403);
        assertThat(fix(alder, request, "Moved it.", "Fixed", null).status()).isEqualTo(403);
        assertThat(historyOf(THEIR_JOB)).isEqualTo(4);
        // Other roles don't get that far, and a customer never works on a job.
        assertThat(call(priya, request, true, "Hello").status()).isEqualTo(403);
        assertThat(plan(as("installation-manager"), request, "2027-01-28", "17:30", DANA).status()).isEqualTo(403);
        assertThat(fix(maya, request, "Moved it.", "Fixed", null).status()).isEqualTo(403);
        assertThat(historyOf("Tried to save a call about a job, and was refused")).isEqualTo(1);
        assertThat(historyOf("Tried to plan a fix, and was refused")).isEqualTo(1);
        assertThat(historyOf("Tried to save what a fix did, and was refused")).isEqualTo(1);
        // Staff never answer, sign or pay on a customer's page.
        assertThat(send(dana, request).status()).isEqualTo(403);
        assertThat(signList(priya, request, true).status()).isEqualTo(403);
        assertThat(payLast(dana, request, 150000, true).status()).isEqualTo(403);
        assertThat(dana.get("/api/my/requests/" + request + "/test-list").status()).isEqualTo(403);
        assertThat(historyOf("Tried to answer a customer's test list, and was refused")).isEqualTo(1);
        assertThat(count("calls where about like 'The fix:%' or about like 'The test list:%'")).isZero();
        assertThat(count("fixes where day is not null")).isZero();
    }

    @Test
    void aCustomerNeverAnswersSignsOrPaysForSomeoneElse() throws Exception {
        at("testing");
        Browser jordan = jordanWithAPrice("9 Oak Lane, 17011");

        assertThat(send(jordan, request).status()).isEqualTo(404);
        assertThat(count("test_answers")).isZero();
        assertThat(send(maya, request).status()).isEqualTo(200);
        assertThat(signList(jordan, request, true).status()).isEqualTo(404);
        assertThat(jordan.post("/api/my/requests/" + request + "/something-new", "{\"text\": \"A camera\"}").status())
                .isEqualTo(404);
        assertThat(count("test_lists")).isZero();
        assertThat(signList(maya, request, false).status()).isEqualTo(200);
        assertThat(payLast(jordan, request, 150000, true).status()).isEqualTo(404);
        assertThat(jordan.get("/api/my/requests/" + request + "/test-list").status()).isEqualTo(404);
        assertThat(paid(request, "Last payment")).isZero();
        // Maya's own answers never use a line of Jordan's list.
        long jordans = jordansRequestId();
        assertThat(jordan.post("/api/my/requests/" + jordans + "/test-list", "{\"round\": 1, \"answers\": "
                + answers(request) + "}").status()).isEqualTo(400);
    }

    // ------------------------------------------------------------------ what can go wrong

    @Test
    void sheDoesNotTryTheListSoWeRemindCallAndGoThroughItWithHer() throws Exception {
        at("testing");

        // Day 2: nothing yet.
        clock.setTo(january(28, 9, 0));
        followUps.run();
        assertThat(emails("test-reminder")).isZero();
        // Day 3: one reminder, however often the follow-ups run.
        clock.setTo(january(29, 9, 0));
        followUps.run();
        followUps.run();
        assertThat(emails("test-reminder")).isEqualTo(1);
        assertThat(email("test-reminder").get("subject")).isEqualTo("Does everything work?");
        assertThat(email("test-reminder").get("body")).asString().contains("we can go through it with you on the phone");
        assertThat(row(dana.get("/api/operations/jobs").list().get(0))).containsEntry("toDo", "Wait for Maya to try the list")
                .containsEntry("late", false);
        // Day 7: the call is due, on the installation specialist's Jobs.
        clock.setTo(january(31, 9, 0).plusDays(2));
        followUps.run();
        assertThat(emails("test-reminder")).isEqualTo(1);
        Map<String, Object> job = row(dana.get("/api/operations/jobs").list().get(0));
        assertThat(job).containsEntry("toDo", "Call Maya, and offer to go through the list together").containsEntry("late", true)
                .containsEntry("status", "Testing");
        assertThat(list(job(dana, request).get("actions"))).containsExactly("call", "answers");

        // She answers the phone, and they go through it together. The round says who typed it.
        Answer entered = onTheJob(dana, request, "answers", "\"answers\": " + answers(request));
        assertThat(entered.status()).isEqualTo(200);
        assertThat(entered.json()).containsEntry("toDo", "Wait for Maya to try the list");
        assertThat(jdbc.sql("select about from calls where request_id = :id order by id desc limit 1").param("id", request)
                .query(String.class).single()).isEqualTo("The test list: went through it together on the phone.");
        Map<String, Object> hers = testing(maya, request);
        assertThat(row(list(hers.get("rounds")).get(0))).containsEntry("enteredBy", "Dana Brooks");
        assertThat(count("test_answers where entered_by is not null")).isEqualTo(4);
        assertThat(email("sign-your-list").get("subject")).isEqualTo("Everything works. Please sign your list");
        // She still signs and pays herself: nothing is signed or paid yet, and only she can.
        assertThat(count("test_lists")).isZero();
        assertThat(count("payments where what_for = 'Last payment'")).isZero();
        assertThat(hers).containsEntry("canSign", true);
        assertThat(signList(dana, request, true).status()).isEqualTo(403);
        assertThat(signList(maya, request, true).status()).isEqualTo(200);
        assertThat(statusOf(request)).isEqualTo("Finished");
    }

    @Test
    void answersEnteredWithHerCanHaveANoToo() throws Exception {
        at("testing");

        assertThat(onTheJob(dana, request, "answers", "\"answers\": " + answers(request, 4)).status()).isEqualTo(200);

        assertThat(statusOf(request)).isEqualTo("Something to fix");
        assertThat(count("fixes")).isEqualTo(1);
        assertThat(jdbc.sql("select note from notes order by id desc limit 1").query(String.class).single())
                .contains("Went through the test list with the customer on the phone",
                        "No to \"The fridge and the Wi-Fi router never go off\"");
        // That call counts: the time for the fix was agreed on the phone.
        assertThat(plan(dana, request, "2027-01-27", "10:00", DANA).status()).isEqualTo(200);
    }

    @Test
    void aBrokenPieceIsReplacedWithANewOneForFree() throws Exception {
        at("testing");
        aNoThatIsPlanned();
        Map<String, Object> sensor = jdbc.sql("""
                select p.id, p.room_id, p.controls from pieces p join rooms r on r.id = p.room_id
                where p.piece_key = 'sensor' and r.name = 'Bedroom 2'
                """).query().singleRow();

        assertThat(fix(dana, request, "The sensor was broken.", "Replaced a smart device", null).json())
                .containsEntry("message", "Choose a smart device that is installed in this home.");
        Answer done = fix(dana, request, "The sensor was broken.", "Replaced a smart device", "\"pieceId\": " + sensor.get("id"));

        assertThat(done.status()).isEqualTo(200);
        assertThat(jdbc.sql("select removed_why from pieces where id = :id").param("id", sensor.get("id"))
                .query(String.class).single()).isEqualTo("Replaced: it was broken");
        Map<String, Object> fresh = jdbc.sql("select room_id, controls, how_many from pieces where piece_key = 'sensor' "
                + "order by id desc limit 1").query().singleRow();
        assertThat(fresh).containsEntry("room_id", sensor.get("room_id")).containsEntry("controls", sensor.get("controls"));
        // The same smart devices are in her home, and it costs nothing.
        assertThat(jdbc.sql("select sum(how_many) from pieces where removed_at is null").query(Long.class).single()).isEqualTo(87);
        assertThat(testing(maya, request)).containsEntry("lastPaymentCents", 150000);
        assertThat(count("extras")).isZero();
        assertThat(count("payments")).isEqualTo(1);
        assertThat(statusOf(request)).isEqualTo("Testing");
        assertThat(email("try-again").get("body")).asString().contains("Replaced a broken smart device with a new one, for free");
    }

    @Test
    void whatWeCannotMakeWorkIsTakenOutAndItsPriceComesOffTheLastPayment() throws Exception {
        at("testing");
        aNoThatIsPlanned();
        List<Long> inBedroom = jdbc.sql("""
                select p.id from pieces p join rooms r on r.id = p.room_id
                where r.name = 'Bedroom 2' and p.piece_key in ('sensor', 'switch-cover') order by p.piece_key
                """).query(Long.class).list();
        long hub = jdbc.sql("select id from pieces where piece_key = 'hub'").query(Long.class).single();

        assertThat(fix(dana, request, "It keeps seeing the curtain.", "Took it out", null).json())
                .containsEntry("message", "Tick the smart devices you took out.");
        assertThat(fix(dana, request, "It keeps seeing the curtain.", "Took it out", "\"pieceIds\": [" + hub + "]").json())
                .containsEntry("message", "The hub stays. Every other smart device talks to it.");
        assertThat(fix(dana, request, "It keeps seeing the curtain.", "Took it out", "\"pieceIds\": [999999]").status())
                .isEqualTo(400);
        assertThat(count("pieces where removed_at is not null")).isZero();
        Answer done = fix(dana, request, "It keeps seeing the curtain.", "Took it out",
                "\"pieceIds\": " + inBedroom);

        assertThat(done.status()).isEqualTo(200);
        // The sensor costs $50 a room on her quote. The switch cover comes with it, and has no price.
        assertThat(jdbc.sql("select kind || ' ' || piece || ' ' || how_many || ' ' || price_cents from extras")
                .query(String.class).list()).containsExactly("Taken out Sensors that turn off the lights 1 5000");
        assertThat(count("pieces where removed_why = 'Taken out: we couldn''t make it work'")).isEqualTo(2);
        Map<String, Object> hers = testing(maya, request);
        assertThat(hers).containsEntry("lastPaymentCents", 145000);
        assertThat(list(hers.get("lines")).stream().map(l -> row(l).get("takenOut"))).containsExactly(false, true, false, false);
        assertThat(row(list(hers.get("fixes")).get(0))).containsEntry("outcome", "Took it out");
        assertThat(email("taken-out").get("body")).asString().contains("$50 comes off your last payment");
        // The line no longer needs a Yes: the three others are Yes, so she can sign, and pays exactly $1,450.
        assertThat(statusOf(request)).isEqualTo("Testing");
        assertThat(hers).containsEntry("canSign", true);
        assertThat(signList(maya, request, true).status()).isEqualTo(200);
        assertThat(paid(request, "Last payment")).isEqualTo(145000);
        assertThat(jdbc.sql("select last_payment_cents from test_lists").query(Long.class).single()).isEqualTo(145000);
        assertThat(statusOf(request)).isEqualTo("Finished");
    }

    @Test
    void somethingAlwaysStaysOnTheList() throws Exception {
        at("testing");
        // Three of her four lines are already taken out.
        List<Long> lines = lines(request);
        assertThat(send(maya, request, 1, 2, 3, 4).status()).isEqualTo(200);
        assertThat(count("fixes")).isEqualTo(4);
        assertThat(call(dana, request, true, "Nothing works.").status()).isEqualTo(200);
        long bulbs = jdbc.sql("select min(id) from pieces where piece_key = 'bulb'").query(Long.class).single();
        List<Long> fixes = jdbc.sql("select id from fixes order by id").query(Long.class).list();
        for (int i = 0; i < 4; i++) {
            assertThat(onTheJob(dana, request, "plan-fix", "\"fixId\": " + fixes.get(i) + ", \"day\": \"" + clock.today()
                    + "\", \"time\": \"16:00\", \"whoGoesId\": " + personId(DANA)).status()).isEqualTo(200);
        }
        List<Long> some = jdbc.sql("select id from pieces where piece_key = 'plug-inside' order by id limit 3").query(Long.class).list();
        for (int i = 0; i < 3; i++) {
            assertThat(onTheJob(dana, request, "do-fix", "\"fixId\": " + fixes.get(i) + ", \"whatWeDid\": \"Took it out\", "
                    + "\"outcome\": \"Took it out\", \"pieceIds\": [" + some.get(i) + "]").status()).isEqualTo(200);
        }

        Answer last = onTheJob(dana, request, "do-fix", "\"fixId\": " + fixes.get(3) + ", \"whatWeDid\": \"Took it out\", "
                + "\"outcome\": \"Took it out\", \"pieceIds\": [" + bulbs + "]");

        assertThat(last.status()).isEqualTo(400);
        assertThat(last.json().get("message")).asString().startsWith("Something has to stay on the list.");
        assertThat(statusOf(request)).isEqualTo("Something to fix");
        assertThat(lines).hasSize(4);
    }

    // ------------------------------------------------------------------ the check

    @Test
    void sheCannotSignWithANoWithAnUnansweredListOrWithAnOldRound() throws Exception {
        at("testing");

        // Nothing answered yet.
        Answer early = maya.post("/api/my/requests/" + request + "/sign-test-list",
                "{\"round\": 1, \"drawn\": \"" + drawn() + "\", \"paymentWorks\": true}");
        assertThat(early.json()).containsEntry("message", "First try each thing on your list, and answer Yes or No.");
        // A No, fixed: "Testing" again, and the newest round still has the No.
        fixed();
        assertThat(statusOf(request)).isEqualTo("Testing");
        Answer withNo = signList(maya, request, true);
        assertThat(withNo.status()).isEqualTo(400);
        assertThat(withNo.json().get("message")).asString().startsWith("You sign and pay only when every answer is Yes.");
        // All Yes in round 2: round 1 is old.
        assertThat(send(maya, request).status()).isEqualTo(200);
        Answer old = maya.post("/api/my/requests/" + request + "/sign-test-list",
                "{\"round\": 1, \"drawn\": \"" + drawn() + "\", \"paymentWorks\": true}");
        assertThat(old.json()).containsEntry("message",
                "Your list changed while you were looking at it. Look at your page again.");
        assertThat(maya.post("/api/my/requests/" + request + "/sign-test-list",
                "{\"drawn\": \"" + drawn() + "\", \"paymentWorks\": true}").status()).isEqualTo(400);
        assertThat(count("test_lists")).isZero();
        assertThat(count("payments where what_for = 'Last payment'")).isZero();
        assertThat(statusOf(request)).isEqualTo("Testing");
        // Every round is kept.
        assertThat(jdbc.sql("select round || ':' || count(*) from test_answers group by round order by round")
                .query(String.class).list()).containsExactly("1:4", "2:4");
    }

    @Test
    void theDatabaseItselfRefusesASignatureOrALastPaymentWithoutEveryYes() throws Exception {
        at("testing");
        String signIt = "insert into test_lists (request_id, round, signed_name, signed_at, last_payment_cents, "
                + "free_help_until, warranty_until) values (:id, :round, 'Maya Okafor', now(), 150000, current_date, current_date)";
        String payIt = "insert into payments (request_id, what_for, amount_cents, worked, paid_at) "
                + "values (:id, 'Last payment', :cents, true, now())";

        // No answers at all.
        assertThatThrownBy(() -> jdbc.sql(signIt).param("id", request).param("round", 1).update())
                .hasMessageContaining("Only the newest round of answers can be signed.");
        assertThatThrownBy(() -> jdbc.sql(payIt).param("id", request).param("cents", 150000).update())
                .hasMessageContaining("The last payment is paid only once the test list is signed.");
        // A No in the newest round.
        fixed();
        assertThatThrownBy(() -> jdbc.sql(signIt).param("id", request).param("round", 1).update())
                .hasMessageContaining("A test list is signed only when every answer is Yes.");
        // All Yes in round 2: round 1 can't be signed any more, and nobody pays more than they owe.
        assertThat(send(maya, request).status()).isEqualTo(200);
        assertThatThrownBy(() -> jdbc.sql(signIt).param("id", request).param("round", 1).update())
                .hasMessageContaining("Only the newest round of answers can be signed.");
        assertThat(signList(maya, request, false).status()).isEqualTo(200);
        assertThatThrownBy(() -> jdbc.sql(payIt).param("id", request).param("cents", 150001).update())
                .hasMessageContaining("This is more than the customer still owes.");
        jdbc.sql(payIt).param("id", request).param("cents", 150000).update();
        assertThatThrownBy(() -> jdbc.sql(payIt).param("id", request).param("cents", 1).update())
                .hasMessageContaining("This is more than the customer still owes.");
        // A signed list never changes.
        assertThatThrownBy(() -> jdbc.sql("update test_lists set last_payment_cents = 1").update()).hasMessageContaining("never");
        assertThatThrownBy(() -> jdbc.sql("delete from test_lists").update()).hasMessageContaining("never");
    }

    @Test
    void sheSignsAndPaysTheLastPaymentInOneStepAndHerWarrantyStarts() throws Exception {
        at("testing");
        assertThat(send(maya, request).status()).isEqualTo(200);
        assertThat(testing(maya, request)).containsEntry("canSign", true).containsEntry("lastPaymentCents", 150000);
        assertThat(myRequest(maya, request).get("forYou"))
                .isEqualTo("Every answer is Yes. Now you can sign your list and pay the last payment.");
        String path = "/api/my/requests/" + request + "/sign-test-list";

        // Without a signature, nothing happens.
        assertThat(maya.post(path, "{\"round\": 1, \"paymentWorks\": true}").json()).containsEntry("message",
                "Sign your list: draw your signature, or type your name.");
        assertThat(maya.post(path, "{\"round\": 1, \"drawn\": \"not a picture\", \"paymentWorks\": true}").status()).isEqualTo(400);
        assertThat(count("test_lists")).isZero();

        Answer signed = signList(maya, request, true);

        assertThat(signed.status()).isEqualTo(200);
        assertThat(nowOf(as("project-specialist"), mayasCustomerId())).isEqualTo("Finished | Customer Service | null");
        assertThat(jdbc.sql("select what_for || ' ' || amount_cents || ' ' || worked from payments order by id")
                .query(String.class).list()).containsExactly("First payment 150000 true", "Last payment 150000 true");
        // Both start the moment she signs: 30 days of free help, and a 12-month warranty.
        Map<String, Object> list = jdbc.sql("select round, free_help_until::text as help, warranty_until::text as warranty, "
                + "last_payment_cents, signature_image is not null as drawn from test_lists").query().singleRow();
        assertThat(list).containsEntry("help", "2027-02-25").containsEntry("warranty", "2028-01-26")
                .containsEntry("last_payment_cents", 150000L).containsEntry("drawn", true);
        Map<String, Object> hers = testing(maya, request);
        assertThat(row(hers.get("signed"))).containsEntry("freeHelpUntil", "2027-02-25").containsEntry("warrantyUntil", "2028-01-26");
        assertThat(row(hers.get("money"))).containsEntry("lastPaymentCents", 150000).containsEntry("paidCents", 150000)
                .containsEntry("openCents", 0);
        assertThat(hers).containsEntry("canAnswer", false).containsEntry("canSign", false);
        assertThat(myRequest(maya, request).get("forYou")).isEqualTo("Everything works, and your home is finished. "
                + "Your 30 days of free help and your 12-month warranty have started.");
        // The email, with where the signed list and the receipt are.
        assertThat(email("finished").get("subject")).isEqualTo("Your home is finished");
        assertThat(email("finished").get("body")).isEqualTo("Hi Maya. Thank you. You signed your test list and paid your last "
                + "payment of $1,500. Your 30 days of free help and your 12-month warranty start today: free help until "
                + "February 25, 2027, and the warranty until January 26, 2028. Your signed list and your receipt are on "
                + "your page, and you can print them there.");
        Map<String, Object> printed = maya.get("/api/my/requests/" + request + "/test-list").json();
        assertThat(printed).containsEntry("customer", "Maya Okafor");
        assertThat(row(printed.get("signed")).get("signatureImage")).asString().startsWith("data:image/png;base64,");
        Map<String, Object> receipt = maya.get("/api/my/requests/" + request + "/receipt").json();
        assertThat(list(receipt.get("paid")).stream().map(p -> row(p).get("what") + " " + row(p).get("amountCents")))
                .containsExactly("First payment, when you signed 150000", "Last payment, after you tested everything 150000");

        // A second click signs nothing and pays nothing.
        Answer again = signList(maya, request, true);
        assertThat(again.status()).isEqualTo(400);
        assertThat(again.json()).containsEntry("message", "You signed your list already. Look at your page again.");
        assertThat(payLast(maya, request, 0, true).status()).isEqualTo(400);
        assertThat(send(maya, request).status()).isEqualTo(400);
        assertThat(count("test_lists")).isEqualTo(1);
        assertThat(paid(request, "First payment") + paid(request, "Last payment")).isEqualTo(300000);
        assertThat(count("payments")).isEqualTo(2);
        assertThat(historyOf("Signed the test list, and paid the last payment of $1,500")).isEqualTo(1);
    }

    @Test
    void theSignatureAndThePaymentAreSavedTogetherOrNotAtAll() throws Exception {
        at("testing");
        assertThat(send(maya, request).status()).isEqualTo(200);
        // The payment can't be saved: a rule that exists only for this test.
        jdbc.sql("create function refuse_for_this_test() returns trigger language plpgsql as "
                + "$$ begin raise exception 'Finance is closed.'; end $$").update();
        jdbc.sql("create trigger only_for_this_test before insert on payments for each row "
                + "execute function refuse_for_this_test()").update();
        try {
            Answer answer = signList(maya, request, true);

            assertThat(answer.status()).isGreaterThanOrEqualTo(500);
        } finally {
            jdbc.sql("drop trigger only_for_this_test on payments").update();
            jdbc.sql("drop function refuse_for_this_test()").update();
        }
        // Nothing is signed, nothing is paid, and nothing is finished.
        assertThat(count("test_lists")).isZero();
        assertThat(count("payments")).isEqualTo(1);
        assertThat(statusOf(request)).isEqualTo("Testing");
        assertThat(emails("finished")).isZero();
        // And she can still do it.
        assertThat(signList(maya, request, true).status()).isEqualTo(200);
        assertThat(count("test_lists")).isEqualTo(1);
        assertThat(paid(request, "Last payment")).isEqualTo(150000);
    }

    @Test
    void aTypedSignatureIsHerOwnName() throws Exception {
        at("testing");
        assertThat(send(maya, request).status()).isEqualTo(200);
        String path = "/api/my/requests/" + request + "/sign-test-list";

        assertThat(maya.post(path, "{\"round\": 1, \"typedName\": \"M\", \"paymentWorks\": true}").json())
                .containsEntry("message", "Type your full name to sign: Maya Okafor. Or draw your signature.");
        assertThat(maya.post(path, "{\"round\": 1, \"typedName\": \"12 34\", \"paymentWorks\": true}").status()).isEqualTo(400);
        assertThat(maya.post(path, "{\"round\": 1, \"typedName\": \"Jordan Lee\", \"paymentWorks\": true}").json())
                .containsEntry("message", "Type your own name to sign: Maya Okafor. Or draw your signature.");
        // A wrong name is refused even beside a drawn signature.
        assertThat(maya.post(path, "{\"round\": 1, \"typedName\": \"Maya\", \"drawn\": \"" + drawn()
                + "\", \"paymentWorks\": true}").status()).isEqualTo(400);
        assertThat(count("test_lists")).isZero();

        // Capitals and extra spaces don't matter.
        assertThat(maya.post(path, "{\"round\": 1, \"typedName\": \"  maya   OKAFOR \", \"paymentWorks\": true}").status())
                .isEqualTo(200);
        assertThat(jdbc.sql("select signed_name from test_lists").query(String.class).single()).isEqualTo("maya OKAFOR");
    }

    @Test
    void theRecordShowsEveryRoundTheFixAndBothPayments() throws Exception {
        at("testing");
        fixed();
        finished(true);

        Map<String, Object> record = mayasRequest(as("customer-support-specialist"));
        Map<String, Object> step = row(record.get("testing"));
        assertThat(list(step.get("lines"))).hasSize(4);
        assertThat(list(step.get("rounds")).stream().map(r -> list(row(r).get("answers")).stream()
                .map(a -> Boolean.TRUE.equals(row(a).get("works")) ? "Yes" : "No").toList().toString()))
                .containsExactly("[Yes, No, Yes, Yes]", "[Yes, Yes, Yes, Yes]");
        Map<String, Object> fix = row(list(step.get("fixes")).get(0));
        assertThat(fix).containsEntry("whatWeDid", "Moved the sensor to another wall.").containsEntry("outcome", "Fixed")
                .containsEntry("doneBy", "Dana Brooks").containsEntry("whoGoes", "Dana Brooks");
        assertThat(row(step.get("money"))).containsEntry("openCents", 0).containsEntry("paidCents", 150000);
        assertThat(list(record.get("payments")).stream().map(p -> row(p).get("whatFor") + " " + row(p).get("amountCents")))
                .containsExactly("First payment 150000", "Last payment 150000");
        List<Object> statuses = list(record.get("statuses"));
        assertThat(statuses.stream().skip(statuses.size() - 4).map(s -> row(s).get("status") + " | "
                + row(s).get("whoHasIt") + " | " + row(s).get("waitingFor"))).containsExactly(
                        "Testing | Dana Brooks, Installation specialist | Maya",
                        "Something to fix | Dana Brooks, Installation specialist | Operations",
                        "Testing | Dana Brooks, Installation specialist | Maya",
                        "Finished | Customer Service | null");
        assertThat(record.get("toDo")).isNull();
        // The timeline tells it in order.
        List<String> timeline = list(record(as("customer-support-specialist"), mayasCustomerId()).get("timeline")).stream()
                .map(e -> row(e).get("what").toString()).toList();
        assertThat(timeline).contains("Paid $1,500, the last payment", "Status: Something to fix. Waiting for Operations",
                "Status: Finished");
    }

    @Test
    void aDoubleClickOnANewPlanTellsTheCustomerOnce() throws Exception {
        at("testing");
        aNoThatIsPlanned();
        String again = "{\"seen\": " + jobSeen(request) + ", \"fixId\": " + fixId(request)
                + ", \"day\": \"2027-01-27\", \"time\": \"09:15\", \"whoGoesId\": " + personId(BIRCH) + "}";

        dana.post("/api/operations/jobs/" + request + "/plan-fix", again);
        dana.post("/api/operations/jobs/" + request + "/plan-fix", again);
        // The same plan from a page that was opened after it: nothing changes either.
        assertThat(plan(dana, request, "2027-01-27", "09:15", BIRCH).status()).isEqualTo(200);

        assertThat(emails("fix-planned")).isEqualTo(2);
        assertThat(row(list(testing(maya, request).get("fixes")).get(0))).containsEntry("day", "2027-01-27");
    }
}
