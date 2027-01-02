package com.homeification;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** What the tests of step 5 share: saying yes as a customer, and a second customer who has a price. */
abstract class StepFiveTestBase extends StepFourTestBase {

    /** Tuesday, January 26: the day Maya picks. Friday the 22nd is the first day she could pick. */
    protected static final String TUESDAY = "2027-01-26";

    /** The history is kept when the demo starts over, so these tests count only what happened after they began. */
    private long historyBefore;

    @Override
    protected void startAt(String state) {
        super.startAt(state);
        historyBefore = jdbc.sql("select coalesce(max(id), 0) from history").query(Long.class).single();
    }

    @Override
    protected long historyOf(String what) {
        return jdbc.sql("select count(*) from history where what = :what and id > :before").param("what", what)
                .param("before", historyBefore).query(Long.class).single();
    }

    protected long sentQuoteOf(long requestId) {
        return jdbc.sql("select max(id) from quotes where request_id = :id and sent_at is not null")
                .param("id", requestId).query(Long.class).single();
    }

    /** What "Yes, go ahead" sends: the price the page showed, the day, the tick, a typed name, and the pretend payment. */
    protected Map<String, Object> yes(long requestId, String day, boolean paymentWorks) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("quoteId", sentQuoteOf(requestId));
        body.put("day", day);
        body.put("agreed", true);
        // A typed signature is the customer's own name.
        body.put("typedName", jdbc.sql("select c.first_name || ' ' || c.last_name from requests r "
                + "join customers c on c.id = r.customer_id where r.id = :id").param("id", requestId)
                .query(String.class).single());
        body.put("paymentWorks", paymentWorks);
        return body;
    }

    protected Answer sign(Browser customer, long requestId, Map<String, Object> body) throws Exception {
        return customer.post("/api/my/requests/" + requestId + "/sign", json(body));
    }

    protected Answer sign(Browser customer, long requestId, String day, boolean paymentWorks) throws Exception {
        return sign(customer, requestId, yes(requestId, day, paymentWorks));
    }

    protected Answer cancel(Browser customer, long requestId, boolean fullRefund) throws Exception {
        return customer.post("/api/my/requests/" + requestId + "/cancel", "{\"fullRefund\": " + fullRefund + "}");
    }

    /**
     * Jordan, a second customer, with a price of $1,000 they can say yes to: a hub and the
     * installation. `address` may be empty: then we ask for it when they sign.
     */
    protected Browser jordanWithAPrice(String address) throws Exception {
        ask(browser(), "Jordan", "Lee", "717-555-0199", JORDAN);
        long jordans = jordansRequestId();
        Browser priya = as("sales-specialist");
        Map<String, Object> answers = new LinkedHashMap<>(mayasAnswers());
        answers.put("address", address);
        answers.put("roomsInside", List.of("Living room", "Kitchen"));
        answers.put("outside", List.of());
        assertThat(confirm(priya, jordans, answers).status()).isEqualTo(200);
        assertThat(press(priya, jordans, "link").status()).isEqualTo(200);
        String link = jdbc.sql("select link from emails where link like '/choose-password#%' order by id desc limit 1")
                .query(String.class).single();
        Browser jordan = browser();
        jordan.get("/api/session");
        assertThat(jordan.post("/api/account-links/use", "{\"token\": \"" + link.substring(link.indexOf('#') + 1)
                + "\", \"password\": \"a-long-phrase-for-2027\"}").status()).isEqualTo(200);
        assertThat(send(jordan, jordans, "Outlet", null, png("outlet.png")).status()).isEqualTo(200);
        assertThat(jordan.post("/api/my/requests/" + jordans + "/send-list", roomsWith(jordans, 2, 2)).status()).isEqualTo(200);
        listComplete(priya, jordans);
        assertThat(press(priya, jordans, "quote", quoteOf(Map.of("hub", 1, "installation", 1))).status()).isEqualTo(200);
        assertThat(statusOf(jordans)).isEqualTo("Quote sent");
        return jordan;
    }

    /** The statuses of one request as the journey prints them: status, who has it, waiting for. */
    protected List<String> statusesOf(Browser reader, long customerId) throws Exception {
        Map<String, Object> request = row(list(record(reader, customerId).get("requests")).get(0));
        return list(request.get("statuses")).stream().map(s -> row(s).get("status")
                + (row(s).get("reason") == null ? "" : ": " + row(s).get("reason")) + " | " + row(s).get("whoHasIt")
                + " | " + row(s).get("waitingFor")).toList();
    }

    /** A small PNG picture as a drawn signature sends it. */
    protected static String drawn() throws Exception {
        return "data:image/png;base64," + java.util.Base64.getEncoder().encodeToString(
                java.nio.file.Files.readAllBytes(java.nio.file.Path.of("../database/seed/maya-signature.png")));
    }
}
