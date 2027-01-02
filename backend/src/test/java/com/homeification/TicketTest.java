package com.homeification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Step 8 of the journey: something isn't right. A ticket, its own statuses, and "solved" only when the customer says so. */
class TicketTest extends StepEightTestBase {

    private static final String SAMS_ANSWER = "Hi Maya. Your sensor looks for movement, and when you read, you hardly "
            + "move. So it thinks the room is empty. In the app, open Living room, then Sensor, and change 10 minutes "
            + "to 30. If that doesn't help, write back, and I'll call you.";

    @BeforeEach
    void mayasHomeIsFinished() throws Exception {
        at("finished");
        clock.setTo(on(2, 9, 20, 40));
    }

    @Test
    void whatSheWritesUnderHelpBecomesATicketOnHerRecord() throws Exception {
        Map<String, Object> home = row(list(help(maya).get("homes")).get(0));
        assertThat(home).containsEntry("freeHelpUntil", "2027-02-27").containsEntry("warrantyUntil", "2028-01-28")
                .containsEntry("personalHelp", true).containsEntry("warrantyNow", true);

        Answer opened = open(maya, request, QUESTION, HER_TICKET);

        assertThat(opened.status()).isEqualTo(200);
        assertThat(opened.json()).containsEntry("says", "Thank you, Maya. A team member will answer you on the next working day.");
        long ticket = newestTicket();
        assertThat(ticketTable(ticket)).containsExactly("New | Tue, Feb 9, 8:40 pm | Nobody yet | Customer Service");
        // The ticket has its own status. Her request stays "Finished".
        assertThat(statusOf(request)).isEqualTo("Finished");
        assertThat(row(list(opened.json().get("tickets")).get(0))).containsEntry("status", "New")
                .containsEntry("firstWords", HER_TICKET).containsEntry("waitingFor", "Us");
        // It's on her record, with her and her request from her session.
        assertThat(jdbc.sql("select customer_id = :customer and request_id = :request from tickets where id = :id")
                .param("customer", mayasCustomerId()).param("request", request).param("id", ticket)
                .query(Boolean.class).single()).isTrue();
        Map<String, Object> onRecord = row(list(row(record(sam, mayasCustomerId()).get("help")).get("tickets")).get(0));
        assertThat(onRecord).containsEntry("status", "New").containsEntry("whoHasIt", "Nobody yet")
                .containsEntry("waitingFor", "Customer Service");
        assertThat(row(list(onRecord.get("messages")).get(0))).containsEntry("text", HER_TICKET).containsEntry("ours", false);
        assertThat(historyOf("Opened a ticket: Question")).isEqualTo(1);
    }

    @Test
    void theTicketsPageShowsTheRestOfHerRecordBesideIt() throws Exception {
        long ticket = mayasTicket();

        Map<String, Object> row = row(sam.get("/api/service/tickets").list().get(0));
        assertThat(row).containsEntry("from", "Maya Okafor").containsEntry("firstWords", HER_TICKET)
                .containsEntry("whoHasIt", "Nobody yet").containsEntry("waitingFor", "Customer Service")
                .containsEntry("fromContactForm", false);
        Map<String, Object> page = page(sam, ticket);
        assertThat(list(page.get("actions"))).containsExactly("take", "lesson");
        Map<String, Object> beside = row(page.get("beside"));
        // Which sensor is in which room, how it was set up, and what Dana fixed in January.
        assertThat(list(beside.get("pieces")).stream().map(piece -> row(piece))
                .filter(piece -> "Living room".equals(piece.get("room")) && "sensor".equals(piece.get("pieceKey")))
                .toList()).isNotEmpty();
        assertThat(list(beside.get("fixed")).stream().map(fix -> String.valueOf(row(fix).get("whatWeDid"))).toList())
                .anyMatch(words -> words.startsWith("Moved the sensor to another wall"));
        assertThat(beside).containsEntry("phone", "717-555-0101").containsEntry("freeHelpNow", true)
                .containsEntry("warrantyNow", true);
        // The safety wording is ready to insert, in the journey's words.
        List<String> ready = list(page.get("readyAnswers")).stream().map(each -> String.valueOf(row(each).get("text"))).toList();
        assertThat(ready).hasSize(2);
        assertThat(ready.get(0)).contains("leave it alone").contains("call the emergency services")
                .contains("licensed electrician").contains("We don't explain wiring");
        assertThat(ready.get(1)).contains("honestly").contains("call your internet company");
        assertThat(String.valueOf(help(maya).get("safety"))).contains("leave it alone").contains("licensed electrician");
    }

