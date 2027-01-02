package com.homeification;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** "Where the journey is now", the strip on the "Follow Maya's journey" page: Maya's step, and the role that acts next. */
class JourneyNowTest extends StepSixTestBase {

    private java.util.Map<String, Object> journey() throws Exception {
        // Nobody is signed in: the page is open to anyone.
        Answer answer = browser().get("/api/demo-journey");
        assertThat(answer.status()).isEqualTo(200);
        return answer.json();
    }

    private static final String TUESDAY_IS = "The installation is on Tuesday, January 26. Today is ";

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            new-request        | 3 | New                               | role  | sales-specialist
            waiting-for-photos | 4 | Waiting for photos                | role  | maya
            photos-received    | 4 | Photos received                   | role  | sales-specialist
            quote-sent         | 5 | Quote sent                        | role  | maya
            signed-and-paid    | 6 | Signed and paid                   | role  | project-specialist
            ordered            | 6 | Ordered                           | role  | supply-chain-specialist
            ready-to-install   | 6 | Ready to install                  | clock | admin
            installing         | 6 | Installing                        | role  | installation-specialist
            testing            | 7 | Testing                           | role  | maya
            something-to-fix   | 7 | Something to fix                  | role  | installation-specialist
            testing-again      | 7 | Testing                           | role  | maya
            finished           | 8 | Finished                          | role  | maya
            needs-help         | 8 | Finished, with an open ticket     | role  | customer-support-specialist
            ticket-solved      | 9 | Finished                          | clock | admin
            no-more-rounds     | 9 | Finished                          | role  | ceo
            a-busy-week          | 9 | Finished                          | role  | ceo
            """)
    void everyPointOfTheJourneyNamesItsStepAndWhoActsNext(String state, int step, String status, String action, String next)
            throws Exception {
        startAt(state);
        java.util.Map<String, Object> now = journey();
        assertThat(((Number) now.get("step")).intValue()).isEqualTo(step);
        assertThat(now).containsEntry("status", status).containsEntry("action", action).containsEntry("next", next);
        assertThat(now.get("waits")).asString().endsWith(".");
        // The page finds the button by its key, so the key must be one of the demo accounts.
        assertThat(jdbc.sql("select key from demo_accounts").query(String.class).list()).contains(next);
    }

    /** The list under "Start at" is grouped by step: each point must be the step the strip then shows. */
    @Test
    void theStartOverListGroupsEachPointUnderTheStepTheStripShows() throws Exception {
        for (Object each : as("admin").get("/api/technology/demo/states").list()) {
            java.util.Map<?, ?> state = (java.util.Map<?, ?>) each;
            // The empty company has no request, and is tested below. The busy week is on no step.
            if (state.get("step") != null && !"brand-new".equals(state.get("key"))) {
                startAt(state.get("key").toString());
                assertThat(journey().get("step")).as(state.get("key").toString()).isEqualTo(state.get("step"));
            }
        }
    }

    @Test
    void beforeAnyoneAsksTheChatbotIsNext() throws Exception {
        startOver();
        assertThat(journey()).containsEntry("step", 0).containsEntry("status", "Nobody has asked for anything yet")
                .containsEntry("action", "ask").containsEntry("next", null);
    }

    @Test
    void theClockIsNextUntilTheInstallationDay() throws Exception {
        startAt("ready-to-install");
        assertThat(journey().get("waits")).isEqualTo(TUESDAY_IS + "Thursday, January 21.");
        while (!clock.today().toString().equals(TUESDAY)) {
            clock.moveToNextWorkingDay();
        }
        assertThat(journey()).containsEntry("action", "role").containsEntry("next", "installation-specialist")
                .containsEntry("waits", "The installation specialist starts in Maya's home.");
    }

    @Test
    void takingTheProjectAndAskingForTheOrderHandsItToSupplyChain() throws Exception {
        startAt("signed-and-paid");
        Browser elena = as("project-specialist");
        assertThat(journey()).containsEntry("waits", "A project specialist takes Maya's project.");
        assertThat(act(elena, request, "take", null).status()).isEqualTo(200);
        assertThat(journey()).containsEntry("waits", "A project specialist orders the smart devices.");
        assertThat(act(elena, request, "ask-for-order", null).status()).isEqualTo(200);
        assertThat(journey()).containsEntry("next", "supply-chain-specialist");
    }

    @Test
    void itTellsOnlyAboutTheDemosOwnCustomerAndNeverHerDetails() throws Exception {
        startAt("a-busy-week");
        String all = journey().toString();
        assertThat(all).doesNotContain("Okafor", "example.com", "717-");
        assertThat(journey().keySet()).containsExactlyInAnyOrder("step", "status", "waits", "action", "next");
    }
}
