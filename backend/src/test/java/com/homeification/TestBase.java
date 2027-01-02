package com.homeification;

import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import com.homeification.service.security.RateLimiter;
import com.homeification.service.technology.CompanyClock;
import com.homeification.service.technology.DemoStateService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.json.JsonParserFactory;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Starts the whole backend against a real PostgreSQL database, and talks to it over HTTP,
 * the way the website does. One database is shared by all the tests.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public abstract class TestBase {

    protected static final String ADMIN_PASSWORD = "only-for-these-tests";

    protected static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("homeification.admin-password", () -> ADMIN_PASSWORD);
        // The follow-ups run only when a test runs them, never by themselves in the middle of one.
        registry.add("homeification.follow-ups-cron", () -> "-");
        // The demo never starts over by itself in the middle of a test.
        registry.add("homeification.nightly-reset-cron", () -> "-");
    }

    @Autowired
    protected JdbcClient jdbc;

    @Autowired
    private Environment environment;

    @Autowired
    protected DemoStateService demo;

    @Autowired
    private RateLimiter limiter;

    @Autowired
    private PasswordEncoder passwords;

    private final List<Long> madeAccounts = new ArrayList<>();
    private final List<Long> madePeople = new ArrayList<>();

    /** Every test talks from the same address, so the limits of the public pages start again each time. */
    @BeforeEach
    void nobodyHasAskedYet() {
        limiter.forgetEveryone();
        // Wrong passwords of an earlier test never pause sign-in in a later one.
        jdbc.sql("update accounts set wrong_passwords = 0, paused_until = null where wrong_passwords > 0 or paused_until is not null")
                .update();
    }

    /** Empties what customers created, as the admin's "Start the demo over" does. */
    protected void startOver() {
        demo.startOver(DemoStateService.BRAND_NEW, null);
    }

    protected long count(String table) {
        return jdbc.sql("select count(*) from " + table).query(Long.class).single();
    }

    /** Leaves details through the chatbot, as a visitor does: a choice, a zip code in our area, then the details. */
    protected Answer ask(Browser visitor, String firstName, String lastName, String phone, String email) throws Exception {
        visitor.get("/api/chatbot");
        Answer opened = visitor.post("/api/chatbot/chats", "{\"picked\":\"I want to automate my home\"}");
        visitor.post("/api/chatbot/zip-code", "{\"zipCode\":\"17011\"}");
        return visitor.post("/api/chatbot/details", details(opened.json().get("chatId"), "I want to automate my home",
                "17011", firstName, lastName, phone, email));
    }

    protected Answer askAsMaya(Browser visitor) throws Exception {
        return ask(visitor, "Maya", "Okafor", "717-555-0101", "maya.okafor@example.com");
    }

    protected static String details(Object chatId, String picked, String zipCode, String firstName, String lastName,
            String phone, String email) {
        return """
                {"chatId": %s, "picked": "%s", "zipCode": "%s", "firstName": "%s", "lastName": "%s",
                 "phone": "%s", "email": "%s"}""".formatted(chatId, picked, zipCode, firstName, lastName, phone, email);
    }

    protected long mayasCustomerId() {
        return jdbc.sql("select id from customers where email = 'maya.okafor@example.com'").query(Long.class).single();
    }

    protected Browser browser() {
        return new Browser("http://localhost:" + environment.getProperty("local.server.port"));
    }

    // ------------------------------------------------------------------ part 2: Sales and Marketing's work

    protected long mayasRequestId() {
        return jdbc.sql("select id from requests where customer_id = :customer order by id desc limit 1")
                .param("customer", mayasCustomerId()).query(Long.class).single();
    }

    /** A browser signed in with one of the "Try as" accounts. */
    protected Browser as(String demoKey) throws Exception {
        Browser browser = browser();
        if (browser.signInAs(demoKey).status() != 200) {
            throw new IllegalStateException("No demo account called " + demoKey);
        }
        return browser;
    }

    /**
     * A browser signed in as someone who has no demo account, such as Marcus, the second sales
     * specialist. The person and their role are made if they don't exist, and the account is made
     * for this one test: `withoutTheTestAccounts` removes it afterwards.
     */
    protected Browser asPerson(String firstName, String lastName, String roleKey) throws Exception {
        String email = (firstName + "." + lastName).toLowerCase() + "@homeification.example";
        Long person = jdbc.sql("select id from people where lower(work_email) = :email").param("email", email)
                .query(Long.class).optional().orElse(null);
        if (person == null) {
            person = jdbc.sql("insert into people (first_name, last_name, work_email) values (:first, :last, :email) returning id")
                    .param("first", firstName).param("last", lastName).param("email", email).query(Long.class).single();
            jdbc.sql("""
                    insert into role_assignments (person_id, role_id, starts_on)
                    select :person, id, date '2026-01-05' from roles where key = :role
                    """).param("person", person).param("role", roleKey).update();
            madePeople.add(person);
        }
        String password = "only-for-this-test-1";
        long account = jdbc.sql("insert into accounts (person_id, email, password_hash) values (:person, :email, :hash) returning id")
                .param("person", person).param("email", email).param("hash", passwords.encode(password))
                .query(Long.class).single();
        madeAccounts.add(account);
        Browser browser = browser();
        if (browser.signIn(email, password).status() != 200) {
            throw new IllegalStateException("Could not sign in as " + email);
        }
        return browser;
    }

    @AfterEach
    void withoutTheTestAccounts() {
        for (long account : madeAccounts) {
            jdbc.sql("delete from sessions where account_id = :id").param("id", account).update();
            jdbc.sql("delete from accounts where id = :id").param("id", account).update();
        }
        madeAccounts.clear();
        if (!madePeople.isEmpty()) {
            // What customers created may point to these people, so it goes first.
            startOver();
        }
        for (long person : madePeople) {
            // Part 8: what People keeps about a made-up person, and what they proposed or decided.
            jdbc.sql("delete from people_changes where person_id = :id or proposed_by = :id or decided_by = :id")
                    .param("id", person).update();
            jdbc.sql("delete from employment where person_id = :id").param("id", person).update();
            jdbc.sql("update employment set approved_by = null where approved_by = :id").param("id", person).update();
            jdbc.sql("delete from training where person_id = :id").param("id", person).update();
            jdbc.sql("delete from goals where set_by = :id").param("id", person).update();
            jdbc.sql("delete from role_assignments where approved_by = :id").param("id", person).update();
            jdbc.sql("delete from role_assignments where person_id = :id").param("id", person).update();
            jdbc.sql("delete from people where id = :id").param("id", person).update();
        }
        madePeople.clear();
    }

    /** How many lines the history has. It is never emptied, so a test counts what was added after a mark. */
    protected long historyMark() {
        return jdbc.sql("select coalesce(max(id), 0) from history").query(Long.class).single();
    }

    /** How many lines with these words were written after a mark. */
    protected long historySince(long mark, String words) {
        return jdbc.sql("select count(*) from history where id > :mark and what like :what")
                .param("mark", mark).param("what", "%" + words + "%").query(Long.class).single();
    }

    protected long idOfPerson(String workEmail) {
        return jdbc.sql("select id from people where lower(work_email) = lower(:email)").param("email", workEmail)
                .query(Long.class).single();
    }

    /** The customer's record as this browser's role reads it. */
    @SuppressWarnings("unchecked")
    protected Map<String, Object> record(Browser browser, long customerId) throws Exception {
        Answer answer = browser.get("/api/customers/" + customerId + "/record");
        if (answer.status() != 200) {
            throw new IllegalStateException("The record answered " + answer.status());
        }
        return answer.json();
    }

    /** The first request on Maya's record, as this browser's role reads it. */
    @SuppressWarnings("unchecked")
    protected Map<String, Object> mayasRequest(Browser browser) throws Exception {
        return (Map<String, Object>) ((List<Object>) record(browser, mayasCustomerId()).get("requests")).get(0);
    }

    /** What a page sends back with an action: the status and the number of calls it showed. */
    protected String seen(long requestId) {
        Map<String, Object> row = jdbc.sql("""
                select (select max(id) from statuses where request_id = :id) as status,
                       (select count(*) from calls where request_id = :id) as calls
                """).param("id", requestId).query().singleRow();
        return "{\"statusId\": " + row.get("status") + ", \"calls\": " + row.get("calls") + "}";
    }

    /** Presses one of Sales and Marketing's buttons on a request, with what the page shows at this moment. */
    protected Answer press(Browser browser, long requestId, String action, String more) throws Exception {
        String body = "{\"seen\": " + seen(requestId) + (more == null || more.isBlank() ? "" : ", " + more) + "}";
        return browser.post("/api/sales/requests/" + requestId + "/" + action, body);
    }

    protected Answer press(Browser browser, long requestId, String action) throws Exception {
        return press(browser, requestId, action, null);
    }

    /** Maya's answers to the journey's twelve questions, as the requirements form sends them. */
    protected static Map<String, Object> mayasAnswers() {
        Map<String, Object> answers = new LinkedHashMap<>();
        answers.put("ownsOrRents", "Owns");
        answers.put("address", "123 Example Street, 17011");
        answers.put("ownWords", "Switch everything on and off from a phone app, with smart plugs in the outlets she has");
        answers.put("whatElse", "Lights that go off by themselves when nobody is in the room");
        answers.put("plugsOff", "The iron, the TV and the lamps");
        answers.put("neverOff", "The fridge and the Wi-Fi router");
        answers.put("kind", "A single-family home with four bedrooms and two bathrooms");
        answers.put("roomsInside", List.of("Bedroom 1", "Bedroom 2", "Bedroom 3", "Bedroom 4", "Bathroom 1",
                "Bathroom 2", "Living room", "Kitchen", "Pantry", "Finished basement", "Storage room", "Attached garage"));
        answers.put("outside", List.of("Front yard", "Backyard"));
        answers.put("counts", "Maya will count them, inside and outside");
        answers.put("firstCheck", "Customer");
        answers.put("heardFrom", "Billboard");
        answers.put("wants", List.of(
                Map.of("what", "Switch things on and off from her phone", "howToTry", "Turn each plug and light on and off in the app"),
                Map.of("what", "Lights off when nobody is in the room", "howToTry", "Leave each room, and wait ten minutes"),
                Map.of("what", "The iron, the TV and the lamps go off by themselves",
                        "howToTry", "Leave the iron on in an empty room, and press Goodnight for the rest"),
                Map.of("what", "The fridge and the Wi-Fi router never go off", "howToTry", "Press Goodnight, and check them")));
        answers.put("saidYes", true);
        return answers;
    }

    /** Confirms requirements on a request, with these answers. */
    protected Answer confirm(Browser browser, long requestId, Map<String, Object> answers) throws Exception {
        String fields = json(answers);
        return press(browser, requestId, "requirements", fields.substring(1, fields.length() - 1));
    }

    /** Writes a value as JSON: text, numbers, yes or no, lists and maps. */
    protected static String json(Object value) {
        if (value == null) {
            return "null";
        }
        if (value instanceof String text) {
            return "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\"";
        }
        if (value instanceof Map<?, ?> map) {
            return map.entrySet().stream().map(e -> json(String.valueOf(e.getKey())) + ": " + json(e.getValue()))
                    .collect(Collectors.joining(", ", "{", "}"));
        }
        if (value instanceof List<?> list) {
            return list.stream().map(TestBase::json).collect(Collectors.joining(", ", "[", "]"));
        }
        return String.valueOf(value);
    }

    // ------------------------------------------------------------------ part 3: the home check and the quote

    /** One of the photos Maya sends: a small, real PNG. */
    protected static byte[] seedPhoto(String name) throws Exception {
        return Files.readAllBytes(Path.of("../database/seed/photos", name));
    }

    protected static Upload png(String name) throws Exception {
        return new Upload(name, "image/png", seedPhoto("kitchen-outlet.png"));
    }

    /** The smallest files that start as a JPEG, a WebP photo and a PDF do. */
    protected static Upload jpeg(String name) {
        return new Upload(name, "image/jpeg", new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16, 'J', 'F', 'I', 'F'});
    }

    protected static Upload webp(String name) {
        return new Upload(name, "image/webp", new byte[] {'R', 'I', 'F', 'F', 4, 0, 0, 0, 'W', 'E', 'B', 'P', 'V', 'P', '8', ' '});
    }

    protected static Upload pdf(String name) {
        return new Upload(name, "application/pdf", "%PDF-1.4\n%%EOF\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    /** A customer's own request with this number, as their page gets it. */
    @SuppressWarnings("unchecked")
    protected Map<String, Object> myRequest(Browser customer, long requestId) throws Exception {
        return customer.get("/api/my/requests").list().stream().map(each -> (Map<String, Object>) each)
                .filter(each -> ((Number) each.get("id")).longValue() == requestId).findFirst().orElseThrow();
    }

    /** The rooms of a request as the list form sends them back, each with these counts. */
    protected String roomsWith(long requestId, int outlets, int lights) {
        List<String> rooms = jdbc.sql("""
                select m.id from rooms m join requests r on r.home_id = m.home_id where r.id = :id order by m.id
                """).param("id", requestId).query(Long.class).list().stream()
                .map(id -> "{\"id\": " + id + ", \"outlets\": " + outlets + ", \"lights\": " + lights
                        + ", \"pluggedIn\": \"Lamp\", \"toControl\": \"Lamp\"}").toList();
        return "{\"rooms\": [" + String.join(", ", rooms) + "]}";
    }

    protected long roomId(long requestId, String name) {
        return jdbc.sql("""
                select m.id from rooms m join requests r on r.home_id = m.home_id where r.id = :id and m.name = :name
                """).param("id", requestId).param("name", name).query(Long.class).single();
    }

    protected String statusOf(long requestId) {
        return jdbc.sql("select status from statuses where request_id = :id order by id desc limit 1")
                .param("id", requestId).query(String.class).single();
    }

    /** The smart device of the price guide with this key, such as "hub". */
    protected int piece(String key) {
        return jdbc.sql("select id from price_guide where key = :key").param("key", key).query(Integer.class).single();
    }

    /** What the quote form sends: how many of each smart device, and the three questions answered with yes. */
    protected String quoteOf(Map<String, Integer> howMany) {
        String lines = howMany.entrySet().stream()
                .map(e -> "{\"pieceId\": " + piece(e.getKey()) + ", \"howMany\": " + e.getValue() + "}")
                .collect(Collectors.joining(", "));
        return "\"lines\": [" + lines + "], \"electrician\": \"\", \"askedFor\": true, \"numbersMatch\": true, "
                + "\"fitsPhotos\": true";
    }

    /** A moment on the office clock in January 2027, such as Wednesday the 13th at 10:15. */
    protected static ZonedDateTime january(int day, int hour, int minute) {
        return ZonedDateTime.of(2027, 1, day, hour, minute, 0, 0, CompanyClock.ZONE);
    }

    /** The demo password of an account, read from the seed file as the backend reads it. */
    @SuppressWarnings("unchecked")
    protected static Map<String, Object> demoAccount(String key) throws Exception {
        Map<String, Object> json = JsonParserFactory.getJsonParser()
                .parseMap(Files.readString(Path.of("../database/seed/demo-accounts.json")));
        return ((List<Map<String, Object>>) json.get("accounts")).stream()
                .filter(a -> key.equals(a.get("key"))).findFirst().orElseThrow();
    }

    /** An answer from the backend. */
    public record Answer(int status, String body) {

        public Map<String, Object> json() {
            return JsonParserFactory.getJsonParser().parseMap(body);
        }

        public List<Object> list() {
            return JsonParserFactory.getJsonParser().parseList(body);
        }
    }

    /** A file as a form sends it: its name, what the browser says it is, and its bytes. */
    public record Upload(String name, String saysItIs, byte[] content) {
    }

    /** A file as the backend served it. */
    public record Opened(int status, Map<String, List<String>> headers, byte[] content) {

        public String text() {
            return new String(content, java.nio.charset.StandardCharsets.UTF_8);
        }

        public String header(String name) {
            return headers.entrySet().stream().filter(e -> e.getKey().equalsIgnoreCase(name))
                    .map(e -> String.join(", ", e.getValue())).findFirst().orElse(null);
        }
    }

    /** A browser of our own: it keeps cookies, and sends the anti-forgery token like the website does. */
    public static class Browser {

        private final String base;
        private final CookieManager cookies = new CookieManager();
        private final HttpClient http = HttpClient.newBuilder().cookieHandler(cookies).build();
        private boolean sendToken = true;
        private final Map<String, String> more = new LinkedHashMap<>();

        /** Sends this header with every request from now on, as a load balancer or a forger would. */
        public Browser with(String header, String value) {
            more.put(header, value);
            return this;
        }

        /** An answer with its headers, for a test that reads them. */
        public Opened send(String method, String path, String json) throws Exception {
            HttpRequest.Builder request = "GET".equals(method)
                    ? HttpRequest.newBuilder(URI.create(base + path)).GET()
                    : change(path).method(method, HttpRequest.BodyPublishers.ofString(json == null ? "" : json));
            more.forEach(request::header);
            HttpResponse<byte[]> response = http.send(request.build(), HttpResponse.BodyHandlers.ofByteArray());
            return new Opened(response.statusCode(), response.headers().map(), response.body());
        }

        Browser(String base) {
            this.base = base;
        }

        /** A forged request from another website can't read the token, so it comes without one. */
        public Browser withoutToken() {
            sendToken = false;
            return this;
        }

        public String cookie(String name) {
            return cookies.getCookieStore().getCookies().stream()
                    .filter(c -> c.getName().equals(name)).map(HttpCookie::getValue).findFirst().orElse(null);
        }

        public Answer get(String path) throws Exception {
            return send(HttpRequest.newBuilder(URI.create(base + path)).GET());
        }

        public Answer post(String path, String json) throws Exception {
            return send(change(path).POST(HttpRequest.BodyPublishers.ofString(json)));
        }

        public Answer delete(String path) throws Exception {
            return send(change(path).DELETE());
        }

        /** Sends a form with files, as the website's photo upload does. */
        public Answer upload(String path, Map<String, String> fields, List<Upload> files) throws Exception {
            String edge = "----homeification" + System.nanoTime();
            java.io.ByteArrayOutputStream form = new java.io.ByteArrayOutputStream();
            for (Map.Entry<String, String> field : fields.entrySet()) {
                form.write(("--" + edge + "\r\nContent-Disposition: form-data; name=\"" + field.getKey() + "\"\r\n\r\n"
                        + field.getValue() + "\r\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }
            for (Upload file : files) {
                form.write(("--" + edge + "\r\nContent-Disposition: form-data; name=\"files\"; filename=\"" + file.name()
                        + "\"\r\nContent-Type: " + file.saysItIs() + "\r\n\r\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
                form.write(file.content());
                form.write("\r\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }
            form.write(("--" + edge + "--\r\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
            HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(base + path))
                    .header("Content-Type", "multipart/form-data; boundary=" + edge);
            String token = cookie("XSRF-TOKEN");
            if (sendToken && token != null) {
                request.header("X-XSRF-TOKEN", token);
            }
            return send(request.POST(HttpRequest.BodyPublishers.ofByteArray(form.toByteArray())));
        }

        /** Opens a file, and keeps its bytes and its headers. */
        public Opened open(String path) throws Exception {
            HttpResponse<byte[]> response = http.send(HttpRequest.newBuilder(URI.create(base + path)).GET().build(),
                    HttpResponse.BodyHandlers.ofByteArray());
            return new Opened(response.statusCode(), response.headers().map(), response.body());
        }

        public Answer signInAs(String demoKey) throws Exception {
            get("/api/session");
            return post("/api/session/demo", "{\"key\":\"" + demoKey + "\"}");
        }

        public Answer signIn(String email, String password) throws Exception {
            get("/api/session");
            return post("/api/session", "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}");
        }

        private HttpRequest.Builder change(String path) {
            HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(base + path))
                    .header("Content-Type", "application/json");
            String token = cookie("XSRF-TOKEN");
            if (sendToken && token != null) {
                request.header("X-XSRF-TOKEN", token);
            }
            return request;
        }

        private Answer send(HttpRequest.Builder request) throws Exception {
            more.forEach(request::header);
            HttpResponse<String> response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
            return new Answer(response.statusCode(), response.body());
        }
    }
}
