package com.homeification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.dao.DataAccessException;

/** Step 2 of the journey: someone asks for help through the chatbot. */
class AskingTest extends TestBase {

    private static final String PICKED = "I want to automate my home";

    @BeforeEach
    void anEmptyCompany() {
        startOver();
    }

    @Test
    void theChatbotGreetsWithTheJourneysWordsAndOnlyThreeChoices() throws Exception {
        Answer answer = browser().get("/api/chatbot");
        assertThat(answer.status()).isEqualTo(200);
        assertThat(answer.json()).containsEntry("greeting",
                "Hi! I'm Homeification's Customer Support ChatBot. What can we help you with?");
        assertThat(answer.json().get("choices")).isEqualTo(List.of(
                "I want to automate my home", "I want to lower my energy bills", "I want to explore my options"));
    }

    @Test
    void pickingAChoiceIsCountedAndTheChatbotAsksForTheZipCode() throws Exception {
        Browser visitor = browser();
        visitor.get("/api/chatbot");
        Answer answer = visitor.post("/api/chatbot/chats", "{\"picked\":\"I want to lower my energy bills\"}");
        assertThat(answer.status()).isEqualTo(200);
        assertThat(answer.json()).containsEntry("says", "Great! First, what's your zip code?");
        assertThat(count("chats")).isEqualTo(1);
        assertThat(count("chats where left_details")).isZero();
        assertThat(count("requests")).isZero();
    }

    @Test
    void thereIsNoBoxToTypeIn() throws Exception {
        Browser visitor = browser();
        visitor.get("/api/chatbot");
        Answer answer = visitor.post("/api/chatbot/chats", "{\"picked\":\"I want all my old outlets changed\"}");
        assertThat(answer.status()).isEqualTo(400);
        assertThat(answer.json()).containsEntry("message", "Please pick one of the choices.");
        assertThat(count("chats")).isZero();
    }

    @Test
    void aZipCodeInOurAreaGetsGoodNews() throws Exception {
        Browser visitor = browser();
        visitor.get("/api/chatbot");
        Answer answer = visitor.post("/api/chatbot/zip-code", "{\"zipCode\":\" 17011 \"}");
        assertThat(answer.json()).containsEntry("served", true).containsEntry("says",
                "Good news, we work in your area. Please leave your details, and our sales team will call you.");
        assertThat(count("outside_area")).isZero();
    }

    @Test
    void aZipCodeOutsideOurAreaIsToldAtOnceAndOnlyTheZipCodeIsSaved() throws Exception {
        Browser visitor = browser();
        visitor.get("/api/chatbot");
        long customers = count("customers");
        Answer answer = visitor.post("/api/chatbot/zip-code", "{\"zipCode\":\"90210\"}");
        assertThat(answer.status()).isEqualTo(200);
        assertThat(answer.json()).containsEntry("served", false)
                .containsEntry("says", "Sorry, we don't work in your area yet.");
        assertThat(jdbc.sql("select zip_code from outside_area").query(String.class).list()).containsExactly("90210");
        assertThat(count("customers")).isEqualTo(customers);
        assertThat(count("requests")).isZero();
    }

    @ParameterizedTest
    @CsvSource({"1701", "170111", "abcde", "''", "17 011"})
    void aZipCodeHasFiveNumbers(String typed) throws Exception {
        Browser visitor = browser();
        visitor.get("/api/chatbot");
        Answer answer = visitor.post("/api/chatbot/zip-code", "{\"zipCode\":\"" + typed + "\"}");
        assertThat(answer.status()).isEqualTo(400);
        assertThat(answer.json()).containsEntry("message", "A zip code has five numbers, such as 17011.");
        assertThat(count("outside_area")).isZero();
    }

    @Test
    void mayaLeavesHerDetailsAndOneRowArrivesForSalesAndMarketing() throws Exception {
        long customers = count("customers");
        Answer answer = askAsMaya(browser());
        assertThat(answer.status()).isEqualTo(200);
        assertThat(answer.json()).containsEntry("says",
                "Thank you, Maya. Our sales team will call you, usually within two working days. If it takes longer, we'll email you.");
        // Nothing about the record goes back.
        assertThat(answer.json().get("chatId")).isNull();
        assertThat(answer.body()).doesNotContain("717-555-0101").doesNotContain("example.com");

        // Maya has a demo account already, so the request joins her one record.
        assertThat(count("customers")).isEqualTo(customers);
        Map<String, Object> row = jdbc.sql("""
                select r.customer_id, r.picked, h.zip_code, h.address, s.status, s.who_has_it, s.waiting_for, s.reason,
                       to_char(r.asked_at at time zone 'America/New_York', 'Dy, Mon DD YYYY') as arrived
                from requests r join homes h on h.id = r.home_id join statuses s on s.request_id = r.id
                """).query().singleRow();
        assertThat(row).containsEntry("customer_id", mayasCustomerId()).containsEntry("picked", PICKED)
                .containsEntry("zip_code", "17011").containsEntry("status", "New")
                .containsEntry("waiting_for", "Sales and Marketing")
                // The company's clock, not the computer's: the journey starts on Tuesday, January 12.
                .containsEntry("arrived", "Tue, Jan 12 2027");
        assertThat(row.get("who_has_it")).isNull();
        assertThat(row.get("address")).isNull();
        assertThat(row.get("reason")).isNull();
        assertThat(count("chats where left_details")).isEqualTo(1);
        assertThat(count("notes")).isZero();
        assertThat(count("history where who = 'The chatbot' and what = 'Saved a new request'")).isPositive();
    }

