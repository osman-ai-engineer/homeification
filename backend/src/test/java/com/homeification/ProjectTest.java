package com.homeification;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Step 6, the project: a project specialist takes it, runs it, and keeps its people, risks and problems. */
class ProjectTest extends StepSixTestBase {

    private Browser elena;

    /** Friday, January 15, 9:20 pm: Maya signed and paid, and Project Management has her request. */
    @BeforeEach
    void mayaSignedAndPaid() throws Exception {
        startAt("signed-and-paid");
        elena = as("project-specialist");
    }

    @Test
    void aProjectSpecialistTakesANewProjectAndRunsItFromThere() throws Exception {
        assertThat(elena.get("/api/projects/new").list()).hasSize(1);
        assertThat(elena.get("/api/projects").list()).isEmpty();
        // Before anyone took it, there is no project page.
        assertThat(elena.get("/api/projects/" + request).status()).isEqualTo(404);

        Answer taken = act(elena, request, "take", null);

        assertThat(taken.status()).isEqualTo(200);
        assertThat(taken.json()).containsEntry("runBy", "Elena Petrova").containsEntry("yours", true)
                .containsEntry("status", "Signed and paid").containsEntry("due", "Order smart devices")
                .containsEntry("day", TUESDAY);
        assertThat(list(taken.json().get("actions"))).containsExactly("ask-for-order", "issues");
        assertThat(list(taken.json().get("people"))).hasSize(1);
        assertThat(row(list(taken.json().get("people")).get(0))).containsEntry("name", "Elena Petrova")
                .containsEntry("role", "Project specialist");
        // The request is hers now, and its status stays as the journey's table has it.
        assertThat(elena.get("/api/projects/new").list()).isEmpty();
        assertThat(nowOf(elena, mayasCustomerId())).isEqualTo("Signed and paid | Project Management | Project Management");
        assertThat(mayasRequest(elena)).containsEntry("whoHasIt", "Elena Petrova, Project specialist")
                .containsEntry("toDo", "Order smart devices");
        Map<String, Object> listed = row(elena.get("/api/projects").list().get(0));
        assertThat(listed).containsEntry("customer", "Maya Okafor").containsEntry("yours", true)
                .containsEntry("due", "Order smart devices").containsEntry("late", false);
        assertThat(historyOf("Took a project")).isEqualTo(1);
    }

    @Test
    void theProjectPageShowsThePlanInFiveLines() throws Exception {
        act(elena, request, "take", null);

        List<Object> plan = list(project(elena, request).get("plan"));

        assertThat(plan.stream().map(step -> row(step).get("what") + ": " + row(step).get("state"))).containsExactly(
                "The order: Not asked for yet",
                "The arrival: Nothing is ordered yet",
                "The team: Not chosen yet",
                "The day: Tuesday, January 26",
                "The email to the customer: Goes out the working day before, once the team is chosen");
    }

    @Test
    void takingTwiceMakesOneProjectAndTheSecondSpecialistIsTold() throws Exception {
        assertThat(act(elena, request, "take", null).status()).isEqualTo(200);
        assertThat(act(elena, request, "take", null).status()).isEqualTo(200);
        Browser hana = asPerson("Hana", "Sato", "project-specialist");

        Answer second = act(hana, request, "take", null);

        assertThat(second.status()).isEqualTo(400);
        assertThat(second.json().get("message")).isEqualTo("Elena Petrova already has this project.");
        assertThat(count("projects")).isEqualTo(1);
        assertThat(jdbc.sql("select count(*) from project_team where removed_at is null").query(Long.class).single())
                .isEqualTo(1);
    }

    @Test
    void anotherProjectSpecialistOrTheChiefTakesOver() throws Exception {
        act(elena, request, "take", null);
        Browser hana = asPerson("Hana", "Sato", "project-specialist");
        // Hana sees the project, and can only take it over.
        assertThat(list(project(hana, request).get("actions"))).containsExactly("take-over");
        assertThat(act(hana, request, "ask-for-order", null).json().get("message"))
                .isEqualTo("Elena Petrova runs this project. Take over first.");

        assertThat(act(hana, request, "take-over", null).status()).isEqualTo(200);

        assertThat(project(hana, request)).containsEntry("runBy", "Hana Sato").containsEntry("yours", true);
        assertThat(mayasRequest(elena)).containsEntry("whoHasIt", "Hana Sato, Project specialist");
        assertThat(list(project(elena, request).get("actions"))).containsExactly("take-over");
        assertThat(list(record(elena, mayasCustomerId()).get("notes")).stream().map(n -> row(n).get("note")))
                .contains("Hana Sato took the project over from Elena Petrova.");
        // The department has no manager: its chief can take a project over too.
        Browser mira = asPerson("Mira", "Costa", "chief-projects");
        assertThat(act(mira, request, "take-over", null).status()).isEqualTo(200);
        assertThat(project(mira, request)).containsEntry("runBy", "Mira Costa");
        List<Object> people = list(project(mira, request).get("people"));
        assertThat(people).hasSize(1);
    }

    @Test
    void onlyProjectManagementSeesProjectsAndOnlyAProjectSpecialistRunsOne() throws Exception {
        Browser priya = as("sales-specialist");
        assertThat(priya.get("/api/projects").status()).isEqualTo(403);
        assertThat(priya.get("/api/projects/" + request).status()).isEqualTo(403);
        assertThat(act(priya, request, "take", null).status()).isEqualTo(403);
        assertThat(as("maya").get("/api/projects").status()).isEqualTo(403);
        Browser associate = asPerson("Lena", "Hart", "project-associate");
        assertThat(associate.get("/api/projects").status()).isEqualTo(200);

        assertThat(act(associate, request, "take", null).status()).isEqualTo(403);

        assertThat(count("projects")).isZero();
        assertThat(historyOf("Tried to take a project, and was refused")).isEqualTo(2);
        assertThat(historyOf("Tried to see the projects, and was refused")).isEqualTo(2);
        assertThat(browser().get("/api/projects").status()).isEqualTo(401);
    }

