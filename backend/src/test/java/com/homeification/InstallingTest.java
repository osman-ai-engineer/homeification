package com.homeification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Step 6, the installation day: at the door, for each smart device, what can go wrong, and "Testing". */
class InstallingTest extends StepSixTestBase {

    private static final String THEIR_JOB = "Tried to work on the job of another installation specialist, and was refused";

    private Browser dana;
    private Browser maya;

    private void at(String state) throws Exception {
        startAt(state);
        dana = as("installation-specialist");
        maya = as("maya");
    }

    private Map<String, Object> room(Map<String, Object> job, String name) {
        return list(job.get("rooms")).stream().map(r -> row(r)).filter(r -> name.equals(r.get("name"))).findFirst()
                .orElseThrow();
    }

    private Map<String, Object> bought(Browser by, String key) throws Exception {
        return list(job(by, request).get("bought")).stream().map(b -> row(b)).filter(b -> key.equals(b.get("pieceKey")))
                .findFirst().orElseThrow();
    }

    private Answer hub() throws Exception {
        return mark(dana, request, "Living room", "hub", 1, null);
    }

    /** Marks everything the customer's list says belongs in each room, as the Job page offers it. */
    private void markEveryRoom() throws Exception {
        for (Object each : list(job(dana, request).get("rooms"))) {
            List<Object> suggested = list(row(each).get("suggested"));
            if (suggested.isEmpty()) {
                continue;
            }
            StringBuilder pieces = new StringBuilder();
            for (Object piece : suggested) {
                pieces.append(pieces.isEmpty() ? "" : ", ").append("{\"piece\": \"").append(row(piece).get("pieceKey"))
                        .append("\", \"howMany\": ").append(row(piece).get("howMany")).append(", \"controls\": ")
                        .append(json(row(piece).get("controls"))).append("}");
            }
            assertThat(onTheJob(dana, request, "pieces", "\"roomId\": " + row(each).get("id") + ", \"pieces\": ["
                    + pieces + "]").status()).isEqualTo(200);
        }
    }

    private long lastPayment() throws Exception {
        return ((Number) installing(maya, request).get("lastPaymentCents")).longValue();
    }

    private Answer answer(Browser customer, Object extraId, String body) throws Exception {
        return customer.post("/api/my/requests/" + request + "/extras/" + extraId + "/answer", body);
    }

    // ------------------------------------------------------------------ at the door

    @Test
    void theInstallationStartsOnItsDayAndOnlyByItsInstallationSpecialist() throws Exception {
        at("ready-to-install");
        // Thursday: the job is on Dana's list, and nothing can be done yet.
        Map<String, Object> listed = row(dana.get("/api/operations/jobs").list().get(0));
        assertThat(listed).containsEntry("customer", "Maya Okafor").containsEntry("day", TUESDAY)
                .containsEntry("yours", true).containsEntry("today", false).containsEntry("status", "Ready to install")
                .containsEntry("yourRole", "Installation specialist");
        assertThat(list(job(dana, request).get("actions"))).isEmpty();
        assertThat(onTheJob(dana, request, "start", null).json().get("message"))
                .isEqualTo("This installation is on Tuesday, January 26.");

        clock.setTo(january(26, 9, 0));
        assertThat(list(job(dana, request).get("actions"))).containsExactly("start", "nobody-home");
        // Another installation specialist reads the job, and can't work on it.
        Browser alder = asPerson("Alder", "Ashdown", "installation-specialist");
        assertThat(job(alder, request)).containsEntry("yours", false);
        assertThat(list(job(alder, request).get("actions"))).isEmpty();
        assertThat(alder.get("/api/operations/jobs").list()).isEmpty();
        assertThat(onTheJob(alder, request, "start", null).status()).isEqualTo(403);
        assertThat(historyOf(THEIR_JOB)).isEqualTo(1);
        // The one more team member is on the job, and doesn't run it.
        Browser birch = asPerson("Birch", "Dunmore", "installation-associate");
        assertThat(row(birch.get("/api/operations/jobs").list().get(0))).containsEntry("yours", false)
                .containsEntry("yourRole", "Installer");
        assertThat(onTheJob(birch, request, "start", null).status()).isEqualTo(403);
        assertThat(onTheJob(as("installation-manager"), request, "start", null).status()).isEqualTo(403);
        assertThat(onTheJob(as("project-specialist"), request, "start", null).status()).isEqualTo(403);
        assertThat(as("sales-specialist").get("/api/operations/jobs").status()).isEqualTo(403);
        assertThat(as("sales-specialist").get("/api/operations/jobs/" + request).status()).isEqualTo(403);
        assertThat(statusOf(request)).isEqualTo("Ready to install");
        String before = jobSeen(request);

        Answer started = onTheJob(dana, request, "start", null);

        assertThat(started.status()).isEqualTo(200);
        assertThat(nowOf(as("project-specialist"), mayasCustomerId()))
                .isEqualTo("Installing | Dana Brooks, Installation specialist | Operations");
        assertThat(list(started.json().get("actions")))
                .containsExactly("pieces", "extra", "unsafe-outlet", "hub-moved", "note", "finish");
        assertThat(list(started.json().get("never"))).hasSize(3);
        assertThat(started.json().get("never").toString()).contains("never do electrical wiring")
                .contains("never ask the customer for their password").contains("not cameras");
        // A second click with what the page showed before starts nothing twice.
        Answer again = dana.post("/api/operations/jobs/" + request + "/start", "{\"seen\": " + before + "}");
        assertThat(again.status()).isEqualTo(400);
        assertThat(jdbc.sql("select count(*) from statuses where status = 'Installing'").query(Long.class).single())
                .isEqualTo(1);
        // Her page says so.
        assertThat(myRequest(maya, request)).containsEntry("status", "Installing");
    }

