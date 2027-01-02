package com.homeification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.homeification.service.shared.FollowUpService;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Step 5: the customer says yes. The day, the signature and the first payment are saved together, or not at all. */
class SigningTest extends StepFiveTestBase {

    @Autowired
    private FollowUpService followUps;

    private Browser maya;

    /** Friday, January 15, 11:00 am: Maya has her price of $3,000. */
    @BeforeEach
    void mayaHasHerPrice() throws Exception {
        startAt("quote-sent");
        maya = as("maya");
    }

    private Map<String, Object> signing() throws Exception {
        return row(myRequest(maya, request).get("signing"));
    }

    private void nothingIsSigned() {
        assertThat(count("agreements where request_id = " + request)).isZero();
        assertThat(count("payments where worked and what_for = 'First payment' and request_id = " + request)).isZero();
        assertThat(count("installations where held_until is null and freed_at is null and request_id = " + request)).isZero();
        assertThat(statusOf(request)).isEqualTo("Quote sent");
    }

    // ------------------------------------------------------------------ the days

    @Test
    void theOpenDaysStartFiveWorkingDaysAwayAndHaveRoom() throws Exception {
        List<Object> days = list(signing().get("days"));
        // Friday the 15th plus five working days is Friday the 22nd. No Saturday or Sunday is offered.
        assertThat(days).hasSize(15).startsWith("2027-01-22", "2027-01-25", "2027-01-26").doesNotContain("2027-01-23", "2027-01-24");
        assertThat(signing()).containsEntry("payNowCents", 150000).containsEntry("addressNeeded", false)
                .containsEntry("whyNot", null).containsEntry("keptDay", null);

        // A day without room for an installation is not offered.
        Browser luis = as("installation-manager");
        assertThat(luis.post("/api/operations/open-days/" + TUESDAY, "{\"installations\": 0, \"visits\": 2}").status()).isEqualTo(200);
        assertThat(list(signing().get("days"))).doesNotContain(TUESDAY).contains("2027-01-27");
        assertThat(sign(maya, request, TUESDAY, true).json())
                .containsEntry("message", "Someone has just taken this day. Please pick another one.");
        nothingIsSigned();

        // A day that is too soon, a Saturday, a day in the past and words are all refused.
        for (String day : List.of("2027-01-21", "2027-01-23", "2027-01-11", "soon", "")) {
            assertThat(sign(maya, request, day, true).status()).as(day).isEqualTo(400);
        }
        nothingIsSigned();
        assertThat(count("installations")).isZero();
        assertThat(count("payments")).isZero();
    }

    // ------------------------------------------------------------------ the agreement

    @Test
    void theAgreementSaysInItsFirstLinesWhatSheGetsWhatItCostsWhenShePaysAndHowSheCancels() throws Exception {
        String text = (String) signing().get("text");
        assertThat(text).startsWith("YOUR AGREEMENT WITH HOMEIFICATION\nHomeification is a fictional company, made for teaching.");
        assertThat(text.indexOf("WHAT YOU GET")).isLessThan(text.indexOf("WHAT IT COSTS"));
        assertThat(text.indexOf("WHAT IT COSTS")).isLessThan(text.indexOf("WHEN YOU PAY"));
        assertThat(text.indexOf("WHEN YOU PAY")).isLessThan(text.indexOf("HOW YOU CAN CANCEL"));
        assertThat(text.indexOf("HOW YOU CAN CANCEL")).isLessThan(text.indexOf("WHAT WE NEVER DO"));
        assertThat(text).contains("20 x Smart plugs, inside, $25 each: $500")
                .contains("1 x Installation, app, set-up and switch covers, $800 a home: $800")
                .contains("Two of your outlets have only two holes")
                .contains("$3,000 in total. It is one fixed price, and it doesn't go up.")
                .contains("$1,500 today, when you sign.")
                .contains("$1,500 after the installation, only once you have tested everything and it works.")
                .contains("If you cancel two working days or more before your installation day, you get back everything you paid")
                .contains("our customer support manager decides what you get back")
                .contains("The day you pick on this page, at 123 Example Street, 17011.")
                .contains("These are version 1 of our terms, valid from January 5, 2026.")
                .doesNotContain("$199");
    }

    // ------------------------------------------------------------------ yes

