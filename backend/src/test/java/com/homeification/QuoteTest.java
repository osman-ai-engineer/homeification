package com.homeification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Step 4, the quote: the price guide, the three questions, the $5,000 check, and what the customer does with the price. */
class QuoteTest extends StepFourTestBase {

    private static final String JOURNEYS_SENTENCE = "Two of your outlets have only two holes, so our plugs won't fit. "
            + "If you want to use them, a licensed electrician has to change them first. That isn't in our price.";

    private Browser maya;
    private Browser priya;
    private Browser grace;

    /** Friday morning: Maya's list and photos are here, and Priya has found them complete. */
    @BeforeEach
    void mayasListIsComplete() throws Exception {
        startAt("photos-received");
        maya = as("maya");
        priya = as("sales-specialist");
        grace = as("sales-manager");
    }

    private Browser product() throws Exception {
        return asPerson("Theo", "Brandt", "tangible-products-specialist");
    }

    /** Hubs at $200 each: 25 of them are exactly $5,000. */
    private Answer hubs(Browser writer, int howMany) throws Exception {
        return press(writer, request, "quote", quoteOf(Map.of("hub", howMany)));
    }

    private long quoteId() {
        return jdbc.sql("select max(id) from quotes").query(Long.class).single();
    }

    private Map<String, Object> newestQuote(Browser reader) throws Exception {
        List<Object> quotes = list(mayasRequest(reader).get("quotes"));
        return row(quotes.get(quotes.size() - 1));
    }

    /** A smart device of one cent, so a quote can be one cent above $5,000. */
    private void aPieceOfOneCent() throws Exception {
        assertThat(product().post("/api/product/price-guide", "{\"name\": \"Cable tie\", \"unit\": \"each\", \"priceCents\": 1}")
                .status()).isEqualTo(200);
    }

    private static String theJourneysQuote(TestBase test) {
        Map<String, Integer> lines = new LinkedHashMap<>();
        lines.put("plug-inside", 20);
        lines.put("plug-outside", 2);
        lines.put("bulb", 40);
        lines.put("sensor", 12);
        lines.put("hub", 1);
        lines.put("installation", 1);
        return test.quoteOf(lines);
    }

    // ------------------------------------------------------------------ the price guide

    @Test
    void thePriceGuideHasTheJourneysPiecesAndPrices() throws Exception {
        Answer guide = priya.get("/api/product/price-guide");
        assertThat(guide.status()).isEqualTo(200);
        assertThat(list(guide.json().get("pieces")).stream().map(piece -> row(piece).get("name") + " | " + row(piece).get("unit")
                + " | " + row(piece).get("priceCents") + " | " + row(piece).get("sold"))).containsExactly(
                "Smart plugs, inside | each | 2500 | true",
                "Smart plugs, outside (weatherproof) | each | 5000 | true",
                "Smart bulbs | each | 2000 | true",
                "Sensors that turn off the lights | a room | 5000 | true",
                "Hub | a home | 20000 | true",
                "Installation, app, set-up and switch covers | a home | 80000 | true");
        assertThat(maya.get("/api/product/price-guide").status()).isEqualTo(403);
        assertThat(as("accounting-associate").get("/api/product/price-guide").status()).isEqualTo(403);
    }

    @Test
    void theTangibleProductsTeamKeepsThePriceGuideAndOthersOnlyReadIt() throws Exception {
        Browser product = product();
        int hub = piece("hub");
        Answer added = product.post("/api/product/price-guide", "{\"name\": \" Door   sensor \", \"unit\": \"each\", \"priceCents\": 3550}");
        assertThat(added.status()).isEqualTo(200);
        assertThat(added.body()).contains("\"name\":\"Door sensor\"", "\"priceCents\":3550");
        assertThat(product.post("/api/product/price-guide", "{\"name\": \"door sensor\", \"unit\": \"each\", \"priceCents\": 100}").json())
                .containsEntry("message", "\"door sensor\" is in the price guide already.");
        assertThat(product.post("/api/product/price-guide", "{\"name\": \"\", \"unit\": \"each\", \"priceCents\": 100}").status()).isEqualTo(400);
        assertThat(product.post("/api/product/price-guide", "{\"name\": \"Free thing\", \"unit\": \"each\", \"priceCents\": 0}").status())
                .isEqualTo(400);
        assertThat(product.post("/api/product/price-guide", "{\"name\": \"No unit\", \"unit\": \" \", \"priceCents\": 100}").status())
                .isEqualTo(400);
        assertThat(product.post("/api/product/price-guide/" + hub, "{\"name\": \"Hub\", \"unit\": \"a home\", \"priceCents\": 25000}")
                .status()).isEqualTo(200);
        assertThat(historyOf("Changed the price guide: Hub, $200 a home is now Hub, $250 a home")).isEqualTo(1);
        assertThat(product.post("/api/product/price-guide/999", "{\"name\": \"x\", \"unit\": \"each\", \"priceCents\": 100}").status())
                .isEqualTo(404);

        // The Services team, Sales and Marketing and a customer don't change prices.
        for (Browser other : List.of(asPerson("Nora", "Hale", "services-specialist"), priya, grace, maya)) {
            assertThat(other.post("/api/product/price-guide", "{\"name\": \"Mine\", \"unit\": \"each\", \"priceCents\": 1}").status())
                    .isEqualTo(403);
            assertThat(other.post("/api/product/price-guide/" + hub, "{\"name\": \"Hub\", \"unit\": \"a home\", \"priceCents\": 1}")
                    .status()).isEqualTo(403);
        }
        assertThat(jdbc.sql("select price_cents from price_guide where id = :id").param("id", hub).query(Long.class).single())
                .isEqualTo(25000);
        // Starting the demo over puts the journey's prices back.
        startOver();
        assertThat(count("price_guide")).isEqualTo(6);
        assertThat(jdbc.sql("select price_cents from price_guide where key = 'hub'").query(Long.class).single()).isEqualTo(20000);
    }