    @Test
    void whenNobodyIsHomeTheCallAndTheWaitAreRecordedAndTheCustomerPicksANewDay() throws Exception {
        at("ready-to-install");
        clock.setTo(january(26, 9, 20));
        long calls = count("calls");
        long payments = count("payments");
        assertThat(onTheJob(dana, request, "nobody-home", "\"called\": true, \"waited\": false").json().get("message"))
                .isEqualTo("First call the customer and wait 15 minutes. Then tick both boxes.");
        assertThat(onTheJob(dana, request, "nobody-home", null).status()).isEqualTo(400);

        Answer recorded = onTheJob(dana, request, "nobody-home", "\"called\": true, \"waited\": true");

        assertThat(recorded.status()).isEqualTo(200);
        assertThat(count("calls")).isEqualTo(calls + 1);
        assertThat(jdbc.sql("select about from calls order by id desc limit 1").query(String.class).single())
                .isEqualTo("Nobody was home for the installation. Waited 15 minutes.");
        assertThat(list(recorded.json().get("actions"))).isEmpty();
        assertThat(onTheJob(dana, request, "start", null).json().get("message"))
                .isEqualTo("The customer picks a new day for this installation.");
        assertThat(email("nobody-home").get("body")).asString().contains("We called you, and waited 15 minutes.")
                .contains("Please pick a new day on your page. It costs nothing.");
        Map<String, Object> hers = installing(maya, request);
        // Nobody was home: the new day is free, and the money is not given back for that.
        assertThat(hers).containsEntry("mayMove", true).containsEntry("moneyBack", false)
                .containsEntry("moveWhy", "Nobody was home on Tuesday, January 26");
        assertThat(list(hers.get("days"))).doesNotContain(TUESDAY).isNotEmpty();
        Map<String, Object> page = project(as("project-specialist"), request);
        assertThat(page).containsEntry("due", "Wait for the customer to pick a new day");
        assertThat(row(list(page.get("issues")).get(0))).containsEntry("what", "Nobody was home on Tuesday, January 26.")
                .containsEntry("addedBy", "Dana Brooks");

        String day = (String) list(hers.get("days")).get(1);
        assertThat(maya.post("/api/my/requests/" + request + "/new-day", "{\"day\": \"" + day + "\"}").status())
                .isEqualTo(200);

        assertThat(installationDay(request)).isEqualTo(day);
        assertThat(count("payments")).isEqualTo(payments);
        assertThat(email("new-day").get("body")).asString().contains("It cost nothing to move it.");
        assertThat(installing(maya, request)).containsEntry("mayMove", false).containsEntry("day", day);
        // A day is picked once: the second try is refused.
        assertThat(maya.post("/api/my/requests/" + request + "/new-day", "{\"day\": \"" + day + "\"}").status())
                .isEqualTo(400);
        // The team is chosen again for the new day.
        assertThat(list(installing(maya, request).get("whoComes"))).isEmpty();
        assertThat(dana.get("/api/operations/jobs").list()).isEmpty();
    }

