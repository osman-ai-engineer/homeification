package com.homeification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Step 6, the order: Supply Chain places it and ticks off what arrived, and Finance pays the supplier. */
class OrderTest extends StepSixTestBase {

    private Browser elena;
    private Browser omar;
    private Browser amara;
    private Browser maya;

    /** Elena took Maya's project and asked Supply Chain for the order. */
    @BeforeEach
    void elenaAskedForTheOrder() throws Exception {
        startAt("signed-and-paid");
        elena = as("project-specialist");
        omar = as("supply-chain-specialist");
        amara = as("accounting-associate");
        maya = as("maya");
        clock.setTo(january(18, 8, 45));
        act(elena, request, "take", null);
        act(elena, request, "ask-for-order", null);
    }

    private List<String> orderLines() {
        return jdbc.sql("select how_many || ' ' || piece from order_lines order by position").query(String.class).list();
    }

    @Test
    void mayasOrderIsExactlyTheJourneys() throws Exception {
        clock.setTo(january(18, 9, 0));

        Answer placed = place(omar, request, 140000);

        assertThat(placed.status()).isEqualTo(200);
        assertThat(orderLines()).containsExactly("20 Smart plugs, inside", "2 Smart plugs, outside (weatherproof)",
                "40 Smart bulbs", "12 Sensors that turn off the lights", "12 Switch covers with a button", "1 Hub");
        assertThat(nowOf(elena, mayasCustomerId())).isEqualTo("Ordered | Elena Petrova, Project specialist | The supplier");
        Map<String, Object> row = row(placed.list().get(0));
        assertThat(row).containsEntry("state", "Waiting for the supplier").containsEntry("billCents", 140000)
                .containsEntry("youMayWork", true);
        assertThat(row.get("billPaidAt")).isNull();
        // The project page and Maya's own page show it too.
        Map<String, Object> page = project(elena, request);
        assertThat(row(list(page.get("plan")).get(0)).get("state")).asString().startsWith("Placed on Mon, Jan 18, 9:00 am");
        assertThat(row(page.get("order"))).containsEntry("placedBy", "Omar Haddad");
        assertThat(myRequest(maya, request)).containsEntry("status", "Ordered");
        assertThat(list(installing(maya, request).get("order"))).hasSize(6);
        assertThat(installing(maya, request).get("arrivedAt")).isNull();
    }

    @Test
    void anOrderIsNotPlacedBeforeItIsAskedForAndNeverTwice() throws Exception {
        long jordans = signedJordan();
        // Nobody took Jordan's project, so nobody asked for an order.
        assertThat(place(omar, jordans, 50000).json().get("message"))
                .isEqualTo("No project specialist has taken this project yet.");
        act(elena, jordans, "take", null);
        assertThat(place(omar, jordans, 50000).json().get("message"))
                .isEqualTo("The project specialist hasn't asked for this order yet.");

        String body = "{\"seen\": " + seen(request) + ", \"billCents\": 140000}";
        // Money is whole cents: a bill with a fraction of a cent is refused, never rounded.
        assertThat(omar.post("/api/operations/orders/" + request + "/place", body.replace("140000", "140000.4")).status())
                .isEqualTo(400);
        assertThat(count("orders")).isZero();
        Answer first = omar.post("/api/operations/orders/" + request + "/place", body);
        // The second click sends what the page showed before the first one.
        Answer second = omar.post("/api/operations/orders/" + request + "/place", body);

        assertThat(first.status()).isEqualTo(200);
        assertThat(second.status()).isEqualTo(400);
        assertThat(count("orders")).isEqualTo(1);
        assertThat(count("supplier_bills")).isEqualTo(1);
        assertThat(count("order_lines")).isEqualTo(6);
        assertThat(place(omar, request, 140000).status()).isEqualTo(400);
        assertThat(count("orders")).isEqualTo(1);
    }

    /** Jordan, a second customer, who signed for a hub and the installation, on the same Tuesday. */
    private long signedJordan() throws Exception {
        clock.setTo(january(15, 12, 0));
        Browser jordan = jordanWithAPrice("9 Sample Road, 17011");
        long jordans = jordansRequestId();
        assertThat(sign(jordan, jordans, TUESDAY, true).status()).isEqualTo(200);
        clock.setTo(january(18, 8, 50));
        return jordans;
    }