    @Test
    void mayaPicksTuesdaySignsAndPaysAndProjectManagementHasHerRequest() throws Exception {
        clock.setTo(january(15, 21, 20));
        Map<String, Object> body = yes(request, TUESDAY, true);
        body.put("typedName", null);
        body.put("drawn", drawn());
        Answer answer = sign(maya, request, body);
        assertThat(answer.status()).isEqualTo(200);

        // The three things, saved together.
        Map<String, Object> agreement = jdbc.sql("""
                select a.text, a.signed_name, octet_length(a.signature_image) as picture, a.quote_id, p.amount_cents, p.worked,
                       p.what_for, i.day::text as day, i.held_until, i.freed_at, t.version
                from agreements a
                join payments p on p.id = a.payment_id
                join installations i on i.id = a.installation_id
                join agreement_terms t on t.id = a.terms_id
                """).query().singleRow();
        assertThat(agreement).containsEntry("signed_name", null).containsEntry("amount_cents", 150000L)
                .containsEntry("worked", true).containsEntry("what_for", "First payment").containsEntry("day", TUESDAY)
                .containsEntry("held_until", null).containsEntry("freed_at", null).containsEntry("version", 1)
                .containsEntry("quote_id", sentQuoteOf(request));
        assertThat((Integer) agreement.get("picture")).isPositive();
        assertThat((String) agreement.get("text")).contains("Tuesday, January 26, 2027, at 123 Example Street, 17011.")
                .contains("This is an agreement between Homeification and Maya Okafor.");

        // "Until now, Priya had Maya's request. Now Project Management has it."
        Browser priya = as("sales-specialist");
        assertThat(statusesOf(priya, mayasCustomerId())).endsWith(
                "Quote sent | Priya Raman, Sales specialist | Maya",
                "Signed and paid | Project Management | Project Management");
        Map<String, Object> onRecord = mayasRequest(priya);
        assertThat(onRecord).containsEntry("status", "Signed and paid").containsEntry("whoHasIt", "Project Management")
                .containsEntry("waitingFor", "Project Management")
                .containsEntry("toDo", "A project specialist takes the new project").containsEntry("late", false);
        assertThat(list(onRecord.get("actions"))).isEmpty();
        assertThat(jdbc.sql("select owner_id from requests").query((rs, n) -> rs.getObject(1)).list()).containsOnlyNulls();
        assertThat(row(onRecord.get("agreement"))).containsEntry("signedName", null).containsEntry("termsVersion", 1)
                .containsEntry("customer", "Maya Okafor");
        assertThat((String) row(onRecord.get("agreement")).get("signatureImage")).startsWith("data:image/png;base64,iVBOR");
        assertThat(row(onRecord.get("installation"))).containsEntry("day", TUESDAY).containsEntry("state", "Booked")
                .containsEntry("mayMove", false);
        assertThat(list(onRecord.get("payments")).stream().map(p -> row(p).get("whatFor") + " " + row(p).get("amountCents")
                + " " + row(p).get("worked"))).containsExactly("First payment 150000 true");
        assertThat(list(record(priya, mayasCustomerId()).get("timeline")).stream().map(e -> (String) row(e).get("what")))
                .contains("Paid $1,500, the first payment",
                        "Said yes: signed the agreement, and paid $1,500. The installation is on Tuesday, January 26.",
                        "Status: Signed and paid. Waiting for Project Management");

        // "Thank you, Maya. We'll see you on January 26."
        assertThat(email("signed")).containsEntry("subject", "Thank you, Maya. We'll see you on January 26.")
                .containsEntry("link", "/portal/customer").containsEntry("address", "maya.okafor@example.com")
                .containsEntry("body", "Hi Maya. We have your signed agreement and your first payment of $1,500. Your "
                        + "installation is on Tuesday, January 26. Your agreement and your receipt are on your page, and "
                        + "you can print them there.");
        assertThat(historyOf("Signed the agreement, paid, and picked 2027-01-26 for the installation")).isEqualTo(1);

        // Her own page: the day, what she paid, and what cancelling gives back.
        Map<String, Object> mine = myRequest(maya, request);
        assertThat(mine).containsEntry("status", "Signed and paid").containsEntry("signing", null).containsEntry("quote", null);
        assertThat((String) mine.get("forYou")).startsWith("Thank you. You signed and paid");
        assertThat(row(mine.get("signed"))).containsEntry("day", TUESDAY).containsEntry("paidCents", 150000)
                .containsEntry("canCancel", true).containsEntry("fullRefund", true).containsEntry("freeUntil", "2027-01-24");
        Map<String, Object> page = maya.get("/api/my/requests/" + request + "/agreement").json();
        assertThat((String) page.get("text")).isEqualTo(agreement.get("text"));
        Map<String, Object> receipt = maya.get("/api/my/requests/" + request + "/receipt").json();
        assertThat(list(receipt.get("paid")).stream().map(l -> row(l).get("what") + " " + row(l).get("amountCents")))
                .containsExactly("First payment, when you signed 150000");
        assertThat(list(receipt.get("paidBack"))).isEmpty();

        // The project specialist sees the new project. Sales and Marketing's lists no longer show it.
        Map<String, Object> project = row(as("project-specialist").get("/api/projects/new").list().get(0));
        assertThat(project).containsEntry("customer", "Maya Okafor").containsEntry("day", TUESDAY)
                .containsEntry("totalCents", 300000).containsEntry("paidCents", 150000)
                .containsEntry("address", "123 Example Street, 17011");
        assertThat(priya.get("/api/sales/requests").list()).isEmpty();
        assertThat(priya.get("/api/sales/requests/with-the-customer").list()).isEmpty();

        // Saying yes twice signs once: a double click, or the back button after paying.
        assertThat(sign(maya, request, TUESDAY, true).json())
                .containsEntry("message", "You signed and paid already. Look at your page again.");
        assertThat(count("agreements")).isEqualTo(1);
        assertThat(count("payments")).isEqualTo(1);
        assertThat(count("installations")).isEqualTo(1);
        // After signing there is no price to say no to, to ask about, or to make smaller.
        assertThat(maya.post("/api/my/requests/" + request + "/say-no", "{\"reason\": \"Changed my mind\"}").status()).isEqualTo(400);
        assertThat(maya.post("/api/my/requests/" + request + "/fewer-rooms", "{\"text\": \"Only the kitchen\"}").status()).isEqualTo(400);
        assertThat(press(priya, request, "close", "\"reason\": \"changed their mind\", \"said\": \"x\"").status()).isEqualTo(400);
    }