    @Test
    void anAnswerIsNotSolvedOnlyTheCustomerSaysSo() throws Exception {
        long ticket = mayasTicket();
        // Before we answered, there is nothing to call solved.
        assertThat(solved(maya, ticket, "It works.").json()).containsEntry("message",
                "We haven't answered yet. A team member will answer you on the next working day.");

        clock.setTo(on(2, 10, 9, 5));
        answered(ticket, SAMS_ANSWER);

        assertThat(ticketTable(ticket)).containsExactly("New | Tue, Feb 9, 8:40 pm | Nobody yet | Customer Service",
                "Answered | Wed, Feb 10, 9:05 am | Sam | The customer");
        assertThat(email("ticket-answer")).containsEntry("subject", "We answered you")
                .containsEntry("link", "/portal/customer/tickets/" + ticket);
        // Nothing Customer Service can press makes it "Solved".
        assertThat(list(page(sam, ticket).get("actions"))).doesNotContain("solved");
        assertThat(act(sam, ticket, "solved", null).status()).isNotEqualTo(200);
        assertThat(ticketStatus(ticket)).isEqualTo("Answered");
        assertThatThrownBy(() -> jdbc.sql("delete from ticket_statuses").update()).hasMessageContaining("never changed");
        assertThatThrownBy(() -> jdbc.sql("update messages set text = 'x'").update()).hasMessageContaining("never changed");

        clock.setTo(on(2, 10, 21, 0));
        Map<String, Object> hers = conversation(maya, ticket);
        assertThat(hers).containsEntry("canSolve", true);
        Answer said = solved(maya, ticket, "It works. Thank you.");

        assertThat(said.status()).isEqualTo(200);
        assertThat(said.json()).containsEntry("status", "Solved").containsEntry("canSolve", false);
        assertThat(ticketTable(ticket)).containsExactly("New | Tue, Feb 9, 8:40 pm | Nobody yet | Customer Service",
                "Answered | Wed, Feb 10, 9:05 am | Sam | The customer", "Solved | Wed, Feb 10, 9:00 pm | Sam | Nobody");
        List<Object> messages = list(page(sam, ticket).get("messages"));
        assertThat(row(messages.get(1))).containsEntry("text", SAMS_ANSWER).containsEntry("ours", true)
                .containsEntry("by", "Sam Carter");
        assertThat(row(messages.get(2))).containsEntry("text", "It works. Thank you.").containsEntry("ours", false);
        assertThat(statusOf(request)).isEqualTo("Finished");
        // A solved ticket is not answered again, and not solved twice.
        assertThat(answer(sam, ticket, "One more thing.").json()).containsEntry("message",
                "This ticket is solved. If the customer writes again, it is new again.");
        assertThat(solved(maya, ticket, null).json()).containsEntry("message",
                "This is solved already. If it came back, write to us here.");
    }

    @Test
    void theAnswerDoesNotHelpSoSheWritesBackAndSamCalls() throws Exception {
        long ticket = mayasTicket();
        clock.setTo(on(2, 10, 9, 5));
        answered(ticket, SAMS_ANSWER);
        clock.setTo(on(2, 10, 21, 0));

        Answer back = write(maya, ticket, "I changed it, and it still goes off.");

        assertThat(back.json()).containsEntry("status", "New")
                .containsEntry("says", "Thank you, Maya. A team member will answer you on the next working day.");
        // It is new again, and whoever had it keeps it.
        assertThat(ticketTable(ticket)).last().isEqualTo("New | Wed, Feb 10, 9:00 pm | Sam | Customer Service");
        assertThat(page(sam, ticket)).containsEntry("yours", true);

        clock.setTo(on(2, 11, 9, 0));
        assertThat(act(sam, ticket, "call", "\"answered\": true").json()).containsEntry("message", "Write what you talked about.");
        assertThat(act(sam, ticket, "call", "\"about\": \"x\"").json()).containsEntry("message", "Choose: the customer answered, or didn't.");
        Answer called = act(sam, ticket, "call", "\"answered\": true, \"about\": \"The sensor is behind a plant. She moves the plant tonight.\"");

        assertThat(called.status()).isEqualTo(200);
        assertThat(row(list(called.json().get("calls")).get(0))).containsEntry("answered", true).containsEntry("by", "Sam Carter");
        assertThat(jdbc.sql("select about from calls where ticket_id = :ticket").param("ticket", ticket).query(String.class)
                .single()).isEqualTo("Ticket " + ticket + ": The sensor is behind a plant. She moves the plant tonight.");
        // A call is not an answer: the ticket still waits for us.
        assertThat(ticketStatus(ticket)).isEqualTo("New");
        assertThat(historyOf("Called the customer about a ticket: answered")).isEqualTo(1);
    }

