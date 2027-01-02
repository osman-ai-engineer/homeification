package com.homeification;

import static org.assertj.core.api.Assertions.assertThat;

import com.homeification.service.shared.FollowUpService;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;

/** What the tests of step 6 share: the people of the journey, and the steps from "Signed and paid" to the door. */
abstract class StepSixTestBase extends StepFiveTestBase {

    protected static final String DANA = "dana.brooks@homeification.example";
    /** The "one more" of Maya's team: an installation associate of Dana's crew. */
    protected static final String BIRCH = "birch.dunmore@homeification.example";
    /** Another installation specialist of Dana's crew. */
    protected static final String ALDER = "alder.ashdown@homeification.example";

    @Autowired
    protected FollowUpService followUps;

    protected long personId(String workEmail) {
        return jdbc.sql("select id from people where work_email = :email").param("email", workEmail)
                .query(Long.class).single();
    }

    protected Map<String, Object> project(Browser reader, long requestId) throws Exception {
        Answer answer = reader.get("/api/projects/" + requestId);
        assertThat(answer.status()).isEqualTo(200);
        return answer.json();
    }

    protected Answer act(Browser by, long requestId, String action, String body) throws Exception {
        return by.post("/api/projects/" + requestId + "/" + action, body == null ? "{}" : body);
    }

    /** Chooses the team on Operations' address: only the installation manager and the chief of operations may. */
    protected Answer chooseTeam(Browser by, long requestId, String specialist, String installer) throws Exception {
        return by.post("/api/operations/installations/" + requestId + "/team", "{\"installationSpecialistId\": "
                + personId(specialist) + ", \"installerId\": " + personId(installer) + "}");
    }

    /** From a project that was taken to an installation that waits for its team: ordered, arrived and scheduled. */
    protected void scheduled(Browser projectSpecialist, long requestId) throws Exception {
        assertThat(act(projectSpecialist, requestId, "ask-for-order", null).status()).isEqualTo(200);
        Browser omar = as("supply-chain-specialist");
        assertThat(place(omar, requestId, 100_00).status()).isEqualTo(200);
        assertThat(arrive(omar, requestId, 0).status()).isEqualTo(200);
        assertThat(act(projectSpecialist, requestId, "schedule-installation", null).status()).isEqualTo(200);
    }

    /** The installation manager's "Installations to schedule". */
    protected List<Object> toSchedule(Browser reader) throws Exception {
        Answer answer = reader.get("/api/operations/installations/to-schedule");
        assertThat(answer.status()).isEqualTo(200);
        return answer.list();
    }

    protected Answer place(Browser by, long requestId, long billCents) throws Exception {
        return by.post("/api/operations/orders/" + requestId + "/place",
                "{\"seen\": " + seen(requestId) + ", \"billCents\": " + billCents + "}");
    }

    protected long orderId(long requestId) {
        return jdbc.sql("select id from orders where request_id = :id").param("id", requestId).query(Long.class).single();
    }

    /** Ticks off this many of every line of an order: `missing` of the last line are still to come. */
    protected Answer arrive(Browser by, long requestId, int missing) throws Exception {
        List<Map<String, Object>> lines = jdbc.sql("select id, how_many from order_lines where order_id = :order order by position")
                .param("order", orderId(requestId)).query().listOfRows();
        String body = lines.stream().map(line -> "{\"lineId\": " + line.get("id") + ", \"arrived\": "
                + (line == lines.get(lines.size() - 1) ? ((Number) line.get("how_many")).intValue() - missing
                : line.get("how_many")) + "}").collect(Collectors.joining(", "));
        return by.post("/api/operations/orders/" + orderId(requestId) + "/arrived", "{\"lines\": [" + body + "]}");
    }

    /** The Job page as this browser's person gets it. */
    protected Map<String, Object> job(Browser by, long requestId) throws Exception {
        Answer answer = by.get("/api/operations/jobs/" + requestId);
        assertThat(answer.status()).isEqualTo(200);
        return answer.json();
    }

    /** What the Job page sends back with an action: the status and how many things were marked. */
    protected String jobSeen(long requestId) {
        Map<String, Object> row = jdbc.sql("""
                select (select max(id) from statuses where request_id = :id) as status,
                       (select count(*) + count(removed_at) from pieces where request_id = :id)
                     + (select count(*) from extras where request_id = :id)
                     + (select count(*) from calls where request_id = :id)
                     + (select count(*) + count(planned_at) + count(done_at) from fixes where request_id = :id)
                     + (select count(*) from test_answers a join wants w on w.id = a.want_id where w.request_id = :id)
                     + (select count(*) from notes n join requests r on r.customer_id = n.customer_id
                        where r.id = :id and n.written_by in (
                            select t.person_id from project_team t join projects p on p.id = t.project_id
                            where p.request_id = :id and t.role = 'Installation specialist'))
                       as changes
                """).param("id", requestId).query().singleRow();
        return "{\"statusId\": " + row.get("status") + ", \"changes\": " + row.get("changes") + "}";
    }

    /** Presses one of the Job page's buttons, with what the page shows at this moment. */
    protected Answer onTheJob(Browser by, long requestId, String action, String more) throws Exception {
        return by.post("/api/operations/jobs/" + requestId + "/" + action,
                "{\"seen\": " + jobSeen(requestId) + (more == null ? "" : ", " + more) + "}");
    }

    protected Answer mark(Browser by, long requestId, String room, String piece, int howMany, String controls)
            throws Exception {
        return onTheJob(by, requestId, "pieces", "\"roomId\": " + roomId(requestId, room) + ", \"pieces\": [{\"piece\": \""
                + piece + "\", \"howMany\": " + howMany + ", \"controls\": " + json(controls) + "}]");
    }

    /** The installation on a customer's own page. */
    protected Map<String, Object> installing(Browser customer, long requestId) throws Exception {
        return row(myRequest(customer, requestId).get("installing"));
    }

    protected long emails(String kind) {
        return jdbc.sql("select count(*) from emails where kind = :kind").param("kind", kind).query(Long.class).single();
    }

    protected String installationDay(long requestId) {
        return jdbc.sql("select day::text from installations where request_id = :id and freed_at is null")
                .param("id", requestId).query(String.class).single();
    }

    /** The newest status of a request as the journey prints it: status, who has it, waiting for. */
    protected String nowOf(Browser reader, long customerId) throws Exception {
        List<String> all = statusesOf(reader, customerId);
        return all.get(all.size() - 1);
    }
}
