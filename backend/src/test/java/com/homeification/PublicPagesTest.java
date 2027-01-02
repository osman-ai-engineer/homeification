package com.homeification;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** The help center and the contact form, and what Customer Service sees of them. */
class PublicPagesTest extends TestBase {

    @BeforeEach
    void anEmptyCompany() {
        startOver();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> row(Object row) {
        return (Map<String, Object>) row;
    }

    private static String question(String name, String email, String text) {
        return "{\"name\":\"%s\",\"email\":\"%s\",\"text\":\"%s\"}".formatted(name, email, text);
    }

    // ------------------------------------------------------------------ the help center

    @Test
    void anyoneReadsTheHelpArticles() throws Exception {
        Answer answer = browser().get("/api/help/articles");
        assertThat(answer.status()).isEqualTo(200);
        assertThat(answer.list()).hasSize(29);
        assertThat(row(answer.list().get(0))).containsEntry("slug", "what-homeification-does")
                .containsEntry("category", "Getting started");
        assertThat(answer.body()).doesNotContain("\"body\"");
    }

    @Test
    void theHelpCenterSearchesByEveryWordTyped() throws Exception {
        List<Object> refunds = browser().get("/api/help/articles?q=Refund%20visit").list();
        assertThat(refunds).isNotEmpty().hasSizeLessThan(29);
        assertThat(refunds.stream().map(a -> row(a).get("slug"))).contains("refunds", "cancelling-a-home-visit");
        assertThat(browser().get("/api/help/articles?q=xylophone").list()).isEmpty();
        assertThat(browser().get("/api/help/articles?q=%20%20").list()).hasSize(29);
        // What someone types is only ever compared, never run.
        assertThat(browser().get("/api/help/articles?q=%27%3B%20drop%20table%20help_articles%3B--").status()).isEqualTo(200);
        assertThat(count("help_articles")).isEqualTo(29);
    }

    @Test
    void aSearchThatIsTooLongIsRefused() throws Exception {
        Answer answer = browser().get("/api/help/articles?q=" + "a".repeat(301));
        assertThat(answer.status()).isEqualTo(400);
        assertThat(answer.json()).containsEntry("message", "Please search with fewer words.");
    }

    @Test
    void oneArticleHasItsTextAsParagraphs() throws Exception {
        Answer answer = browser().get("/api/help/articles/check-your-home-yourself");
        assertThat(answer.status()).isEqualTo(200);
        assertThat(answer.json()).containsEntry("title", "Check your home yourself");
        assertThat((List<?>) answer.json().get("body")).hasSize(6);
        assertThat(browser().get("/api/help/articles/no-such-article").status()).isEqualTo(404);
    }

    @Test
    void theArticlesSayWhatTheJourneyAndTheBusinessPlanSay() {
        String everything = String.join(" ", jdbc.sql("select title || ' ' || summary || ' ' || body from help_articles")
                .query(String.class).list());
        assertThat(everything).contains("A typical home costs $3,000", "We do no electrical wiring",
                "smart plugs, smart bulbs, motion sensors and a hub", "the customer support manager");
        assertThat(everything).doesNotContain("Head of", "team member", "six-digit");
    }

    // ------------------------------------------------------------------ the contact form

    @Test
    void aQuestionFromTheContactFormBecomesATicketForCustomerService() throws Exception {
        Browser visitor = browser();
        visitor.get("/api/chatbot");
        Answer answer = visitor.post("/api/contact",
                question("  Maya   Okafor ", "maya.okafor@example.com", "Do you work in old homes?"));
        assertThat(answer.status()).isEqualTo(200);
        assertThat(answer.json()).containsEntry("says", "Thank you, Maya. A team member will answer you on the next working day.");

        Map<String, Object> ticket = jdbc.sql("""
                select t.customer_id, t.name, t.email, length(t.link) as link, d.name as department, s.status, s.who_has_it,
                       s.waiting_for, m.text, m.written_by
                from tickets t join departments d on d.id = t.department_id
                join ticket_statuses s on s.ticket_id = t.id join messages m on m.ticket_id = t.id
                """).query().singleRow();
        assertThat(ticket).containsEntry("name", "Maya Okafor").containsEntry("email", "maya.okafor@example.com")
                .containsEntry("department", "Customer Service").containsEntry("status", "New")
                .containsEntry("waiting_for", "Customer Service").containsEntry("text", "Do you work in old homes?");
        // The form doesn't know who is asking, even when the email address is a customer's.
        assertThat(ticket.get("customer_id")).isNull();
        assertThat(ticket.get("who_has_it")).isNull();
        assertThat(ticket.get("written_by")).isNull();
        assertThat((Integer) ticket.get("link")).isGreaterThanOrEqualTo(32);
        assertThat(answer.body()).doesNotContain("link");
        assertThat(count("history where who = 'The contact form' and what = 'Saved a new question'")).isPositive();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "''   | maya.okafor@example.com | A question | Please type your name.",
        "Maya | maya.okafor             | A question | That doesn't look like an email address.",
        "Maya | maya.okafor@example.com | ''         | Please write your question.",
    })
    void theContactFormNeedsEveryBox(String name, String email, String text, String message) throws Exception {
        Browser visitor = browser();
        visitor.get("/api/chatbot");
        Answer answer = visitor.post("/api/contact", question(name, email, text));
        assertThat(answer.status()).isEqualTo(400);
        assertThat(answer.json()).containsEntry("message", message);
        assertThat(count("tickets")).isZero();
    }