    // ------------------------------------------------------------------ one smart device at a time

    @Test
    void theHubComesFirstAndNothingMoreIsMarkedThanTheCustomerBought() throws Exception {
        at("installing");
        assertThat(mark(dana, request, "Kitchen", "plug-inside", 1, "Coffee machine").json().get("message"))
                .isEqualTo("Start with the hub. Every other smart device talks to it.");
        assertThat(count("pieces")).isZero();

        Answer hub = hub();

        assertThat(hub.status()).isEqualTo(200);
        long livingRoom = roomId(request, "Living room");
        assertThat(((Number) hub.json().get("hubRoomId")).longValue()).isEqualTo(livingRoom);
        Map<String, Object> marked = row(list(room(hub.json(), "Living room").get("installed")).get(0));
        assertThat(marked).containsEntry("pieceKey", "hub").containsEntry("controls", "Every smart device in the home")
                .containsEntry("installedBy", "Dana Brooks").containsEntry("room", "Living room");
        // Maya bought one hub, 20 and 2 plugs, 40 bulbs and 12 sensors, each with its switch cover.
        assertThat(list(hub.json().get("bought")).stream().map(b -> row(b).get("pieceKey") + " " + row(b).get("howMany")
                + " " + row(b).get("installed"))).containsExactlyInAnyOrder("hub 1 1", "plug-inside 20 0",
                        "plug-outside 2 0", "bulb 40 0", "sensor 12 0", "switch-cover 12 0");
        assertThat(hub().json().get("message")).asString().contains("bought 1 of").contains("That leaves 0.");
        assertThat(mark(dana, request, "Kitchen", "bulb", 41, "The lights").json().get("message")).asString()
                .contains("bought 40 of").contains("That leaves 40.");
        assertThat(mark(dana, request, "Kitchen", "bulb", 0, "The lights").status()).isEqualTo(400);
        assertThat(mark(dana, request, "Kitchen", "bulb", 2, " ").json().get("message")).asString()
                .startsWith("Write what");
        assertThat(mark(dana, request, "Kitchen", "camera", 1, "The door").json().get("message"))
                .isEqualTo("The customer didn't buy this smart device. Offer it as an extra first.");
        assertThat(mark(dana, request, "Kitchen", "installation", 1, "The home").status()).isEqualTo(400);
        assertThat(mark(dana, request, "Kitchen", "bulb", 2, "x".repeat(201)).status()).isEqualTo(400);
        assertThat(onTheJob(dana, request, "pieces", "\"roomId\": 999999, \"pieces\": [{\"piece\": \"bulb\", "
                + "\"howMany\": 1, \"controls\": \"The lights\"}]").json().get("message"))
                .isEqualTo("Choose a room of this home.");
        assertThat(onTheJob(dana, request, "pieces", "\"roomId\": " + roomId(request, "Kitchen") + ", \"pieces\": []")
                .status()).isEqualTo(400);
        assertThat(count("pieces")).isEqualTo(1);

        // A very long name of what it controls is kept as typed, up to 200 letters.
        assertThat(mark(dana, request, "Kitchen", "bulb", 2, "y".repeat(200)).status()).isEqualTo(200);
        assertThat(bought(dana, "bulb")).containsEntry("installed", 2);
    }