    @Test
    void somethingIsNotInThePriceGuideSoPriyaAsksProductAndServices() throws Exception {
        assertThat(press(priya, request, "product-question", "\"question\": \" \"").status()).isEqualTo(400);
        assertThat(press(priya, request, "product-question", "\"question\": \"Do we sell a plug for a 240-volt dryer outlet?\"")
                .status()).isEqualTo(200);
        // The same question twice is one question.
        assertThat(press(priya, request, "product-question", "\"question\": \"Do we sell a plug for a 240-volt dryer outlet?\"")
                .json()).containsEntry("message", "Product and Services has this question already.");
        assertThat(statusOf(request)).isEqualTo("Photos received");

        Browser product = product();
        Answer questions = product.get("/api/product/questions");
        assertThat(questions.status()).isEqualTo(200);
        Map<String, Object> question = row(questions.list().get(0));
        assertThat(question).containsEntry("customer", "Maya Okafor").containsEntry("askedBy", "Priya Raman")
                .containsEntry("question", "Do we sell a plug for a 240-volt dryer outlet?").containsEntry("answer", null);
        // The Services team sees it, and the roles that keep the price guide answer it.
        Browser services = asPerson("Nora", "Hale", "services-specialist");
        assertThat(services.get("/api/product/questions").status()).isEqualTo(200);
        assertThat(services.post("/api/product/questions/" + question.get("id") + "/answer", "{\"answer\": \"No.\"}").status())
                .isEqualTo(403);
        assertThat(priya.get("/api/product/questions").status()).isEqualTo(403);
        assertThat(product.post("/api/product/questions/" + question.get("id") + "/answer", "{\"answer\": \"\"}").status())
                .isEqualTo(400);
        assertThat(product.post("/api/product/questions/" + question.get("id") + "/answer",
                "{\"answer\": \"No. The dryer switches itself off, so we leave it.\"}").status()).isEqualTo(200);
        assertThat(product.post("/api/product/questions/" + question.get("id") + "/answer", "{\"answer\": \"Again.\"}").json())
                .containsEntry("message", "This question was answered already.");
        assertThat(product.post("/api/product/questions/999/answer", "{\"answer\": \"x\"}").status()).isEqualTo(404);

        // Priya reads the answer on Maya's record.
        Map<String, Object> onRecord = row(list(mayasRequest(priya).get("priceQuestions")).get(0));
        assertThat(onRecord).containsEntry("answer", "No. The dryer switches itself off, so we leave it.")
                .containsEntry("answeredBy", "Theo Brandt");
        // A role that doesn't call customers can't ask in their name.
        assertThat(press(as("installation-specialist"), request, "product-question", "\"question\": \"x\"").status()).isEqualTo(403);
    }

    // ------------------------------------------------------------------ writing the quote

    @Test
    void theFormSuggestsWhatMayasListNeedsAndTheJourneysSentence() throws Exception {
        // The quote waits until the list and photos are found complete.
        assertThat(list(mayasRequest(priya).get("actions"))).doesNotContain("quote");
        assertThat(mayasRequest(priya).get("quoteDraft")).isNull();
        assertThat(hubs(priya, 1).json()).containsEntry("message", "Go through the list and photos first, and mark them as complete.");

        long storage = roomId(request, "Storage room");
        assertThat(press(priya, request, "electrician", "\"rooms\": [{\"roomId\": " + storage + ", \"outlets\": 2, \"why\": \"only two holes\"}]")
                .status()).isEqualTo(200);
        listComplete(priya, request);
        Map<String, Object> draft = row(mayasRequest(priya).get("quoteDraft"));
        Map<Object, Object> suggested = new LinkedHashMap<>();
        for (Object line : list(draft.get("suggested"))) {
            suggested.put(row(line).get("pieceId"), row(line).get("howMany"));
        }
        // 22 things to control from her phone: 20 inside and 2 outside. A bulb for each of 40 lights, a sensor for 12 rooms.
        assertThat(suggested).containsEntry(piece("plug-inside"), 20).containsEntry(piece("plug-outside"), 2)
                .containsEntry(piece("bulb"), 40).containsEntry(piece("sensor"), 12).containsEntry(piece("hub"), 1)
                .containsEntry(piece("installation"), 1).hasSize(6);
        assertThat(draft).containsEntry("electrician", JOURNEYS_SENTENCE).containsEntry("checkAboveCents", 500000)
                .containsEntry("visitCreditCents", 0);
        assertThat(list(draft.get("pieces"))).hasSize(6);
        // Maya's own page shows no price yet, and other roles get no form.
        assertThat(myRequest(maya, request).get("quote")).isNull();
        assertThat(mayasRequest(grace).get("quoteDraft")).isNull();
        assertThat(mayasRequest(as("accounting-associate")).get("quoteDraft")).isNull();
    }