    @Test
    void aTypedNameSignsAsWellAsADrawing() throws Exception {
        assertThat(sign(maya, request, TUESDAY, true).status()).isEqualTo(200);
        assertThat(jdbc.sql("select signed_name, signature_image is null as no_picture from agreements").query().singleRow())
                .containsEntry("signed_name", "Maya Okafor").containsEntry("no_picture", true);
        Map<String, Object> page = maya.get("/api/my/requests/" + request + "/agreement").json();
        assertThat(page).containsEntry("signedName", "Maya Okafor").containsEntry("signatureImage", null);
    }

    // ------------------------------------------------------------------ all three, or nothing

    @Test
    void withoutASignatureNothingIsSaved() throws Exception {
        Map<String, Object> body = yes(request, TUESDAY, true);
        body.put("typedName", "   ");
        assertThat(sign(maya, request, body).json())
                .containsEntry("message", "Sign the agreement: draw your signature, or type your name.");
        nothingIsSigned();
        assertThat(count("installations")).isZero();
        assertThat(count("payments")).isZero();

        // A drawing nobody drew on, something that isn't a picture, and a picture that is too big are no signature.
        body.put("drawn", "data:image/png;base64," + java.util.Base64.getEncoder().encodeToString(blankPng()));
        assertThat(sign(maya, request, body).json())
                .containsEntry("message", "Your signature is empty. Draw it, or type your name.");
        body.put("drawn", "data:image/png;base64," + java.util.Base64.getEncoder().encodeToString("<svg onload=alert(1)>".getBytes()));
        assertThat(sign(maya, request, body).status()).isEqualTo(400);
        body.put("drawn", "data:text/html;base64,PGI+");
        assertThat(sign(maya, request, body).status()).isEqualTo(400);
        body.put("drawn", "not base64 at all!");
        assertThat(sign(maya, request, body).status()).isEqualTo(400);
        body.put("drawn", "data:image/png;base64," + "A".repeat(390_000));
        assertThat(sign(maya, request, body).status()).isEqualTo(400);
        body.put("drawn", null);
        body.put("typedName", "x".repeat(101));
        assertThat(sign(maya, request, body).json()).containsEntry("message", "Please keep your name under 100 letters.");
        nothingIsSigned();
        assertThat(count("installations")).isZero();
        assertThat(count("payments")).isZero();
    }

    @Test
    void aTypedSignatureIsTheCustomersOwnName() throws Exception {
        Map<String, Object> body = yes(request, TUESDAY, true);
        body.put("typedName", "M");
        assertThat(sign(maya, request, body).json())
                .containsEntry("message", "Type your full name to sign: Maya Okafor. Or draw your signature.");
        body.put("typedName", "X 1");
        assertThat(sign(maya, request, body).status()).isEqualTo(400);
        body.put("typedName", "Jordan Lee");
        assertThat(sign(maya, request, body).json())
                .containsEntry("message", "Type your own name to sign: Maya Okafor. Or draw your signature.");
        // A name that isn't hers is refused beside a drawn signature too.
        body.put("drawn", drawn());
        assertThat(sign(maya, request, body).status()).isEqualTo(400);
        nothingIsSigned();
        assertThat(count("payments")).isZero();

        // Capitals and extra spaces don't matter.
        body.put("drawn", null);
        body.put("typedName", "  maya    OKAFOR ");
        assertThat(sign(maya, request, body).status()).isEqualTo(200);
        assertThat(jdbc.sql("select signed_name from agreements").query(String.class).single()).isEqualTo("maya OKAFOR");
    }

