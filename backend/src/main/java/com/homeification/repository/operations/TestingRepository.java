package com.homeification.repository.operations;

import com.homeification.model.operations.Testing;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Reads and writes Operations' test answers, signed test lists and fixes, and Finance's ways to pay a
 * last payment in parts.
 */
@Repository
public class TestingRepository {

    private static final String FIX = """
            select f.id, f.request_id, f.answer_id, f.why, f.created_at, f.day, f.at_time, f.who_goes,
                   (select p.first_name || ' ' || p.last_name from people p where p.id = f.who_goes) as who_goes_name,
                   f.what_we_did, f.outcome, f.want_id,
                   (select p.first_name || ' ' || p.last_name from people p where p.id = f.done_by) as done_by, f.done_at,
                   f.ticket_id
            from fixes f
            """;

    private final JdbcClient jdbc;

    public TestingRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    // ------------------------------------------------------------------ the list and the answers

    /** The lines of a request's test list, in the order the customer said them. */
    public List<Testing.Line> lines(long requestId) {
        return jdbc.sql("""
                select w.id, w.what, w.how_to_try,
                       exists (select 1 from fixes f where f.want_id = w.id and f.outcome = 'Took it out') as taken_out
                from wants w where w.request_id = :request order by w.position
                """)
                .param("request", requestId)
                .query((rs, n) -> new Testing.Line(rs.getLong("id"), rs.getString("what"), rs.getString("how_to_try"),
                        rs.getBoolean("taken_out")))
                .list();
    }

    /** Every round of a request, oldest first, each with its answers in the order of the list. */
    public List<Testing.Round> rounds(long requestId) {
        List<Testing.Round> rounds = new ArrayList<>();
        jdbc.sql("""
                select a.round, a.want_id, a.works, a.comment, a.answered_at,
                       (select p.first_name || ' ' || p.last_name from people p where p.id = a.entered_by) as entered_by
                from test_answers a join wants w on w.id = a.want_id
                where w.request_id = :request order by a.round, w.position
                """)
                .param("request", requestId)
                .query((rs, n) -> {
                    int round = rs.getInt("round");
                    if (rounds.isEmpty() || rounds.get(rounds.size() - 1).round() != round) {
                        rounds.add(new Testing.Round(round, rs.getObject("answered_at", OffsetDateTime.class),
                                rs.getString("entered_by"), new ArrayList<>()));
                    }
                    rounds.get(rounds.size() - 1).answers().add(new Testing.Answer(rs.getLong("want_id"),
                            rs.getBoolean("works"), rs.getString("comment")));
                    return round;
                })
                .list();
        return rounds;
    }

    public long addAnswer(long wantId, int round, boolean works, String comment, OffsetDateTime at, Long enteredBy) {
        return jdbc.sql("""
                insert into test_answers (want_id, round, works, comment, answered_at, entered_by)
                values (:want, :round, :works, :comment, :at, :by)
                returning id
                """)
                .param("want", wantId).param("round", round).param("works", works)
                .param("comment", comment, Types.VARCHAR).param("at", at).param("by", enteredBy, Types.BIGINT)
                .query(Long.class).single();
    }

    // ------------------------------------------------------------------ the fixes

    private static Testing.Fix fix(ResultSet rs, int n) throws SQLException {
        LocalTime time = rs.getObject("at_time", LocalTime.class);
        return new Testing.Fix(rs.getLong("id"), rs.getLong("request_id"), (Long) rs.getObject("answer_id"),
                rs.getString("why"), rs.getObject("created_at", OffsetDateTime.class),
                rs.getObject("day", LocalDate.class), time == null ? null : time.toString().substring(0, 5),
                (Long) rs.getObject("who_goes"), rs.getString("who_goes_name"), rs.getString("what_we_did"),
                rs.getString("outcome"), (Long) rs.getObject("want_id"), rs.getString("done_by"),
                rs.getObject("done_at", OffsetDateTime.class), (Long) rs.getObject("ticket_id"));
    }

