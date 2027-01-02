package com.homeification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Legal and Compliance's terms of the agreement: versions with "valid from", and who may add one. */
class AgreementTermsTest extends StepFiveTestBase {

    private static String version(String text, String from) {
        return json(Map.of("text", text, "validFrom", from));
    }

    private Browser legalManager() throws Exception {
        return asPerson("Lena", "Hart", "legal-manager");
    }

    @Test
    void legalReadsTheTermsTheCompanyStartedWithAndOnlyLegalRolesAddAVersion() throws Exception {
        startAt("quote-sent");
        Browser lena = legalManager();
        Map<String, Object> page = lena.get("/api/legal/agreement-terms").json();
        assertThat(page).containsEntry("youMayWrite", true).containsEntry("today", "2027-01-15");
        Map<String, Object> first = row(list(page.get("versions")).get(0));
        assertThat(first).containsEntry("version", 1).containsEntry("validFrom", "2026-01-05").containsEntry("current", true)
                .containsEntry("writtenBy", null);
        assertThat((String) first.get("text")).startsWith("WHAT WE NEVER DO\nWe never do electrical wiring")
                .contains("IF WE CAN'T COME").contains("We never save card numbers");

        // The compliance team and the privacy team read, and don't write: the Legal team writes the agreement.
        Browser compliance = asPerson("Omar", "Reyes", "compliance-specialist");
        assertThat(compliance.get("/api/legal/agreement-terms").json()).containsEntry("youMayWrite", false);
        assertThat(compliance.post("/api/legal/agreement-terms", version("New terms", "2027-02-01")).status()).isEqualTo(403);
        // Other departments and customers don't open Legal's page.
        for (String other : List.of("sales-specialist", "customer-support-manager", "ceo", "maya")) {
            assertThat(as(other).get("/api/legal/agreement-terms").status()).as(other).isEqualTo(403);
            assertThat(as(other).post("/api/legal/agreement-terms", version("New terms", "2027-02-01")).status()).as(other).isEqualTo(403);
        }
        assertThat(browser().get("/api/legal/agreement-terms").status()).isEqualTo(401);
        assertThat(historyOf("Tried to add a version of the agreement's terms, and was refused")).isEqualTo(5);
        assertThat(count("agreement_terms")).isEqualTo(1);
    }

    @Test
    void aNewVersionIsValidFromItsDayAndASignedAgreementKeepsItsWords() throws Exception {
        startAt("quote-sent");
        Browser lena = legalManager();
        Browser maya = as("maya");

        // What a new version needs.
        assertThat(lena.post("/api/legal/agreement-terms", version("   ", "2027-01-20")).json())
                .containsEntry("message", "Write the terms.");
        assertThat(lena.post("/api/legal/agreement-terms", version("New terms", "")).json())
                .containsEntry("message", "From which day are these terms valid? Pick a day.");
        assertThat(lena.post("/api/legal/agreement-terms", version("New terms", "2027-01-14")).json())
                .containsEntry("message", "New terms can be valid from today or a later day, never from a day in the past.");
        assertThat(lena.post("/api/legal/agreement-terms", version("New terms", "2031-01-01")).status()).isEqualTo(400);
        assertThat(lena.post("/api/legal/agreement-terms", version("x".repeat(20_001), "2027-01-20")).status()).isEqualTo(400);
        assertThat(count("agreement_terms")).isEqualTo(1);

        String newTerms = "WHAT WE NEVER DO\nWe never do electrical wiring.\n\nA NEW PROMISE\nWe call you the day before we come.";
        Answer added = lena.post("/api/legal/agreement-terms", version(newTerms, "2027-01-20"));
        assertThat(added.status()).isEqualTo(200);
        List<Object> versions = list(added.json().get("versions"));
        assertThat(versions.stream().map(v -> row(v).get("version") + " " + row(v).get("validFrom") + " " + row(v).get("current")
                + " " + row(v).get("writtenBy"))).containsExactly("2 2027-01-20 false Lena Hart", "1 2026-01-05 true null");
        assertThat(historyOf("Added version 2 of the agreement's terms, valid from 2027-01-20")).isEqualTo(1);
        // The next version has to be valid from a later day, and a double click adds nothing.
        assertThat(lena.post("/api/legal/agreement-terms", version(newTerms, "2027-01-20")).status()).isEqualTo(400);
        assertThat(lena.post("/api/legal/agreement-terms", version("Other words", "2027-01-19")).json()).containsEntry("message",
                "Version 2 is valid from January 20, 2027. A new version has to be valid from a later day.");
        assertThat(count("agreement_terms")).isEqualTo(2);

        // Before the 20th, Maya reads and signs version 1.
        assertThat((String) row(myRequest(maya, request).get("signing")).get("text"))
                .contains("These are version 1 of our terms").doesNotContain("A NEW PROMISE");
        assertThat(sign(maya, request, TUESDAY, true).status()).isEqualTo(200);

        // From the 20th, a customer who signs gets version 2. Maya's signed agreement keeps version 1, word for word.
        Browser jordan = jordanWithAPrice("9 Sample Road, 17011");
        long jordans = jordansRequestId();
        clock.setTo(january(20, 9, 0));
        assertThat(row(list(lena.get("/api/legal/agreement-terms").json().get("versions")).get(0))).containsEntry("current", true);
        assertThat((String) row(myRequest(jordan, jordans).get("signing")).get("text"))
                .contains("A NEW PROMISE").contains("These are version 2 of our terms, valid from January 20, 2027.");
        Map<String, Object> body = yes(jordans, "2027-01-28", true);
        body.put("typedName", "Jordan Lee");
        assertThat(sign(jordan, jordans, body).status()).isEqualTo(200);
        assertThat(jdbc.sql("""
                select t.version || ' ' || (a.text like '%A NEW PROMISE%') from agreements a
                join agreement_terms t on t.id = a.terms_id order by a.id
                """).query(String.class).list()).containsExactly("1 false", "2 true");
        Map<String, Object> mayas = maya.get("/api/my/requests/" + request + "/agreement").json();
        assertThat(mayas).containsEntry("termsVersion", 1);
        assertThat((String) mayas.get("text")).contains("IF WE CAN'T COME").doesNotContain("A NEW PROMISE");
    }

    @Test
    void aVersionIsNeverChangedOrDeletedEvenStraightInTheDatabase() throws Exception {
        startOver();
        assertThatThrownBy(() -> jdbc.sql("update agreement_terms set text = 'Something else'").update())
                .hasMessageContaining("never changed");
        assertThatThrownBy(() -> jdbc.sql("delete from agreement_terms").update()).hasMessageContaining("never changed");
        assertThatThrownBy(() -> jdbc.sql("""
                insert into agreement_terms (version, text, valid_from, written_at) values (2, 'Two on one day', date '2026-01-05', now())
                """).update()).hasMessageContaining("agreement_terms_valid_from_key");
    }
}