    @Test
    void aDoubleClickOrTwoPeopleAtOnceNeverInstallATwice() throws Exception {
        at("installing");
        hub();
        String seen = jobSeen(request);
        String body = "{\"seen\": " + seen + ", \"roomId\": " + roomId(request, "Kitchen")
                + ", \"pieces\": [{\"piece\": \"plug-inside\", \"howMany\": 1, \"controls\": \"Coffee machine\"}]}";

        Answer first = dana.post("/api/operations/jobs/" + request + "/pieces", body);
        Answer second = as("installation-specialist").post("/api/operations/jobs/" + request + "/pieces", body);

        assertThat(first.status()).isEqualTo(200);
        assertThat(second.status()).isEqualTo(400);
        assertThat(second.json().get("message")).asString().contains("changed");
        assertThat(count("pieces")).isEqualTo(2);
        assertThat(bought(dana, "plug-inside")).containsEntry("installed", 1);

        // A mark made by mistake is taken back, once. The row stays.
        Object piece = row(list(room(job(dana, request), "Kitchen").get("installed")).get(0)).get("id");
        String before = jobSeen(request);
        String takeBack = "/api/operations/jobs/" + request + "/pieces/" + piece + "/take-back";
        assertThat(dana.post(takeBack, "{\"seen\": " + before + "}").status()).isEqualTo(200);
        assertThat(dana.post(takeBack, "{\"seen\": " + before + "}").status()).isEqualTo(400);
        assertThat(onTheJob(dana, request, "pieces/" + piece + "/take-back", null).status()).isEqualTo(404);
        assertThat(onTheJob(dana, request, "pieces/999999/take-back", null).status()).isEqualTo(404);
        assertThat(count("pieces")).isEqualTo(2);
        assertThat(bought(dana, "plug-inside")).containsEntry("installed", 0);
    }

    @Test
    void anotherInstallationSpecialistCantMarkThisJob() throws Exception {
        at("installing");
        hub();
        Browser alder = asPerson("Alder", "Ashdown", "installation-specialist");

        assertThat(mark(alder, request, "Kitchen", "plug-inside", 1, "Coffee machine").status()).isEqualTo(403);
        assertThat(onTheJob(alder, request, "finish", null).status()).isEqualTo(403);
        assertThat(onTheJob(alder, request, "extras", "\"pieceId\": " + piece("sensor") + ", \"howMany\": 1").status())
                .isEqualTo(403);
        assertThat(onTheJob(alder, request, "unsafe-outlet", "\"roomId\": 1, \"controls\": \"TV\", \"what\": \"hot\"")
                .status()).isEqualTo(403);
        assertThat(onTheJob(alder, request, "hub-moved", "\"roomId\": 1").status()).isEqualTo(403);
        assertThat(onTheJob(alder, request, "note", "\"text\": \"Hello\"").status()).isEqualTo(403);

        assertThat(historyOf(THEIR_JOB)).isEqualTo(6);
        assertThat(count("pieces")).isEqualTo(1);
        assertThat(count("extras")).isZero();
        assertThat(statusOf(request)).isEqualTo("Installing");
        // A job that doesn't exist is not found, whoever asks.
        assertThat(dana.get("/api/operations/jobs/999999").status()).isEqualTo(404);
        assertThat(onTheJob(dana, 999999, "finish", null).status()).isIn(400, 404);
    }

    @Test
    void theInstallationIsFinishedOnlyWhenEveryPieceIsMarkedAndThenMayaGetsHerList() throws Exception {
        at("installing");
        assertThat(onTheJob(dana, request, "finish", null).json().get("message")).asString()
                .startsWith("Not every smart device is marked yet: 20 x ").endsWith("1 x Hub.");
        hub();
        assertThat(job(dana, request).get("whyNotFinish")).asString().contains("20 x ").contains("40 x ");
        // While we install, her list is not on her page yet.
        assertThat(list(installing(maya, request).get("toTry"))).isEmpty();

        markEveryRoom();

        assertThat(job(dana, request).get("whyNotFinish")).isNull();
        assertThat(jdbc.sql("select sum(how_many) from pieces where removed_at is null").query(Long.class).single())
                .isEqualTo(87);
        String before = jobSeen(request);
        Answer finished = dana.post("/api/operations/jobs/" + request + "/finish", "{\"seen\": " + before + "}");
        assertThat(finished.status()).isEqualTo(200);
        assertThat(dana.post("/api/operations/jobs/" + request + "/finish", "{\"seen\": " + before + "}").status())
                .isEqualTo(400);

        assertThat(count("history where what like 'Marked 1 smart device as installed in the %'")).isPositive();
        assertThat(count("history where what = 'Finished the installation: 87 smart devices'")).isPositive();

        assertThat(nowOf(as("project-specialist"), mayasCustomerId()))
                .isEqualTo("Testing | Dana Brooks, Installation specialist | Maya");
        // Nothing more is installed. From here on Dana can only call about the list, or go through it with her.
        assertThat(list(finished.json().get("actions"))).containsExactly("call", "answers");
        assertThat(mark(dana, request, "Kitchen", "bulb", 1, "The lights").status()).isEqualTo(400);
        assertThat(emails("test-list")).isEqualTo(1);
        assertThat(email("test-list").get("subject")).isEqualTo("Everything is installed. Try these this evening");
        // Her list is built from what she wanted, and she only reads it.
        Map<String, Object> hers = installing(maya, request);
        List<Object> wants = list(row(mayasRequest(as("sales-specialist")).get("requirements")).get("wants"));
        assertThat(list(hers.get("toTry"))).hasSameSizeAs(wants).isNotEmpty();
        for (Object want : list(hers.get("toTry"))) {
            assertThat(email("test-list").get("body")).asString().contains(row(want).get("howToTry").toString());
        }
        assertThat(list(hers.get("pieces")).stream().mapToInt(p -> ((Number) row(p).get("howMany")).intValue()).sum())
                .isEqualTo(87);
        assertThat(myRequest(maya, request)).containsEntry("status", "Testing");
        assertThat(project(as("project-specialist"), request)).containsEntry("due", "Wait for the customer to test everything");
    }