    /** A fix that Customer Service hands to Operations from a ticket, after the installation is finished. */
    public void addTicketFix(long requestId, long ticketId, String why, OffsetDateTime at) {
        jdbc.sql("insert into fixes (request_id, ticket_id, why, created_at) values (:request, :ticket, :why, :at)")
                .param("request", requestId).param("ticket", ticketId).param("why", why).param("at", at).update();
    }

    /** The fixes a ticket led to, oldest first. */
    public List<Testing.Fix> ofTicket(long ticketId) {
        return jdbc.sql(FIX + "where f.ticket_id = :ticket order by f.id").param("ticket", ticketId)
                .query(TestingRepository::fix).list();
    }

    public void addFix(long requestId, Long answerId, String why, OffsetDateTime at) {
        jdbc.sql("insert into fixes (request_id, answer_id, why, created_at) values (:request, :answer, :why, :at)")
                .param("request", requestId).param("answer", answerId, Types.BIGINT).param("why", why).param("at", at)
                .update();
    }

    /** The fixes of a request, oldest first. */
    public List<Testing.Fix> fixes(long requestId) {
        return jdbc.sql(FIX + "where f.request_id = :request order by f.id").param("request", requestId)
                .query(TestingRepository::fix).list();
    }

    /** Plans a fix that is not done, or plans it again. The answer is false when there was none to plan. */
    public boolean plan(long requestId, long fixId, LocalDate day, LocalTime time, long whoGoes, long by,
            OffsetDateTime at) {
        return jdbc.sql("""
                update fixes set day = :day, at_time = :time, who_goes = :who, planned_by = :by, planned_at = :at
                where id = :id and request_id = :request and done_at is null
                """)
                .param("day", day).param("time", time).param("who", whoGoes).param("by", by).param("at", at)
                .param("id", fixId).param("request", requestId).update() == 1;
    }

    public boolean done(long requestId, long fixId, String whatWeDid, String outcome, Long wantId, long by,
            OffsetDateTime at) {
        return jdbc.sql("""
                update fixes set what_we_did = :what, outcome = :outcome, want_id = :want, done_by = :by, done_at = :at
                where id = :id and request_id = :request and done_at is null and day is not null
                """)
                .param("what", whatWeDid).param("outcome", outcome).param("want", wantId, Types.BIGINT).param("by", by)
                .param("at", at).param("id", fixId).param("request", requestId).update() == 1;
    }

    /** The line of the test list an answer belongs to. */
    public Optional<Long> wantOf(long answerId) {
        return jdbc.sql("select want_id from test_answers where id = :id").param("id", answerId).query(Long.class)
                .optional();
    }

    /** People keeps the days someone is away: nobody goes to a fix on one of theirs. */
    public boolean isAway(long personId, LocalDate day) {
        return jdbc.sql("select count(*) from days_away where person_id = :person and day = :day")
                .param("person", personId).param("day", day).query(Long.class).single() > 0;
    }

    // ------------------------------------------------------------------ the signed list

    public void sign(long requestId, int round, String signedName, byte[] signature, OffsetDateTime at,
            long lastPaymentCents, LocalDate freeHelpUntil, LocalDate warrantyUntil) {
        jdbc.sql("""
                insert into test_lists (request_id, round, signed_name, signature_image, signed_at, last_payment_cents,
                                        free_help_until, warranty_until)
                values (:request, :round, :name, :image, :at, :cents, :help, :warranty)
                """)
                .param("request", requestId).param("round", round).param("name", signedName, Types.VARCHAR)
                .param("image", signature, Types.BINARY).param("at", at).param("cents", lastPaymentCents)
                .param("help", freeHelpUntil).param("warranty", warrantyUntil).update();
    }

    public Optional<Testing.Signed> signed(long requestId) {
        return jdbc.sql("""
                select round, signed_name, signature_image, signed_at, last_payment_cents, free_help_until, warranty_until
                from test_lists where request_id = :request
                """)
                .param("request", requestId)
                .query((rs, n) -> {
                    byte[] image = rs.getBytes("signature_image");
                    return new Testing.Signed(rs.getInt("round"), rs.getString("signed_name"),
                            image == null ? null : "data:image/png;base64," + Base64.getEncoder().encodeToString(image),
                            rs.getObject("signed_at", OffsetDateTime.class), rs.getLong("last_payment_cents"),
                            rs.getObject("free_help_until", LocalDate.class),
                            rs.getObject("warranty_until", LocalDate.class));
                })
                .optional();
    }