    @Test
    void someoneNewBecomesACustomerAndTheirPhoneNumberIsTidied() throws Exception {
        Answer answer = ask(browser(), "  Jordan ", "Lee", "+1 (717) 555.0199", "Jordan.Lee@example.com");
        assertThat(answer.status()).isEqualTo(200);
        assertThat(answer.json().get("says").toString()).startsWith("Thank you, Jordan.");
        Map<String, Object> customer = jdbc.sql("select * from customers where email = 'Jordan.Lee@example.com'")
                .query().singleRow();
        assertThat(customer).containsEntry("first_name", "Jordan").containsEntry("last_name", "Lee")
                .containsEntry("phone", "717-555-0199");
        assertThat(count("requests")).isEqualTo(1);
    }

    @Test
    void sendingTheDetailsTwiceKeepsOneRecordAndAddsANote() throws Exception {
        Browser visitor = browser();
        askAsMaya(visitor);
        long customers = count("customers");
        Answer again = askAsMaya(visitor);
        assertThat(again.status()).isEqualTo(200);
        assertThat(again.json().get("says").toString()).startsWith("Thank you, Maya.");
        assertThat(count("customers")).isEqualTo(customers);
        assertThat(count("requests")).isEqualTo(1);
        assertThat(count("statuses")).isEqualTo(1);
        String note = jdbc.sql("select note from notes where customer_id = :id")
                .param("id", mayasCustomerId()).query(String.class).single();
        assertThat(note).matches("Sent their details again, Tue, \\d{1,2}:\\d{2} [ap]m\\.");
    }

    @Test
    void theSamePhoneNumberWithAnotherEmailAddressIsTheSameCustomer() throws Exception {
        Browser visitor = browser();
        askAsMaya(visitor);
        long customers = count("customers");
        Answer again = ask(visitor, "Maya", "Okafor", "7175550101", "maya@example.org");
        assertThat(again.status()).isEqualTo(200);
        assertThat(count("customers")).isEqualTo(customers);
        assertThat(count("requests")).isEqualTo(1);
        assertThat(jdbc.sql("select note from notes").query(String.class).single())
                .startsWith("Sent their details again, ").endsWith(" This time with another email: maya@example.org.");
    }