    @Test
    void aQuoteIsSentOnlyAfterTheThreeQuestionsOfTheCheck() throws Exception {
        listComplete(priya, request);
        String lines = "\"lines\": [{\"pieceId\": " + piece("hub") + ", \"howMany\": 1}], \"electrician\": \"\", ";
        for (String check : List.of(
                "\"askedFor\": false, \"numbersMatch\": true, \"fitsPhotos\": true",
                "\"askedFor\": true, \"numbersMatch\": false, \"fitsPhotos\": true",
                "\"askedFor\": true, \"numbersMatch\": true, \"fitsPhotos\": false",
                "\"askedFor\": true, \"numbersMatch\": true")) {
            Answer answer = press(priya, request, "quote", lines + check);
            assertThat(answer.status()).isEqualTo(400);
            assertThat(answer.json()).containsEntry("message", "Answer the three questions of the check with yes before you send the price.");
        }
        assertThat(count("quotes")).isZero();
        assertThat(statusOf(request)).isEqualTo("Photos received");
    }

    @Test
    void aQuoteContainsOnlyPiecesOfThePriceGuideAtTheGuidesPrices() throws Exception {
        listComplete(priya, request);
        String checked = ", \"electrician\": \"\", \"askedFor\": true, \"numbersMatch\": true, \"fitsPhotos\": true";
        // A smart device that isn't in the guide, a made-up price, nothing at all, and nonsense numbers.
        assertThat(press(priya, request, "quote", "\"lines\": [{\"pieceId\": 999, \"howMany\": 1}]" + checked).json().get("message")
                .toString()).startsWith("One of the smart devices isn't in the price guide.");
        assertThat(press(priya, request, "quote", "\"lines\": []" + checked).json().get("message").toString())
                .startsWith("The quote is empty.");
        assertThat(press(priya, request, "quote", "\"lines\": [{\"pieceId\": " + piece("hub") + ", \"howMany\": 0}]" + checked).status())
                .isEqualTo(400);
        assertThat(press(priya, request, "quote", "\"lines\": [{\"pieceId\": " + piece("hub") + ", \"howMany\": -2}]" + checked).status())
                .isEqualTo(400);
        assertThat(press(priya, request, "quote", "\"lines\": [{\"pieceId\": " + piece("hub") + ", \"howMany\": 1001}]" + checked)
                .status()).isEqualTo(400);
        assertThat(press(priya, request, "quote", "\"lines\": [{\"pieceId\": " + piece("hub") + ", \"howMany\": 1}, {\"pieceId\": "
                + piece("hub") + ", \"howMany\": 2}]" + checked).json().get("message").toString()).contains("is in the quote twice");
        // A smart device we stopped selling can't go into a new quote.
        int bulb = piece("bulb");
        assertThat(product().post("/api/product/price-guide/" + bulb,
                "{\"name\": \"Smart bulbs\", \"unit\": \"each\", \"priceCents\": 2000, \"sold\": false}").status()).isEqualTo(200);
        assertThat(press(priya, request, "quote", "\"lines\": [{\"pieceId\": " + bulb + ", \"howMany\": 1}]" + checked).status())
                .isEqualTo(400);
        assertThat(count("quotes")).isZero();
        assertThat(count("quote_lines")).isZero();

        // A price the page sends is ignored: the line gets the guide's price.
        assertThat(press(priya, request, "quote", "\"lines\": [{\"pieceId\": " + piece("hub")
                + ", \"howMany\": 2, \"priceCents\": 1, \"piece\": \"Gold hub\"}]" + checked).status()).isEqualTo(200);
        assertThat(jdbc.sql("select piece || ' ' || price_cents || ' ' || how_many from quote_lines").query(String.class).list())
                .containsExactly("Hub 20000 2");
        assertThat(jdbc.sql("select total_cents from quotes").query(Long.class).single()).isEqualTo(40000);
    }

    @Test
    void onlyTheRolesThatWriteQuotesWriteOneAndOnlyForTheirOwnCustomer() throws Exception {
        listComplete(priya, request);
        for (Browser other : List.of(maya, as("accounting-associate"), as("installation-manager"), as("customer-support-specialist"))) {
            assertThat(hubs(other, 1).status()).isEqualTo(403);
        }
        assertThat(browser().post("/api/sales/requests/" + request + "/quote", "{}").status()).isIn(401, 403);
        // Another sales specialist takes over first.
        Browser marcus = asPerson("Marcus", "Bell", "sales-specialist");
        assertThat(hubs(marcus, 1).json()).containsEntry("message", "Priya Raman has this customer. Take over first.");
        assertThat(count("quotes")).isZero();
        assertThat(historyOf("Tried to write a quote, and was refused")).isEqualTo(4);
    }

    @Test
    void priyaIsSickOnFridaySoMarcusOpensMayasRecordAndWritesTheQuote() throws Exception {
        Browser marcus = asPerson("Marcus", "Bell", "sales-specialist");
        assertThat(list(mayasRequest(marcus).get("actions"))).containsExactly("take-over");
        assertThat(press(marcus, request, "take-over").status()).isEqualTo(200);
        listComplete(marcus, request);
        assertThat(press(marcus, request, "quote", theJourneysQuote(this)).status()).isEqualTo(200);
        assertThat(jdbc.sql("""
                select s.status || ' | ' || (select p.first_name from people p where p.id = s.who_has_it) || ' | ' || s.waiting_for
                from statuses s order by s.id desc limit 1
                """).query(String.class).single()).isEqualTo("Quote sent | Marcus | The customer");
        assertThat(newestQuote(marcus)).containsEntry("writtenBy", "Marcus Bell").containsEntry("totalCents", 300000);
    }