    /** A real PNG, 40 by 20, with nothing drawn on it. */
    private static byte[] blankPng() throws Exception {
        java.awt.image.BufferedImage image = new java.awt.image.BufferedImage(40, 20, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(image, "png", out);
        return out.toByteArray();
    }

    @Test
    void withoutADayOrWithoutAgreeingNothingIsSaved() throws Exception {
        Map<String, Object> body = yes(request, null, true);
        assertThat(sign(maya, request, body).json()).containsEntry("message", "Pick a day for your installation.");
        body = yes(request, TUESDAY, true);
        body.put("agreed", false);
        assertThat(sign(maya, request, body).json())
                .containsEntry("message", "Tick the box to say that you read the agreement and agree to it.");
        body.remove("agreed");
        assertThat(sign(maya, request, body).status()).isEqualTo(400);
        nothingIsSigned();
        assertThat(count("installations")).isZero();
        assertThat(count("payments")).isZero();
    }

    @Test
    void aPaymentThatFailsAfterSheSignedSignsNothingAndKeepsHerDayFor24Hours() throws Exception {
        clock.setTo(january(15, 21, 20));
        Map<String, Object> body = yes(request, TUESDAY, false);
        body.put("drawn", drawn());
        Answer failed = sign(maya, request, body);
        assertThat(failed.status()).isEqualTo(400);
        assertThat(failed.json()).containsEntry("message", "The payment didn't work, so nothing is signed, nothing is "
                + "ordered and nothing was paid. We keep your day for 24 hours. Please try again.");

        // The failed payment is saved, the day is kept, and nothing else moved: "Nothing is ordered."
        nothingIsSigned();
        assertThat(jdbc.sql("select what_for || ' ' || amount_cents || ' ' || worked from payments").query(String.class).list())
                .containsExactly("First payment 150000 false");
        assertThat(count("installations where freed_at is null and held_until is not null")).isEqualTo(1);
        assertThat(count("emails where kind = 'signed'")).isZero();
        assertThat(as("project-specialist").get("/api/projects/new").list()).isEmpty();
        Map<String, Object> signing = signing();
        assertThat(signing).containsEntry("keptDay", TUESDAY);
        assertThat((String) signing.get("keptUntil")).startsWith("2027-01-17T02:20");
        Browser priya = as("sales-specialist");
        Map<String, Object> onRecord = mayasRequest(priya);
        assertThat(row(onRecord.get("installation"))).containsEntry("day", TUESDAY)
                .containsEntry("state", "Kept until the payment works");
        assertThat(onRecord.get("agreement")).isNull();
        assertThat(list(record(priya, mayasCustomerId()).get("timeline")).stream().map(e -> (String) row(e).get("what")))
                .contains("A payment failed: $1,500, the first payment");

        // She tries again: now all three are saved, on the day we kept.
        clock.setTo(january(16, 10, 0));
        body.put("paymentWorks", true);
        assertThat(sign(maya, request, body).status()).isEqualTo(200);
        assertThat(count("agreements")).isEqualTo(1);
        assertThat(count("installations")).isEqualTo(1);
        assertThat(count("installations where held_until is null and freed_at is null")).isEqualTo(1);
        assertThat(jdbc.sql("select worked from payments order by id").query(Boolean.class).list()).containsExactly(false, true);
        assertThat(statusOf(request)).isEqualTo("Signed and paid");
    }

    @Test
    void tryingAgainDoesNotKeepTheDayLongerAndAfter24HoursSomeoneElseCanPickIt() throws Exception {
        Browser jordan = jordanWithAPrice("9 Sample Road, 17011");
        long jordans = jordansRequestId();
        assertThat(as("installation-manager").post("/api/operations/open-days/" + TUESDAY, "{\"installations\": 1, \"visits\": 2}")
                .status()).isEqualTo(200);

        clock.setTo(january(15, 21, 20));
        assertThat(sign(maya, request, TUESDAY, false).status()).isEqualTo(400);
        // While we keep her day, nobody else sees it or gets it.
        assertThat(list(row(myRequest(jordan, jordans).get("signing")).get("days"))).doesNotContain(TUESDAY);
        assertThat(sign(jordan, jordans, TUESDAY, true).json())
                .containsEntry("message", "Someone has just taken this day. Please pick another one.");
        assertThat(statusOf(jordans)).isEqualTo("Quote sent");
        assertThat(count("payments where request_id = " + jordans)).isZero();
        // Maya still sees her kept day, although it is full for everyone else.
        assertThat(list(signing().get("days"))).contains(TUESDAY);

        // 23 hours later she tries again, and it fails again: the 24 hours are not longer for that.
        clock.setTo(january(16, 20, 20));
        assertThat(sign(maya, request, TUESDAY, false).status()).isEqualTo(400);
        assertThat((String) signing().get("keptUntil")).startsWith("2027-01-17T02:20");
        assertThat(count("installations")).isEqualTo(1);

        // After 24 hours the day is free again: the company gives it back by itself.
        clock.setTo(january(16, 21, 21));
        assertThat(signing()).containsEntry("keptDay", null);
        assertThat(list(row(myRequest(jordan, jordans).get("signing")).get("days"))).contains(TUESDAY);
        followUps.run();
        followUps.run();
        assertThat(count("installations where freed_at is not null")).isEqualTo(1);
        assertThat(row(mayasRequest(as("sales-specialist")).get("installation"))).containsEntry("state", "Given back");
        assertThat(sign(jordan, jordans, TUESDAY, true).status()).isEqualTo(200);
        assertThat(statusOf(jordans)).isEqualTo("Signed and paid");

        // Maya is too late for Tuesday, and picks another day.
        assertThat(sign(maya, request, TUESDAY, true).json())
                .containsEntry("message", "Someone has just taken this day. Please pick another one.");
        nothingIsSigned();
        assertThat(sign(maya, request, "2027-01-27", true).status()).isEqualTo(200);
        assertThat(jdbc.sql("select day::text from installations where freed_at is null order by day").query(String.class).list())
                .containsExactly(TUESDAY, "2027-01-27");
    }

    @Test
    void pickingAnotherDayAfterAFailedPaymentGivesTheFirstOneBack() throws Exception {
        assertThat(sign(maya, request, TUESDAY, false).status()).isEqualTo(400);
        assertThat(sign(maya, request, "2027-01-28", true).status()).isEqualTo(200);
        assertThat(jdbc.sql("select day::text || ' ' || (freed_at is null) from installations order by id").query(String.class).list())
                .containsExactly(TUESDAY + " false", "2027-01-28 true");
    }

    @Test
    void twoCustomersWhoPickTheLastPlaceOnADayAtTheSameMomentCannotBothGetIt() throws Exception {
        Browser jordan = jordanWithAPrice("9 Sample Road, 17011");
        long jordans = jordansRequestId();
        assertThat(as("installation-manager").post("/api/operations/open-days/" + TUESDAY, "{\"installations\": 1, \"visits\": 2}")
                .status()).isEqualTo(200);

        ExecutorService both = Executors.newFixedThreadPool(2);
        CountDownLatch go = new CountDownLatch(1);
        try {
            Future<Answer> first = both.submit(() -> {
                go.await();
                return sign(maya, request, TUESDAY, true);
            });
            Future<Answer> second = both.submit(() -> {
                go.await();
                return sign(jordan, jordans, TUESDAY, true);
            });
            go.countDown();
            assertThat(List.of(first.get().status(), second.get().status())).containsExactlyInAnyOrder(200, 400);
        } finally {
            both.shutdownNow();
        }
        assertThat(count("installations")).isEqualTo(1);
        assertThat(count("agreements")).isEqualTo(1);
        // Who didn't get the day paid nothing.
        assertThat(count("payments")).isEqualTo(1);
        assertThat(count("statuses where status = 'Signed and paid'")).isEqualTo(1);

        // The database itself refuses two installations in the same place, and two days for one request.
        assertThatThrownBy(() -> jdbc.sql("""
                insert into installations (request_id, day, slot, taken_at)
                select :other, day, slot, now() from installations
                """).param("other", "Signed and paid".equals(statusOf(request)) ? jordans : request).update())
                .hasMessageContaining("installations_one_place");
        assertThatThrownBy(() -> jdbc.sql("""
                insert into installations (request_id, day, slot, taken_at)
                select request_id, date '2027-01-27', 1, now() from installations
                """).update()).hasMessageContaining("installations_one_day");
    }

    @Test
    void theSameCustomerPressingPayTwiceAtTheSameMomentSignsAndPaysOnce() throws Exception {
        ExecutorService both = Executors.newFixedThreadPool(2);
        CountDownLatch go = new CountDownLatch(1);
        try {
            Future<Answer> first = both.submit(() -> {
                go.await();
                return sign(maya, request, TUESDAY, true);
            });
            Future<Answer> second = both.submit(() -> {
                go.await();
                return sign(as("maya"), request, TUESDAY, true);
            });
            go.countDown();
            assertThat(List.of(first.get().status(), second.get().status())).containsExactlyInAnyOrder(200, 400);
        } finally {
            both.shutdownNow();
        }
        assertThat(count("agreements")).isEqualTo(1);
        assertThat(count("payments")).isEqualTo(1);
        assertThat(count("installations")).isEqualTo(1);
        assertThat(count("emails where kind = 'signed'")).isEqualTo(1);
    }

    @Test
    void theDatabaseItselfRefusesAnAgreementWithoutAWorkingPaymentOrWithoutItsDay() throws Exception {
        long quote = sentQuoteOf(request);
        long failed = jdbc.sql("""
                insert into payments (request_id, what_for, amount_cents, worked, paid_at)
                values (:request, 'First payment', 150000, false, now()) returning id
                """).param("request", request).query(Long.class).single();
        long day = jdbc.sql("""
                insert into installations (request_id, day, slot, taken_at) values (:request, date '2027-01-26', 1, now())
                returning id
                """).param("request", request).query(Long.class).single();
        String insert = """
                insert into agreements (request_id, quote_id, terms_id, text, signed_name, signed_at, payment_id, installation_id)
                values (:request, :quote, 1, 'The agreement', :name, now(), :payment, :day)
                """;
        assertThatThrownBy(() -> jdbc.sql(insert).param("request", request).param("quote", quote).param("name", "Maya Okafor")
                .param("payment", failed).param("day", day).update())
                .hasMessageContaining("An agreement needs a payment of its own request that worked.");
        long worked = jdbc.sql("""
                insert into payments (request_id, what_for, amount_cents, worked, paid_at)
                values (:request, 'First payment', 150000, true, now()) returning id
                """).param("request", request).query(Long.class).single();
        // Without a signature.
        assertThatThrownBy(() -> jdbc.sql(insert).param("request", request).param("quote", quote).param("name", null)
                .param("payment", worked).param("day", day).update()).hasMessageContaining("agreements_are_signed");
        // With a day that was given back.
        jdbc.sql("update installations set freed_at = now() where id = :id").param("id", day).update();
        assertThatThrownBy(() -> jdbc.sql(insert).param("request", request).param("quote", quote).param("name", "Maya Okafor")
                .param("payment", worked).param("day", day).update())
                .hasMessageContaining("An agreement needs the day of its own request.");
        assertThat(count("agreements")).isZero();
    }

    @Test
    void aSignedAgreementCannotBeChangedEvenStraightInTheDatabase() throws Exception {
        assertThat(sign(maya, request, TUESDAY, true).status()).isEqualTo(200);
        assertThatThrownBy(() -> jdbc.sql("update agreements set text = 'Something else'").update())
                .hasMessageContaining("never changed");
        assertThatThrownBy(() -> jdbc.sql("update agreements set signed_name = 'Someone Else'").update())
                .hasMessageContaining("never changed");
        assertThatThrownBy(() -> jdbc.sql("delete from agreements").update()).hasMessageContaining("never changed");
        assertThatThrownBy(() -> jdbc.sql("update payments set amount_cents = 1").update()).hasMessageContaining("never changed");
        assertThat(jdbc.sql("select signed_name from agreements").query(String.class).single()).isEqualTo("Maya Okafor");
    }

    // ------------------------------------------------------------------ the address

    @Test
    void theAddressIsAskedForAgainWhenSheSignsBecauseWeCannotComeWithoutIt() throws Exception {
        Browser jordan = jordanWithAPrice("   ");
        long jordans = jordansRequestId();
        Map<String, Object> signing = row(myRequest(jordan, jordans).get("signing"));
        assertThat(signing).containsEntry("addressNeeded", true).containsEntry("payNowCents", 50000);
        assertThat((String) signing.get("text")).contains("The day you pick on this page, at the address you type on this page.");

        Map<String, Object> body = yes(jordans, TUESDAY, true);
        body.put("typedName", "Jordan Lee");
        assertThat(sign(jordan, jordans, body).json())
                .containsEntry("message", "Type the address of your home. We can't come without it.");
        body.put("address", "x".repeat(201));
        assertThat(sign(jordan, jordans, body).status()).isEqualTo(400);
        assertThat(count("installations")).isZero();
        assertThat(count("homes where address is null")).isEqualTo(1);

        body.put("address", "  9 Sample Road, 17011 ");
        assertThat(sign(jordan, jordans, body).status()).isEqualTo(200);
        assertThat(jdbc.sql("select h.address from homes h join requests r on r.home_id = h.id where r.id = :id")
                .param("id", jordans).query(String.class).single()).isEqualTo("9 Sample Road, 17011");
        assertThat(jdbc.sql("select text from agreements").query(String.class).single())
                .contains("Tuesday, January 26, 2027, at 9 Sample Road, 17011.")
                .contains("$500 today, when you sign.").contains("Homeification and Jordan Lee");

        // An address we already have is never replaced by what a page sends.
        Map<String, Object> mayas = yes(request, "2027-01-27", true);
        mayas.put("address", "1 Somewhere Else");
        assertThat(sign(maya, request, mayas).status()).isEqualTo(200);
        assertThat(count("homes where address = '123 Example Street, 17011'")).isEqualTo(1);
    }

    // ------------------------------------------------------------------ whose request, and which price

    @Test
    void aCustomerOnlyEverSignsTheirOwnRequestAndReadsTheirOwnAgreement() throws Exception {
        Browser jordan = jordanWithAPrice("9 Sample Road, 17011");
        long jordans = jordansRequestId();
        assertThat(sign(maya, request, TUESDAY, true).status()).isEqualTo(200);

        // Jordan tries Maya's numbers: every answer is the one for a request that doesn't exist.
        Map<String, Object> body = yes(request, TUESDAY, true);
        for (Answer answer : List.of(sign(jordan, request, body), cancel(jordan, request, true),
                jordan.post("/api/my/requests/" + request + "/fewer-rooms", "{\"text\": \"x\"}"),
                jordan.get("/api/my/requests/" + request + "/agreement"),
                jordan.get("/api/my/requests/" + request + "/receipt"),
                jordan.get("/api/my/requests/999999/agreement"))) {
            assertThat(answer.status()).isEqualTo(404);
            assertThat(answer.json()).containsEntry("message", "You have no request with this number.");
        }
        assertThat(statusOf(request)).isEqualTo("Signed and paid");
        // Jordan's own request with Maya's quote number is refused too.
        Map<String, Object> wrongPrice = yes(jordans, TUESDAY, true);
        wrongPrice.put("quoteId", sentQuoteOf(request));
        assertThat(sign(jordan, jordans, wrongPrice).json())
                .containsEntry("message", "Your price changed while you were looking at it. Look at your page again.");
        assertThat(jordan.get("/api/my/requests").body()).doesNotContain("Okafor").doesNotContain("123 Example Street");
        // Jordan hasn't signed: there is no agreement and no receipt to open.
        assertThat(jordan.get("/api/my/requests/" + jordans + "/agreement").status()).isEqualTo(404);
        assertThat(jordan.get("/api/my/requests/" + jordans + "/receipt").status()).isEqualTo(404);

        // Staff and visitors don't use the customer's own addresses.
        Browser priya = as("sales-specialist");
        assertThat(sign(priya, jordans, yes(jordans, TUESDAY, true)).status()).isEqualTo(403);
        assertThat(priya.get("/api/my/requests/" + request + "/agreement").status()).isEqualTo(403);
        assertThat(cancel(priya, request, true).status()).isEqualTo(403);
        assertThat(browser().get("/api/my/requests/" + request + "/agreement").status()).isEqualTo(401);
        Browser nobody = browser();
        nobody.get("/api/session");
        assertThat(sign(nobody, request, body).status()).isEqualTo(401);
        assertThat(historyOf("Tried to sign a customer's agreement, and was refused")).isEqualTo(1);
    }

    // ------------------------------------------------------------------ it costs too much

    @Test
    void itCostsTooMuchSoASalesSpecialistWritesANewQuoteAndOnlyTheNewestCanBeSigned() throws Exception {
        Browser priya = as("sales-specialist");
        long first = sentQuoteOf(request);
        assertThat(maya.post("/api/my/requests/" + request + "/fewer-rooms", "{\"text\": \"  \"}").status()).isEqualTo(400);
        assertThat(maya.post("/api/my/requests/" + request + "/fewer-rooms", "{\"text\": \"" + "x".repeat(501) + "\"}").status())
                .isEqualTo(400);
        assertThat(maya.post("/api/my/requests/" + request + "/fewer-rooms",
                "{\"text\": \"Only the kitchen and the living room, please\"}").status()).isEqualTo(200);
        // A double click asks once.
        assertThat(maya.post("/api/my/requests/" + request + "/fewer-rooms", "{\"text\": \"Only the kitchen\"}").json())
                .containsEntry("message", "We're writing you a new price already. We email you when it's ready.");
        assertThat(count("notes where from_customer and note like 'Asked for a price with fewer rooms: %'")).isEqualTo(1);
        assertThat(myRequest(maya, request)).containsEntry("askedForFewerRooms", true).containsEntry("status", "Quote sent");

        // Sales and Marketing sees it on its list and on the record. The status doesn't change.
        Map<String, Object> waiting = row(priya.get("/api/sales/requests").list().get(0));
        assertThat(waiting).containsEntry("toDo", "Write a new quote with fewer rooms").containsEntry("late", false);
        Map<String, Object> onRecord = mayasRequest(priya);
        assertThat(onRecord).containsEntry("fewerRooms", "Only the kitchen and the living room, please");
        assertThat(list(onRecord.get("actions"))).contains("quote");
        // Two working days later it is late, like any quote.
        clock.setTo(january(19, 11, 0));
        assertThat(row(priya.get("/api/sales/requests").list().get(0)))
                .containsEntry("toDo", "Write a new quote with fewer rooms. It is late: the sales manager is told")
                .containsEntry("late", true);

        // The new quote: the old one stays as it was sent, and she gets a new email.
        assertThat(press(priya, request, "quote", quoteOf(Map.of("hub", 1, "installation", 1, "bulb", 10))).status()).isEqualTo(200);
        long second = sentQuoteOf(request);
        assertThat(second).isNotEqualTo(first);
        assertThat(jdbc.sql("select total_cents from quotes order by id").query(Long.class).list()).containsExactly(300000L, 120000L);
        assertThat(count("quote_lines where quote_id = " + first)).isEqualTo(6);
        assertThat(count("emails where kind = 'quote'")).isEqualTo(2);
        Map<String, Object> mine = myRequest(maya, request);
        assertThat(mine).containsEntry("askedForFewerRooms", false);
        assertThat(row(mine.get("signing"))).containsEntry("payNowCents", 60000).containsEntry("quoteId", (int) second);
        assertThat(row(priya.get("/api/sales/requests/with-the-customer").list().get(0)))
                .containsEntry("toDo", "Wait for the customer's answer");
        assertThat(mayasRequest(priya)).containsEntry("fewerRooms", null);

        // She can only say yes to the newest one.
        Map<String, Object> old = yes(request, TUESDAY, true);
        old.put("quoteId", first);
        assertThat(sign(maya, request, old).json())
                .containsEntry("message", "Your price changed while you were looking at it. Look at your page again.");
        nothingIsSigned();
        assertThat(sign(maya, request, TUESDAY, true).status()).isEqualTo(200);
        assertThat(jdbc.sql("select a.quote_id || ' ' || p.amount_cents from agreements a join payments p on p.id = a.payment_id")
                .query(String.class).single()).isEqualTo(second + " 60000");
    }

    @Test
    void whileANewQuoteWaitsForTheSalesManagerTheOldPriceCannotBeSigned() throws Exception {
        Browser priya = as("sales-specialist");
        // A new quote is written only when she asks for a change.
        assertThat(maya.post("/api/my/requests/" + request + "/fewer-rooms", "{\"text\": \"Only the hub, please.\"}").status()).isEqualTo(200);
        assertThat(press(priya, request, "quote", quoteOf(Map.of("hub", 30))).status()).isEqualTo(200);
        assertThat((String) signing().get("whyNot")).startsWith("We're writing you a new price.");
        assertThat(sign(maya, request, TUESDAY, true).json()).containsEntry("message",
                "We're writing you a new price. We email you when it's ready, and then you can say yes here.");
        nothingIsSigned();
        assertThat(count("installations")).isZero();
    }

    @Test
    void aPriceOlderThan30DaysCannotBeSignedAndSalesIsToldToWriteANewOne() throws Exception {
        // Sent on January 15, valid until February 14. On that day she can still sign.
        clock.setTo(january(31, 10, 0).plusDays(14));
        assertThat(signing()).containsEntry("whyNot", null);
        clock.setTo(january(31, 10, 0).plusDays(15));
        assertThat((String) signing().get("whyNot")).isEqualTo("This price was valid until Sunday, February 14, 2027. "
                + "A sales specialist writes you a new one, and we email you when it's ready.");
        Map<String, Object> body = yes(request, "2027-03-01", true);
        assertThat(sign(maya, request, body).json()).containsEntry("message", (String) signing().get("whyNot"));
        nothingIsSigned();
        assertThat(count("installations")).isZero();
        assertThat(count("payments")).isZero();
        Browser priya = as("sales-specialist");
        assertThat(row(priya.get("/api/sales/requests").list().get(0)))
                .containsEntry("toDo", "Write a new quote: the price is no longer valid").containsEntry("late", true);
        assertThat(as("sales-manager").get("/api/sales/requests/late").list()).hasSize(1);

        // The new quote is valid for 30 days again, and can be signed.
        assertThat(press(priya, request, "quote", quoteOf(Map.of("hub", 1))).status()).isEqualTo(200);
        assertThat(signing()).containsEntry("whyNot", null);
        assertThat(sign(maya, request, "2027-03-01", true).status()).isEqualTo(200);
    }

    /** Jordan chose our visit, paid $199 for it, and the visit is made. The quote can be written. */
    private Browser jordanAfterOurVisit() throws Exception {
        Browser jordan = jordan("Owns", "Visit");
        long jordans = jordansRequestId();
        Browser luis = as("installation-manager");
        assertThat(jordan.post("/api/my/requests/" + jordans + "/visit", "{\"day\": \"2027-01-19\", \"part\": \"Morning\", \"paymentWorks\": true}")
                .status()).isEqualTo(200);
        long visit = jdbc.sql("select id from visits").query(Long.class).single();
        long dana = jdbc.sql("select id from people where first_name = 'Dana' and last_name = 'Brooks'").query(Long.class).single();
        assertThat(luis.post("/api/operations/visits/" + visit + "/who-goes", "{\"personId\": " + dana + "}").status()).isEqualTo(200);
        clock.setTo(january(19, 11, 0));
        Browser whoWent = as("installation-specialist");
        assertThat(whoWent.upload("/api/operations/visits/" + visit + "/photos", Map.of("kind", "Outlet", "roomId", ""),
                List.of(png("outlet.png"))).status()).isEqualTo(200);
        assertThat(whoWent.post("/api/operations/visits/" + visit + "/done", roomsWith(jordans, 2, 2)).status()).isEqualTo(200);
        listComplete(as("sales-specialist"), jordans);
        return jordan;
    }

    @Test
    void aVisitSheAlreadyPaidForIsTakenOffTheFirstPayment() throws Exception {
        // Jordan paid $199 for our visit, and the price is $1,000: $500 less $199 is $301 when they sign.
        Browser jordan = jordanAfterOurVisit();
        long jordans = jordansRequestId();
        assertThat(press(as("sales-specialist"), jordans, "quote", quoteOf(Map.of("hub", 1, "installation", 1))).status()).isEqualTo(200);

        Map<String, Object> signing = row(myRequest(jordan, jordans).get("signing"));
        assertThat(signing).containsEntry("payNowCents", 30100);
        assertThat((String) signing.get("text")).contains("$301 today, when you sign. You paid $199 for our visit, and we took it off.")
                .contains("The $199 for the visit we made isn't paid back.");
        Map<String, Object> body = yes(jordans, "2027-01-27", true);
        body.put("typedName", "Jordan Lee");
        assertThat(sign(jordan, jordans, body).status()).isEqualTo(200);
        assertThat(jdbc.sql("select what_for || ' ' || amount_cents from payments order by id").query(String.class).list())
                .containsExactly("Visit 19900", "First payment 30100");
        Map<String, Object> receipt = jordan.get("/api/my/requests/" + jordans + "/receipt").json();
        assertThat(list(receipt.get("paid")).stream().map(l -> row(l).get("what") + " " + row(l).get("amountCents")))
                .containsExactly("Our visit to check your home 19900", "First payment, when you signed 30100");

        // Cancelling in time gives back the first payment, and not the $199 of the visit we made.
        assertThat(cancel(jordan, jordans, true).status()).isEqualTo(200);
        assertThat(jdbc.sql("select approved_cents from refund_requests").query(Long.class).single()).isEqualTo(30100L);
    }

    @Test
    void whatTheFirstHalfCannotHoldOfTheVisitComesOffTheLastPayment() throws Exception {
        // A hub and two plugs are $300. The first half is $150, so $49 of the $199 is left for the second half.
        Browser jordan = jordanAfterOurVisit();
        long jordans = jordansRequestId();
        assertThat(press(as("sales-specialist"), jordans, "quote", quoteOf(Map.of("hub", 1, "plug-outside", 2))).status())
                .isEqualTo(200);

        // With the $199 of the visit, Jordan pays $300 in all, and never more than the price.
        assertThat(row(myRequest(jordan, jordans).get("quote"))).containsEntry("totalCents", 30000)
                .containsEntry("visitCreditCents", 19900).containsEntry("atSigningCents", 0)
                .containsEntry("afterTestingCents", 10100);
        assertThat((String) row(myRequest(jordan, jordans).get("signing")).get("text")).contains("Nothing today.")
                .contains("$101 after the installation");
    }
}