    @Test
    void sheAsksSupplyChainForTheOrderOnce() throws Exception {
        act(elena, request, "take", null);

        assertThat(act(elena, request, "ask-for-order", null).status()).isEqualTo(200);

        Map<String, Object> page = project(elena, request);
        assertThat(page).containsEntry("due", "Wait for Supply Chain to place the order");
        assertThat(list(page.get("actions"))).doesNotContain("ask-for-order");
        Answer again = act(elena, request, "ask-for-order", null);
        assertThat(again.status()).isEqualTo(400);
        assertThat(again.json().get("message")).isEqualTo("Supply Chain was asked already.");
        // Supply Chain sees it as an order to place, with exactly the journey's numbers.
        Map<String, Object> toPlace = row(as("supply-chain-specialist").get("/api/operations/orders").list().get(0));
        assertThat(toPlace).containsEntry("state", "To place").containsEntry("customer", "Maya Okafor")
                .containsEntry("askedBy", "Elena Petrova");
        assertThat(list(toPlace.get("lines")).stream().map(l -> row(l).get("howMany") + " " + row(l).get("piece")))
                .containsExactly("20 Smart plugs, inside", "2 Smart plugs, outside (weatherproof)", "40 Smart bulbs",
                        "12 Sensors that turn off the lights", "12 Switch covers with a button", "1 Hub");
    }

    @Test
    void risksAndProblemsAreOpenOrSolvedWithWhatWeDo() throws Exception {
        act(elena, request, "take", null);
        assertThat(act(elena, request, "issues", "{\"kind\": \"Worry\", \"what\": \"x\", \"whatWeDo\": \"y\"}")
                .json().get("message")).isEqualTo("Choose: a risk, or a problem.");
        assertThat(act(elena, request, "issues", "{\"kind\": \"Risk\", \"what\": \"  \", \"whatWeDo\": \"y\"}")
                .json().get("message")).isEqualTo("Write what the risk is.");
        assertThat(act(elena, request, "issues", "{\"kind\": \"Risk\", \"what\": \"x\", \"whatWeDo\": \"\"}")
                .json().get("message")).isEqualTo("Write what we do about it.");
        assertThat(act(elena, request, "issues", "{\"kind\": \"Risk\", \"what\": \"" + "x".repeat(501)
                + "\", \"whatWeDo\": \"y\"}").status()).isEqualTo(400);

        Answer added = act(elena, request, "issues", "{\"kind\": \"Risk\", \"what\": \"The supplier is slow in January\", "
                + "\"whatWeDo\": \"Ask Supply Chain every morning\"}");

        Map<String, Object> issue = row(list(added.json().get("issues")).get(0));
        assertThat(issue).containsEntry("kind", "Risk").containsEntry("what", "The supplier is slow in January")
                .containsEntry("whatWeDo", "Ask Supply Chain every morning").containsEntry("state", "Open")
                .containsEntry("addedBy", "Elena Petrova");
        long id = ((Number) issue.get("id")).longValue();
        // Someone who doesn't run the project can't solve its problems.
        Browser hana = asPerson("Hana", "Sato", "project-specialist");
        assertThat(act(hana, request, "issues/" + id + "/solve", null).status()).isEqualTo(400);

        Answer solved = act(elena, request, "issues/" + id + "/solve", null);

        assertThat(row(list(solved.json().get("issues")).get(0))).containsEntry("state", "Solved")
                .containsEntry("solvedBy", "Elena Petrova");
        assertThat(act(elena, request, "issues/" + id + "/solve", null).status()).isEqualTo(400);
        assertThat(act(elena, request, "issues/999999/solve", null).status()).isEqualTo(400);
    }

    @Test
    void aProjectThatDoesNotExistIsNotFound() throws Exception {
        assertThat(elena.get("/api/projects/999999").status()).isEqualTo(404);
        assertThat(act(elena, 999999, "take", null).status()).isEqualTo(404);
        assertThat(act(elena, 999999, "ask-for-order", null).status()).isEqualTo(404);
        assertThat(elena.get("/api/projects/abc").status()).isEqualTo(400);
    }

    @Test
    void aRequestThatIsNotSignedIsNoProject() throws Exception {
        startAt("quote-sent");

        Answer answer = act(elena, request, "take", null);

        assertThat(answer.status()).isEqualTo(400);
        assertThat(answer.json().get("message")).isEqualTo("Only a request that is signed and paid becomes a project.");
    }

    @Test
    void whenTheCustomerCancelsTheProjectClosesAndTheTeamIsFree() throws Exception {
        act(elena, request, "take", null);
        scheduled(elena, request);
        assertThat(chooseTeam(as("installation-manager"), request, DANA, BIRCH).status()).isEqualTo(200);

        assertThat(cancel(as("maya"), request, true).status()).isEqualTo(200);

        Map<String, Object> page = project(elena, request);
        assertThat(page.get("closedAt")).isNotNull();
        assertThat(list(page.get("actions"))).isEmpty();
        assertThat(elena.get("/api/projects").list()).isEmpty();
        assertThat(jdbc.sql("select count(*) from project_team where day is not null and removed_at is null")
                .query(Long.class).single()).isZero();
        assertThat(act(elena, request, "ask-for-order", null).json().get("message"))
                .isEqualTo("This project is closed. Nothing more can be done with it.");
    }
}