    // ------------------------------------------------------------------ what can go wrong in the home

    @Test
    void anExtraIsAddedOnlyWhenTheCustomerSaysYesInWriting() throws Exception {
        at("installing");
        hub();
        long before = lastPayment();
        long sensor = jdbc.sql("select price_cents from price_guide where key = 'sensor'").query(Long.class).single();
        assertThat(onTheJob(dana, request, "extras", "\"pieceId\": " + piece("hub") + ", \"howMany\": 1").json()
                .get("message")).isEqualTo("Choose a smart device from the price guide.");
        assertThat(onTheJob(dana, request, "extras", "\"pieceId\": " + piece("installation") + ", \"howMany\": 1")
                .status()).isEqualTo(400);
        assertThat(onTheJob(dana, request, "extras", "\"pieceId\": " + piece("sensor") + ", \"howMany\": 0").json()
                .get("message")).isEqualTo("Type how many, from 1 to 100.");
        assertThat(onTheJob(dana, request, "extras", "\"pieceId\": " + piece("sensor") + ", \"howMany\": 101").status())
                .isEqualTo(400);

        Answer offered = onTheJob(dana, request, "extras", "\"pieceId\": " + piece("sensor") + ", \"howMany\": 1");

        assertThat(offered.status()).isEqualTo(200);
        // Offered is not added: the cost is shown, and nothing changes yet.
        Map<String, Object> extra = row(list(installing(maya, request).get("extras")).get(0));
        assertThat(extra).containsEntry("kind", "Added").containsEntry("howMany", 1)
                .containsEntry("offeredBy", "Dana Brooks");
        assertThat(((Number) extra.get("totalCents")).longValue()).isEqualTo(sensor);
        assertThat(extra.get("answer")).isNull();
        assertThat(lastPayment()).isEqualTo(before);
        assertThat(bought(dana, "sensor")).containsEntry("howMany", 12);
        assertThat(email("extra").get("body")).asString().contains("only if you say yes in writing");
        assertThat(onTheJob(dana, request, "finish", null).json().get("message"))
                .isEqualTo("The customer hasn't answered the extra yet. They say yes or no on their own page.");

        // A yes without a signature adds nothing.
        Object id = extra.get("id");
        assertThat(answer(maya, id, "{\"yes\": true}").json().get("message"))
                .isEqualTo("To say yes, sign: draw your signature, or type your name.");
        assertThat(answer(maya, id, "{\"yes\": true, \"typedName\": \"  \", \"drawn\": \"\"}").status()).isEqualTo(400);
        assertThat(answer(maya, id, "{}").json().get("message")).isEqualTo("Choose yes or no.");
        // A typed name is her own name.
        assertThat(answer(maya, id, "{\"yes\": true, \"typedName\": \"M\"}").status()).isEqualTo(400);
        assertThat(answer(maya, id, "{\"yes\": true, \"typedName\": \"Jordan Lee\"}").json().get("message"))
                .isEqualTo("Type your own name to sign: Maya Okafor. Or draw your signature.");
        assertThat(lastPayment()).isEqualTo(before);
        // Nobody else answers for her: not our own people, not another customer.
        assertThat(answer(dana, id, "{\"yes\": true, \"typedName\": \"Maya Okafor\"}").status()).isEqualTo(403);
        assertThat(answer(as("sales-specialist"), id, "{\"yes\": true, \"typedName\": \"Maya Okafor\"}").status())
                .isEqualTo(403);
        // The database refuses a yes without a signature too.
        assertThatThrownBy(() -> jdbc.sql("update extras set answer = 'Yes', answered_at = now()").update())
                .hasMessageContaining("extras_yes_is_signed");

        Answer yes = answer(maya, id, "{\"yes\": true, \"typedName\": \"Maya Okafor\", \"drawn\": \"" + drawn() + "\"}");

        assertThat(yes.status()).isEqualTo(200);
        assertThat(lastPayment()).isEqualTo(before + sensor);
        Map<String, Object> answered = row(list(installing(maya, request).get("extras")).get(0));
        assertThat(answered).containsEntry("answer", "Yes").containsEntry("signedName", "Maya Okafor");
        assertThat(answered.get("signatureImage")).asString().startsWith("data:image/png;base64,");
        // A sensor comes with its switch cover, and both are now to install.
        assertThat(bought(dana, "sensor")).containsEntry("howMany", 13);
        assertThat(bought(dana, "switch-cover")).containsEntry("howMany", 13);
        assertThat(answer(maya, id, "{\"yes\": false}").json().get("message"))
                .isEqualTo("You answered this already. Look at your page again.");
        assertThatThrownBy(() -> jdbc.sql("update extras set answer = 'No', signed_name = null").update())
                .isInstanceOf(Exception.class);
        assertThat(count("history where what like 'Said yes in writing to an extra: 1 x %'")).isEqualTo(1);

        // She can also say no: then nothing is added.
        onTheJob(dana, request, "extras", "\"pieceId\": " + piece("bulb") + ", \"howMany\": 3");
        Object second = row(list(installing(maya, request).get("extras")).get(1)).get("id");
        assertThat(answer(maya, second, "{\"yes\": false}").status()).isEqualTo(200);
        assertThat(lastPayment()).isEqualTo(before + sensor);
        assertThat(bought(dana, "bulb")).containsEntry("howMany", 40);
        assertThat(answer(maya, 999999, "{\"yes\": false}").status()).isEqualTo(404);
        // The record shows both, with her signature on the yes.
        List<Object> onRecord = list(row(mayasRequest(as("project-specialist")).get("project")).get("extras"));
        assertThat(onRecord.stream().map(e -> row(e).get("piece") + " " + row(e).get("answer")).toList()).hasSize(2)
                .anyMatch(text -> text.endsWith(" Yes")).anyMatch(text -> text.endsWith(" No"));
    }