    @Test
    void theBillNeedsAnAmount() throws Exception {
        assertThat(omar.post("/api/operations/orders/" + request + "/place", "{\"seen\": " + seen(request) + "}").status())
                .isEqualTo(400);
        assertThat(place(omar, request, 0).status()).isEqualTo(400);
        assertThat(place(omar, request, -5).status()).isEqualTo(400);
        assertThat(place(omar, request, 100_000_01L).status()).isEqualTo(400);
        assertThat(omar.post("/api/operations/orders/" + request + "/place", "{\"billCents\": 140000}").status())
                .isEqualTo(400);
        assertThat(count("orders")).isZero();
        assertThat(statusOf(request)).isEqualTo("Signed and paid");
    }

    @Test
    void onlyASupplyChainRolePlacesAndTicksOff() throws Exception {
        assertThat(elena.get("/api/operations/orders").status()).isEqualTo(403);
        assertThat(place(elena, request, 140000).status()).isEqualTo(403);
        assertThat(place(as("installation-manager"), request, 140000).status()).isEqualTo(403);
        Browser chief = asPerson("Theo", "Brandt", "chief-operations");
        assertThat(chief.get("/api/operations/orders").status()).isEqualTo(200);
        assertThat(row(chief.get("/api/operations/orders").list().get(0))).containsEntry("youMayWork", false);
        assertThat(place(chief, request, 140000).status()).isEqualTo(403);
        assertThat(count("orders")).isZero();
        assertThat(historyOf("Tried to place an order, and was refused")).isEqualTo(3);

        place(omar, request, 140000);
        assertThat(arrive(elena, request, 0).status()).isEqualTo(403);
        assertThat(statusOf(request)).isEqualTo("Ordered");
        assertThat(historyOf("Tried to tick off what arrived, and was refused")).isEqualTo(1);
    }

    @Test
    void nothingIsReadyToInstallWhileAPieceIsMissing() throws Exception {
        place(omar, request, 140000);
        clock.setTo(january(20, 10, 0));

        // Everything is here, except the hub.
        Answer most = arrive(omar, request, 1);

        assertThat(most.status()).isEqualTo(200);
        assertThat(statusOf(request)).isEqualTo("Ordered");
        assertThat(row(most.list().get(0))).containsEntry("state", "Waiting for the supplier");
        assertThat(emails("arrived")).isZero();
        assertThat(row(list(project(elena, request).get("plan")).get(1)).get("state"))
                .isEqualTo("86 of 87 smart devices have arrived");
        // The database refuses too, whatever the code does.
        assertThatThrownBy(() -> jdbc.sql("update orders set arrived_at = now()").update())
                .hasMessageContaining("An order has arrived only when every smart device has arrived.");

        clock.setTo(january(21, 14, 0));
        Answer all = arrive(omar, request, 0);

        assertThat(all.status()).isEqualTo(200);
        assertThat(nowOf(elena, mayasCustomerId()))
                .isEqualTo("Smart devices arrived | Elena Petrova, Project specialist | Project Management");
        assertThat(project(elena, request)).containsEntry("due", "Schedule the installation");
        assertThat(row(all.list().get(0))).containsEntry("state", "Arrived").containsEntry("youMayWork", false);
        assertThat(email("arrived").get("body")).asString()
                .isEqualTo("Hi Maya. Every smart device for your home has arrived. We'll see you on Tuesday, January 26.");
        assertThat(installing(maya, request).get("arrivedAt")).isNotNull();
        // What arrived stays arrived.
        assertThat(arrive(omar, request, 0).json().get("message")).isEqualTo("Everything of this order has arrived already.");
        assertThatThrownBy(() -> jdbc.sql("update order_lines set arrived = 0").update())
                .hasMessageContaining("What arrived is not taken back.");
        assertThat(emails("arrived")).isEqualTo(1);
    }

