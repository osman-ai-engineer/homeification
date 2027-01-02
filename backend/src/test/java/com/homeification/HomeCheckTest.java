package com.homeification;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Step 4, the home check: the guide, the customer's list and photos, and what a sales specialist does with them. */
class HomeCheckTest extends StepFourTestBase {

    private Browser maya;
    private Browser priya;

    @BeforeEach
    void mayaHasTheLink() throws Exception {
        startAt("waiting-for-photos");
        maya = as("maya");
        priya = as("sales-specialist");
    }

    private Answer sendList(Browser customer, long requestId) throws Exception {
        return customer.post("/api/my/requests/" + requestId + "/send-list", roomsWith(requestId, 2, 1));
    }

    private void mayaSendsHerList() throws Exception {
        assertThat(send(maya, request, "Outlet", roomId(request, "Kitchen"), png("kitchen.png")).status()).isEqualTo(200);
        assertThat(send(maya, request, "Light socket", null, png("light.png")).status()).isEqualTo(200);
        assertThat(sendList(maya, request).status()).isEqualTo(200);
    }

    // ------------------------------------------------------------------ the guide

    @Test
    void anyoneReadsTheGuideAndItIsTheJourneysSixSteps() throws Exception {
        Answer answer = browser().get("/api/home-check-guide");
        assertThat(answer.status()).isEqualTo(200);
        List<Object> steps = list(answer.json().get("steps"));
        assertThat(steps.stream().map(step -> row(step).get("position") + ". " + row(step).get("whatToDo"))).containsExactly(
                "1. Go from room to room. Count the outlets and the lights.",
                "2. Write down what is plugged into each outlet.",
                "3. Take one photo of each kind of wall outlet, and one of each kind of light socket with the light off.",
                "4. Only take photos from the outside. Don't open or unscrew anything.",
                "5. If an outlet is burnt, broken or hot, stop using it and call us.",
                "6. Send us your list and photos.");
        assertThat(row(steps.get(2)).get("whatToPhotograph"))
                .isEqualTo("One of each kind of wall outlet, and one of each kind of light socket");
    }

    @Test
    void theServicesTeamChangesTheGuideAndStartingOverPutsItBack() throws Exception {
        Browser services = asPerson("Nora", "Hale", "services-specialist");
        Answer added = services.post("/api/product/home-check-guide",
                "{\"whatToDo\": \"  Count the smoke alarms too.  \", \"whatToPhotograph\": \"\"}");
        assertThat(added.status()).isEqualTo(200);
        List<Object> steps = list(added.json().get("steps"));
        assertThat(steps).hasSize(7);
        Map<String, Object> seventh = row(steps.get(6));
        assertThat(seventh).containsEntry("position", 7).containsEntry("whatToDo", "Count the smoke alarms too.")
                .containsEntry("whatToPhotograph", null);

        // It moves to the first place, and the others are numbered again.
        Answer moved = services.post("/api/product/home-check-guide/" + seventh.get("id"),
                "{\"whatToDo\": \"Count the smoke alarms.\", \"whatToPhotograph\": \"One smoke alarm\", \"position\": 1}");
        assertThat(moved.status()).isEqualTo(200);
        assertThat(list(moved.json().get("steps")).stream().map(step -> row(step).get("position") + ". " + row(step).get("whatToDo"))
                .limit(2)).containsExactly("1. Count the smoke alarms.", "2. Go from room to room. Count the outlets and the lights.");
        assertThat(browser().get("/api/home-check-guide").body()).contains("Count the smoke alarms.", "One smoke alarm");

        assertThat(services.post("/api/product/home-check-guide/" + seventh.get("id"),
                "{\"whatToDo\": \"x\", \"position\": 9}").json()).containsEntry("message", "Choose a place from 1 to 7.");
        assertThat(services.post("/api/product/home-check-guide", "{\"whatToDo\": \"   \"}").status()).isEqualTo(400);
        assertThat(services.post("/api/product/home-check-guide/999", "{\"whatToDo\": \"x\"}").status()).isEqualTo(404);

        assertThat(services.delete("/api/product/home-check-guide/" + seventh.get("id")).status()).isEqualTo(200);
        assertThat(list(browser().get("/api/home-check-guide").json().get("steps"))).hasSize(6);
        assertThat(historyOf("Took a step out of the home-check guide: Count the smoke alarms.")).isEqualTo(1);

        services.post("/api/product/home-check-guide", "{\"whatToDo\": \"Something new.\"}");
        startOver();
        assertThat(list(browser().get("/api/home-check-guide").json().get("steps"))).hasSize(6);
        assertThat(browser().get("/api/home-check-guide").body()).doesNotContain("Something new.");
    }