    // ------------------------------------------------------------------ the $5,000 check

    @Test
    void aQuoteOfExactly5000IsSentByItsWriter() throws Exception {
        listComplete(priya, request);
        assertThat(hubs(priya, 25).status()).isEqualTo(200);
        assertThat(statusOf(request)).isEqualTo("Quote sent");
        Map<String, Object> quote = newestQuote(priya);
        assertThat(quote).containsEntry("totalCents", 500000).containsEntry("state", "Sent").containsEntry("checkedBy", null)
                .containsEntry("current", true);
        assertThat(email("quote")).containsEntry("subject", "Your price is ready");
        assertThat(email("quote").get("body").toString()).startsWith("Hi Maya. Your price is $5,000.");
        assertThat(grace.get("/api/sales/quotes/to-check").list()).isEmpty();
    }

    @Test
    void aQuoteOneCentAbove5000WaitsForTheSalesManager() throws Exception {
        aPieceOfOneCent();
        listComplete(priya, request);
        Map<String, Integer> lines = new LinkedHashMap<>();
        lines.put("hub", 25);
        lines.put("cable-tie", 1);
        long emailsBefore = count("emails");
        assertThat(press(priya, request, "quote", quoteOf(lines)).status()).isEqualTo(200);

        // Nothing is sent: the status stays, Maya sees no price, and no email went out.
        assertThat(statusOf(request)).isEqualTo("Photos received");
        assertThat(count("emails")).isEqualTo(emailsBefore);
        assertThat(myRequest(maya, request).get("quote")).isNull();
        Map<String, Object> waiting = newestQuote(priya);
        assertThat(waiting).containsEntry("totalCents", 500001).containsEntry("state", "Waiting for the check")
                .containsEntry("sentAt", null).containsEntry("current", false).containsEntry("youMayCheck", false);
        Map<String, Object> onRecord = mayasRequest(priya);
        assertThat(onRecord).containsEntry("toDo", "The sales manager checks the quote: $5,000.01");
        assertThat(list(onRecord.get("actions"))).contains("quote-take-back").doesNotContain("quote");
        // A second quote can't be written while one waits.
        assertThat(hubs(priya, 1).json())
                .containsEntry("message", "A quote waits for the sales manager's check already. Take it back first.");

        // Its writer can't check it: a sales specialist has no such permission.
        long quote = quoteId();
        assertThat(priya.post("/api/sales/quotes/" + quote + "/check", "{}").status()).isEqualTo(403);
        assertThat(priya.get("/api/sales/quotes/to-check").status()).isEqualTo(403);
        assertThat(maya.post("/api/sales/quotes/" + quote + "/check", "{}").status()).isEqualTo(403);
        assertThat(historyOf("Tried to check a quote, and was refused")).isEqualTo(2);
        assertThat(statusOf(request)).isEqualTo("Photos received");

        // The sales manager sees it on her page, checks it, and it is sent in the same step.
        List<Object> toCheck = grace.get("/api/sales/quotes/to-check").list();
        assertThat(toCheck).hasSize(1);
        assertThat(row(toCheck.get(0))).containsEntry("customer", "Maya Okafor").containsEntry("totalCents", 500001)
                .containsEntry("writtenBy", "Priya Raman").containsEntry("yours", false);
        assertThat(newestQuote(grace)).containsEntry("youMayCheck", true);
        Answer checked = grace.post("/api/sales/quotes/" + quote + "/check", "{}");
        assertThat(checked.status()).isEqualTo(200);
        assertThat(statusOf(request)).isEqualTo("Quote sent");
        assertThat(newestQuote(priya)).containsEntry("state", "Sent").containsEntry("checkedBy", "Grace Liu").containsEntry("current", true);
        assertThat(email("quote").get("body").toString()).startsWith("Hi Maya. Your price is $5,000.01.");
        assertThat(row(myRequest(maya, request).get("quote"))).containsEntry("totalCents", 500001);
        assertThat(grace.get("/api/sales/quotes/to-check").list()).isEmpty();
        // A second click checks nothing twice.
        assertThat(grace.post("/api/sales/quotes/" + quote + "/check", "{}").json())
                .containsEntry("message", "This quote doesn't wait for a check any more. Look at the record again.");
        assertThat(count("statuses where status = 'Quote sent'")).isEqualTo(1);
        assertThat(count("emails where kind = 'quote'")).isEqualTo(1);
        assertThat(grace.post("/api/sales/quotes/999999/check", "{}").status()).isEqualTo(404);
    }