    @Test
    void anotherCustomerNeverSeesOrAnswersMayasInstallation() throws Exception {
        at("installing");
        hub();
        onTheJob(dana, request, "extras", "\"pieceId\": " + piece("sensor") + ", \"howMany\": 1");
        Object id = row(list(installing(maya, request).get("extras")).get(0)).get("id");
        Browser jordan = jordanWithAPrice("9 Sample Road, 17011");

        assertThat(answer(jordan, id, "{\"yes\": true, \"typedName\": \"Jordan Lee\"}").status()).isEqualTo(404);
        assertThat(jordan.post("/api/my/requests/" + jordansRequestId() + "/extras/" + id + "/answer",
                "{\"yes\": true, \"typedName\": \"Jordan Lee\"}").status()).isEqualTo(404);
        assertThat(jordan.post("/api/my/requests/" + request + "/new-day", "{\"day\": \"2027-02-02\"}").status())
                .isEqualTo(404);
        assertThat(jordan.post("/api/my/requests/" + jordansRequestId() + "/new-day", "{\"day\": \"2027-02-02\"}")
                .status()).isEqualTo(400);
        assertThat(jordan.get("/api/operations/jobs/" + request).status()).isEqualTo(403);
        assertThat(jordan.get("/api/projects/" + request).status()).isEqualTo(403);
        // Her own request has no installation yet.
        assertThat(myRequest(jordan, jordansRequestId()).get("installing")).isNull();
        assertThat(row(list(installing(maya, request).get("extras")).get(0)).get("answer")).isNull();
    }