    @Test
    void onlyTheRolesThatKeepTheGuideChangeIt() throws Exception {
        int first = jdbc.sql("select id from home_check_guide where position = 1").query(Integer.class).single();
        // A sales specialist, a customer, and Product and Services' other team are all refused.
        for (Browser other : List.of(priya, maya, asPerson("Theo", "Brandt", "tangible-products-specialist"))) {
            assertThat(other.post("/api/product/home-check-guide", "{\"whatToDo\": \"Open the outlet.\"}").status()).isEqualTo(403);
            assertThat(other.post("/api/product/home-check-guide/" + first, "{\"whatToDo\": \"Open the outlet.\"}").status())
                    .isEqualTo(403);
            assertThat(other.delete("/api/product/home-check-guide/" + first).status()).isEqualTo(403);
        }
        assertThat(browser().post("/api/product/home-check-guide", "{\"whatToDo\": \"x\"}").status()).isIn(401, 403);
        assertThat(count("home_check_guide")).isEqualTo(6);
        assertThat(jdbc.sql("""
                select count(*) from history
                where who = 'Priya Raman' and what = 'Tried to change the home-check guide, and was refused'
                """).query(Long.class).single()).isEqualTo(1);
    }

    // ------------------------------------------------------------------ the customer's list

    @Test
    void mayasPageHasHerRoomsFromTheFirstCallReadyToCount() throws Exception {
        Map<String, Object> check = row(myRequest(maya, request).get("homeCheck"));
        List<Object> rooms = list(check.get("rooms"));
        assertThat(rooms).hasSize(14);
        assertThat(row(rooms.get(0))).containsEntry("name", "Bedroom 1").containsEntry("outside", false)
                .containsEntry("outlets", null).containsEntry("lights", null).containsEntry("added", false);
        assertThat(row(rooms.get(13))).containsEntry("name", "Backyard").containsEntry("outside", true);
        assertThat(check).containsEntry("rents", false).containsEntry("outletsInside", 0).containsEntry("outletsOutside", 0);
        assertThat(list(check.get("photos"))).isEmpty();
    }

    @Test
    void mayaSavesHerListForLaterAddsARoomAndTakesItOutAgain() throws Exception {
        long kitchen = roomId(request, "Kitchen");
        String rooms = roomsWith(request, 3, 2);
        String withLaundry = rooms.substring(0, rooms.length() - 2)
                + ", {\"name\": \"  Laundry   room \", \"outside\": false, \"outlets\": 4, \"lights\": 1, "
                + "\"pluggedIn\": \"Washer, dryer\", \"toControl\": \"\"}]}";
        Answer saved = maya.post("/api/my/requests/" + request + "/rooms", withLaundry);
        assertThat(saved.status()).isEqualTo(200);
        Map<String, Object> check = row(myRequest(maya, request).get("homeCheck"));
        assertThat(list(check.get("rooms"))).hasSize(15);
        Map<String, Object> laundry = row(list(check.get("rooms")).get(12));
        // A room that is inside comes before the yards, and its name is tidied.
        assertThat(laundry).containsEntry("name", "Laundry room").containsEntry("added", true).containsEntry("outlets", 4);
        assertThat(check).containsEntry("outletsInside", 12 * 3 + 4).containsEntry("outletsOutside", 6)
                .containsEntry("lights", 14 * 2 + 1).containsEntry("toControl", 14);
        assertThat(statusOf(request)).isEqualTo("Waiting for photos");

        // The same name twice is refused, and nothing is saved.
        assertThat(maya.post("/api/my/requests/" + request + "/rooms", rooms.substring(0, rooms.length() - 2)
                + ", {\"id\": " + laundry.get("id") + ", \"outlets\": 4, \"lights\": 1}, {\"name\": \"kitchen\", \"outlets\": 1, \"lights\": 1}]}")
                .json().get("message").toString()).contains("is on the list already");
        // Leaving the added room out takes it off the list. A room from the first call can't be left out.
        assertThat(maya.post("/api/my/requests/" + request + "/rooms", rooms).status()).isEqualTo(200);
        assertThat(list(row(myRequest(maya, request).get("homeCheck")).get("rooms"))).hasSize(14);
        Answer without = maya.post("/api/my/requests/" + request + "/rooms",
                "{\"rooms\": [{\"id\": " + kitchen + ", \"outlets\": 1, \"lights\": 1}]}");
        assertThat(without.status()).isEqualTo(400);
        assertThat(without.json().get("message").toString()).startsWith("Please fill in every room.");
        assertThat(maya.post("/api/my/requests/" + request + "/rooms",
                rooms.replaceFirst("\"outlets\": 3", "\"outlets\": -1")).status()).isEqualTo(400);
        assertThat(maya.post("/api/my/requests/" + request + "/rooms",
                rooms.replaceFirst("\"outlets\": 3", "\"outlets\": 5000")).status()).isEqualTo(400);
        assertThat(maya.post("/api/my/requests/" + request + "/rooms",
                rooms.replaceFirst("\"id\": " + kitchen, "\"id\": 999999")).status()).isEqualTo(400);
        assertThat(jdbc.sql("select outlets from rooms where id = :id").param("id", kitchen).query(Integer.class).single())
                .isEqualTo(3);
    }