    @Test
    void theSalesManagerNeverChecksAQuoteSheWroteHerself() throws Exception {
        // Grace takes Maya over and writes the quote herself.
        assertThat(press(grace, request, "take-over").status()).isEqualTo(200);
        listComplete(grace, request);
        assertThat(hubs(grace, 30).status()).isEqualTo(200);
        long quote = quoteId();
        assertThat(statusOf(request)).isEqualTo("Photos received");
        assertThat(newestQuote(grace)).containsEntry("youMayCheck", false).containsEntry("writtenBy", "Grace Liu");
        assertThat(row(grace.get("/api/sales/quotes/to-check").list().get(0))).containsEntry("yours", true);

        Answer own = grace.post("/api/sales/quotes/" + quote + "/check", "{}");
        assertThat(own.status()).isEqualTo(400);
        assertThat(own.json()).containsEntry("message", "You wrote this quote, so someone else has to check it.");
        assertThat(statusOf(request)).isEqualTo("Photos received");
        assertThat(jdbc.sql("""
                select count(*) from history
                where who = 'Grace Liu' and what = 'Refused: tried to check a quote they wrote themselves'
                """).query(Long.class).single()).isEqualTo(1);

        // Someone else with the permission does: the chief sales and marketing officer.
        Browser chief = asPerson("Helen", "Marsh", "chief-sales");
        assertThat(newestQuote(chief)).containsEntry("youMayCheck", true);
        assertThat(chief.post("/api/sales/quotes/" + quote + "/check", "{}").status()).isEqualTo(200);
        assertThat(statusOf(request)).isEqualTo("Quote sent");
        assertThat(newestQuote(grace)).containsEntry("checkedBy", "Helen Marsh").containsEntry("state", "Sent");
    }

    @Test
    void theDatabaseItselfRefusesAnUncheckedQuoteAbove5000AndACheckByItsWriter() {
        long writer = jdbc.sql("select id from people where first_name = 'Priya'").query(Long.class).single();
        long other = jdbc.sql("select id from people where first_name = 'Grace'").query(Long.class).single();
        int hub = piece("hub");
        // Straight into the tables, past every service.
        long above = jdbc.sql("""
                insert into quotes (request_id, total_cents, written_by, written_at, asked_for, numbers_match, fits_photos)
                values (:request, 500001, :writer, now(), true, true, true) returning id
                """).param("request", request).param("writer", writer).query(Long.class).single();
        assertThatThrownBy(() -> jdbc.sql("update quotes set sent_at = now(), valid_until = current_date + 30 where id = :id")
                .param("id", above).update()).hasMessageContaining("The total of a quote must be the sum of its lines.");
        // Give it lines that add up to its total: a quote is only ever made of whole smart devices, so use two tables' worth.
        long big = jdbc.sql("""
                insert into quotes (request_id, total_cents, written_by, written_at, asked_for, numbers_match, fits_photos)
                values (:request, 520000, :writer, now(), true, true, true) returning id
                """).param("request", request).param("writer", writer).query(Long.class).single();
        jdbc.sql("insert into quote_lines (quote_id, position, piece_id, piece, unit, price_cents, how_many) "
                + "values (:quote, 1, :piece, 'Hub', 'a home', 20000, 26)").param("quote", big).param("piece", hub).update();
        // Sent without a check.
        assertThatThrownBy(() -> jdbc.sql("update quotes set sent_at = now(), valid_until = current_date + 30 where id = :id")
                .param("id", big).update()).hasMessageContaining("quotes_above_5000_are_checked");
        // Checked by the person who wrote it.
        assertThatThrownBy(() -> jdbc.sql("""
                update quotes set checked_by = :writer, checked_at = now(), sent_at = now(), valid_until = current_date + 30
                where id = :id
                """).param("writer", writer).param("id", big).update()).hasMessageContaining("quotes_checked_by_someone_else");
        // A quote can't be born sent, or born checked.
        assertThatThrownBy(() -> jdbc.sql("""
                insert into quotes (request_id, total_cents, written_by, written_at, asked_for, numbers_match, fits_photos,
                                    checked_by, checked_at, sent_at, valid_until)
                values (:request, 520000, :writer, now(), true, true, true, :other, now(), now(), current_date + 30)
                """).param("request", request).param("writer", writer).param("other", other).update())
                .hasMessageContaining("A quote is written first");
        // The three questions are part of the row: a quote without a yes to each can't exist.
        assertThatThrownBy(() -> jdbc.sql("""
                insert into quotes (request_id, total_cents, written_by, written_at, asked_for, numbers_match, fits_photos)
                values (:request, 100, :writer, now(), true, false, true)
                """).param("request", request).param("writer", writer).update()).hasMessageContaining("check constraint");

        // Checked by someone else, it is sent. After that nothing about it changes, ever.
        assertThat(jdbc.sql("""
                update quotes set checked_by = :other, checked_at = now(), sent_at = now(), valid_until = current_date + 30
                where id = :id
                """).param("other", other).param("id", big).update()).isEqualTo(1);
        assertThatThrownBy(() -> jdbc.sql("update quotes set total_cents = 1 where id = :id").param("id", big).update())
                .hasMessageContaining("is never changed");
        assertThatThrownBy(() -> jdbc.sql("update quotes set valid_until = current_date + 300 where id = :id").param("id", big).update())
                .hasMessageContaining("is never changed");
        assertThatThrownBy(() -> jdbc.sql("delete from quotes where id = :id").param("id", big).update())
                .hasMessageContaining("never deleted");
        assertThatThrownBy(() -> jdbc.sql("update quote_lines set how_many = 1 where quote_id = :id").param("id", big).update())
                .hasMessageContaining("never changed or deleted");
        assertThatThrownBy(() -> jdbc.sql("delete from quote_lines where quote_id = :id").param("id", big).update())
                .hasMessageContaining("never changed or deleted");
        assertThatThrownBy(() -> jdbc.sql("insert into quote_lines (quote_id, position, piece_id, piece, unit, price_cents, how_many) "
                + "values (:quote, 2, :piece, 'Bulb', 'each', 1, 1)").param("quote", big).param("piece", piece("bulb")).update())
                .hasMessageContaining("gets no more lines");
        // Exactly $5,000 needs no check, also in the database.
        long exact = jdbc.sql("""
                insert into quotes (request_id, total_cents, written_by, written_at, asked_for, numbers_match, fits_photos)
                values (:request, 500000, :writer, now(), true, true, true) returning id
                """).param("request", request).param("writer", writer).query(Long.class).single();
        jdbc.sql("insert into quote_lines (quote_id, position, piece_id, piece, unit, price_cents, how_many) "
                + "values (:quote, 1, :piece, 'Hub', 'a home', 20000, 25)").param("quote", exact).param("piece", hub).update();
        assertThat(jdbc.sql("update quotes set sent_at = now(), valid_until = current_date + 30 where id = :id")
                .param("id", exact).update()).isEqualTo(1);
    }

