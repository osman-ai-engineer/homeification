package com.homeification;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** What the tests of step 7 share: answering the test list, the fix, and signing with the last payment. */
abstract class StepSevenTestBase extends StepSixTestBase {

    protected static final String HER_WORDS = "Not in one of the kids' rooms.";

    protected Browser dana;
    protected Browser maya;

    protected void at(String state) throws Exception {
        startAt(state);
        dana = as("installation-specialist");
        maya = as("maya");
    }

    /** The lines of a request's test list, in order. */
    protected List<Long> lines(long requestId) {
        return jdbc.sql("select id from wants where request_id = :id order by position").param("id", requestId)
                .query(Long.class).list();
    }

    /** Step 7 on a customer's own page. */
    protected Map<String, Object> testing(Browser customer, long requestId) throws Exception {
        return row(myRequest(customer, requestId).get("testing"));
    }

    /** The answers a customer sends: Yes for each line, except the lines numbered in `noes`, counted from 1. */
    protected String answers(long requestId, Integer... noes) {
        List<Long> lines = lines(requestId);
        List<Integer> no = List.of(noes);
        return "[" + lines.stream().map(line -> no.contains(lines.indexOf(line) + 1)
                ? "{\"wantId\": " + line + ", \"works\": false, \"comment\": " + json(HER_WORDS) + "}"
                : "{\"wantId\": " + line + ", \"works\": true}").collect(Collectors.joining(", ")) + "]";
    }

    protected int nextRound(long requestId) {
        return jdbc.sql("""
                select coalesce(max(a.round), 0) + 1 from test_answers a join wants w on w.id = a.want_id
                where w.request_id = :id
                """).param("id", requestId).query(Integer.class).single();
    }

    /** The customer sends the list as the page shows it now. */
    protected Answer send(Browser customer, long requestId, Integer... noes) throws Exception {
        return customer.post("/api/my/requests/" + requestId + "/test-list",
                "{\"round\": " + nextRound(requestId) + ", \"answers\": " + answers(requestId, noes) + "}");
    }

    /** Signs the newest round with a drawn signature, and pays with the pretend button. */
    protected Answer signList(Browser customer, long requestId, boolean paymentWorks) throws Exception {
        return customer.post("/api/my/requests/" + requestId + "/sign-test-list", "{\"round\": "
                + (nextRound(requestId) - 1) + ", \"drawn\": \"" + drawn() + "\", \"paymentWorks\": " + paymentWorks + "}");
    }

    protected Answer payLast(Browser customer, long requestId, long openCents, boolean works) throws Exception {
        return customer.post("/api/my/requests/" + requestId + "/last-payment",
                "{\"openCents\": " + openCents + ", \"paymentWorks\": " + works + "}");
    }

    protected long fixId(long requestId) {
        return jdbc.sql("select max(id) from fixes where request_id = :id").param("id", requestId).query(Long.class)
                .single();
    }

    protected Answer call(Browser by, long requestId, boolean answered, String about) throws Exception {
        return onTheJob(by, requestId, "call", "\"answered\": " + answered + ", \"about\": " + json(about));
    }

    protected Answer plan(Browser by, long requestId, String day, String time, String whoGoes) throws Exception {
        return onTheJob(by, requestId, "plan-fix", "\"fixId\": " + fixId(requestId) + ", \"day\": \"" + day
                + "\", \"time\": \"" + time + "\", \"whoGoesId\": " + personId(whoGoes));
    }

    protected Answer fix(Browser by, long requestId, String whatWeDid, String outcome, String more) throws Exception {
        return onTheJob(by, requestId, "do-fix", "\"fixId\": " + fixId(requestId) + ", \"whatWeDid\": " + json(whatWeDid)
                + ", \"outcome\": \"" + outcome + "\"" + (more == null ? "" : ", " + more));
    }

    /** Maya says No to the second line, Dana calls, plans the fix for today, and goes. */
    protected void aNoThatIsPlanned() throws Exception {
        assertThat(send(maya, request, 2).status()).isEqualTo(200);
        assertThat(call(dana, request, true, "Only the curtain moves. It's above the heater.").status()).isEqualTo(200);
        assertThat(plan(dana, request, clock.today().toString(), "17:30", DANA).status()).isEqualTo(200);
    }

    /** From "Testing": a No, the fix, and "Testing" again. */
    protected void fixed() throws Exception {
        aNoThatIsPlanned();
        assertThat(fix(dana, request, "Moved the sensor to another wall.", "Fixed", null).status()).isEqualTo(200);
    }

    /** From "Testing": every answer Yes, signed, and the last payment paid or failed. */
    protected void finished(boolean paymentWorks) throws Exception {
        assertThat(send(maya, request).status()).isEqualTo(200);
        assertThat(signList(maya, request, paymentWorks).status()).isEqualTo(200);
    }

    protected long paid(long requestId, String whatFor) {
        return jdbc.sql("select coalesce(sum(amount_cents), 0) from payments where request_id = :id and what_for = :what and worked")
                .param("id", requestId).param("what", whatFor).query(Long.class).single();
    }

    protected Map<String, Object> lastPayment(Browser finance, long requestId) throws Exception {
        return finance.get("/api/finance/last-payments").list().stream().map(r -> row(r))
                .filter(r -> ((Number) r.get("requestId")).longValue() == requestId).findFirst().orElseThrow();
    }

    protected long cents(Object number) {
        return ((Number) number).longValue();
    }
}