    @Test
    void anOutletThatIsLooseOrHotIsNotUsedAndItsPlugComesOffTheLastPayment() throws Exception {
        at("installing");
        hub();
        long before = lastPayment();
        long plug = jdbc.sql("select price_cents from price_guide where key = 'plug-inside'").query(Long.class).single();
        String kitchen = "\"roomId\": " + roomId(request, "Kitchen");
        assertThat(onTheJob(dana, request, "unsafe-outlet", kitchen + ", \"controls\": \"\", \"what\": \"hot\"").json()
                .get("message")).isEqualTo("Write what the plug was for, such as \"Heater\".");
        assertThat(onTheJob(dana, request, "unsafe-outlet", kitchen + ", \"controls\": \"Coffee machine\"").json()
                .get("message")).isEqualTo("Write what is wrong with the outlet, such as \"loose\" or \"hot\".");

        Answer answer = onTheJob(dana, request, "unsafe-outlet", kitchen + ", \"controls\": \"Coffee machine\", \"what\": \"hot\"");

        assertThat(answer.status()).isEqualTo(200);
        assertThat(lastPayment()).isEqualTo(before - plug);
        assertThat(bought(dana, "plug-inside")).containsEntry("howMany", 19);
        Map<String, Object> takenOut = row(list(installing(maya, request).get("extras")).get(0));
        assertThat(takenOut).containsEntry("kind", "Taken out")
                .containsEntry("why", "The outlet for the Coffee machine in the Kitchen is hot.");
        assertThat(email("unsafe-outlet").get("body")).asString().contains("We did not use it.")
                .contains("please call a licensed electrician").contains("comes off your last payment");
        Map<String, Object> page = project(as("project-specialist"), request);
        assertThat(row(list(page.get("issues")).get(0))).containsEntry("kind", "Problem").containsEntry("state", "Open")
                .containsEntry("what", "The outlet for the Coffee machine in the Kitchen is hot. We did not use it.");
        assertThat(jdbc.sql("select count(*) from notes where note like '%told the customer to call a licensed electrician%'")
                .query(Long.class).single()).isEqualTo(1);
        // There is nothing for her to answer: it is not an extra.
        assertThat(answer(maya, takenOut.get("id"), "{\"yes\": false}").status()).isEqualTo(404);

        // With one plug less to install, the installation can still be finished.
        markEveryRoom();
        assertThat(bought(dana, "plug-inside")).containsEntry("installed", 19);
        assertThat(job(dana, request).get("whyNotFinish")).isNull();
        assertThat(onTheJob(dana, request, "finish", null).status()).isEqualTo(200);
    }

    @Test
    void whenARoomIsTooFarFromTheHubANoteSaysTheHubWasMoved() throws Exception {
        at("installing");
        assertThat(onTheJob(dana, request, "hub-moved", "\"roomId\": " + roomId(request, "Kitchen")).json().get("message"))
                .isEqualTo("The hub isn't installed yet.");
        hub();
        assertThat(onTheJob(dana, request, "hub-moved", "\"roomId\": " + roomId(request, "Living room")).json()
                .get("message")).isEqualTo("The hub is in the Living room already.");

        Answer moved = onTheJob(dana, request, "hub-moved", "\"roomId\": " + roomId(request, "Kitchen")
                + ", \"why\": \"The garage was too far from it\"");

        assertThat(moved.status()).isEqualTo(200);
        assertThat(((Number) moved.json().get("hubRoomId")).longValue()).isEqualTo(roomId(request, "Kitchen"));
        assertThat(bought(dana, "hub")).containsEntry("installed", 1);
        assertThat(jdbc.sql("select removed_why from pieces where removed_at is not null").query(String.class).single())
                .isEqualTo("Moved to the Kitchen");
        assertThat(jdbc.sql("select count(*) from notes where note = "
                + "'The hub was moved from the Living room to the Kitchen: The garage was too far from it.'")
                .query(Long.class).single()).isEqualTo(1);
    }

    @Test
    void aNoteAboutTheJobGoesOnTheRecord() throws Exception {
        at("installing");
        assertThat(onTheJob(dana, request, "note", "\"text\": \" \"").json().get("message")).isEqualTo("Write the note first.");
        assertThat(onTheJob(dana, request, "note", "\"text\": \"" + "n".repeat(1001) + "\"").status()).isEqualTo(400);

        assertThat(onTheJob(dana, request, "note", "\"text\": \"Set up Goodnight.\"").status()).isEqualTo(200);

        assertThat(jdbc.sql("select count(*) from notes where note = 'Set up Goodnight.'").query(Long.class).single())
                .isEqualTo(1);
    }