    @Test
    void whenACallDoesNotHelpOperationsGoesAndABrokenPieceIsReplacedForFree() throws Exception {
        long ticket = mayasTicket();
        clock.setTo(on(2, 10, 9, 5));
        assertThat(act(sam, ticket, "take", null).status()).isEqualTo(200);
        assertThat(as("installation-specialist").get("/api/operations/jobs").list()).isEmpty();
        assertThat(act(sam, ticket, "to-operations", "\"why\": \" \"").json()).containsEntry("message",
                "Write what doesn't work. The installation specialist reads it.");

        Answer handed = act(sam, ticket, "to-operations", "\"why\": \"The living room sensor stopped working\"");

        assertThat(handed.status()).isEqualTo(200);
        // "Answered, until the new one works": it waits for Operations, and the request stays "Finished".
        assertThat(ticketTable(ticket)).last().isEqualTo("Answered | Wed, Feb 10, 9:05 am | Sam | Operations");
        assertThat(statusOf(request)).isEqualTo("Finished");
        assertThat(list(handed.json().get("actions"))).doesNotContain("to-operations");
        assertThat(act(sam, ticket, "to-operations", "\"why\": \"Again\"").json()).containsEntry("message",
                "Operations has this ticket's problem already.");
        assertThat(row(list(handed.json().get("visits")).get(0))).containsEntry("why", "The living room sensor stopped working.");
        // The job is on the installation specialist's list again, though the project is closed.
        Map<String, Object> job = row(dana.get("/api/operations/jobs").list().get(0));
        assertThat(job).containsEntry("customer", "Maya Okafor").containsEntry("status", "Finished")
                .containsEntry("toDo", "Call Maya, and plan the fix");
        assertThat(list(job(dana, request).get("actions"))).containsExactly("call", "plan-fix", "do-fix");

        // Sam's own call about the ticket agreed on no time: Dana calls first.
        assertThat(act(sam, ticket, "call", "\"answered\": true, \"about\": \"Told her Operations will call.\"").status()).isEqualTo(200);
        assertThat(plan(dana, request, "2027-02-11", "17:30", DANA).json()).containsEntry("message",
                "First call the customer, and agree on a time. Then plan the fix.");
        assertThat(call(dana, request, true, "Thursday at 5:30 is fine.").status()).isEqualTo(200);
        assertThat(plan(dana, request, "2027-02-11", "17:30", DANA).status()).isEqualTo(200);
        assertThat(row(list(conversation(maya, ticket).get("visits")).get(0))).containsEntry("day", "2027-02-11")
                .containsEntry("time", "5:30 pm").containsEntry("whoGoes", "Dana Brooks");

        clock.setTo(on(2, 11, 17, 30));
        long sensor = jdbc.sql("""
                select p.id from pieces p join rooms r on r.id = p.room_id
                where p.request_id = :request and p.piece_key = 'sensor' and r.name = 'Living room' and p.removed_at is null
                """).param("request", request).query(Long.class).single();
        long pieces = count("pieces where removed_at is null");
        // The list is signed and paid: nothing is taken out of it any more.
        assertThat(fix(dana, request, "Took it out.", "Took it out", null).json()).containsEntry("message",
                "Choose what you did: fixed it, or replaced a smart device.");
        Answer done = fix(dana, request, "The sensor was broken.", "Replaced a smart device", "\"pieceId\": " + sensor);

        assertThat(done.status()).isEqualTo(200);
        assertThat(count("pieces where removed_at is null")).isEqualTo(pieces);
        assertThat(count("pieces where id = " + sensor + " and removed_at is not null")).isEqualTo(1);
        assertThat(count("payments")).isEqualTo(2);
        assertThat(statusOf(request)).isEqualTo("Finished");
        // The ticket goes back to her, with what we did. It is solved when she says so.
        assertThat(ticketTable(ticket)).last().isEqualTo("Answered | Thu, Feb 11, 5:30 pm | Sam | The customer");
        List<Object> messages = list(conversation(maya, ticket).get("messages"));
        assertThat(row(messages.get(messages.size() - 1)).get("text").toString())
                .contains("The sensor was broken.").contains("Replaced a broken smart device with a new one, for free")
                .contains("It cost nothing.");
        assertThat(dana.get("/api/operations/jobs").list()).isEmpty();
        assertThat(call(dana, request, true, "Once more.").json()).containsEntry("message",
                "This request is finished. Nothing more can be done with it.");
        assertThat(solved(maya, ticket, "It works now.").status()).isEqualTo(200);
        assertThat(ticketStatus(ticket)).isEqualTo("Solved");
    }

    @Test
    void afterTheWarrantyARepairIsANewQuote() throws Exception {
        long ticket = mayasTicket();
        assertThat(act(sam, ticket, "take", null).status()).isEqualTo(200);
        // The warranty runs until January 28, 2028, and that day still counts.
        clock.setTo(on(1, 28, 9, 0).plusYears(1));
        assertThat(list(page(sam, ticket).get("actions"))).contains("to-operations");

        clock.setTo(on(1, 29, 9, 0).plusYears(1));

        assertThat(list(page(sam, ticket).get("actions"))).doesNotContain("to-operations");
        assertThat(act(sam, ticket, "to-operations", "\"why\": \"A plug stopped working\"").json()).containsEntry("message",
                "The warranty ended on January 28, 2028. A repair is now a new quote: the customer asks for it on their "
                        + "page, with \"I want something new\".");
        assertThat(count("fixes where ticket_id is not null")).isZero();
        assertThat(open(maya, request, INSTALLED, "A plug stopped working.").json()).containsEntry("message",
                "Your warranty ended on January 28, 2028. A repair is now a new quote: choose \"I want something new\" "
                        + "on your page, and tell us what doesn't work.");
        assertThat(row(list(help(maya).get("homes")).get(0))).containsEntry("warrantyNow", false);
    }