    @Test
    void aCharacterTheDatabaseCannotKeepIsTheSendersMistakeNotOurs() throws Exception {
        Browser visitor = browser();
        visitor.get("/api/chatbot");
        Answer answer = visitor.post("/api/contact", question("Maya", "maya.okafor@example.com", "A question\\u0000"));
        assertThat(answer.status()).isEqualTo(400);
        assertThat(answer.json()).containsEntry("message", "The request couldn't be read.");
        assertThat(count("tickets")).isZero();
    }

    @Test
    void aQuestionCanBeLongButNotEndless() throws Exception {
        Browser visitor = browser();
        visitor.get("/api/chatbot");
        assertThat(visitor.post("/api/contact", question("Maya", "maya.okafor@example.com", "a".repeat(4000))).status())
                .isEqualTo(200);
        Answer tooLong = visitor.post("/api/contact", question("Maya", "maya.okafor@example.com", "a".repeat(4001)));
        assertThat(tooLong.status()).isEqualTo(400);
        assertThat(tooLong.json()).containsEntry("message", "Please keep your question under 4,000 letters.");
        assertThat(count("tickets")).isEqualTo(1);
    }

    @Test
    void oneAddressCanAskOnlySoOften() throws Exception {
        Browser visitor = browser();
        visitor.get("/api/chatbot");
        String body = question("Maya", "maya.okafor@example.com", "Do you work in old homes?");
        for (int i = 0; i < 5; i++) {
            assertThat(visitor.post("/api/contact", body).status()).isEqualTo(200);
        }
        assertThat(visitor.post("/api/contact", body).status()).isEqualTo(429);
        assertThat(count("tickets")).isEqualTo(5);
    }

    @Test
    void theContactFormRefusesARequestForgedByAnotherWebsite() throws Exception {
        Browser forged = browser().withoutToken();
        forged.get("/api/chatbot");
        assertThat(forged.post("/api/contact", question("Maya", "maya.okafor@example.com", "A question")).status())
                .isEqualTo(403);
        assertThat(count("tickets")).isZero();
    }

    @Test
    void aTicketsStatusIsNeverChangedOrDeleted() throws Exception {
        Browser visitor = browser();
        visitor.get("/api/chatbot");
        visitor.post("/api/contact", question("Maya", "maya.okafor@example.com", "A question"));
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> jdbc.sql("update ticket_statuses set status = 'Solved'").update())
                .isInstanceOf(org.springframework.dao.DataAccessException.class);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> jdbc.sql("delete from ticket_statuses").update())
                .isInstanceOf(org.springframework.dao.DataAccessException.class);
    }

    // ------------------------------------------------------------------ what Customer Service sees

    @Test
    void customerServiceSeesTheQuestionsOldestFirst() throws Exception {
        Browser visitor = browser();
        visitor.get("/api/chatbot");
        visitor.post("/api/contact", question("Jordan Lee", "jordan.lee@example.com", "Do you install door locks?"));
        visitor.post("/api/contact", question("Ana Silva", "ana.silva@example.com", "What does a visit cost?"));

        Browser sam = browser();
        sam.signInAs("customer-support-specialist");
        Answer answer = sam.get("/api/service/questions");
        assertThat(answer.status()).isEqualTo(200);
        assertThat(answer.list()).hasSize(2);
        assertThat(row(answer.list().get(0))).containsEntry("name", "Jordan Lee")
                .containsEntry("email", "jordan.lee@example.com").containsEntry("text", "Do you install door locks?")
                .containsEntry("status", "New").containsEntry("whoHasIt", "Nobody yet")
                .containsEntry("waitingFor", "Customer Service");
        assertThat(answer.body()).doesNotContain("link");
    }

    @Test
    void customerServiceSeesTheChatbotsCountsOfTheWeek() throws Exception {
        Browser visitor = browser();
        visitor.get("/api/chatbot");
        // Three people open the chatbot: one leaves details, one is outside our area, one just leaves.
        askAsMaya(visitor);
        visitor.post("/api/chatbot/chats", "{\"picked\":\"I want to explore my options\"}");
        visitor.post("/api/chatbot/zip-code", "{\"zipCode\":\"90210\"}");
        visitor.post("/api/chatbot/chats", "{\"picked\":\"I want to lower my energy bills\"}");

        Browser kenji = browser();
        kenji.signInAs("customer-experience-specialist");
        Answer answer = kenji.get("/api/service/chats");
        assertThat(answer.status()).isEqualTo(200);
        assertThat(answer.list()).hasSize(2);
        assertThat(row(answer.list().get(0))).containsEntry("weekStarts", "2027-01-11").containsEntry("opened", 3)
                .containsEntry("leftDetails", 1).containsEntry("leftWithoutDetails", 2).containsEntry("outsideArea", 1);
        assertThat(row(answer.list().get(1))).containsEntry("weekStarts", "2027-01-04").containsEntry("opened", 0);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/service/questions", "/api/service/chats"})
    void onlyCustomerServiceSeesThem(String path) throws Exception {
        assertThat(browser().get(path).status()).isEqualTo(401);

        Browser priya = browser();
        priya.signInAs("sales-specialist");
        assertThat(priya.get(path).status()).isEqualTo(403);
        assertThat(count("history where who = 'Priya Raman' and what like 'Tried to see the %, and was refused'")).isPositive();

        Browser maya = browser();
        maya.signInAs("maya");
        assertThat(maya.get(path).status()).isEqualTo(403);
    }
}