    // ------------------------------------------------------------------ the photos

    @Test
    void photosAreSavedInTheDatabaseAsTheKindTheirFirstBytesShow() throws Exception {
        long kitchen = roomId(request, "Kitchen");
        // The browser may say anything: a PNG that calls itself a JPEG is saved as the PNG it is.
        Answer answer = send(maya, request, "Outlet", kitchen, new Upload("C:\\photos\\kitchen wall.jpg", "image/jpeg",
                seedPhoto("kitchen-outlet.png")), jpeg("two.jpeg"), webp("three.webp"));
        assertThat(answer.status()).isEqualTo(200);
        List<Object> photos = myPhotos(maya, request);
        assertThat(photos).hasSize(3);
        assertThat(row(photos.get(0))).containsEntry("kind", "Outlet").containsEntry("room", "Kitchen")
                .containsEntry("fileName", "kitchen wall.jpg").containsEntry("contentType", "image/png")
                .containsEntry("sentBy", "The customer").containsEntry("unsafe", false);
        assertThat(photos.stream().map(photo -> row(photo).get("contentType"))).containsExactly("image/png", "image/jpeg", "image/webp");
        assertThat(jdbc.sql("select octet_length(content) from photos order by id limit 1").query(Integer.class).single())
                .isEqualTo(seedPhoto("kitchen-outlet.png").length);
        assertThat(historyOf("Sent 3 files for the home check")).isEqualTo(1);

        // She takes one out again.
        long first = ((Number) row(photos.get(0)).get("id")).longValue();
        assertThat(maya.delete("/api/my/requests/" + request + "/photos/" + first).status()).isEqualTo(200);
        assertThat(myPhotos(maya, request)).hasSize(2);
        assertThat(maya.delete("/api/my/requests/" + request + "/photos/" + first).status()).isEqualTo(404);
    }

    @Test
    void aFileThatIsTooBigOrNotAPhotoIsRefusedAndNothingIsSaved() throws Exception {
        // One byte more than 5 MB, starting as a real PNG does.
        byte[] tooBig = Arrays.copyOf(seedPhoto("kitchen-outlet.png"), 5 * 1024 * 1024 + 1);
        Answer big = send(maya, request, "Outlet", null, new Upload("big.png", "image/png", tooBig));
        assertThat(big.status()).isEqualTo(400);
        assertThat(big.json()).containsEntry("message", "\"big.png\" is too big. A photo or a document can be 5 MB at most.");
        // Exactly 5 MB is fine.
        assertThat(send(maya, request, "Outlet", null, new Upload("just.png", "image/png",
                Arrays.copyOf(seedPhoto("kitchen-outlet.png"), 5 * 1024 * 1024))).status()).isEqualTo(200);
        assertThat(count("photos")).isEqualTo(1);

        // A text file, and a program renamed to look like a photo: the first bytes say what it is.
        Answer text = send(maya, request, "Outlet", null, new Upload("notes.png", "image/png", "just some words".getBytes()));
        assertThat(text.status()).isEqualTo(400);
        assertThat(text.json()).containsEntry("message", "\"notes.png\" isn't a photo we can open. Send a JPEG, PNG or WebP photo.");
        byte[] program = Arrays.copyOf(new byte[] {'M', 'Z', (byte) 0x90, 0, 3, 0, 0, 0}, 2048);
        Answer exe = send(maya, request, "Light socket", null, new Upload("light.jpg", "image/jpeg", program));
        assertThat(exe.status()).isEqualTo(400);
        assertThat(exe.json().get("message").toString()).contains("isn't a photo we can open");
        Answer html = send(maya, request, "Document", null,
                new Upload("lease.pdf", "application/pdf", "<html><script>alert(1)</script></html>".getBytes()));
        assertThat(html.status()).isEqualTo(400);
        assertThat(html.json().get("message").toString()).contains("isn't a document we can open");
        // A PDF is a document, never a photo of an outlet.
        assertThat(send(maya, request, "Outlet", null, pdf("outlet.pdf")).status()).isEqualTo(400);
        assertThat(send(maya, request, "Document", null, pdf("lease.pdf")).status()).isEqualTo(200);

        // One bad file among good ones: none of them is saved.
        assertThat(send(maya, request, "Outlet", null, png("good.png"), new Upload("bad.png", "image/png", new byte[] {1, 2, 3}))
                .status()).isEqualTo(400);
        assertThat(send(maya, request, "Outlet", null, new Upload("empty.png", "image/png", new byte[0])).status()).isEqualTo(400);
        assertThat(send(maya, request, "Outlet", null).json()).containsEntry("message", "Choose a photo first.");
        assertThat(send(maya, request, "Selfie", null, png("me.png")).status()).isEqualTo(400);
        assertThat(send(maya, request, "Outlet", 999999L, png("x.png")).json())
                .containsEntry("message", "Choose one of the rooms on the list.");
        Upload[] seven = new Upload[7];
        Arrays.fill(seven, jpeg("many.jpg"));
        assertThat(send(maya, request, "Outlet", null, seven).json()).containsEntry("message", "Send at most 6 files at a time.");
        assertThat(count("photos")).isEqualTo(2);
    }