    @Test
    void sheNeverWritesBackSoWeAskOnceMoreOnDay3AndCloseOnDay7AndSheCanOpenItAgain() throws Exception {
        long ticket = mayasTicket();
        clock.setTo(on(2, 10, 9, 5));
        answered(ticket, SAMS_ANSWER);

        arriveAt(on(2, 12, 9, 0));
        assertThat(emails("ticket-reminder")).isZero();
        arriveAt(on(2, 13, 9, 0));
        followUps.run();
        assertThat(emails("ticket-reminder")).isEqualTo(1);
        assertThat(email("ticket-reminder")).containsEntry("subject", "Did our answer help?")
                .containsEntry("link", "/portal/customer/tickets/" + ticket);
        arriveAt(on(2, 16, 9, 0));
        assertThat(ticketStatus(ticket)).isEqualTo("Answered");
        assertThat(emails("ticket-reminder")).isEqualTo(1);

        arriveAt(on(2, 17, 9, 0));
        followUps.run();

        assertThat(ticketTable(ticket)).last().isEqualTo("Closed: no answer | Wed, Feb 17, 9:00 am | Sam | Nobody");
        assertThat(emails("ticket-closed")).isEqualTo(1);
        assertThat(historyOf("Closed a ticket: no answer")).isEqualTo(1);
        assertThat(conversation(maya, ticket)).containsEntry("status", "Closed").containsEntry("reason", "no answer")
                .containsEntry("writeLabel", "Open it again").containsEntry("canSolve", false);
        assertThat(statusOf(request)).isEqualTo("Finished");

        // She can open it again, also weeks later.
        clock.setTo(on(3, 20, 10, 0));
        assertThat(write(maya, ticket, "It started again.").json()).containsEntry("status", "New");
        assertThat(ticketTable(ticket)).last().isEqualTo("New | Sat, Mar 20, 10:00 am | Sam | Customer Service");
    }

    @Test
    void aTicketThatWaitsForUsOrForOperationsIsNeverClosedForNoAnswer() throws Exception {
        long waitsForUs = mayasTicket();
        assertThat(open(maya, request, INSTALLED, "The hallway plug clicks.").status()).isEqualTo(200);
        long waitsForOperations = newestTicket();
        assertThat(act(sam, waitsForOperations, "take", null).status()).isEqualTo(200);
        assertThat(act(sam, waitsForOperations, "to-operations", "\"why\": \"The hallway plug clicks\"").status()).isEqualTo(200);

        arriveAt(on(2, 22, 9, 0));

        assertThat(ticketStatus(waitsForUs)).isEqualTo("New");
        assertThat(ticketStatus(waitsForOperations)).isEqualTo("Answered");
        assertThat(emails("ticket-reminder") + emails("ticket-closed")).isZero();
    }

    @Test
    void careCustomersAreAnsweredFirstThenTheOldest() throws Exception {
        // Jordan asked first. Maya asked later, and has Care.
        jordan("Owns", "Customer");
        long jordans = ticketFor(jordansCustomerId(), jordansRequestId(), "How do I rename a room?", on(2, 8, 10, 0));
        long mayas = mayasTicket();
        List<Object> oldestFirst = sam.get("/api/service/tickets").list();
        assertThat(oldestFirst.stream().map(each -> ((Number) row(each).get("ticketId")).longValue()).toList())
                .containsExactly(jordans, mayas);

        assertThat(maya.post("/api/my/package", "{\"packageKey\": \"care\"}").status()).isEqualTo(200);

        List<Object> careFirst = sam.get("/api/service/tickets").list();
        assertThat(careFirst.stream().map(each -> ((Number) row(each).get("ticketId")).longValue()).toList())
                .containsExactly(mayas, jordans);
        assertThat(row(careFirst.get(0))).containsEntry("care", true).containsEntry("packageName", "Care");
        assertThat(row(careFirst.get(1))).containsEntry("care", false);
        // What waits for us comes before what waits for the customer, Care or not.
        answered(mayas, "Open Living room, then Sensor.");
        assertThat(sam.get("/api/service/tickets").list().stream()
                .map(each -> ((Number) row(each).get("ticketId")).longValue()).toList()).containsExactly(jordans, mayas);
        // Plus gives personal help, and is not answered first.
        assertThat(maya.post("/api/my/package/stop", "{}").status()).isEqualTo(200);
        assertThat(maya.post("/api/my/package", "{\"packageKey\": \"plus\"}").status()).isEqualTo(200);
        assertThat(open(maya, request, QUESTION, "And the bedroom?").status()).isEqualTo(200);
        assertThat(sam.get("/api/service/tickets").list().stream()
                .map(each -> ((Number) row(each).get("ticketId")).longValue()).toList())
                .containsExactly(jordans, newestTicket(), mayas);
    }