    @Test
    void theSalesManagerSendsAQuoteBackWithTheReason() throws Exception {
        listComplete(priya, request);
        hubs(priya, 30);
        long quote = quoteId();
        assertThat(grace.post("/api/sales/quotes/" + quote + "/send-back", "{\"why\": \"  \"}").status()).isEqualTo(400);
        assertThat(priya.post("/api/sales/quotes/" + quote + "/send-back", "{\"why\": \"Too many hubs\"}").status()).isEqualTo(403);
        assertThat(grace.post("/api/sales/quotes/" + quote + "/send-back", "{\"why\": \"One home needs one hub, not 30.\"}").status())
                .isEqualTo(200);
        assertThat(statusOf(request)).isEqualTo("Photos received");
        assertThat(newestQuote(priya)).containsEntry("state", "Sent back").containsEntry("sentBackWhy", "One home needs one hub, not 30.")
                .containsEntry("sentAt", null);
        assertThat(count("emails where kind = 'quote'")).isZero();
        // It can't be checked any more, and Priya writes a new one.
        assertThat(grace.post("/api/sales/quotes/" + quote + "/check", "{}").status()).isEqualTo(400);
        assertThat(list(mayasRequest(priya).get("actions"))).contains("quote");
        assertThat(mayasRequest(priya)).containsEntry("toDo", "Write the quote");
        assertThat(hubs(priya, 1).status()).isEqualTo(200);
        assertThat(statusOf(request)).isEqualTo("Quote sent");
        assertThat(count("quotes")).isEqualTo(2);
    }

    @Test
    void theWriterTakesAWaitingQuoteBack() throws Exception {
        listComplete(priya, request);
        assertThat(press(priya, request, "quote-take-back").json())
                .containsEntry("message", "No quote waits for the sales manager's check.");
        hubs(priya, 30);
        long quote = quoteId();
        assertThat(press(grace, request, "quote-take-back").status()).isEqualTo(400);
        assertThat(press(priya, request, "quote-take-back").status()).isEqualTo(200);
        assertThat(newestQuote(priya)).containsEntry("state", "Taken back");
        assertThat(grace.get("/api/sales/quotes/to-check").list()).isEmpty();
        assertThat(grace.post("/api/sales/quotes/" + quote + "/check", "{}").status()).isEqualTo(400);
        assertThat(statusOf(request)).isEqualTo("Photos received");
    }

    @Test
    void aClosedRequestsQuoteIsNeverSent() throws Exception {
        listComplete(priya, request);
        hubs(priya, 30);
        long quote = quoteId();
        assertThat(press(priya, request, "close", "\"reason\": \"changed their mind\", \"said\": \"Too expensive.\"").status())
                .isEqualTo(200);
        assertThat(grace.get("/api/sales/quotes/to-check").list()).isEmpty();
        assertThat(grace.post("/api/sales/quotes/" + quote + "/check", "{}").json())
                .containsEntry("message", "This request is closed. Its quote can't be sent any more.");
        assertThat(count("emails where kind = 'quote'")).isZero();
    }

    @Test
    void aQuoteWrittenBeforeTheListWasSentAgainIsNotSent() throws Exception {
        listComplete(priya, request);
        hubs(priya, 30);
        long quote = quoteId();
        assertThat(press(priya, request, "ask-again", "\"what\": \"Please add the laundry room.\"").status()).isEqualTo(200);
        assertThat(maya.post("/api/my/requests/" + request + "/send-list", roomsWith(request, 2, 2)).status()).isEqualTo(200);

        assertThat(grace.post("/api/sales/quotes/" + quote + "/check", "{}").json()).containsEntry("message",
                "The list changed after this quote was written. Send it back, so a new one is written.");
        assertThat(statusOf(request)).isEqualTo("Photos received");
        assertThat(count("emails where kind = 'quote'")).isZero();

        // Sent back, it makes room for a quote that fits the new list.
        assertThat(grace.post("/api/sales/quotes/" + quote + "/send-back", "{\"why\": \"The list changed.\"}").status()).isEqualTo(200);
        listComplete(priya, request);
        assertThat(hubs(priya, 1).status()).isEqualTo(200);
        assertThat(statusOf(request)).isEqualTo("Quote sent");
    }

    // ------------------------------------------------------------------ a sent quote