    @Test
    void anUploadThatIsFarTooBigIsStoppedBeforeItIsRead() throws Exception {
        byte[] huge = Arrays.copyOf(seedPhoto("kitchen-outlet.png"), 8 * 1024 * 1024);
        Answer answer = send(maya, request, "Outlet", null, new Upload("huge.png", "image/png", huge));
        assertThat(answer.status()).isEqualTo(400);
        assertThat(answer.json().get("message").toString()).startsWith("That is too big. A photo or a document can be 5 MB at most");
        assertThat(count("photos")).isZero();
        // The page still works afterwards.
        assertThat(send(maya, request, "Outlet", null, png("small.png")).status()).isEqualTo(200);
    }

    @Test
    void aRequestKeepsAtMost40Files() throws Exception {
        Upload[] six = new Upload[6];
        Arrays.fill(six, jpeg("outlet.jpg"));
        for (int i = 0; i < 6; i++) {
            assertThat(send(maya, request, "Outlet", null, six).status()).isEqualTo(200);
        }
        assertThat(send(maya, request, "Outlet", null, six).status()).isEqualTo(400);
        assertThat(send(maya, request, "Outlet", null, jpeg("a.jpg"), jpeg("b.jpg"), jpeg("c.jpg"), jpeg("d.jpg")).status())
                .isEqualTo(200);
        assertThat(send(maya, request, "Outlet", null, jpeg("one-more.jpg")).json().get("message").toString())
                .startsWith("That is more than 40 files.");
        assertThat(count("photos")).isEqualTo(40);
    }