    @Test
    void amongTheTicketsThatAreOverTheNewestToEndIsOnTopCareOrNot() throws Exception {
        Browser jordan = jordan("Owns", "Customer");
        long jordans = ticketFor(jordansCustomerId(), jordansRequestId(), "How do I rename a room?", on(2, 8, 10, 0));
        long mayas = mayasTicket();
        assertThat(maya.post("/api/my/package", "{\"packageKey\": \"care\"}").status()).isEqualTo(200);
        assertThat(open(maya, request, QUESTION, "And the bedroom?").status()).isEqualTo(200);
        long mayasSecond = newestTicket();
        answered(mayas, SAMS_ANSWER);
        answered(jordans, "Open the room, then its name.");
        answered(mayasSecond, SAMS_ANSWER);

        clock.setTo(on(2, 10, 10, 0));
        assertThat(solved(maya, mayas, null).status()).isEqualTo(200);
        clock.setTo(on(2, 10, 11, 0));
        assertThat(solved(jordan, jordans, null).status()).isEqualTo(200);
        clock.setTo(on(2, 10, 12, 0));
        assertThat(solved(maya, mayasSecond, null).status()).isEqualTo(200);

        assertThat(sam.get("/api/service/tickets").list().stream()
                .map(each -> ((Number) row(each).get("ticketId")).longValue()).toList())
                .containsExactly(mayasSecond, jordans, mayas);
    }

    @Test
    void afterThe30DaysPersonalHelpNeedsAPackageButAWarrantyProblemAlwaysReachesAPerson() throws Exception {
        // Saturday, February 27 is the last day of free help.
        clock.setTo(on(2, 27, 23, 0));
        assertThat(open(maya, request, QUESTION, "How do I add a routine?").status()).isEqualTo(200);

        clock.setTo(on(2, 28, 9, 0));
        Map<String, Object> home = row(list(help(maya).get("homes")).get(0));
        assertThat(home).containsEntry("freeHelpNow", false).containsEntry("personalHelp", false)
                .containsEntry("warrantyNow", true);
        Answer refused = open(maya, request, QUESTION, "How do I change a routine?");

        assertThat(refused.status()).isEqualTo(400);
        assertThat(refused.json()).containsEntry("message", "Your 30 days of free help ended on February 27, 2027. Our "
                + "help articles are always free. For personal help, you can take a package on this page: Plus for $12 "
                + "a month, or Care for $25 a month. You don't have to. If something we installed doesn't work, choose "
                + "that instead: your warranty covers it until January 28, 2028.");
        assertThat(count("tickets")).isEqualTo(1);
        // "A customer without a package can always reach a person about a warranty problem."
        assertThat(open(maya, request, INSTALLED, "The kitchen plug doesn't switch.").status()).isEqualTo(200);
        assertThat(count("tickets where kind = 'Something we installed'")).isEqualTo(1);
        // She can still write in a ticket she has.
        assertThat(write(maya, newestTicket(), "It's the one by the window.").status()).isEqualTo(200);

        // With a package, a team member answers her questions again.
        assertThat(maya.post("/api/my/package", "{\"packageKey\": \"plus\"}").status()).isEqualTo(200);
        assertThat(row(list(help(maya).get("homes")).get(0))).containsEntry("personalHelp", true);
        assertThat(open(maya, request, QUESTION, "How do I change a routine?").status()).isEqualTo(200);
        // A package that is stopped, or whose month ran out, gives none.
        clock.setTo(on(4, 15, 9, 0));
        assertThat(row(list(help(maya).get("homes")).get(0))).containsEntry("personalHelp", false);
        assertThat(open(maya, request, QUESTION, "One more question.").status()).isEqualTo(400);
    }

    @Test
    void helpOpensOnlyOnceAHomeIsFinishedAndAnEmptyOrVeryLongMessageIsRefused() throws Exception {
        assertThat(open(maya, request, QUESTION, "   ").json()).containsEntry("message", "Please write what you need help with.");
        assertThat(open(maya, request, QUESTION, "a".repeat(4001)).json()).containsEntry("message", "Please keep it under 4,000 letters.");
        assertThat(open(maya, request, QUESTION, "a".repeat(5001)).status()).isEqualTo(400);
        assertThat(open(maya, request, "Not happy", "x").json()).containsEntry("message",
                "Choose what it is about: a question, or something we installed that doesn't work.");
        assertThat(count("tickets")).isZero();
        assertThat(open(maya, request, QUESTION, "a".repeat(4000)).status()).isEqualTo(200);

        Browser jordan = jordan("Owns", "Customer");
        assertThat(list(help(jordan).get("homes"))).isEmpty();
        assertThat(open(jordan, jordansRequestId(), QUESTION, "Hello?").json()).containsEntry("message",
                "Help opens here once your home is finished.");
    }

    @Test
    void anotherCustomersTicketIsNotThere() throws Exception {
        long ticket = mayasTicket();
        Browser jordan = jordan("Owns", "Customer");

        for (Answer answer : List.of(jordan.get("/api/my/tickets/" + ticket), write(jordan, ticket, "Hello"),
                solved(jordan, ticket, "Hello"), jordan.get("/api/my/tickets/999999"))) {
            assertThat(answer.status()).isEqualTo(404);
            assertThat(answer.json()).containsEntry("message", "You have no ticket with this number.");
        }
        // Nor can Jordan open a ticket about Maya's home.
        Answer hers = jordan.post("/api/my/tickets", "{\"requestId\": " + request + ", \"kind\": \"Question\", "
                + "\"text\": \"What is in this home?\", \"tickets\": 0}");
        assertThat(hers.status()).isEqualTo(404);
        assertThat(hers.json()).containsEntry("message", "You have no request with this number.");
        assertThat(count("tickets")).isEqualTo(1);
        assertThat(count("messages")).isEqualTo(1);
        assertThat(list(help(jordan).get("tickets"))).isEmpty();
        // Without signing in, nothing.
        assertThat(browser().get("/api/my/tickets/" + ticket).status()).isEqualTo(401);
        assertThat(browser().get("/api/service/tickets").status()).isEqualTo(401);
    }

