package com.homeification;

import static org.assertj.core.api.Assertions.assertThat;

import com.homeification.service.technology.CompanyClock;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** The demo states of step 3: each one replays Maya's journey at the journey's own days and times. */
class JourneyStateTest extends TestBase {

    @Autowired
    private CompanyClock clock;

    @AfterEach
    void anEmptyCompanyAgain() {
        startOver();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> row(Object row) {
        return (Map<String, Object>) row;
    }

    @SuppressWarnings("unchecked")
    private static List<Object> list(Object list) {
        return (List<Object>) list;
    }

    /** The statuses table as the journey prints it: status, since when on the office clock, who has it, waiting for. */
    private List<String> statusTable() {
        return jdbc.sql("""
                select s.status || ' | ' || to_char(s.since at time zone 'America/New_York', 'FMDy FMMon FMDD FMHH12:MI am')
                       || ' | ' || coalesce((select p.first_name from people p where p.id = s.who_has_it), 'Nobody yet')
                       || ' | ' || s.waiting_for
                from statuses s order by s.id
                """).query(String.class).list();
    }

    @Test
    void newRequestIsWednesdayMorningWithMayasRowOnTheList() throws Exception {
        demo.startOver("new-request", null);

        assertThat(clock.today().toString()).isEqualTo("2027-01-13");
        assertThat(statusTable()).containsExactly("New | Tue Jan 12 7:42 pm | Nobody yet | Sales and Marketing");
        assertThat(count("customers")).isEqualTo(1);
        assertThat(count("calls")).isZero();
        // The "we got your request" email from step 2, and nothing late yet.
        assertThat(jdbc.sql("select kind from emails").query(String.class).list()).doesNotContain("call-late");

        Browser priya = as("sales-specialist");
        Map<String, Object> waiting = row(priya.get("/api/sales/requests").list().get(0));
        assertThat(waiting).containsEntry("customer", "Maya Okafor").containsEntry("status", "New")
                .containsEntry("whoHasIt", "Nobody yet").containsEntry("toDo", "First call").containsEntry("late", false);
        assertThat(list(mayasRequest(priya).get("actions"))).contains("take");
        // Maya can open her page: she has one of the "Try as" accounts.
        assertThat(as("maya").get("/api/my/requests").list()).hasSize(1);
    }

    @Test
    void waitingForPhotosReproducesTheJourneysStatusTable() throws Exception {
        demo.startOver("waiting-for-photos", null);

        assertThat(statusTable()).containsExactly(
                "New | Tue Jan 12 7:42 pm | Nobody yet | Sales and Marketing",
                "Called, no answer | Wed Jan 13 10:15 am | Priya | The customer",
                "Call agreed | Wed Jan 13 10:40 am | Priya | Thursday, lunchtime",
                "Requirements confirmed | Thu Jan 14 12:30 pm | Priya | Sales and Marketing",
                "Waiting for photos | Thu Jan 14 12:45 pm | Priya | The customer");
        assertThat(clock.today().toString()).isEqualTo("2027-01-14");

        // The record shows the same table, with Maya's name, and how long each status lasted, to the second.
        Browser priya = as("sales-specialist");
        Map<String, Object> request = mayasRequest(priya);
        List<Object> statuses = list(request.get("statuses"));
        assertThat(statuses.stream().map(s -> row(s).get("status") + " | " + row(s).get("whoHasIt") + " | "
                + row(s).get("waitingFor") + " | " + row(s).get("lastedSeconds")).limit(4)).containsExactly(
                "New | Nobody yet | Sales and Marketing | 52380",
                "Called, no answer | Priya Raman, Sales specialist | Maya | 1500",
                "Call agreed | Priya Raman, Sales specialist | Thursday, lunchtime | 93000",
                "Requirements confirmed | Priya Raman, Sales specialist | Sales and Marketing | 900");
        assertThat(row(statuses.get(4))).containsEntry("status", "Waiting for photos").containsEntry("waitingFor", "Maya");
        assertThat(request).containsEntry("status", "Waiting for photos").containsEntry("waitingFor", "Maya")
                .containsEntry("whoHasIt", "Priya Raman, Sales specialist").containsEntry("heardFrom", "Billboard")
                .containsEntry("toDo", "Wait for the list and photos").containsEntry("answered", null);
        assertThat(list(request.get("actions"))).containsExactly("ask-again", "unsafe-outlet", "call", "close");

        // The calls: one she missed, and the one with her answers.
        assertThat(jdbc.sql("""
                select to_char(called_at at time zone 'America/New_York', 'FMDy FMHH12:MI am') || ' ' || answered || ' ' || about
                from calls order by id
                """).query(String.class).list())
                .containsExactly("Wed 10:15 am false First call", "Thu 12:30 pm true The agreed call: the requirements");

        // Her home: twelve rooms inside and two yards, not counted yet.
        assertThat(count("rooms where not outside")).isEqualTo(12);
        assertThat(count("rooms where outside")).isEqualTo(2);
        assertThat(count("rooms where outlets is not null or lights is not null")).isZero();
        assertThat(count("wants")).isEqualTo(4);
        Map<String, Object> requirements = row(request.get("requirements"));
        assertThat(requirements).containsEntry("ownsOrRents", "Owns").containsEntry("address", "123 Example Street, 17011")
                .containsEntry("neverOff", "The fridge and the Wi-Fi router").containsEntry("firstCheck", "Customer")
                .containsEntry("confirmedBy", "Priya Raman");
        assertThat(list(requirements.get("roomsInside"))).hasSize(12).contains("Finished basement", "Attached garage");
        assertThat(list(requirements.get("outside"))).containsExactly("Front yard", "Backyard");

        // The emails, in the order she got them, and her answer to the second.
        assertThat(jdbc.sql("select subject from emails order by id").query(String.class).list()).endsWith(
                "We tried to call you. When is a good time?", "Check your home yourself");
        assertThat(jdbc.sql("select link from emails order by id desc limit 1").query(String.class).single())
                .isEqualTo("/portal/customer");
        assertThat(count("notes where from_customer and note = 'A good time for the call: Tomorrow, at lunchtime'")).isEqualTo(1);
        assertThat(count("account_links")).isZero();

        // Maya's own page says what to do next, and shows what she confirmed.
        Map<String, Object> mine = row(as("maya").get("/api/my/requests").list().get(0));
        assertThat(mine).containsEntry("status", "Waiting for photos").containsEntry("asksForATime", false);
        assertThat((String) mine.get("forYou")).contains("count your outlets and lights").contains("photo");
        assertThat(row(mine.get("requirements"))).containsEntry("ownWords",
                "Switch everything on and off from a phone app, with smart plugs in the outlets she has");
    }

    @Test
    void photosReceivedIsFridayMorningWithMayasListOf50Outlets() throws Exception {
        demo.startOver("photos-received", null);

        assertThat(clock.here().toString()).startsWith("2027-01-15T09:00");
        assertThat(statusTable()).endsWith(
                "Waiting for photos | Thu Jan 14 12:45 pm | Priya | The customer",
                "Photos received | Thu Jan 14 9:30 pm | Priya | Sales and Marketing");
        assertThat(statusTable()).hasSize(6);

        // "There are 50: 45 inside and 5 outside." 40 lights, and 22 things she wants to control from her phone.
        Browser priya = as("sales-specialist");
        Map<String, Object> request = mayasRequest(priya);
        Map<String, Object> check = row(request.get("homeCheck"));
        assertThat(check).containsEntry("outletsInside", 45).containsEntry("outletsOutside", 5).containsEntry("lights", 40)
                .containsEntry("toControl", 22).containsEntry("rents", false).containsEntry("listCheckedBy", null);
        assertThat(list(check.get("rooms"))).hasSize(14);
        // "The fridge, the Wi-Fi router and the washer need nothing from us."
        assertThat(jdbc.sql("select string_agg(plugged_in, ', ') from rooms").query(String.class).single())
                .contains("Fridge", "Wi-Fi router", "washer");
        assertThat(jdbc.sql("select string_agg(to_control, ', ') from rooms").query(String.class).single().toLowerCase())
                .doesNotContain("fridge").doesNotContain("router").doesNotContain("washer");
        // Her three photos, each a real picture kept in the database.
        assertThat(list(check.get("photos")).stream().map(photo -> row(photo).get("kind") + " | " + row(photo).get("room") + " | "
                + row(photo).get("fileName") + " | " + row(photo).get("contentType") + " | " + row(photo).get("sentBy")))
                .containsExactly("Outlet | Kitchen | kitchen-outlet.png | image/png | The customer",
                        "Outlet | Storage room | storage-room-outlet.png | image/png | The customer",
                        "Light socket | Living room | living-room-light.png | image/png | The customer");
        assertThat(jdbc.sql("select to_char(sent_at at time zone 'America/New_York', 'FMDy FMHH12:MI am') from photos")
                .query(String.class).list()).containsOnly("Thu 9:30 pm");
        assertThat(priya.open(row(list(check.get("photos")).get(0)).get("address").toString()).status()).isEqualTo(200);

        assertThat(request).containsEntry("status", "Photos received").containsEntry("waitingFor", "Sales and Marketing")
                .containsEntry("toDo", "Go through the list and photos").containsEntry("late", false);
        assertThat(list(request.get("actions")))
                .containsExactly("ask-again", "unsafe-outlet", "electrician", "list-complete", "product-question", "call", "close");
        assertThat(list(request.get("quotes"))).isEmpty();
        assertThat(count("quotes")).isZero();
        assertThat(count("emails where kind in ('quote', 'quote-late', 'photos-reminder')")).isZero();
        Map<String, Object> waiting = row(priya.get("/api/sales/requests").list().get(0));
        assertThat(waiting).containsEntry("customer", "Maya Okafor").containsEntry("toDo", "Go through the list and photos");
        Map<String, Object> mine = row(as("maya").get("/api/my/requests").list().get(0));
        assertThat(mine).containsEntry("status", "Photos received");
        assertThat(mine.get("quote")).isNull();
    }

    @Test
    void quoteSentReproducesTheJourneysStatusTableAndThe3000QuoteLineByLine() throws Exception {
        demo.startOver("quote-sent", null);

        assertThat(clock.here().toString()).startsWith("2027-01-15T11:00");
        assertThat(statusTable()).containsExactly(
                "New | Tue Jan 12 7:42 pm | Nobody yet | Sales and Marketing",
                "Called, no answer | Wed Jan 13 10:15 am | Priya | The customer",
                "Call agreed | Wed Jan 13 10:40 am | Priya | Thursday, lunchtime",
                "Requirements confirmed | Thu Jan 14 12:30 pm | Priya | Sales and Marketing",
                "Waiting for photos | Thu Jan 14 12:45 pm | Priya | The customer",
                "Photos received | Thu Jan 14 9:30 pm | Priya | Sales and Marketing",
                "Quote sent | Fri Jan 15 11:00 am | Priya | The customer");

        // Step 4's table, with how long each status lasted: 8 hours 45 minutes, then 13 and a half hours.
        Browser priya = as("sales-specialist");
        Map<String, Object> request = mayasRequest(priya);
        List<Object> statuses = list(request.get("statuses"));
        assertThat(statuses.stream().skip(4).map(s -> row(s).get("status") + " | " + row(s).get("whoHasIt") + " | "
                + row(s).get("waitingFor") + " | " + row(s).get("lastedSeconds")).limit(2)).containsExactly(
                "Waiting for photos | Priya Raman, Sales specialist | Maya | " + (8 * 3600 + 45 * 60),
                "Photos received | Priya Raman, Sales specialist | Sales and Marketing | " + (13 * 3600 + 30 * 60));
        assertThat(row(statuses.get(6))).containsEntry("status", "Quote sent").containsEntry("waitingFor", "Maya");
        assertThat(request).containsEntry("status", "Quote sent").containsEntry("toDo", "Wait for the customer's answer");

        // The quote, line by line, as the journey prints it.
        assertThat(jdbc.sql("""
                select l.piece || ' | ' || l.how_many || ' | ' || l.unit || ' | ' || l.price_cents / 100 || ' | '
                       || l.price_cents * l.how_many / 100
                from quote_lines l order by l.position
                """).query(String.class).list()).containsExactly(
                "Smart plugs, inside | 20 | each | 25 | 500",
                "Smart plugs, outside (weatherproof) | 2 | each | 50 | 100",
                "Smart bulbs | 40 | each | 20 | 800",
                "Sensors that turn off the lights | 12 | a room | 50 | 600",
                "Hub | 1 | a home | 200 | 200",
                "Installation, app, set-up and switch covers | 1 | a home | 800 | 800");
        Map<String, Object> quote = row(list(request.get("quotes")).get(0));
        assertThat(quote).containsEntry("totalCents", 300000).containsEntry("state", "Sent").containsEntry("current", true)
                .containsEntry("writtenBy", "Priya Raman").containsEntry("checkedBy", null).containsEntry("validUntil", "2027-02-14")
                .containsEntry("electrician", "Two of your outlets have only two holes, so our plugs won't fit. If you want to "
                        + "use them, a licensed electrician has to change them first. That isn't in our price.");
        assertThat(list(quote.get("lines"))).hasSize(6);
        assertThat(count("quotes")).isEqualTo(1);
        // Maya's is $3,000, so Priya sent it herself: nobody had to check it.
        assertThat(jdbc.sql("""
                select to_char(sent_at at time zone 'America/New_York', 'FMDy FMHH12:MI am') || ' ' || (checked_by is null)
                from quotes
                """).query(String.class).single()).isEqualTo("Fri 11:00 am true");
        // Two outlets in the storage room are for an electrician.
        assertThat(jdbc.sql("select name || ' ' || for_electrician || ' ' || for_electrician_why from rooms where for_electrician > 0")
                .query(String.class).list()).containsExactly("Storage room 2 only two holes");

        // "At 11:00, Maya gets an email: 'Your price is ready', with a private link."
        Map<String, Object> email = jdbc.sql("""
                select subject, body, link, to_char(sent_at at time zone 'America/New_York', 'FMDy FMHH12:MI am') as at
                from emails order by id desc limit 1
                """).query().singleRow();
        assertThat(email).containsEntry("subject", "Your price is ready").containsEntry("link", "/portal/customer")
                .containsEntry("at", "Fri 11:00 am").containsEntry("body", "Hi Maya. Your price is $3,000. It's one fixed "
                        + "price, with every smart device listed, and it's valid until Sunday, February 14, 2027.");

        // Her own page shows the price with every smart device.
        Map<String, Object> mine = row(as("maya").get("/api/my/requests").list().get(0));
        Map<String, Object> hers = row(mine.get("quote"));
        assertThat(hers).containsEntry("totalCents", 300000).containsEntry("atSigningCents", 150000)
                .containsEntry("afterTestingCents", 150000).containsEntry("valid", true);
        assertThat(list(hers.get("lines")).stream().map(line -> row(line).get("piece") + " " + row(line).get("howMany") + " "
                + row(line).get("totalCents"))).containsExactly("Smart plugs, inside 20 50000",
                "Smart plugs, outside (weatherproof) 2 10000", "Smart bulbs 40 80000",
                "Sensors that turn off the lights 12 60000", "Hub 1 20000",
                "Installation, app, set-up and switch covers 1 80000");
    }

    @Test
    void signedAndPaidReproducesStep5sStatusTableOnFridayNight() throws Exception {
        demo.startOver("signed-and-paid", null);

        assertThat(clock.here().toString()).startsWith("2027-01-15T21:20");
        // Step 5's status table: "Quote sent" lasted 10 hours 20 minutes, and now Project Management has it.
        assertThat(jdbc.sql("""
                select s.status || ' | ' || to_char(s.since at time zone 'America/New_York', 'FMDy, FMHH12:MI am')
                       || ' | ' || coalesce((select p.first_name from people p where p.id = s.who_has_it), s.department)
                       || ' | ' || s.waiting_for
                from statuses s order by s.id desc limit 2
                """).query(String.class).list()).containsExactly(
                "Signed and paid | Fri, 9:20 pm | Project Management | Project Management",
                "Quote sent | Fri, 11:00 am | Priya | The customer");
        assertThat(statusTable()).hasSize(8);
        Browser priya = as("sales-specialist");
        Map<String, Object> request = mayasRequest(priya);
        List<Object> statuses = list(request.get("statuses"));
        assertThat(statuses.stream().skip(6).map(s -> row(s).get("status") + " | " + row(s).get("whoHasIt") + " | "
                + row(s).get("waitingFor") + " | " + row(s).get("lastedSeconds")).limit(1)).containsExactly(
                "Quote sent | Priya Raman, Sales specialist | Maya | " + (10 * 3600 + 20 * 60));
        assertThat(row(statuses.get(7))).containsEntry("status", "Signed and paid")
                .containsEntry("whoHasIt", "Project Management").containsEntry("waitingFor", "Project Management");
        assertThat(request).containsEntry("status", "Signed and paid").containsEntry("whoHasIt", "Project Management");

        // She picked Tuesday, January 26, signed with her finger, and paid $1,500, all at 9:20 pm.
        assertThat(jdbc.sql("""
                select i.day::text || ' | ' || p.amount_cents || ' | ' || p.worked || ' | ' || (a.signature_image is not null)
                       || ' | ' || to_char(a.signed_at at time zone 'America/New_York', 'FMDy FMHH12:MI am')
                       || ' | ' || to_char(p.paid_at at time zone 'America/New_York', 'FMDy FMHH12:MI am')
                       || ' | ' || (i.held_until is null)
                from agreements a join payments p on p.id = a.payment_id join installations i on i.id = a.installation_id
                """).query(String.class).list())
                .containsExactly("2027-01-26 | 150000 | true | true | Fri 9:20 pm | Fri 9:20 pm | true");
        assertThat(count("payments")).isEqualTo(1);
        assertThat(count("refund_requests")).isZero();

        // "Thank you, Maya. We'll see you on January 26."
        Map<String, Object> email = jdbc.sql("""
                select subject, link, to_char(sent_at at time zone 'America/New_York', 'FMDy FMHH12:MI am') as at
                from emails order by id desc limit 1
                """).query().singleRow();
        assertThat(email).containsEntry("subject", "Thank you, Maya. We'll see you on January 26.")
                .containsEntry("link", "/portal/customer").containsEntry("at", "Fri 9:20 pm");

        // Her page, and Project Management's first page.
        Browser maya = as("maya");
        Map<String, Object> mine = row(maya.get("/api/my/requests").list().get(0));
        assertThat(mine).containsEntry("status", "Signed and paid");
        assertThat(row(mine.get("signed"))).containsEntry("day", "2027-01-26").containsEntry("paidCents", 150000)
                .containsEntry("canCancel", true).containsEntry("fullRefund", true);
        assertThat((String) maya.get("/api/my/requests/" + mine.get("id") + "/agreement").json().get("text"))
                .contains("Tuesday, January 26, 2027, at 123 Example Street, 17011.");
        List<Object> projects = as("project-specialist").get("/api/projects/new").list();
        assertThat(projects).hasSize(1);
        assertThat(row(projects.get(0))).containsEntry("customer", "Maya Okafor").containsEntry("day", "2027-01-26");
    }

    @Test
    void everyTableOfStep5IsEmptiedWhenTheDemoStartsOverAndTheTermsArePutBack() throws Exception {
        demo.startOver("signed-and-paid", null);
        assertThat(count("agreements")).isEqualTo(1);
        assertThat(count("installations")).isEqualTo(1);
        Browser maya = as("maya");
        long request = mayasRequestId();
        assertThat(maya.post("/api/my/requests/" + request + "/cancel", "{\"fullRefund\": true}").status()).isEqualTo(200);
        long refund = jdbc.sql("select id from refund_requests").query(Long.class).single();
        assertThat(as("accounting-associate").post("/api/finance/refunds/" + refund + "/pay", "{}").status()).isEqualTo(200);
        assertThat(count("refunds_paid")).isEqualTo(1);

        demo.startOver("brand-new", null);
        for (String table : List.of("agreements", "installations", "refund_requests", "refunds_paid", "payments", "statuses")) {
            assertThat(count(table)).as(table).isZero();
        }
        // The terms the company started with are there again, as version 1.
        assertThat(jdbc.sql("select version || ' ' || valid_from from agreement_terms").query(String.class).list())
                .containsExactly("1 2026-01-05");
    }

    @Test
    void everyTableOfStep4IsEmptiedWhenTheDemoStartsOver() throws Exception {
        demo.startOver("quote-sent", null);
        assertThat(count("photos")).isEqualTo(3);
        assertThat(count("quote_lines")).isEqualTo(6);
        demo.startOver("brand-new", null);
        for (String table : List.of("photos", "quotes", "quote_lines", "price_questions", "visits", "payments")) {
            assertThat(count(table)).as(table).isZero();
        }
        // The guides and the open days are put back as they start.
        assertThat(count("home_check_guide")).isEqualTo(6);
        assertThat(count("price_guide")).isEqualTo(6);
        assertThat(count("open_days where day <= date '2027-01-12'")).isZero();
        assertThat(count("open_days")).isPositive();
        // Thirteen accounts on the sign-in page, as before.
        assertThat(count("accounts")).isEqualTo(13);
    }

    @Test
    void theAdminChoosesAStateAndStartingOverEmptiesItAgain() throws Exception {
        Browser admin = browser();
        admin.signIn("ines.moreau@homeification.example", ADMIN_PASSWORD);
        assertThat(admin.post("/api/technology/demo/start-over", "{\"state\":\"waiting-for-photos\"}").status()).isEqualTo(200);
        assertThat(count("statuses")).isEqualTo(5);
        // Choosing it twice gives the same company, not two of them.
        assertThat(admin.post("/api/technology/demo/start-over", "{\"state\":\"waiting-for-photos\"}").status()).isEqualTo(200);
        assertThat(count("statuses")).isEqualTo(5);
        assertThat(count("requests")).isEqualTo(1);

        assertThat(admin.post("/api/technology/demo/start-over", "{\"state\":\"brand-new\"}").status()).isEqualTo(200);
        for (String table : List.of("requests", "statuses", "calls", "requirements", "wants", "rooms", "homes", "notes",
                "emails", "account_links")) {
            assertThat(count(table)).as(table).isZero();
        }
        assertThat(clock.today().toString()).isEqualTo("2027-01-12");
        // Maya's account is one of the "Try as" accounts, so it stays.
        assertThat(count("accounts where email = 'maya.okafor@example.com'")).isEqualTo(1);
    }

    /** The last rows of the status table as step 6 prints them: status, since, who has it, waiting for. */
    private List<String> lastStatuses(int howMany) {
        List<String> all = jdbc.sql("""
                select s.status || ' | ' || to_char(s.since at time zone 'America/New_York', 'FMDy FMMon FMDD FMHH12:MI am')
                       || ' | ' || coalesce((select p.first_name from people p where p.id = s.who_has_it), s.department)
                       || ' | ' || s.waiting_for
                from statuses s order by s.id
                """).query(String.class).list();
        return all.subList(all.size() - howMany, all.size());
    }

    @Test
    void orderedIsMondayMorningWithMayasOrderAtTheSupplier() throws Exception {
        demo.startOver("ordered", null);

        assertThat(clock.here().toString()).startsWith("2027-01-18T09:00");
        assertThat(lastStatuses(2)).containsExactly(
                "Signed and paid | Fri Jan 15 9:20 pm | Project Management | Project Management",
                "Ordered | Mon Jan 18 9:00 am | Elena | The supplier");
        // Maya's order, exactly: what she bought, and a switch cover with a button for each sensor room.
        assertThat(jdbc.sql("select piece || ' ' || how_many || ' ' || arrived from order_lines order by position")
                .query(String.class).list()).containsExactly("Smart plugs, inside 20 0",
                        "Smart plugs, outside (weatherproof) 2 0", "Smart bulbs 40 0",
                        "Sensors that turn off the lights 12 0", "Switch covers with a button 12 0", "Hub 1 0");
        Browser elena = as("project-specialist");
        Map<String, Object> request = mayasRequest(elena);
        assertThat(request).containsEntry("status", "Ordered")
                .containsEntry("whoHasIt", "Elena Petrova, Project specialist").containsEntry("waitingFor", "The supplier");
        assertThat(elena.get("/api/projects/new").list()).isEmpty();
        assertThat(row(elena.get("/api/projects").list().get(0))).containsEntry("customer", "Maya Okafor")
                .containsEntry("yours", true);
        // Finance has the supplier's bill to pay.
        assertThat(count("supplier_bills where paid_at is null")).isEqualTo(1);
        assertThat(as("maya").get("/api/my/requests").list()).hasSize(1);
    }

    @Test
    void readyToInstallIsThursdayAfternoonWithEverythingArrivedAndTheTeamChosen() throws Exception {
        demo.startOver("ready-to-install", null);

        assertThat(clock.here().toString()).startsWith("2027-01-21T15:00");
        // At 2:00 pm everything arrived and Elena scheduled the installation. At 3:00 pm Luis chose the team.
        assertThat(lastStatuses(5)).containsExactly(
                "Signed and paid | Fri Jan 15 9:20 pm | Project Management | Project Management",
                "Ordered | Mon Jan 18 9:00 am | Elena | The supplier",
                "Smart devices arrived | Thu Jan 21 2:00 pm | Elena | Project Management",
                "Smart devices arrived | Thu Jan 21 2:00 pm | Elena | Operations",
                "Ready to install | Thu Jan 21 3:00 pm | Elena | The day the customer picked");
        assertThat(jdbc.sql("""
                select p.first_name || ' ' || p.last_name from project_team t join people p on p.id = t.added_by
                where t.day is not null
                """).query(String.class).list()).containsExactly("Luis Ortega", "Luis Ortega");
        assertThat(count("order_lines where arrived <> how_many")).isZero();
        assertThat(count("supplier_bills where paid_at is not null")).isEqualTo(1);
        assertThat(jdbc.sql("""
                select p.first_name || ', ' || t.role from project_team t join people p on p.id = t.person_id
                where t.removed_at is null order by t.id
                """).query(String.class).list()).containsExactly("Elena, Project specialist",
                        "Dana, Installation specialist", "Birch, Installer");
        Browser elena = as("project-specialist");
        Map<String, Object> request = mayasRequest(elena);
        // On the pages, "the customer" has her name.
        assertThat(request).containsEntry("status", "Ready to install").containsEntry("waitingFor", "The day Maya picked");
        assertThat(row(request.get("project"))).containsEntry("day", "2027-01-26")
                .containsEntry("due", "Wait for the installation on Tuesday, January 26");
        // The day before has not come: Maya has no email about who is coming yet.
        assertThat(count("emails where kind = 'who-is-coming'")).isZero();
        assertThat(count("emails where kind = 'arrived'")).isEqualTo(1);
    }

    @Test
    void installingIsTuesdayMorningWithDanaInTheHome() throws Exception {
        demo.startOver("installing", null);

        assertThat(clock.here().toString()).startsWith("2027-01-26T09:00");
        assertThat(lastStatuses(2)).containsExactly(
                "Ready to install | Thu Jan 21 3:00 pm | Elena | The day the customer picked",
                "Installing | Tue Jan 26 9:00 am | Dana | Operations");
        // On Monday, the working day before, Maya was told who is coming. Once.
        assertThat(jdbc.sql("select body from emails where kind = 'who-is-coming'").query(String.class).list())
                .containsExactly("Hi Maya. Dana and one more team member will be with you tomorrow, between 9 and 9:30 am. "
                        + "This is Dana's picture, so you know who is at your door.");
        assertThat(jdbc.sql("select to_char(sent_at at time zone 'America/New_York', 'FMDy FMMon FMDD FMHH12:MI am') "
                + "from emails where kind = 'who-is-coming'").query(String.class).single()).isEqualTo("Mon Jan 25 9:00 am");
        assertThat(count("pieces")).isZero();
        Map<String, Object> request = mayasRequest(as("project-specialist"));
        assertThat(request).containsEntry("status", "Installing")
                .containsEntry("whoHasIt", "Dana Brooks, Installation specialist").containsEntry("waitingFor", "Operations");
    }

    @Test
    void testingIsTuesdayAfternoonWithEveryPieceMarkedInItsRoom() throws Exception {
        demo.startOver("testing", null);

        assertThat(clock.here().toString()).startsWith("2027-01-26T15:00");
        // Step 6's status table, whole.
        assertThat(lastStatuses(7)).containsExactly(
                "Signed and paid | Fri Jan 15 9:20 pm | Project Management | Project Management",
                "Ordered | Mon Jan 18 9:00 am | Elena | The supplier",
                "Smart devices arrived | Thu Jan 21 2:00 pm | Elena | Project Management",
                "Smart devices arrived | Thu Jan 21 2:00 pm | Elena | Operations",
                "Ready to install | Thu Jan 21 3:00 pm | Elena | The day the customer picked",
                "Installing | Tue Jan 26 9:00 am | Dana | Operations",
                "Testing | Tue Jan 26 3:00 pm | Dana | The customer");
        Browser elena = as("project-specialist");
        Map<String, Object> request = mayasRequest(elena);
        List<Object> statuses = list(request.get("statuses"));
        assertThat(statuses.stream().skip(statuses.size() - 7).map(s -> row(s).get("status") + " | "
                + row(s).get("whoHasIt") + " | " + row(s).get("waitingFor"))).containsExactly(
                        "Signed and paid | Project Management | Project Management",
                        "Ordered | Elena Petrova, Project specialist | The supplier",
                        "Smart devices arrived | Elena Petrova, Project specialist | Project Management",
                        "Smart devices arrived | Elena Petrova, Project specialist | Operations",
                        "Ready to install | Elena Petrova, Project specialist | The day Maya picked",
                        "Installing | Dana Brooks, Installation specialist | Operations",
                        "Testing | Dana Brooks, Installation specialist | Maya");
        // Every smart device is marked in its room: 87 of them, and the hub is in the living room.
        assertThat(jdbc.sql("select piece_key || ' ' || sum(how_many) from pieces where removed_at is null "
                + "group by piece_key order by piece_key").query(String.class).list()).containsExactly("bulb 40", "hub 1",
                        "plug-inside 20", "plug-outside 2", "sensor 12", "switch-cover 12");
        assertThat(jdbc.sql("select r.name from pieces p join rooms r on r.id = p.room_id where p.piece_key = 'hub'")
                .query(String.class).single()).isEqualTo("Living room");
        assertThat(count("pieces where btrim(controls) = ''")).isZero();
        assertThat(jdbc.sql("select count(*) from notes where note like 'Set up Goodnight:%'").query(Long.class).single())
                .isEqualTo(1);
        List<Object> pieces = list(row(request.get("project")).get("pieces"));
        assertThat(pieces.stream().mapToInt(p -> ((Number) row(p).get("howMany")).intValue()).sum()).isEqualTo(87);
        // Maya has her list of things to try, on her page and in an email.
        Map<String, Object> hers = row(row(as("maya").get("/api/my/requests").list().get(0)).get("installing"));
        assertThat(list(hers.get("toTry"))).isNotEmpty();
        assertThat(count("emails where kind = 'test-list'")).isEqualTo(1);
        assertThat(count("accounts")).isEqualTo(13);
    }
    /** The journey's test table: what she asked for, and her answer in each round. */
    private List<String> testTable() {
        return jdbc.sql("""
                select w.what || ' | ' || w.how_to_try || ' | ' || string_agg(case when a.works then 'Yes' else 'No' end, ' | ' order by a.round)
                from wants w join test_answers a on a.want_id = w.id
                group by w.id, w.what, w.how_to_try, w.position order by w.position
                """).query(String.class).list();
    }

    @Test
    void somethingToFixIsTuesdayNightWithOneNoInHerOwnWords() throws Exception {
        demo.startOver("something-to-fix", null);

        assertThat(clock.here().toString()).startsWith("2027-01-26T22:00");
        assertThat(lastStatuses(2)).containsExactly(
                "Testing | Tue Jan 26 3:00 pm | Dana | The customer",
                "Something to fix | Tue Jan 26 10:00 pm | Dana | Operations");
        // Tuesday: Yes, No, Yes, Yes.
        assertThat(testTable()).containsExactly(
                "Switch things on and off from her phone | Turn each plug and light on and off in the app | Yes",
                "Lights off when nobody is in the room | Leave each room, and wait ten minutes | No",
                "The iron, the TV and the lamps go off by themselves | Leave the iron on in an empty room, and press Goodnight for the rest | Yes",
                "The fridge and the Wi-Fi router never go off | Press Goodnight, and check them | Yes");
        assertThat(jdbc.sql("select comment from test_answers where not works").query(String.class).single())
                .isEqualTo("Not in one of the kids' rooms.");
        assertThat(jdbc.sql("select why from fixes").query(String.class).single())
                .isEqualTo("Lights off when nobody is in the room: Not in one of the kids' rooms.");
        // She doesn't pay, and nobody asks her to.
        assertThat(count("payments")).isEqualTo(1);
        assertThat(count("test_lists")).isZero();
        Map<String, Object> request = mayasRequest(as("installation-specialist"));
        assertThat(request).containsEntry("status", "Something to fix")
                .containsEntry("whoHasIt", "Dana Brooks, Installation specialist").containsEntry("waitingFor", "Operations");
        assertThat(row(as("installation-specialist").get("/api/operations/jobs").list().get(0)))
                .containsEntry("toDo", "Call Maya, and plan the fix");
        assertThat(count("accounts")).isEqualTo(13);
    }

    @Test
    void testingAgainIsThursdayAfterDanaMovedTheSensor() throws Exception {
        demo.startOver("testing-again", null);

        assertThat(clock.here().toString()).startsWith("2027-01-28T17:30");
        assertThat(lastStatuses(3)).containsExactly(
                "Testing | Tue Jan 26 3:00 pm | Dana | The customer",
                "Something to fix | Tue Jan 26 10:00 pm | Dana | Operations",
                "Testing | Thu Jan 28 5:30 pm | Dana | The customer");
        // Dana called on Wednesday morning, and went back on Thursday at 5:30 pm.
        assertThat(jdbc.sql("select to_char(called_at at time zone 'America/New_York', 'FMDy FMMon FMDD FMHH12:MI am') || ' | ' "
                + "|| about from calls order by id desc limit 1").query(String.class).single()).isEqualTo("Wed Jan 27 9:30 am | "
                        + "The fix: \"Is there anything in that room that moves?\" \"Only the curtain. It's above the heater.\"");
        Map<String, Object> fix = jdbc.sql("""
                select f.day::text as day, f.at_time::text as at_time, p.first_name as who, f.what_we_did, f.outcome,
                       to_char(f.done_at at time zone 'America/New_York', 'FMDy FMMon FMDD FMHH12:MI am') as done
                from fixes f join people p on p.id = f.who_goes
                """).query().singleRow();
        assertThat(fix).containsEntry("day", "2027-01-28").containsEntry("at_time", "17:30:00").containsEntry("who", "Dana")
                .containsEntry("outcome", "Fixed").containsEntry("done", "Thu Jan 28 5:30 pm")
                .containsEntry("what_we_did", "Moved the sensor to another wall, away from the curtain above the heater. "
                        + "It took ten minutes.");
        // It cost Maya nothing, and she has not signed or paid.
        assertThat(count("payments")).isEqualTo(1);
        assertThat(count("extras")).isZero();
        assertThat(count("test_lists")).isZero();
        Map<String, Object> hers = row(row(as("maya").get("/api/my/requests").list().get(0)).get("testing"));
        assertThat(hers).containsEntry("canAnswer", true).containsEntry("canSign", false).containsEntry("nextRound", 2)
                .containsEntry("lastPaymentCents", 150000);
        assertThat(count("emails where kind = 'fix-planned'")).isEqualTo(1);
        assertThat(count("emails where kind = 'try-again'")).isEqualTo(1);
    }

    @Test
    void finishedIsThursdayNightSignedPaidAndHandedOver() throws Exception {
        demo.startOver("finished", null);

        assertThat(clock.here().toString()).startsWith("2027-01-28T21:30");
        // Step 7's status table, whole. "Finished" waits for nobody.
        assertThat(jdbc.sql("""
                select s.status || ' | ' || to_char(s.since at time zone 'America/New_York', 'FMDy FMMon FMDD FMHH12:MI am')
                       || ' | ' || coalesce((select p.first_name from people p where p.id = s.who_has_it), s.department)
                       || ' | ' || coalesce(s.waiting_for, 'Nobody')
                from statuses s order by s.id desc limit 4
                """).query(String.class).list()).containsExactly(
                        "Finished | Thu Jan 28 9:30 pm | Customer Service | Nobody",
                        "Testing | Thu Jan 28 5:30 pm | Dana | The customer",
                        "Something to fix | Tue Jan 26 10:00 pm | Dana | Operations",
                        "Testing | Tue Jan 26 3:00 pm | Dana | The customer");
        // The journey's test table: Tuesday Yes, No, Yes, Yes. Thursday all Yes.
        assertThat(testTable()).containsExactly(
                "Switch things on and off from her phone | Turn each plug and light on and off in the app | Yes | Yes",
                "Lights off when nobody is in the room | Leave each room, and wait ten minutes | No | Yes",
                "The iron, the TV and the lamps go off by themselves | Leave the iron on in an empty room, and press Goodnight for the rest | Yes | Yes",
                "The fridge and the Wi-Fi router never go off | Press Goodnight, and check them | Yes | Yes");
        // Signed with her finger, and both payments: $3,000 in all.
        assertThat(jdbc.sql("select what_for || ' ' || amount_cents || ' ' || worked from payments order by id")
                .query(String.class).list()).containsExactly("First payment 150000 true", "Last payment 150000 true");
        Map<String, Object> list = jdbc.sql("select round, signature_image is not null as drawn, free_help_until::text as help, "
                + "warranty_until::text as warranty from test_lists").query().singleRow();
        assertThat(list).containsEntry("drawn", true).containsEntry("help", "2027-02-27").containsEntry("warranty", "2028-01-28");
        assertThat(((Number) list.get("round")).intValue()).isEqualTo(2);
        assertThat(count("emails where kind = 'finished'")).isEqualTo(1);
        // Elena closed the project, and Customer Service has Maya, with what is in her home.
        assertThat(jdbc.sql("select p.first_name from projects j join people p on p.id = j.closed_by").query(String.class)
                .single()).isEqualTo("Elena");
        Map<String, Object> request = mayasRequest(as("customer-support-specialist"));
        assertThat(request).containsEntry("status", "Finished").containsEntry("whoHasIt", "Customer Service");
        assertThat(request.get("waitingFor")).isNull();
        assertThat(row(as("customer-support-specialist").get("/api/service/customers").list().get(0)))
                .containsEntry("customer", "Maya Okafor").containsEntry("pieces", 87).containsEntry("openCents", 0);
        assertThat(as("project-specialist").get("/api/projects").list()).isEmpty();
        assertThat(as("installation-specialist").get("/api/operations/jobs").list()).isEmpty();
        assertThat(count("accounts")).isEqualTo(13);
    }

    /** A ticket's statuses as step 8's table prints them: status, since, who has it, waiting for. */
    private List<String> ticketTable() {
        return jdbc.sql("""
                select s.status || ' | ' || to_char(s.since at time zone 'America/New_York', 'FMDy, FMMon FMDD, FMHH12:MI am')
                       || ' | ' || coalesce((select p.first_name from people p where p.id = s.who_has_it), 'Nobody yet')
                       || ' | ' || coalesce(s.waiting_for, 'Nobody')
                from ticket_statuses s order by s.id
                """).query(String.class).list();
    }

    @Test
    void needsHelpIsTuesdayNightWithHerTicketNewAndNobodyOnItYet() throws Exception {
        demo.startOver("needs-help", null);

        assertThat(clock.here().toString()).startsWith("2027-02-09T20:40");
        assertThat(ticketTable()).containsExactly("New | Tue, Feb 9, 8:40 pm | Nobody yet | Customer Service");
        assertThat(jdbc.sql("select text from messages").query(String.class).list())
                .containsExactly("The living room light goes off while I'm reading.");
        // The ticket has its own status. Her request stays "Finished".
        assertThat(mayasRequest(as("customer-support-specialist"))).containsEntry("status", "Finished");
        Map<String, Object> row = row(as("customer-support-specialist").get("/api/service/tickets").list().get(0));
        assertThat(row).containsEntry("from", "Maya Okafor").containsEntry("whoHasIt", "Nobody yet")
                .containsEntry("waitingFor", "Customer Service").containsEntry("status", "New");
        assertThat(count("emails where kind = 'happy'")).isZero();
        assertThat(count("accounts")).isEqualTo(13);
    }

    @Test
    void ticketSolvedReproducesStepEightsTableAndTheLessonIsTold() throws Exception {
        demo.startOver("ticket-solved", null);

        assertThat(clock.here().toString()).startsWith("2027-02-11T09:00");
        // Step 8's ticket table, whole.
        assertThat(ticketTable()).containsExactly(
                "New | Tue, Feb 9, 8:40 pm | Nobody yet | Customer Service",
                "Answered | Wed, Feb 10, 9:05 am | Sam | The customer",
                "Solved | Wed, Feb 10, 9:00 pm | Sam | Nobody");
        // The messages, word for word.
        assertThat(jdbc.sql("select coalesce((select p.first_name from people p where p.id = m.written_by), 'Maya') || ': ' || m.text "
                + "from messages m order by m.id").query(String.class).list()).containsExactly(
                        "Maya: The living room light goes off while I'm reading.",
                        "Sam: Hi Maya. Your sensor looks for movement, and when you read, you hardly move. So it thinks the "
                                + "room is empty. In the app, open Living room, then Sensor, and change 10 minutes to 30. If "
                                + "that doesn't help, write back, and I'll call you.",
                        "Maya: It works. Thank you.");
        // How long each status lasted, as the page counts it: almost 12 and a half hours, then almost 12 hours.
        Browser sam = as("customer-support-specialist");
        long ticket = jdbc.sql("select id from tickets").query(Long.class).single();
        List<Object> statuses = list(sam.get("/api/service/tickets/" + ticket).json().get("statuses"));
        assertThat(row(statuses.get(0))).containsEntry("lastedSeconds", 12 * 3600 + 25 * 60)
                .containsEntry("whoHasIt", "Nobody yet").containsEntry("waitingFor", "Customer Service");
        assertThat(row(statuses.get(1))).containsEntry("lastedSeconds", 11 * 3600 + 55 * 60)
                .containsEntry("whoHasIt", "Sam Carter, Customer support specialist").containsEntry("waitingFor", "Maya");
        assertThat(row(statuses.get(2))).containsEntry("waitingFor", "Nobody");
        assertThat(row(statuses.get(2)).get("lastedSeconds")).isNull();
        assertThat(count("emails where kind = 'ticket-answer'")).isEqualTo(1);
        assertThat(mayasRequest(sam)).containsEntry("status", "Finished");
        // "One ticket helps the next customer": Operations and Product and Services read it on their portals.
        Map<String, Object> lesson = row(as("installation-specialist").get("/api/lessons").list().get(0));
        assertThat(lesson).containsEntry("whatWeDo", "From now on, Dana asks every customer: \"Where do you sit still?\" "
                + "Those rooms get 30 minutes from the first day.").containsEntry("toldBy", "Sam Carter");
        assertThat(count("accounts")).isEqualTo(13);
    }

    @Test
    void noMoreRoundsIsMondayNightAndSheAnsweredTheOneQuestion() throws Exception {
        demo.startOver("no-more-rounds", null);

        assertThat(clock.here().toString()).startsWith("2027-03-01T22:00");
        // Her 30 days ended on Saturday, February 27. We asked on the next working day, in the morning.
        assertThat(jdbc.sql("select to_char(sent_at at time zone 'America/New_York', 'FMDy, FMMon FMDD, FMHH12:MI am') || ' | ' "
                + "|| subject from emails where kind = 'happy'").query(String.class).list())
                .containsExactly("Mon, Mar 1, 9:00 am | Are you happy with your home?");
        assertThat(jdbc.sql("select body from emails where kind = 'happy'").query(String.class).single())
                .contains("ended on Saturday, February 27").contains("your warranty goes on until January 28, 2028")
                .contains("You don't have to.");
        assertThat(jdbc.sql("select happy || ' | ' || words || ' | ' "
                + "|| to_char(answered_at at time zone 'America/New_York', 'FMDy, FMMon FMDD, FMHH12:MI am') from happy_answers")
                .query(String.class).list()).containsExactly("true | Yes. I don't walk around at night anymore. | Mon, Mar 1, 10:00 pm");
        // Nora and the chief executive officer read it: a first name, and a journey of 16 days.
        Map<String, Object> said = row(list(as("ceo").get("/api/executive/what-customers-say").json().get("thisWeek")).get(0));
        assertThat(said).containsEntry("firstName", "Maya").containsEntry("words", "Yes. I don't walk around at night anymore.")
                .containsEntry("journeyDays", 16);
        // The ticket of step 8 stays solved, and a yes opens no other.
        assertThat(ticketTable()).hasSize(3);
        assertThat(count("emails where kind = 'happy-again'")).isZero();
        assertThat(mayasRequest(as("customer-support-specialist"))).containsEntry("status", "Finished");
        assertThat(count("accounts")).isEqualTo(13);
    }
}
