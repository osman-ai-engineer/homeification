package com.homeification;

import static org.assertj.core.api.Assertions.assertThat;

import com.homeification.service.technology.CompanyClock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;

/** What the tests of step 4 share: a point of Maya's journey to start from, and a second customer. */
abstract class StepFourTestBase extends TestBase {

    protected static final String JORDAN = "jordan.lee@example.com";

    @Autowired
    protected CompanyClock clock;

    /** Maya's request. */
    protected long request;

    @AfterEach
    void anEmptyCompanyAgain() {
        startOver();
    }

    /** Starts at one of the demo's states, which replays Maya's journey up to there. */
    protected void startAt(String state) {
        demo.startOver(state, null);
        request = mayasRequestId();
    }

    @SuppressWarnings("unchecked")
    protected static Map<String, Object> row(Object row) {
        return (Map<String, Object>) row;
    }

    @SuppressWarnings("unchecked")
    protected static List<Object> list(Object list) {
        return (List<Object>) list;
    }

    protected long jordansRequestId() {
        return jdbc.sql("select r.id from requests r join customers c on c.id = r.customer_id where c.email = :email")
                .param("email", JORDAN).query(Long.class).single();
    }

    protected long jordansCustomerId() {
        return jdbc.sql("select id from customers where email = :email").param("email", JORDAN).query(Long.class).single();
    }

    /**
     * A second customer, Jordan, who asked, confirmed the requirements on the first call, got the
     * private link and chose a password. The browser that comes back is signed in as Jordan.
     */
    protected Browser jordan(String ownsOrRents, String firstCheck) throws Exception {
        ask(browser(), "Jordan", "Lee", "717-555-0199", JORDAN);
        long jordans = jordansRequestId();
        Browser priya = as("sales-specialist");
        Map<String, Object> answers = new LinkedHashMap<>(mayasAnswers());
        answers.put("ownsOrRents", ownsOrRents);
        answers.put("firstCheck", firstCheck);
        answers.put("address", "9 Sample Road, 17011");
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
        return jordan;
    }

    /** Uploads files to a customer's own request, as the photo form does. */
    protected Answer send(Browser customer, long requestId, String kind, Long roomId, Upload... files) throws Exception {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("kind", kind);
        fields.put("roomId", roomId == null ? "" : String.valueOf(roomId));
        return customer.upload("/api/my/requests/" + requestId + "/photos", fields, List.of(files));
    }

    /** The photos of a request as its customer's page lists them. */
    protected List<Object> myPhotos(Browser customer, long requestId) throws Exception {
        return list(row(myRequest(customer, requestId).get("homeCheck")).get("photos"));
    }

    protected long newestPhotoId() {
        return jdbc.sql("select max(id) from photos").query(Long.class).single();
    }

    protected long historyOf(String what) {
        return jdbc.sql("select count(*) from history where what = :what").param("what", what).query(Long.class).single();
    }

    /** The newest email of one kind to a customer. */
    protected Map<String, Object> email(String kind) {
        return jdbc.sql("select subject, body, link, address from emails where kind = :kind order by id desc limit 1")
                .param("kind", kind).query().singleRow();
    }

    /** Marks the list and photos as complete, so the quote can be written. */
    protected void listComplete(Browser specialist, long requestId) throws Exception {
        assertThat(press(specialist, requestId, "list-complete").status()).isEqualTo(200);
    }
}