    @Test
    void aQuestionFromTheContactFormNeverShowsOrLinksACustomersRecord() throws Exception {
        // Someone else asks about Maya's home, with her name and her email address.
        Browser stranger = browser();
        stranger.get("/api/chatbot");
        assertThat(stranger.post("/api/contact", "{\"name\": \"Maya Okafor\", \"email\": \"maya.okafor@example.com\", "
                + "\"text\": \"Which sensors does Maya have at home?\"}").status()).isEqualTo(200);
        long ticket = newestTicket();

        // It is nobody's ticket: not on her page, and not on her record.
        assertThat(count("tickets where id = " + ticket + " and customer_id is null and request_id is null")).isEqualTo(1);
        assertThat(list(help(maya).get("tickets"))).isEmpty();
        assertThat(maya.get("/api/my/tickets/" + ticket).status()).isEqualTo(404);
        assertThat(list(row(record(sam, mayasCustomerId()).get("help")).get("tickets"))).isEmpty();
        Map<String, Object> row = row(sam.get("/api/service/tickets").list().get(0));
        assertThat(row).containsEntry("fromContactForm", true).containsEntry("kind", "From the contact form");
        assertThat(row.get("customerId")).isNull();
        Map<String, Object> page = page(sam, ticket);
        assertThat(page).containsEntry("fromContactForm", true);
        assertThat(page.get("customerId")).isNull();
        assertThat(page.get("requestId")).isNull();
        assertThat(page.get("beside")).isNull();
        assertThat(page.get("refundRoom")).isNull();
        assertThat(String.valueOf(page.get("rule"))).contains("we tell them nothing")
                .contains("We talk about a home only with its customer");
        // The page of a customer's own ticket has no such reminder, and has their record.
        assertThat(page(sam, mayasTicket()).get("rule")).isNull();

        assertThat(act(sam, ticket, "take", null).status()).isEqualTo(200);
        assertThat(list(page(sam, ticket).get("actions"))).containsExactly("answer", "lesson");
        String unknown = "This question came from the contact form. We don't know who is asking, so we only answer it by email.";
        assertThat(act(sam, ticket, "call", "\"answered\": true, \"about\": \"x\"").json()).containsEntry("message", unknown);
        assertThat(act(sam, ticket, "to-operations", "\"why\": \"x\"").json()).containsEntry("message", unknown);
        assertThat(refund(sam, ticket, 1000, "x").json()).containsEntry("message", unknown);
        // The database refuses a contact-form ticket with a request, whatever the code does.
        assertThatThrownBy(() -> jdbc.sql("update tickets set request_id = :request where id = :id").param("request", request)
                .param("id", ticket).update()).hasMessageContaining("never changed");
        assertThatThrownBy(() -> jdbc.sql("""
                insert into tickets (request_id, name, email, department_id, link, opened_at)
                values (:request, 'A', 'a@example.com', 7, 'x', now())
                """).param("request", request).update()).hasMessageContaining("A ticket is about its own customer's request.");

        // We answer by email: it goes to the address they typed, and belongs to no customer.
        assertThat(answer(sam, ticket, "We talk about a home only with its customer. If you are a customer, please "
                + "sign in and write from your page.").status()).isEqualTo(200);
        Map<String, Object> email = jdbc.sql("select customer_id, request_id, address, body, link from emails where kind = 'question-answer'")
                .query().singleRow();
        assertThat(email).containsEntry("address", "maya.okafor@example.com");
        assertThat(email.get("customer_id")).isNull();
        assertThat(email.get("request_id")).isNull();
        assertThat(String.valueOf(email.get("body"))).contains("We talk about a home only with its customer.");
        assertThat(maya.get("/api/my/emails").list().stream().map(each -> String.valueOf(row(each).get("kind"))).toList())
                .doesNotContain("question-answer");
        assertThat(ticketTable(ticket)).last().asString().endsWith("| Sam | The person who asked");

        // Whoever holds the link reads the answer and writes back. The page says nothing about any customer.
        String link = String.valueOf(email.get("link"));
        assertThat(link).startsWith("/contact/question#");
        String secret = link.substring(link.indexOf('#') + 1);
        Answer theirs = stranger.post("/api/contact/question", "{\"link\": \"" + secret + "\"}");
        assertThat(theirs.status()).isEqualTo(200);
        assertThat(theirs.body()).doesNotContain("customerId").doesNotContain("717-555").doesNotContain("requestId")
                .doesNotContain("Okafor");
        assertThat(theirs.json()).containsEntry("status", "Answered").containsEntry("canSolve", true);
        assertThat(stranger.post("/api/contact/question", "{\"link\": \"not-the-link\"}").status()).isEqualTo(404);
        assertThat(stranger.post("/api/contact/question", "{}").status()).isEqualTo(404);
        Answer back = stranger.post("/api/contact/question/messages", "{\"link\": \"" + secret + "\", \"seen\": "
                + json(theirs.json().get("seen")) + ", \"text\": \"I am her neighbor.\"}");
        assertThat(back.json()).containsEntry("status", "New");
        Answer over = stranger.post("/api/contact/question/solved", "{\"link\": \"" + secret + "\", \"seen\": "
                + json(back.json().get("seen")) + "}");
        assertThat(over.json()).containsEntry("message", "We haven't answered yet. A team member will answer you on the next working day.");
        // A customer's own ticket has no page by link, even for someone who knows its secret.
        String mayasLink = jdbc.sql("select link from tickets where customer_id is not null").query(String.class).single();
        assertThat(stranger.post("/api/contact/question", "{\"link\": \"" + mayasLink + "\"}").status()).isEqualTo(404);
    }