    @Test
    void aCustomerWhoseRequestIsOverGetsANewOne() throws Exception {
        Browser visitor = browser();
        askAsMaya(visitor);
        jdbc.sql("""
                insert into statuses (request_id, status, since, reason)
                select id, 'Closed', asked_at + interval '1 minute', 'changed her mind' from requests
                """).update();
        askAsMaya(visitor);
        assertThat(count("requests")).isEqualTo(2);
        assertThat(count("homes")).isEqualTo(1);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "''   | Okafor | 717-555-0101 | maya.okafor@example.com | Please type your first name.",
        "Maya | ''     | 717-555-0101 | maya.okafor@example.com | Please type your last name.",
        "Maya | Okafor | ''           | maya.okafor@example.com | A phone number has ten numbers, such as 717-555-0101.",
        "Maya | Okafor | 555-0101     | maya.okafor@example.com | A phone number has ten numbers, such as 717-555-0101.",
        "Maya | Okafor | 717-555-0101 | ''                      | That doesn't look like an email address.",
        "Maya | Okafor | 717-555-0101 | maya.okafor             | That doesn't look like an email address.",
        "Maya | Okafor | 717-555-0101 | maya okafor@example.com | That doesn't look like an email address.",
    })
    void everyBoxMustBeFilledInAndTheEmailMustLookLikeOne(String first, String last, String phone, String email,
            String message) throws Exception {
        Answer answer = ask(browser(), first, last, phone, email);
        assertThat(answer.status()).isEqualTo(400);
        assertThat(answer.json()).containsEntry("message", message);
        assertThat(count("requests")).isZero();
        assertThat(count("chats where left_details")).isZero();
    }

    @Test
    void detailsWithoutAChoiceOrFromOutsideOurAreaAreRefused() throws Exception {
        Browser visitor = browser();
        visitor.get("/api/chatbot");
        Answer noChoice = visitor.post("/api/chatbot/details",
                details(null, "Call me", "17011", "Maya", "Okafor", "717-555-0101", "maya.okafor@example.com"));
        assertThat(noChoice.status()).isEqualTo(400);
        assertThat(noChoice.json()).containsEntry("message", "Please pick one of the choices.");

        Answer outside = visitor.post("/api/chatbot/details",
                details(null, PICKED, "90210", "Maya", "Okafor", "717-555-0101", "maya.okafor@example.com"));
        assertThat(outside.status()).isEqualTo(400);
        assertThat(outside.json()).containsEntry("message", "Sorry, we don't work in your area yet.");

        Answer nothing = visitor.post("/api/chatbot/details", "{}");
        assertThat(nothing.status()).isEqualTo(400);
        assertThat(count("requests")).isZero();
    }

    @Test
    void veryLongInputIsRefused() throws Exception {
        Answer answer = ask(browser(), "M".repeat(201), "Okafor", "717-555-0101", "maya.okafor@example.com");
        assertThat(answer.status()).isEqualTo(400);
        assertThat(answer.json()).containsEntry("message", "That is too long.");

        Answer longName = ask(browser(), "M".repeat(61), "Okafor", "717-555-0177", "someone.else@example.com");
        assertThat(longName.status()).isEqualTo(400);
        assertThat(longName.json()).containsEntry("message", "Please keep your first name under 60 letters.");
        assertThat(count("requests")).isZero();
    }

    @Test
    void theDatabaseItselfRefusesASecondCustomerWithTheSamePhoneNumber() {
        assertThatThrownBy(() -> jdbc.sql("""
                insert into customers (first_name, last_name, phone, email)
                values ('Someone', 'Else', '717-555-0101', 'someone.else@example.com')
                """).update()).isInstanceOf(DataAccessException.class);
        // And a phone number is always saved in one shape, so the same number can't hide in another.
        assertThatThrownBy(() -> jdbc.sql("""
                insert into customers (first_name, last_name, phone, email)
                values ('Someone', 'Else', '(717) 555-0101', 'someone.else@example.com')
                """).update()).isInstanceOf(DataAccessException.class);
    }

    @Test
    void clickingSendTwiceAtTheSameMomentStillMakesOneCustomerAndOneRequest() throws Exception {
        long customers = count("customers");
        int clicks = 6;
        ExecutorService pool = Executors.newFixedThreadPool(clicks);
        CountDownLatch together = new CountDownLatch(1);
        try {
            List<Future<Answer>> answers = new java.util.ArrayList<>();
            for (int i = 0; i < clicks; i++) {
                Browser visitor = browser();
                visitor.get("/api/chatbot");
                Callable<Answer> click = () -> {
                    together.await();
                    return visitor.post("/api/chatbot/details",
                            details(null, PICKED, "17011", "Jordan", "Lee", "717-555-0199", "jordan.lee@example.com"));
                };
                answers.add(pool.submit(click));
            }
            together.countDown();
            for (Future<Answer> answer : answers) {
                assertThat(answer.get().status()).isEqualTo(200);
            }
        } finally {
            pool.shutdownNow();
        }
        assertThat(count("customers")).isEqualTo(customers + 1);
        assertThat(count("requests")).isEqualTo(1);
        assertThat(count("statuses")).isEqualTo(1);
        assertThat(count("notes")).isEqualTo(clicks - 1);
    }

    @Test
    void oneAddressCanLeaveDetailsOnlySoOften() throws Exception {
        Browser visitor = browser();
        visitor.get("/api/chatbot");
        String body = details(null, PICKED, "17011", "Maya", "Okafor", "717-555-0101", "maya.okafor@example.com");
        for (int i = 0; i < 10; i++) {
            assertThat(visitor.post("/api/chatbot/details", body).status()).isEqualTo(200);
        }
        Answer tooMany = visitor.post("/api/chatbot/details", body);
        assertThat(tooMany.status()).isEqualTo(429);
        assertThat(tooMany.json()).containsEntry("message", "That's too many tries. Please wait a few minutes, and try again.");
        assertThat(count("notes")).isEqualTo(9);
    }

    @Test
    void theChatbotRefusesARequestForgedByAnotherWebsite() throws Exception {
        Browser forged = browser().withoutToken();
        forged.get("/api/chatbot");
        Answer answer = forged.post("/api/chatbot/details",
                details(null, PICKED, "17011", "Maya", "Okafor", "717-555-0101", "maya.okafor@example.com"));
        assertThat(answer.status()).isEqualTo(403);
        assertThat(count("requests")).isZero();
    }

    @Test
    void aStatusIsNeverChangedOrDeletedAndClosedAlwaysHasAReason() throws Exception {
        askAsMaya(browser());
        assertThatThrownBy(() -> jdbc.sql("update statuses set status = 'Quote sent'").update())
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.sql("delete from statuses").update())
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.sql("""
                insert into statuses (request_id, status, since) select id, 'Closed', now() from requests
                """).update()).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.sql("""
                insert into statuses (request_id, status, since, reason) select id, 'New', now(), 'a reason' from requests
                """).update()).isInstanceOf(DataAccessException.class);
    }

    @Test
    void theServiceAreaIsCentralPennsylvania() {
        assertThat(count("service_area")).isEqualTo(800);
        assertThat(count("service_area where zip_code = '17011'")).isEqualTo(1);
        assertThat(count("service_area where zip_code = '16901'")).isZero();
    }
}