    @Test
    void aFileIsServedOnlyToItsCustomerAndToStaffWhoReadTheRecord() throws Exception {
        send(maya, request, "Outlet", null, png("kitchen.png"));
        long photo = newestPhotoId();
        String address = row(myPhotos(maya, request).get(0)).get("address").toString();
        assertThat(address).isEqualTo("/api/my/files/" + photo);

        Opened mine = maya.open(address);
        assertThat(mine.status()).isEqualTo(200);
        assertThat(mine.content()).isEqualTo(seedPhoto("kitchen-outlet.png"));
        assertThat(mine.header("Content-Type")).isEqualTo("image/png");
        assertThat(mine.header("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(mine.header("Content-Security-Policy")).isEqualTo("default-src 'none'; sandbox");
        assertThat(mine.header("Content-Disposition")).startsWith("inline").contains("kitchen.png");
        assertThat(mine.header("Cache-Control")).contains("no-store").contains("private");

        // Another customer: Maya's file, and her request, are answered like ones that don't exist.
        Browser jordan = jordan("Owns", "Customer");
        assertThat(jordan.open(address).status()).isEqualTo(404);
        assertThat(jordan.open("/api/customers/" + mayasCustomerId() + "/files/" + photo).status()).isEqualTo(403);
        assertThat(jordan.delete("/api/my/requests/" + request + "/photos/" + photo).status()).isEqualTo(404);
        assertThat(send(jordan, request, "Outlet", null, png("mine.png")).status()).isEqualTo(404);
        assertThat(jordan.post("/api/my/requests/" + request + "/rooms", roomsWith(request, 9, 9)).status()).isEqualTo(404);
        assertThat(jordan.post("/api/my/requests/" + request + "/send-list", roomsWith(request, 9, 9)).status()).isEqualTo(404);
        assertThat(jordan.post("/api/my/requests/" + request + "/want-visit", "{}").status()).isEqualTo(404);
        // Jordan can't take out Maya's photo through a request of their own either.
        assertThat(jordan.delete("/api/my/requests/" + jordansRequestId() + "/photos/" + photo).status()).isEqualTo(404);
        // Nor put a photo in one of Maya's rooms.
        assertThat(send(jordan, jordansRequestId(), "Outlet", roomId(request, "Kitchen"), png("x.png")).status()).isEqualTo(400);
        assertThat(count("photos")).isEqualTo(1);
        assertThat(count("rooms where outlets is not null")).isZero();
        // Nobody who isn't signed in.
        assertThat(browser().open(address).status()).isEqualTo(401);

        // Staff who may read the record open it there, under the customer it belongs to.
        Opened staff = priya.open("/api/customers/" + mayasCustomerId() + "/files/" + photo);
        assertThat(staff.status()).isEqualTo(200);
        assertThat(staff.header("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(priya.open("/api/customers/" + jordansCustomerId() + "/files/" + photo).status()).isEqualTo(404);
        assertThat(priya.open("/api/my/files/" + photo).status()).isEqualTo(403);
        assertThat(as("installation-specialist").open("/api/customers/" + mayasCustomerId() + "/files/" + photo).status())
                .isEqualTo(200);
        // Product and Services doesn't work for customers, and doesn't read their records.
        assertThat(asPerson("Theo", "Brandt", "tangible-products-specialist")
                .open("/api/customers/" + mayasCustomerId() + "/files/" + photo).status()).isEqualTo(403);
        assertThat(row(list(row(mayasRequest(priya).get("homeCheck")).get("photos")).get(0)).get("address"))
                .isEqualTo("/api/customers/" + mayasCustomerId() + "/files/" + photo);
    }

    // ------------------------------------------------------------------ sending the list

    @Test
    void sendingNeedsTheCountsAndAtLeastOnePhoto() throws Exception {
        // No photo yet.
        Answer noPhoto = sendList(maya, request);
        assertThat(noPhoto.status()).isEqualTo(400);
        assertThat(noPhoto.json().get("message").toString()).startsWith("Send at least one photo first");
        // A document is not a photo of an outlet or a light socket.
        send(maya, request, "Document", null, pdf("lease.pdf"));
        assertThat(sendList(maya, request).status()).isEqualTo(400);
        send(maya, request, "Outlet", null, png("kitchen.png"));

        // A room without its numbers.
        Answer notCounted = maya.post("/api/my/requests/" + request + "/send-list",
                roomsWith(request, 2, 1).replaceFirst("\"outlets\": 2", "\"outlets\": null"));
        assertThat(notCounted.status()).isEqualTo(400);
        assertThat(notCounted.json()).containsEntry("message", "How many outlets and lights are in: Bedroom 1? Type 0 for none.");
        // Every room with nothing in it.
        assertThat(maya.post("/api/my/requests/" + request + "/send-list", roomsWith(request, 0, 0)).json())
                .containsEntry("message", "Count the outlets and the lights first.");
        assertThat(statusOf(request)).isEqualTo("Waiting for photos");
        // What was refused is not saved either.
        assertThat(count("rooms where outlets is not null")).isZero();

        clock.setTo(january(14, 21, 30));
        assertThat(sendList(maya, request).status()).isEqualTo(200);
        assertThat(jdbc.sql("""
                select s.status || ' | ' || to_char(s.since at time zone 'America/New_York', 'FMDy FMHH12:MI am') || ' | '
                       || (select p.first_name from people p where p.id = s.who_has_it) || ' | ' || s.waiting_for
                from statuses s order by s.id desc limit 1
                """).query(String.class).single()).isEqualTo("Photos received | Thu 9:30 pm | Priya | Sales and Marketing");
        Map<String, Object> mine = myRequest(maya, request);
        assertThat((String) mine.get("forYou")).startsWith("We have your list and photos.");
        assertThat(mayasRequest(priya)).containsEntry("toDo", "Go through the list and photos").containsEntry("waitingFor", "Sales and Marketing");
        assertThat(count("notes where from_customer and note like 'Sent the list and the photos: 28 outlets (24 inside and 4 outside), 14 lights, 2 files.'"))
                .isEqualTo(1);

        // A second click, or a change after sending, is refused: we aren't waiting for it any more.
        assertThat(sendList(maya, request).json()).containsEntry("message", "We aren't waiting for your list and photos right now.");
        assertThat(send(maya, request, "Outlet", null, png("late.png")).status()).isEqualTo(400);
        assertThat(maya.post("/api/my/requests/" + request + "/rooms", roomsWith(request, 9, 9)).status()).isEqualTo(400);
        assertThat(count("statuses where status = 'Photos received'")).isEqualTo(1);
    }

    @Test
    void staffCannotUseTheCustomersOwnEndpoints() throws Exception {
        assertThat(priya.post("/api/my/requests/" + request + "/send-list", roomsWith(request, 2, 1)).status()).isEqualTo(403);
        assertThat(send(priya, request, "Outlet", null, png("x.png")).status()).isEqualTo(403);
        assertThat(priya.post("/api/my/requests/" + request + "/want-visit", "{}").status()).isEqualTo(403);
        assertThat(count("photos")).isZero();
    }

    // ------------------------------------------------------------------ a sales specialist goes through it

    @Test
    void aBlurryPhotoIsAskedForAgainAndOnlyThatOne() throws Exception {
        mayaSendsHerList();
        long blurry = jdbc.sql("select min(id) from photos").query(Long.class).single();
        Answer asked = press(priya, request, "ask-again",
                "\"photoId\": " + blurry + ", \"what\": \"Please take this photo again: it is blurry\"");
        assertThat(asked.status()).isEqualTo(200);
        assertThat(statusOf(request)).isEqualTo("Waiting for photos");
        assertThat(email("one-more-photo")).containsEntry("subject", "One more thing, please")
                .containsEntry("body", "Hi Maya. Thank you for your list and photos. We need only this again: The photo "
                        + "kitchen.png (Kitchen): Please take this photo again: it is blurry. Everything else is saved.")
                .containsEntry("link", "/portal/customer");
        // Everything else is saved, and her page says which one.
        Map<String, Object> check = row(myRequest(maya, request).get("homeCheck"));
        assertThat(check).containsEntry("outletsInside", 24);
        assertThat(list(check.get("photos")).stream().map(photo -> String.valueOf(row(photo).get("askedAgain"))))
                .containsExactly("Please take this photo again: it is blurry", "null");
        assertThat(mayasRequest(priya)).containsEntry("toDo", "Wait for the list and photos");

        // The photo we asked for again no longer counts: with only that kind left, she can't send yet.
        long light = jdbc.sql("select max(id) from photos").query(Long.class).single();
        maya.delete("/api/my/requests/" + request + "/photos/" + light);
        assertThat(sendList(maya, request).status()).isEqualTo(400);
        maya.delete("/api/my/requests/" + request + "/photos/" + blurry);
        send(maya, request, "Outlet", roomId(request, "Kitchen"), png("kitchen-sharp.png"));
        assertThat(sendList(maya, request).status()).isEqualTo(200);
        assertThat(statusOf(request)).isEqualTo("Photos received");
    }

    @Test
    void aMissingRoomIsAskedForAgain() throws Exception {
        mayaSendsHerList();
        long garage = roomId(request, "Attached garage");
        assertThat(press(priya, request, "ask-again", "\"what\": \"   \"").status()).isEqualTo(400);
        assertThat(press(priya, request, "ask-again", "\"roomId\": 999999, \"what\": \"Count it again\"").status()).isEqualTo(400);
        assertThat(press(priya, request, "ask-again", "\"roomId\": " + garage + ", \"photoId\": 1, \"what\": \"Both\"").status())
                .isEqualTo(400);
        assertThat(statusOf(request)).isEqualTo("Photos received");
        assertThat(press(priya, request, "ask-again", "\"roomId\": " + garage + ", \"what\": \"Please count the outlets again.\"")
                .status()).isEqualTo(200);
        assertThat(email("one-more-photo").get("body").toString())
                .contains("We need only this again: Attached garage: Please count the outlets again. Everything else is saved.");
        assertThat(jdbc.sql("select asked_again from rooms where id = :id").param("id", garage).query(String.class).single())
                .isEqualTo("Please count the outlets again.");
        // She sends again, and what we asked for is answered.
        assertThat(sendList(maya, request).status()).isEqualTo(200);
        assertThat(count("rooms where asked_again is not null")).isZero();
        // Something that isn't on the list at all: a room she forgot.
        assertThat(press(priya, request, "ask-again", "\"what\": \"Please add the laundry room.\"").status()).isEqualTo(200);
        assertThat(email("one-more-photo").get("body").toString()).contains("A room is missing: Please add the laundry room.");
        assertThat(count("emails where kind = 'one-more-photo'")).isEqualTo(2);
    }

    @Test
    void aBurntOutletIsACallAtOnce() throws Exception {
        mayaSendsHerList();
        long photo = jdbc.sql("select min(id) from photos").query(Long.class).single();
        assertThat(press(priya, request, "unsafe-outlet", "\"photoId\": " + photo + ", \"where\": \"\"").status()).isEqualTo(400);
        Answer answer = press(priya, request, "unsafe-outlet",
                "\"photoId\": " + photo + ", \"where\": \"the outlet beside the kitchen sink\"");
        assertThat(answer.status()).isEqualTo(200);
        assertThat(statusOf(request)).isEqualTo("Waiting for photos");
        assertThat(jdbc.sql("select answered || ' ' || about from calls order by id desc limit 1").query(String.class).single())
                .isEqualTo("true Unsafe outlet: the outlet beside the kitchen sink");
        assertThat(count("notes where not from_customer and note = 'Unsafe outlet: the outlet beside the kitchen sink. "
                + "We called at once: stop using it, and have a licensed electrician look at it.'")).isEqualTo(1);
        assertThat(jdbc.sql("select unsafe from photos where id = :id").param("id", photo).query(Boolean.class).single()).isTrue();
        assertThat(email("unsafe-outlet")).containsEntry("subject", "Please stop using this outlet");
        assertThat(email("unsafe-outlet").get("body").toString()).contains("licensed electrician").contains("We don't work on wiring");
        // A second click finds the request changed, and saves nothing more.
        assertThat(count("calls where about like 'Unsafe outlet%'")).isEqualTo(1);
    }

    @Test
    void outletsWithOnlyTwoHolesAreMarkedForAnElectrician() throws Exception {
        mayaSendsHerList();
        long storage = roomId(request, "Storage room");
        long kitchen = roomId(request, "Kitchen");
        // More outlets than the room has, or no reason.
        assertThat(press(priya, request, "electrician", "\"rooms\": [{\"roomId\": " + storage + ", \"outlets\": 3, \"why\": \"only two holes\"}]")
                .json()).containsEntry("message", "Storage room has 2 outlets. Type a number from 0 to 2.");
        assertThat(press(priya, request, "electrician", "\"rooms\": [{\"roomId\": " + storage + ", \"outlets\": 1, \"why\": \"\"}]")
                .status()).isEqualTo(400);
        assertThat(press(priya, request, "electrician", "\"rooms\": [{\"roomId\": 999999, \"outlets\": 1, \"why\": \"x\"}]").status())
                .isEqualTo(400);
        assertThat(press(priya, request, "electrician", "\"rooms\": [{\"roomId\": " + storage + ", \"outlets\": 2, \"why\": \"only two holes\"}, "
                + "{\"roomId\": " + kitchen + ", \"outlets\": 0, \"why\": \"\"}]").status()).isEqualTo(200);
        Map<String, Object> room = list(row(mayasRequest(priya).get("homeCheck")).get("rooms")).stream().map(StepFourTestBase::row)
                .filter(each -> "Storage room".equals(each.get("name"))).findFirst().orElseThrow();
        assertThat(room).containsEntry("forElectrician", 2).containsEntry("forElectricianWhy", "only two holes");
        // Zero takes the mark away again.
        assertThat(press(priya, request, "electrician", "\"rooms\": [{\"roomId\": " + storage + ", \"outlets\": 0, \"why\": \"\"}]")
                .status()).isEqualTo(200);
        assertThat(count("rooms where for_electrician > 0")).isZero();
    }

    @Test
    void theListIsMarkedCompleteOnceAndOnlyByWhoHasTheCustomer() throws Exception {
        // Nothing to go through while we wait for the photos.
        assertThat(press(priya, request, "list-complete").status()).isEqualTo(400);
        mayaSendsHerList();
        assertThat(list(mayasRequest(priya).get("actions")))
                .containsExactly("ask-again", "unsafe-outlet", "electrician", "list-complete", "product-question", "call", "close");
        Browser marcus = asPerson("Marcus", "Bell", "sales-specialist");
        assertThat(press(marcus, request, "list-complete").json()).containsEntry("message", "Priya Raman has this customer. Take over first.");
        String before = seen(request);
        assertThat(priya.post("/api/sales/requests/" + request + "/list-complete", "{\"seen\": " + before + "}").status()).isEqualTo(200);
        assertThat(priya.post("/api/sales/requests/" + request + "/list-complete", "{\"seen\": " + before + "}").json())
                .containsEntry("message", "The list and photos are marked as complete already.");
        Map<String, Object> onRecord = mayasRequest(priya);
        assertThat(onRecord).containsEntry("toDo", "Write the quote");
        assertThat(row(onRecord.get("homeCheck"))).containsEntry("listCheckedBy", "Priya Raman");
        assertThat(list(onRecord.get("actions"))).contains("quote").doesNotContain("list-complete");
        // The other departments read the list, and get nothing to do with it.
        assertThat(list(mayasRequest(as("installation-specialist")).get("actions"))).isEmpty();
        assertThat(press(as("accounting-associate"), request, "ask-again", "\"what\": \"x\"").status()).isEqualTo(403);
        assertThat(press(maya, request, "list-complete").status()).isEqualTo(403);
    }

    @Test
    void aRenterSendsADocumentSuchAsALease() throws Exception {
        Browser jordan = jordan("Rents", "Customer");
        long jordans = jordansRequestId();
        assertThat(email("check-guide").get("body").toString())
                .contains("You rent your home, so please also send us a document such as your lease.");
        assertThat(row(myRequest(jordan, jordans).get("homeCheck"))).containsEntry("rents", true);
        send(jordan, jordans, "Outlet", null, png("outlet.png"));
        assertThat(sendList(jordan, jordans).status()).isEqualTo(200);

        // Without the document, the list is not complete, and no quote is written.
        Answer complete = press(priya, jordans, "list-complete");
        assertThat(complete.status()).isEqualTo(400);
        assertThat(complete.json()).containsEntry("message",
                "They rent their home. We need a valid document, such as a lease, first. Ask for it again.");
        assertThat(press(priya, jordans, "ask-again", "\"what\": \"Please send us a document such as your lease.\"").status())
                .isEqualTo(200);
        assertThat(send(jordan, jordans, "Document", null, pdf("lease.pdf")).status()).isEqualTo(200);
        assertThat(sendList(jordan, jordans).status()).isEqualTo(200);
        assertThat(press(priya, jordans, "list-complete").status()).isEqualTo(200);
        // The lease is saved on their record.
        assertThat(record(priya, jordansCustomerId()).toString()).contains("lease.pdf").contains("application/pdf");
    }

    // ------------------------------------------------------------------ too much work

    @Test
    void mayaFindsTheCheckTooMuchWorkAndSwitchesToTheVisit() throws Exception {
        assertThat(maya.post("/api/my/requests/" + request + "/own-check", "{}").status()).isEqualTo(400);
        assertThat(maya.post("/api/my/requests/" + request + "/want-visit", "{}").status()).isEqualTo(200);
        assertThat(statusOf(request)).isEqualTo("Visit requested");
        Map<String, Object> mine = myRequest(maya, request);
        assertThat((String) mine.get("forYou")).contains("$199").contains("you pick a day");
        assertThat(row(mine.get("visit"))).containsEntry("feeCents", 19900).containsEntry("booked", null);
        assertThat(mayasRequest(priya)).containsEntry("toDo", "Wait for the customer to pick a day").containsEntry("waitingFor", "Maya");
        assertThat(maya.post("/api/my/requests/" + request + "/want-visit", "{}").status()).isEqualTo(400);
        // And back again, as long as nothing is booked.
        assertThat(maya.post("/api/my/requests/" + request + "/own-check", "{}").status()).isEqualTo(200);
        assertThat(statusOf(request)).isEqualTo("Waiting for photos");
        assertThat(myRequest(maya, request).get("visit")).isNull();
    }

    // ------------------------------------------------------------------ a second request for the same home

    @Test
    void aNewRequestForAHomeWeInstalledInKeepsItsRoomsTheirCountsAndItsAddress() throws Exception {
        startAt("testing");
        maya = as("maya");
        assertThat(maya.post("/api/my/requests/" + request + "/something-new", "{\"text\": \"A smart doorbell\"}").status())
                .isEqualTo(200);
        long added = jdbc.sql("select max(id) from requests").query(Long.class).single();
        long kitchen = roomId(request, "Kitchen");
        int outlets = jdbc.sql("select outlets from rooms where id = :id").param("id", kitchen).query(Integer.class).single();
        long installed = count("pieces p join rooms m on m.id = p.room_id");
        assertThat(installed).isPositive();

        Map<String, Object> answers = new LinkedHashMap<>(mayasAnswers());
        answers.put("address", "");
        answers.put("roomsInside", List.of("Garden room", "kitchen"));
        answers.put("outside", List.of());
        assertThat(confirm(priya, added, answers).status()).isEqualTo(200);

        // The kitchen is the same room, with what was counted in it, and everything we installed is still in its room.
        assertThat(jdbc.sql("select id from rooms where lower(name) = 'kitchen'").query(Long.class).single()).isEqualTo(kitchen);
        assertThat(jdbc.sql("select outlets from rooms where id = :id").param("id", kitchen).query(Integer.class).single())
                .isEqualTo(outlets);
        assertThat(count("pieces p join rooms m on m.id = p.room_id")).isEqualTo(installed);
        assertThat(jdbc.sql("select name from rooms order by position limit 2").query(String.class).list())
                .containsExactly("Garden room", "kitchen");
        // No address was given on this call. The one we have stays: the team still needs it.
        assertThat(count("homes where address = '123 Example Street, 17011'")).isEqualTo(1);
        // The new request goes on like any other.
        assertThat(press(priya, added, "link").status()).isEqualTo(200);
        assertThat(maya.post("/api/my/requests/" + added + "/rooms", roomsWith(added, 2, 2)).status()).isEqualTo(200);
    }
}