    @Test
    void aDoubleClickOrTwoPeopleAtOnceNeverDoItTwice() throws Exception {
        // Two clicks on "Send" with the same page open one ticket.
        String body = "{\"requestId\": " + request + ", \"kind\": \"Question\", \"text\": " + json(HER_TICKET) + ", \"tickets\": 0}";
        Browser sameMaya = as("maya");
        ExecutorService two = Executors.newFixedThreadPool(2);
        try {
            Future<Answer> first = two.submit(() -> maya.post("/api/my/tickets", body));
            Future<Answer> second = two.submit(() -> sameMaya.post("/api/my/tickets", body));
            assertThat(List.of(first.get().status(), second.get().status())).containsExactlyInAnyOrder(200, 400);
        } finally {
            two.shutdown();
        }
        assertThat(count("tickets")).isEqualTo(1);
        long ticket = newestTicket();

        // Two specialists take it at the same moment: one has it.
        Browser lee = asPerson("Lee", "Morgan", "customer-support-specialist");
        String seen = seenOf(ticket);
        assertThat(sam.post("/api/service/tickets/" + ticket + "/take", "{\"seen\": " + seen + "}").status()).isEqualTo(200);
        assertThat(lee.post("/api/service/tickets/" + ticket + "/take", "{\"seen\": " + seen + "}").json())
                .containsEntry("message", "Sam Carter has this ticket already. Look at the page again.");
        // Lee can't answer Sam's ticket, until Lee takes it over.
        assertThat(answer(lee, ticket, "Hello").json()).containsEntry("message",
                "Sam Carter has this ticket. Take it over first, if they are away.");
        assertThat(list(page(lee, ticket).get("actions"))).containsExactly("take-over");

        // The same answer sent twice is saved once.
        String before = seenOf(ticket);
        String answer = "{\"seen\": " + before + ", \"text\": \"Open Living room, then Sensor.\"}";
        assertThat(sam.post("/api/service/tickets/" + ticket + "/answer", answer).status()).isEqualTo(200);
        assertThat(sam.post("/api/service/tickets/" + ticket + "/answer", answer).json())
                .containsEntry("message", "This ticket changed while you were looking at it. Look at it again.");
        assertThat(count("messages")).isEqualTo(2);
        assertThat(emails("ticket-answer")).isEqualTo(1);
        // And "This solved it" twice is one status.
        String hers = seenOf(ticket);
        String said = "{\"seen\": " + hers + ", \"text\": \"It works.\"}";
        assertThat(maya.post("/api/my/tickets/" + ticket + "/solved", said).status()).isEqualTo(200);
        assertThat(maya.post("/api/my/tickets/" + ticket + "/solved", said).status()).isEqualTo(400);
        assertThat(count("ticket_statuses where status = 'Solved'")).isEqualTo(1);
        assertThat(act(lee, ticket, "take-over", null).json()).containsEntry("message",
                "This ticket is solved. If the customer writes again, it is new again.");
    }

    @Test
    void someoneWhoIsAwayCanBeTakenOverFrom() throws Exception {
        long ticket = mayasTicket();
        assertThat(act(sam, ticket, "take", null).status()).isEqualTo(200);
        Browser lee = asPerson("Lee", "Morgan", "customer-support-specialist");

        assertThat(act(lee, ticket, "take-over", null).status()).isEqualTo(200);

        assertThat(page(lee, ticket)).containsEntry("yours", true).containsEntry("whoHasIt", "Lee Morgan");
        assertThat(answer(lee, ticket, "Hello Maya.").status()).isEqualTo(200);
        assertThat(historyOf("Took over a ticket from Sam Carter")).isEqualTo(1);
    }