    @Test
    void aDoubleClickWritesANoteOnce() throws Exception {
        at("installing");
        String note = "{\"seen\": " + json(job(dana, request).get("seen")) + ", \"text\": \"Set up Goodnight.\"}";

        assertThat(dana.post("/api/operations/jobs/" + request + "/note", note).status()).isEqualTo(200);
        assertThat(dana.post("/api/operations/jobs/" + request + "/note", note).status()).isEqualTo(400);

        assertThat(count("notes where note = 'Set up Goodnight.'")).isEqualTo(1);
    }

    @Test
    void anEmptyLineAmongTheSmartDevicesIsRefusedAndNotAnError() throws Exception {
        at("installing");

        Answer answer = onTheJob(dana, request, "pieces", "\"roomId\": " + roomId(request, "Kitchen") + ", \"pieces\": [null]");

        assertThat(answer.status()).isEqualTo(400);
        assertThat(answer.json()).containsEntry("message", "Tick at least one smart device.");
    }

    /** Jordan bought only a hub. A plug they added later can be taken out like one of the quote. */
    @Test
    void aPlugThatWasOnlyAddedAsAnExtraComesOffTooWhenItsOutletIsNotSafe() throws Exception {
        at("ready-to-install");
        clock.setTo(january(15, 12, 0));
        Browser jordan = jordanWithAPrice("9 Sample Road, 17011");
        long jordans = jordansRequestId();
        assertThat(sign(jordan, jordans, "2027-01-27", true).status()).isEqualTo(200);
        clock.setTo(january(21, 15, 0));
        Browser elena = as("project-specialist");
        assertThat(act(elena, jordans, "take", null).status()).isEqualTo(200);
        scheduled(elena, jordans);
        assertThat(chooseTeam(as("installation-manager"), jordans, DANA, BIRCH).status()).isEqualTo(200);
        clock.setTo(january(27, 9, 0));
        assertThat(onTheJob(dana, jordans, "start", null).status()).isEqualTo(200);
        assertThat(mark(dana, jordans, "Living room", "hub", 1, null).status()).isEqualTo(200);
        Object before = installing(jordan, jordans).get("lastPaymentCents");
        onTheJob(dana, jordans, "extras", "\"pieceId\": " + piece("plug-inside") + ", \"howMany\": 1");
        Object extra = row(list(installing(jordan, jordans).get("extras")).get(0)).get("id");
        assertThat(jordan.post("/api/my/requests/" + jordans + "/extras/" + extra + "/answer",
                "{\"yes\": true, \"typedName\": \"Jordan Lee\"}").status()).isEqualTo(200);

        Answer unsafe = onTheJob(dana, jordans, "unsafe-outlet", "\"roomId\": " + roomId(jordans, "Living room")
                + ", \"controls\": \"Lamp\", \"what\": \"loose\"");

        assertThat(unsafe.status()).isEqualTo(200);
        assertThat(installing(jordan, jordans)).containsEntry("lastPaymentCents", before);
        assertThat(onTheJob(dana, jordans, "finish", null).status()).isEqualTo(200);
    }

    // ------------------------------------------------------------------ the day we keep after a failed payment

    /** On Tuesday the first day a new customer can pick is a day later than on Monday. */
    @Test
    void theDayWeKeepFor24HoursIsStillTheirsTheNextDay() throws Exception {
        at("quote-sent");
        clock.setTo(january(18, 10, 0));
        assertThat(sign(maya, request, "2027-01-25", false).json().get("message")).asString()
                .contains("We keep your day for 24 hours.");
        assertThat(statusOf(request)).isEqualTo("Quote sent");

        clock.setTo(january(19, 9, 0));

        assertThat(list(row(myRequest(maya, request).get("signing")).get("days"))).contains("2027-01-25");
        assertThat(sign(maya, request, "2027-01-25", true).status()).isEqualTo(200);
        assertThat(statusOf(request)).isEqualTo("Signed and paid");
        assertThat(installationDay(request)).isEqualTo("2027-01-25");
    }
}