    @Test
    void whatArrivedIsNeverMoreThanWeOrdered() throws Exception {
        place(omar, request, 140000);
        long hub = jdbc.sql("select id from order_lines where piece_key = 'hub'").query(Long.class).single();
        String path = "/api/operations/orders/" + orderId(request) + "/arrived";

        assertThat(omar.post(path, "{\"lines\": [{\"lineId\": " + hub + ", \"arrived\": 2}]}").json().get("message"))
                .isEqualTo("We ordered 1 of \"Hub\". Type a number from 0 to 1.");
        assertThat(omar.post(path, "{\"lines\": [{\"lineId\": " + hub + ", \"arrived\": -1}]}").status()).isEqualTo(400);
        assertThat(omar.post(path, "{\"lines\": [{\"lineId\": " + hub + "}]}").status()).isEqualTo(400);
        assertThat(omar.post(path, "{\"lines\": [{\"lineId\": 999999, \"arrived\": 1}]}").status()).isEqualTo(400);
        assertThat(omar.post(path, "{\"lines\": []}").status()).isEqualTo(400);
        assertThat(omar.post(path, "{\"lines\": [null]}").status()).isEqualTo(400);
        assertThat(omar.post(path, "{}").status()).isEqualTo(400);
        assertThat(omar.post("/api/operations/orders/999999/arrived", "{\"lines\": []}").status()).isEqualTo(404);
        assertThat(jdbc.sql("select sum(arrived) from order_lines").query(Long.class).single()).isZero();
        // A number typed too high by mistake can be corrected while the order is not complete.
        assertThat(omar.post(path, "{\"lines\": [{\"lineId\": " + hub + ", \"arrived\": 1}]}").status()).isEqualTo(200);
        assertThat(omar.post(path, "{\"lines\": [{\"lineId\": " + hub + ", \"arrived\": 0}]}").status()).isEqualTo(200);
        assertThat(jdbc.sql("select sum(arrived) from order_lines").query(Long.class).single()).isZero();
    }

    @Test
    void financePaysTheSuppliersBillOnce() throws Exception {
        place(omar, request, 140000);
        Map<String, Object> bill = row(amara.get("/api/finance/supplier-bills").list().get(0));
        assertThat(bill).containsEntry("customer", "Maya Okafor").containsEntry("amountCents", 140000)
                .containsEntry("youMayPay", true);
        long id = ((Number) bill.get("id")).longValue();
        // Everyone in Finance sees the bill. Only an accounting role pays it.
        Browser planner = asPerson("Noor", "Aziz", "financial-planning-analyst");
        assertThat(row(planner.get("/api/finance/supplier-bills").list().get(0))).containsEntry("youMayPay", false);
        assertThat(planner.post("/api/finance/supplier-bills/" + id + "/pay", "{}").status()).isEqualTo(403);
        assertThat(omar.post("/api/finance/supplier-bills/" + id + "/pay", "{}").status()).isEqualTo(403);
        assertThat(omar.get("/api/finance/supplier-bills").status()).isEqualTo(403);
        assertThat(historyOf("Tried to pay a supplier's bill, and was refused")).isEqualTo(2);

        Answer paid = amara.post("/api/finance/supplier-bills/" + id + "/pay", "{}");

        assertThat(paid.status()).isEqualTo(200);
        assertThat(row(paid.list().get(0))).containsEntry("paidBy", "Amara Nwosu").containsEntry("youMayPay", false);
        Answer again = amara.post("/api/finance/supplier-bills/" + id + "/pay", "{}");
        assertThat(again.status()).isEqualTo(400);
        assertThat(again.json().get("message")).isEqualTo("This bill is paid already.");
        assertThat(amara.post("/api/finance/supplier-bills/999999/pay", "{}").status()).isEqualTo(404);
        assertThat(historyOf("Paid the supplier's bill of $1,400")).isEqualTo(1);
        assertThatThrownBy(() -> jdbc.sql("update supplier_bills set amount_cents = 1").update())
                .hasMessageContaining("A paid bill is never changed.");
        assertThat(row(project(elena, request).get("order")).get("billPaidAt")).isNotNull();
    }