    @Test
    void oneTicketHelpsTheNextCustomerSamTellsOperationsAndProductAndServices() throws Exception {
        long ticket = mayasTicket();
        answered(ticket, SAMS_ANSWER);
        assertThat(solved(maya, ticket, "It works. Thank you.").status()).isEqualTo(200);
        String happened = "The light went off while she read: the sensor saw no movement.";
        String whatWeDo = "From now on, Dana asks every customer: \"Where do you sit still?\" Those rooms get 30 minutes from the first day.";
        assertThat(act(sam, ticket, "lesson", "\"whatHappened\": \"\", \"whatWeDo\": \"x\"").json())
                .containsEntry("message", "Write what happened, in a sentence or two.");
        assertThat(act(sam, ticket, "lesson", "\"whatHappened\": \"x\"").json())
                .containsEntry("message", "Write what we do from now on.");

        Answer told = act(sam, ticket, "lesson", "\"whatHappened\": " + json(happened) + ", \"whatWeDo\": " + json(whatWeDo));

        assertThat(told.status()).isEqualTo(200);
        assertThat(row(told.json().get("lesson"))).containsEntry("whatWeDo", whatWeDo).containsEntry("toldBy", "Sam Carter");
        assertThat(list(told.json().get("actions"))).doesNotContain("lesson");
        assertThat(act(sam, ticket, "lesson", "\"whatHappened\": \"x\", \"whatWeDo\": \"y\"").json()).containsEntry("message",
                "Operations and Product and Services were told about this ticket already.");
        assertThatThrownBy(() -> jdbc.sql("update lessons set what_we_do = 'x'").update()).hasMessageContaining("never changed");

        // Both departments see it on their portals. They read what happened, not the customer's own words.
        Browser product = asPerson("Nora", "Hale", "services-specialist");
        for (Browser reader : List.of(dana, product)) {
            Map<String, Object> lesson = row(reader.get("/api/lessons").list().get(0));
            assertThat(lesson).containsEntry("whatHappened", happened).containsEntry("whatWeDo", whatWeDo)
                    .containsEntry("youMayTakeUp", true);
            assertThat(lesson.get("about")).isNull();
            assertThat(lesson.get("ticketId")).isNull();
        }
        Map<String, Object> forSam = row(sam.get("/api/lessons").list().get(0));
        assertThat(forSam).containsEntry("about", HER_TICKET).containsEntry("youMayTakeUp", false);
        long lesson = ((Number) forSam.get("id")).longValue();

        // Each department says once that it took the lesson up.
        Answer taken = dana.post("/api/lessons/" + lesson + "/taken-up", "{}");
        assertThat(taken.status()).isEqualTo(200);
        assertThat(row(taken.list().get(0))).containsEntry("youMayTakeUp", false);
        assertThat(row(list(row(taken.list().get(0)).get("takenUp")).get(0))).containsEntry("department", "Operations")
                .containsEntry("by", "Dana Brooks");
        assertThat(dana.post("/api/lessons/" + lesson + "/taken-up", "{}").json())
                .containsEntry("message", "Your department took this up already.");
        assertThat(product.post("/api/lessons/" + lesson + "/taken-up", "{}").status()).isEqualTo(200);
        assertThat(list(row(sam.get("/api/lessons").list().get(0)).get("takenUp"))).hasSize(2);
        assertThat(dana.post("/api/lessons/999/taken-up", "{}").status()).isEqualTo(404);
        // Customer Service tells, and doesn't take up. Other departments don't read the lessons.
        assertThat(sam.post("/api/lessons/" + lesson + "/taken-up", "{}").status()).isEqualTo(403);
        assertThat(as("sales-specialist").get("/api/lessons").status()).isEqualTo(403);
        assertThat(maya.get("/api/lessons").status()).isEqualTo(403);
        assertThat(historyOf("Tried to say a department took a lesson up, and was refused")).isEqualTo(1);
    }

    @Test
    void onlyTheCustomerSupportTeamWorksOnTicketsAndEveryRefusalIsInTheHistory() throws Exception {
        long ticket = mayasTicket();
        Browser kenji = as("customer-experience-specialist");
        Browser priya = as("sales-specialist");

        // All of Customer Service reads the tickets. Only the Customer support team answers them.
        assertThat(kenji.get("/api/service/tickets").status()).isEqualTo(200);
        assertThat(list(page(kenji, ticket).get("actions"))).isEmpty();
        for (String action : List.of("take", "take-over", "answer", "call", "to-operations", "refund", "lesson")) {
            assertThat(act(kenji, ticket, action, null).status()).isEqualTo(403);
            assertThat(act(maya, ticket, action, null).status()).isEqualTo(403);
        }
        assertThat(historyOf("Tried to answer a ticket, and was refused")).isEqualTo(2);
        assertThat(historyOf("Tried to ask for a refund in a ticket, and was refused")).isEqualTo(2);
        assertThat(historyOf("Tried to hand a ticket's problem to Operations, and was refused")).isEqualTo(2);
        for (Browser other : List.of(priya, maya, dana)) {
            assertThat(other.get("/api/service/tickets").status()).isEqualTo(403);
            assertThat(other.get("/api/service/tickets/" + ticket).status()).isEqualTo(403);
            assertThat(other.get("/api/service/packages").status()).isEqualTo(403);
            assertThat(other.get("/api/service/happy-answers").status()).isEqualTo(403);
        }
        assertThat(historyOf("Tried to see the tickets, and was refused")).isEqualTo(3);
        // Someone of ours has no customer's page.
        assertThat(sam.get("/api/my/help").status()).isEqualTo(403);
        assertThat(sam.post("/api/my/tickets", "{}").status()).isEqualTo(403);
        assertThat(sam.get("/api/service/tickets/999999").status()).isEqualTo(404);
        assertThat(count("ticket_statuses")).isEqualTo(1);
    }
}