    /** A signed list with its customer and what was paid of the last payment, for Finance's page. */
    public record Owed(long requestId, long customerId, String customer, String phone, OffsetDateTime signedAt,
            long lastPaymentCents, long paidCents, Calls calls) {
    }

    private static final String PAID = """
            (select coalesce(sum(m.amount_cents), 0) from payments m
             where m.request_id = l.request_id and m.what_for = 'Last payment' and m.worked)
            """;

    /** Every signed list, the newest first. */
    public List<Owed> owed() {
        return jdbc.sql("""
                select l.request_id, r.customer_id, c.first_name || ' ' || c.last_name as customer, c.phone, l.signed_at,
                       l.last_payment_cents, k.how_many, k.answered, k.last,
                """ + PAID + """
                       as paid_cents
                from test_lists l
                join requests r on r.id = l.request_id
                join customers c on c.id = r.customer_id
                cross join lateral (
                    select count(*) as how_many, count(*) filter (where answered) as answered, max(called_at) as last
                    from calls where request_id = l.request_id and called_at >= l.signed_at and about like :about) k
                order by l.signed_at desc, l.id desc
                """)
                .param("about", ABOUT_LAST_PAYMENT + "%")
                .query((rs, n) -> new Owed(rs.getLong("request_id"), rs.getLong("customer_id"), rs.getString("customer"),
                        rs.getString("phone"), rs.getObject("signed_at", OffsetDateTime.class),
                        rs.getLong("last_payment_cents"), rs.getLong("paid_cents"), calls(rs, n)))
                .list();
    }

    /** The requests whose last payment is still open, with no way to pay it in parts, the newest first. */
    public List<Long> openWithoutPlan() {
        return jdbc.sql("""
                select l.request_id from test_lists l
                where not exists (select 1 from payment_plans p where p.request_id = l.request_id)
                  and l.last_payment_cents >
                """ + PAID + "order by l.signed_at desc, l.id desc")
                .query(Long.class).list();
    }

    /** A finished home, for Customer Service's page: its customer, its dates, and how much is installed. */
    public record Home(long requestId, long customerId, String customer, String address, String phone, String email,
            OffsetDateTime signedAt, LocalDate freeHelpUntil, LocalDate warrantyUntil, long lastPaymentCents,
            long paidCents, int pieces, int rooms) {
    }

    /** Every finished home, the newest first. */
    public List<Home> finishedHomes() {
        return jdbc.sql("""
                select l.request_id, r.customer_id, c.first_name || ' ' || c.last_name as customer, h.address, c.phone,
                       c.email, l.signed_at, l.free_help_until, l.warranty_until, l.last_payment_cents, i.pieces, i.rooms,
                """ + PAID + """
                       as paid_cents
                from test_lists l
                join requests r on r.id = l.request_id
                join customers c on c.id = r.customer_id
                join homes h on h.id = r.home_id
                cross join lateral (
                    select coalesce(sum(how_many), 0) as pieces, count(distinct room_id) as rooms
                    from pieces where request_id = l.request_id and removed_at is null) i
                order by l.signed_at desc, l.id desc
                """)
                .query((rs, n) -> new Home(rs.getLong("request_id"), rs.getLong("customer_id"), rs.getString("customer"),
                        rs.getString("address"), rs.getString("phone"), rs.getString("email"),
                        rs.getObject("signed_at", OffsetDateTime.class),
                        rs.getObject("free_help_until", LocalDate.class),
                        rs.getObject("warranty_until", LocalDate.class), rs.getLong("last_payment_cents"),
                        rs.getLong("paid_cents"), rs.getInt("pieces"), rs.getInt("rooms")))
                .list();
    }

    // ------------------------------------------------------------------ paying in parts

    public long addPlan(long requestId, long wholeCents, int parts, long by, OffsetDateTime at) {
        return jdbc.sql("""
                insert into payment_plans (request_id, whole_cents, parts, agreed_by, agreed_at)
                values (:request, :whole, :parts, :by, :at)
                returning id
                """)
                .param("request", requestId).param("whole", wholeCents).param("parts", parts).param("by", by)
                .param("at", at).query(Long.class).single();
    }