    @Test
    void aSentQuoteIsNeverChangedANewQuoteReplacesIt() throws Exception {
        listComplete(priya, request);
        assertThat(press(priya, request, "quote", theJourneysQuote(this)).status()).isEqualTo(200);
        long first = quoteId();
        // The quote is done: nobody can write it twice.
        assertThat(list(mayasRequest(priya).get("actions"))).contains("quote-done").doesNotContain("quote", "product-question");
        assertThat(press(priya, request, "quote", theJourneysQuote(this)).json())
                .containsEntry("message", "The quote is sent. Write a new one when the customer asks for a change.");
        assertThat(count("quotes")).isEqualTo(1);
        // Maya asks for one more plug: Priya writes a new quote while the first one stays as it was.
        assertThat(maya.post("/api/my/requests/" + request + "/question", "{\"text\": \"Can you add one more plug?\"}").status())
                .isEqualTo(200);
        Map<String, Integer> more = new LinkedHashMap<>();
        more.put("plug-inside", 21);
        more.put("plug-outside", 2);
        more.put("bulb", 40);
        more.put("sensor", 12);
        more.put("hub", 1);
        more.put("installation", 1);
        assertThat(list(mayasRequest(priya).get("actions"))).contains("quote");
        assertThat(press(priya, request, "quote", quoteOf(more)).status()).isEqualTo(200);
        List<Object> quotes = list(mayasRequest(priya).get("quotes"));
        assertThat(quotes.stream().map(quote -> row(quote).get("totalCents") + " " + row(quote).get("state") + " "
                + row(quote).get("current"))).containsExactly("300000 Sent false", "302500 Sent true");
        assertThat(jdbc.sql("select total_cents from quotes where id = :id").param("id", first).query(Long.class).single())
                .isEqualTo(300000);
        assertThat(row(myRequest(maya, request).get("quote"))).containsEntry("totalCents", 302500);
        assertThat(list(mayasRequest(priya).get("actions"))).contains("quote-done").doesNotContain("quote");
        assertThat(count("statuses where status = 'Quote sent'")).isEqualTo(2);
        assertThat(count("emails where kind = 'quote'")).isEqualTo(2);
    }

    @Test
    void ourPricesGoUpAndMayaKeepsHersFor30Days() throws Exception {
        startAt("quote-sent");
        maya = as("maya");
        // The next week, a hub costs $300.
        assertThat(product().post("/api/product/price-guide/" + piece("hub"),
                "{\"name\": \"Hub\", \"unit\": \"a home\", \"priceCents\": 30000}").status()).isEqualTo(200);
        clock.setTo(january(22, 9, 0));
        Map<String, Object> quote = row(myRequest(maya, request).get("quote"));
        assertThat(quote).containsEntry("totalCents", 300000).containsEntry("validUntil", "2027-02-14").containsEntry("valid", true);
        assertThat(list(quote.get("lines")).stream().map(StepFourTestBase::row).filter(line -> "Hub".equals(line.get("piece")))
                .findFirst().orElseThrow()).containsEntry("priceCents", 20000).containsEntry("totalCents", 20000);
        // Maya asks for a change: the new quote would use the new price.
        assertThat(maya.post("/api/my/requests/" + request + "/question", "{\"text\": \"Can you add one more plug?\"}").status())
                .isEqualTo(200);
        Map<String, Object> draft = row(mayasRequest(as("sales-specialist")).get("quoteDraft"));
        assertThat(list(draft.get("pieces")).stream().map(StepFourTestBase::row).filter(piece -> "Hub".equals(piece.get("name")))
                .findFirst().orElseThrow()).containsEntry("priceCents", 30000);
        // On the 30th day it is still valid; the day after, the page says it no longer is.
        clock.setTo(january(31, 9, 0).plusDays(14));
        assertThat(row(myRequest(maya, request).get("quote"))).containsEntry("valid", true);
        clock.setTo(january(31, 9, 0).plusDays(15));
        assertThat(row(myRequest(maya, request).get("quote"))).containsEntry("valid", false);
    }

    // ------------------------------------------------------------------ the customer and her price

    @Test
    void mayaSeesHerPriceWithEveryPieceAndWhatSheWouldPayWhen() throws Exception {
        startAt("quote-sent");
        maya = as("maya");
        Map<String, Object> mine = myRequest(maya, request);
        assertThat(mine).containsEntry("status", "Quote sent")
                .containsEntry("forYou", "Your price is ready. It's one fixed price, with every smart device listed.");
        Map<String, Object> quote = row(mine.get("quote"));
        assertThat(quote).containsEntry("totalCents", 300000).containsEntry("atSigningCents", 150000)
                .containsEntry("afterTestingCents", 150000).containsEntry("visitCreditCents", 0)
                .containsEntry("electrician", JOURNEYS_SENTENCE).containsEntry("validUntil", "2027-02-14");
        assertThat(list(quote.get("lines"))).hasSize(6);
        // Her list is no longer something to fill in, and nothing on her page lets her say yes yet.
        assertThat(mine.get("homeCheck")).isNull();
        assertThat(mine.get("visit")).isNull();
        // Another customer never sees it.
        Browser jordan = jordan("Owns", "Customer");
        assertThat(jordan.get("/api/my/requests").body()).doesNotContain("300000").doesNotContain("Okafor");
    }