    @Test
    void whenTheOrderIsLateMayaPicksANewDayForFree() throws Exception {
        place(omar, request, 140000);
        clock.setTo(january(22, 10, 0));
        assertThat(act(elena, request, "order-late", "{\"what\": \" \"}").json().get("message"))
                .isEqualTo("Write what is late or missing. The customer reads it.");
        // Before we say so, her day stays where it is.
        assertThat(maya.post("/api/my/requests/" + request + "/new-day", "{\"day\": \"2027-02-02\"}").json().get("message"))
                .isEqualTo("Your installation day stays as it is. To change it, please contact us.");
        long payments = count("payments");

        Answer told = act(elena, request, "order-late", "{\"what\": \"the hub comes a week later\"}");

        assertThat(told.status()).isEqualTo(200);
        assertThat(told.json()).containsEntry("mayMove", true).containsEntry("due", "Wait for the customer to pick a new day");
        assertThat(email("order-late").get("body")).asString().isEqualTo("Hi Maya. We're sorry. Part of your order is late: "
                + "the hub comes a week later. We can't install on Tuesday, January 26. Please pick a new day on your page. "
                + "It costs nothing.");
        assertThat(row(list(told.json().get("issues")).get(0))).containsEntry("kind", "Problem")
                .containsEntry("what", "The order is late: the hub comes a week later.")
                .containsEntry("whatWeDo", "The customer picks a new day for free.").containsEntry("state", "Open");
        assertThat(act(elena, request, "order-late", "{\"what\": \"again\"}").json().get("message"))
                .isEqualTo("The customer was told already, and picks a new day.");
        Map<String, Object> hers = installing(maya, request);
        assertThat(hers).containsEntry("mayMove", true).containsEntry("moneyBack", false)
                .containsEntry("moveWhy", "The order is late: the hub comes a week later");
        // The smart devices have to arrive first: the first day is five working days away.
        assertThat(list(hers.get("days")).get(0)).isEqualTo("2027-01-29");
        assertThat(maya.post("/api/my/requests/" + request + "/new-day", "{\"day\": \"2027-01-27\"}").status()).isEqualTo(400);
        assertThat(maya.post("/api/my/requests/" + request + "/new-day", "{\"day\": \"soon\"}").status()).isEqualTo(400);
        assertThat(maya.post("/api/my/requests/" + request + "/new-day", "{\"day\": \"2027-01-30\"}").status()).isEqualTo(400);

        Answer moved = maya.post("/api/my/requests/" + request + "/new-day", "{\"day\": \"2027-02-02\"}");

        assertThat(moved.status()).isEqualTo(200);
        assertThat(installationDay(request)).isEqualTo("2027-02-02");
        assertThat(count("payments")).isEqualTo(payments);
        assertThat(installing(maya, request)).containsEntry("mayMove", false).containsEntry("day", "2027-02-02");
        assertThat(email("new-day").get("subject")).isEqualTo("Your new installation day: Tuesday, February 2");
        assertThat(project(elena, request)).containsEntry("day", "2027-02-02").containsEntry("mayMove", false);
        // The old day is free again for someone else.
        assertThat(jdbc.sql("select count(*) from installations where day = date '2027-01-26' and freed_at is null")
                .query(Long.class).single()).isZero();
        assertThat(maya.post("/api/my/requests/" + request + "/new-day", "{\"day\": \"2027-02-03\"}").status()).isEqualTo(400);
    }

    @Test
    void nobodyPicksANewDayForSomeoneElse() throws Exception {
        place(omar, request, 140000);
        act(elena, request, "order-late", "{\"what\": \"the bulbs\"}");
        long jordans = signedJordan();
        Browser jordan = browser();
        jordan.get("/api/session");
        assertThat(jordan.signIn(JORDAN, "a-long-phrase-for-2027").status()).isEqualTo(200);

        assertThat(jordan.post("/api/my/requests/" + request + "/new-day", "{\"day\": \"2027-02-02\"}").status()).isEqualTo(404);
        assertThat(jordan.post("/api/my/requests/" + jordans + "/new-day", "{\"day\": \"2027-02-02\"}").status()).isEqualTo(400);
        assertThat(elena.post("/api/my/requests/" + request + "/new-day", "{\"day\": \"2027-02-02\"}").status()).isEqualTo(403);
        assertThat(installationDay(request)).isEqualTo(TUESDAY);
    }
}