    public void addPart(long planId, int position, LocalDate dueDay, long amountCents) {
        jdbc.sql("insert into payment_parts (plan_id, position, due_day, amount_cents) values (:plan, :position, :day, :amount)")
                .param("plan", planId).param("position", position).param("day", dueDay).param("amount", amountCents)
                .update();
    }

    private static final String PLAN = """
            select p.request_id, p.whole_cents, w.first_name || ' ' || w.last_name as agreed_by, p.agreed_at,
                   t.position, t.due_day, t.amount_cents, m.paid_at
            from payment_plans p
            join people w on w.id = p.agreed_by
            join payment_parts t on t.plan_id = p.id
            left join payments m on m.id = t.payment_id
            """;

    /** Adds one row of PLAN, a part, to the plan of its request. */
    private static void part(ResultSet rs, Map<Long, Testing.Plan> plans) throws SQLException {
        Testing.Plan plan = plans.get(rs.getLong("request_id"));
        if (plan == null) {
            plan = new Testing.Plan(rs.getLong("whole_cents"), rs.getString("agreed_by"),
                    rs.getObject("agreed_at", OffsetDateTime.class), new ArrayList<>());
            plans.put(rs.getLong("request_id"), plan);
        }
        plan.parts().add(new Testing.Part(rs.getInt("position"), rs.getObject("due_day", LocalDate.class),
                rs.getLong("amount_cents"), rs.getObject("paid_at", OffsetDateTime.class)));
    }

    public Optional<Testing.Plan> plan(long requestId) {
        Map<Long, Testing.Plan> plans = new HashMap<>();
        jdbc.sql(PLAN + "where p.request_id = :request order by t.position").param("request", requestId)
                .query(rs -> {
                    part(rs, plans);
                });
        return Optional.ofNullable(plans.get(requestId));
    }

    /** Every way to pay in parts, by its request. */
    public Map<Long, Testing.Plan> plans() {
        Map<Long, Testing.Plan> plans = new HashMap<>();
        jdbc.sql(PLAN + "order by p.request_id, t.position").query(rs -> {
            part(rs, plans);
        });
        return plans;
    }

    /** Marks the part at this position as paid by this payment. */
    public void partPaid(long requestId, int position, long paymentId) {
        jdbc.sql("""
                update payment_parts set payment_id = :payment
                where position = :position and plan_id = (select id from payment_plans where request_id = :request)
                """)
                .param("payment", paymentId).param("position", position).param("request", requestId).update();
    }

    // ------------------------------------------------------------------ the calls about a list or a payment

    /** How Finance's call about a last payment starts. It tells that call from one about the job. */
    public static final String ABOUT_LAST_PAYMENT = "The last payment: ";

    /** How many calls were made since a moment, how many the customer answered, and when the last one was. */
    public record Calls(int howMany, int answered, OffsetDateTime last) {
    }

    private static Calls calls(ResultSet rs, int n) throws SQLException {
        return new Calls(rs.getInt("how_many"), rs.getInt("answered"), rs.getObject("last", OffsetDateTime.class));
    }

    /**
     * The calls about the job of a request. Customer Service's call about a ticket and Finance's call
     * about the last payment are not among them: they agreed on nothing about the job.
     */
    public Calls callsSince(long requestId, OffsetDateTime since) {
        return jdbc.sql("""
                select count(*) as how_many, count(*) filter (where answered) as answered, max(called_at) as last
                from calls where request_id = :request and called_at >= :since and ticket_id is null
                  and about not like :payment
                """)
                .param("request", requestId).param("since", since).param("payment", ABOUT_LAST_PAYMENT + "%")
                .query(TestingRepository::calls).single();
    }

    /** How often Finance called about the last payment of a request. */
    public int paymentCallsSince(long requestId, OffsetDateTime since) {
        return jdbc.sql("""
                select count(*) from calls where request_id = :request and called_at >= :since and about like :payment
                """)
                .param("request", requestId).param("since", since).param("payment", ABOUT_LAST_PAYMENT + "%")
                .query(Integer.class).single();
    }
}