    @Test
    void mayaAsksAQuestionAboutHerPriceAndPriyaAnswersByEmail() throws Exception {
        startAt("quote-sent");
        maya = as("maya");
        priya = as("sales-specialist");
        assertThat(maya.post("/api/my/requests/" + request + "/question", "{\"text\": \"  \"}").status()).isEqualTo(400);
        assertThat(maya.post("/api/my/requests/" + request + "/question", "{\"text\": \"" + "x".repeat(1001) + "\"}").status())
                .isEqualTo(400);
        assertThat(press(priya, request, "answer-question", "\"text\": \"Hello\"").json())
                .containsEntry("message", "The customer has no question that waits for an answer.");
        Answer asked = maya.post("/api/my/requests/" + request + "/question", "{\"text\": \"Why do I need 12 sensors?\"}");
        assertThat(asked.status()).isEqualTo(200);
        assertThat(myRequest(maya, request)).containsEntry("yourQuestion", "Why do I need 12 sensors?");
        // A double click asks it once.
        assertThat(maya.post("/api/my/requests/" + request + "/question", "{\"text\": \"Why do I need 12 sensors?\"}").status())
                .isEqualTo(400);
        assertThat(count("notes where from_customer and note = 'A question about the price: Why do I need 12 sensors?'")).isEqualTo(1);

        // Sales and Marketing sees it on the record and on the list of customers waiting.
        Map<String, Object> onRecord = mayasRequest(priya);
        assertThat(onRecord).containsEntry("customerQuestion", "Why do I need 12 sensors?")
                .containsEntry("toDo", "Answer the customer's question about the price").containsEntry("answered", null);
        assertThat(list(onRecord.get("actions"))).contains("answer-question");
        assertThat(priya.get("/api/sales/requests").body()).contains("Answer the customer's question about the price");
        assertThat(press(priya, request, "answer-question", "\"text\": \"\"").status()).isEqualTo(400);
        assertThat(press(priya, request, "answer-question", "\"text\": \"One for each room with a light, so each goes off by itself.\"")
                .status()).isEqualTo(200);
        assertThat(email("price-answer")).containsEntry("subject", "About your price").containsEntry("body",
                "Hi Maya. You asked: \"Why do I need 12 sensors?\" Our answer: One for each room with a light, so each goes off by itself.");
        assertThat(myRequest(maya, request).get("yourQuestion")).isNull();
        Map<String, Object> after = mayasRequest(priya);
        assertThat(after).containsEntry("customerQuestion", null).containsEntry("toDo", "Wait for the customer's answer");
        assertThat(list(after.get("actions"))).doesNotContain("answer-question");
        assertThat(statusOf(request)).isEqualTo("Quote sent");

        // Someone else's request, and a request without a price, take no question.
        Browser jordan = jordan("Owns", "Customer");
        assertThat(jordan.post("/api/my/requests/" + request + "/question", "{\"text\": \"What does Maya pay?\"}").status()).isEqualTo(404);
        assertThat(jordan.post("/api/my/requests/" + request + "/say-no", "{\"reason\": \"No\"}").status()).isEqualTo(404);
        assertThat(jordan.post("/api/my/requests/" + jordansRequestId() + "/question", "{\"text\": \"How much?\"}").json())
                .containsEntry("message", "You can ask about your price once we have sent it.");
        assertThat(statusOf(request)).isEqualTo("Quote sent");
    }

    @Test
    void mayaDoesNotSeeTheEmailSoPriyaCallsHer() throws Exception {
        startAt("quote-sent");
        priya = as("sales-specialist");
        assertThat(list(mayasRequest(priya).get("actions"))).contains("call");
        assertThat(press(priya, request, "call", "\"answered\": true, \"about\": \"\"").status()).isEqualTo(400);
        assertThat(press(priya, request, "call", "\"about\": \"Her price\"").status()).isEqualTo(400);
        assertThat(press(priya, request, "call", "\"answered\": true, \"about\": \"Told her the price is on her page\"").status())
                .isEqualTo(200);
        assertThat(jdbc.sql("select answered || ' ' || about from calls order by id desc limit 1").query(String.class).single())
                .isEqualTo("true Told her the price is on her page");
        assertThat(statusOf(request)).isEqualTo("Quote sent");
        assertThat(press(as("accounting-associate"), request, "call", "\"answered\": true, \"about\": \"x\"").status()).isEqualTo(403);
    }

    @Test
    void mayaSaysNoAndWeSaveHerReason() throws Exception {
        startAt("quote-sent");
        maya = as("maya");
        assertThat(maya.post("/api/my/requests/" + request + "/say-no", "{\"reason\": \"\"}").json())
                .containsEntry("message", "Please tell us why. It helps us do better.");
        assertThat(maya.post("/api/my/requests/" + request + "/say-no", "{\"reason\": \"It is more than we can spend this year.\"}")
                .status()).isEqualTo(200);
        assertThat(jdbc.sql("select status || ': ' || reason from statuses order by id desc limit 1").query(String.class).single())
                .isEqualTo("Closed: said no");
        assertThat(count("notes where from_customer and note = 'Said no to the price. Their reason: "
                + "\"It is more than we can spend this year.\"'")).isEqualTo(1);
        assertThat(email("said-no")).containsEntry("subject", "Thank you for telling us");
        Map<String, Object> mine = myRequest(maya, request);
        assertThat(mine).containsEntry("status", "Closed").containsEntry("reason", "said no");
        assertThat((String) mine.get("forYou")).startsWith("Thank you for telling us.");
        assertThat(mine.get("quote")).isNull();
        // Closed is closed.
        assertThat(maya.post("/api/my/requests/" + request + "/say-no", "{\"reason\": \"Again\"}").status()).isEqualTo(400);
        assertThat(maya.post("/api/my/requests/" + request + "/question", "{\"text\": \"Still there?\"}").status()).isEqualTo(400);
        assertThat(count("statuses where status = 'Closed'")).isEqualTo(1);
        assertThat(list(mayasRequest(as("sales-specialist")).get("actions"))).isEmpty();
    }
}
