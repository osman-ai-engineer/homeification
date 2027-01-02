package com.homeification.repository.customerservice;

import com.homeification.model.customerservice.Question;
import com.homeification.model.customerservice.Ticket;
import com.homeification.model.sales.Call;
import com.homeification.repository.people.PeopleRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Reads and writes Customer Service's tickets, their statuses and their messages. */
@Repository
public class TicketRepository {

    /** A person as a name and the roles they fill today, or "Nobody yet". `%s` holds the person's number. */
    private static final String WHO = """
            coalesce((select p.first_name || ' ' || p.last_name || coalesce(', ' || (
                          select string_agg(r.title, ', ' order by r.title)
                          from role_assignments a join roles r on r.id = a.role_id
                          where a.person_id = p.id and""" + PeopleRepository.FILLS_ON + """
                          ), '')
                      from people p where p.id = %s), 'Nobody yet')
            """;

    /** How many things a ticket has: every button sends this back, so nothing is done twice. */
    private static final String CHANGES = """
            ((select count(*) from messages m where m.ticket_id = t.id)
             + (select count(*) from calls k where k.ticket_id = t.id)
             + (select count(*) + count(f.planned_at) + count(f.done_at) from fixes f where f.ticket_id = t.id)
             + (select count(*) + count(q.decided_at) from refund_requests q where q.ticket_id = t.id)
             + (select count(*) from lessons l where l.ticket_id = t.id))
            """;

    private static final String SAVED = """
            select t.id, t.customer_id, t.request_id, t.name, t.email, t.kind, t.link, t.opened_at, t.owner_id,
                   (select p.first_name || ' ' || p.last_name from people p where p.id = t.owner_id) as owner,
                   s.id as status_id, s.status, s.since, s.waiting_for, s.reason,
            """ + CHANGES + """
                   as changes
            from tickets t
            join ticket_statuses s on s.id = (select max(x.id) from ticket_statuses x where x.ticket_id = t.id)
            """;

    private final JdbcClient jdbc;

    public TicketRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private static Ticket.Saved saved(ResultSet rs, int n) throws SQLException {
        return new Ticket.Saved(rs.getLong("id"), (Long) rs.getObject("customer_id"), (Long) rs.getObject("request_id"),
                rs.getString("name"), rs.getString("email"), rs.getString("kind"), rs.getString("link"),
                rs.getObject("opened_at", OffsetDateTime.class), (Long) rs.getObject("owner_id"), rs.getString("owner"),
                rs.getLong("status_id"), rs.getString("status"), rs.getObject("since", OffsetDateTime.class),
                rs.getString("waiting_for"), rs.getString("reason"), rs.getInt("changes"));
    }

    /** Opens a ticket for a department, by its key. Without a customer, we don't know who is asking. */
    public long open(Long customerId, Long requestId, String name, String email, String departmentKey, String link,
            OffsetDateTime openedAt) {
        return open(customerId, requestId, name, email, departmentKey, link, openedAt, Ticket.QUESTION);
    }

    public long open(Long customerId, Long requestId, String name, String email, String departmentKey, String link,
            OffsetDateTime openedAt, String kind) {
        return jdbc.sql("""
                insert into tickets (customer_id, request_id, name, email, department_id, link, opened_at, kind)
                values (:customer, :request, :name, :email, (select id from departments where key = :department), :link,
                        :opened, :kind)
                returning id
                """)
                .param("customer", customerId, Types.BIGINT).param("request", requestId, Types.BIGINT)
                .param("name", name).param("email", email).param("department", departmentKey).param("link", link)
                .param("opened", openedAt).param("kind", kind)
                .query(Long.class).single();
    }

    public void addStatus(long ticketId, String status, OffsetDateTime since, Long whoHasIt, String waitingFor, String reason) {
        jdbc.sql("""
                insert into ticket_statuses (ticket_id, status, since, who_has_it, waiting_for, reason)
                values (:ticket, :status, :since, :who, :waiting, :reason)
                """)
                .param("ticket", ticketId).param("status", status).param("since", since)
                .param("who", whoHasIt, Types.BIGINT).param("waiting", waitingFor, Types.VARCHAR)
                .param("reason", reason, Types.VARCHAR)
                .update();
    }

    /** Adds a message. Without a person, the customer wrote it. */
    public void addMessage(long ticketId, Long writtenBy, String text, OffsetDateTime writtenAt) {
        jdbc.sql("insert into messages (ticket_id, written_by, text, written_at) values (:ticket, :by, :text, :at)")
                .param("ticket", ticketId).param("by", writtenBy, Types.BIGINT).param("text", text).param("at", writtenAt)
                .update();
    }

    /** Who has the ticket now. */
    public void giveTo(long ticketId, long personId) {
        jdbc.sql("update tickets set owner_id = :person where id = :id").param("person", personId).param("id", ticketId)
                .update();
    }

    /**
     * Holds a ticket until this piece of work is saved, so two people never answer it at the same
     * moment. It is read only after it is held.
     */
    public Optional<Ticket.Saved> hold(long ticketId) {
        if (jdbc.sql("select id from tickets where id = :id for no key update").param("id", ticketId).query(Long.class)
                .optional().isEmpty()) {
            return Optional.empty();
        }
        return byId(ticketId);
    }

    public Optional<Ticket.Saved> byId(long ticketId) {
        return jdbc.sql(SAVED + "where t.id = :id").param("id", ticketId).query(TicketRepository::saved).optional();
    }

    /** A question from the contact form, by the secret part of its page's address. Never a customer's ticket. */
    public Optional<Long> byLink(String link) {
        return jdbc.sql("select id from tickets where link = :link and customer_id is null").param("link", link)
                .query(Long.class).optional();
    }

    /** Every ticket, in the order they were opened. */
    public List<Ticket.Saved> all() {
        return jdbc.sql(SAVED + "order by t.opened_at, t.id").query(TicketRepository::saved).list();
    }

    /** The tickets that are not solved or closed. */
    public List<Ticket.Saved> open() {
        return jdbc.sql(SAVED + "where s.status in ('New', 'Answered') order by t.opened_at, t.id")
                .query(TicketRepository::saved).list();
    }

    /** A customer's tickets, the newest first. */
    public List<Ticket.Saved> ofCustomer(long customerId) {
        return jdbc.sql(SAVED + "where t.customer_id = :customer order by t.id desc").param("customer", customerId)
                .query(TicketRepository::saved).list();
    }

    public int countOfCustomer(long customerId) {
        return jdbc.sql("select count(*) from tickets where customer_id = :customer").param("customer", customerId)
                .query(Integer.class).single();
    }

    /** The first message of a ticket: what was asked. */
    public String firstWords(long ticketId) {
        return jdbc.sql("select text from messages where ticket_id = :ticket order by id limit 1").param("ticket", ticketId)
                .query(String.class).optional().orElse("");
    }

    /** The first message of every ticket, by the ticket's number, for a page that lists them all. */
    public Map<Long, String> firstWordsOfAll() {
        Map<Long, String> words = new HashMap<>();
        jdbc.sql("select distinct on (ticket_id) ticket_id, text from messages order by ticket_id, id")
                .query(rs -> {
                    words.put(rs.getLong("ticket_id"), rs.getString("text"));
                });
        return words;
    }

    /** Every status of a ticket, oldest first. */
    public List<Ticket.Status> statuses(long ticketId, LocalDate today) {
        return jdbc.sql("select s.id, s.status, s.since, s.waiting_for, s.reason, " + WHO.formatted("s.who_has_it") + """
                 as who
                from ticket_statuses s where s.ticket_id = :ticket order by s.id
                """)
                .param("ticket", ticketId).param("today", today)
                .query((rs, n) -> new Ticket.Status(rs.getLong("id"), rs.getString("status"),
                        rs.getObject("since", OffsetDateTime.class), rs.getString("who"), rs.getString("waiting_for"),
                        rs.getString("reason"), null))
                .list();
    }

    /** The whole conversation, oldest first. */
    public List<Ticket.Message> messages(long ticketId, LocalDate today) {
        return jdbc.sql("""
                select m.id, m.written_by, m.text, m.written_at, p.first_name || ' ' || p.last_name as by,
                       (select string_agg(r.title, ', ' order by r.title)
                        from role_assignments a join roles r on r.id = a.role_id
                        where a.person_id = p.id and""" + PeopleRepository.FILLS_ON + """
                        ) as role
                from messages m left join people p on p.id = m.written_by
                where m.ticket_id = :ticket order by m.id
                """)
                .param("ticket", ticketId).param("today", today)
                .query((rs, n) -> new Ticket.Message(rs.getLong("id"), rs.getObject("written_by") != null,
                        rs.getString("by"), rs.getString("role"), rs.getString("text"),
                        rs.getObject("written_at", OffsetDateTime.class)))
                .list();
    }

    // ------------------------------------------------------------------ calls about a ticket

    public void addCall(long requestId, long ticketId, long calledBy, OffsetDateTime at, boolean answered, String about) {
        jdbc.sql("""
                insert into calls (request_id, ticket_id, called_by, called_at, answered, about)
                values (:request, :ticket, :by, :at, :answered, :about)
                """)
                .param("request", requestId).param("ticket", ticketId).param("by", calledBy).param("at", at)
                .param("answered", answered).param("about", about).update();
    }

    public List<Call> calls(long ticketId) {
        return jdbc.sql("""
                select k.id, k.request_id, k.called_at, k.answered, k.about, p.first_name || ' ' || p.last_name as by
                from calls k join people p on p.id = k.called_by
                where k.ticket_id = :ticket order by k.called_at, k.id
                """)
                .param("ticket", ticketId)
                .query((rs, n) -> new Call(rs.getLong("id"), rs.getLong("request_id"),
                        rs.getObject("called_at", OffsetDateTime.class), rs.getString("by"), rs.getBoolean("answered"),
                        rs.getString("about")))
                .list();
    }

    // ------------------------------------------------------------------ what the installation team wrote down

    /** The notes the people of a request's installation team wrote on the customer's record, oldest first. */
    public List<String> setUp(long requestId) {
        return jdbc.sql("""
                select n.note from notes n
                join requests r on r.id = :request and r.customer_id = n.customer_id
                where n.written_by in (select t.person_id from project_team t join projects p on p.id = t.project_id
                                       where p.request_id = :request and t.day is not null)
                order by n.written_at, n.id
                """)
                .param("request", requestId).query(String.class).list();
    }

    /** The person who fills a role today, such as the customer support manager. */
    public Optional<Long> whoIs(String roleKey, LocalDate today) {
        return jdbc.sql("""
                select a.person_id from role_assignments a join roles r on r.id = a.role_id
                where r.key = :role and""" + PeopleRepository.FILLS_ON + "order by a.id limit 1")
                .param("role", roleKey).param("today", today).query(Long.class).optional();
    }

    /** The questions from the contact form, the oldest first, each with its first message. */
    public List<Question> fromTheContactForm() {
        return jdbc.sql("""
                select t.id, t.name, t.email, t.opened_at, s.status, s.waiting_for,
                       (select m.text from messages m where m.ticket_id = t.id order by m.id limit 1) as text,
                       coalesce((select p.first_name || ' ' || p.last_name from people p where p.id = t.owner_id),
                                'Nobody yet') as who
                from tickets t
                join ticket_statuses s on s.id = (select max(x.id) from ticket_statuses x where x.ticket_id = t.id)
                where t.customer_id is null
                order by t.opened_at, t.id
                """)
                .query((rs, n) -> new Question(rs.getLong("id"), rs.getString("name"), rs.getString("email"),
                        rs.getString("text"), rs.getObject("opened_at", OffsetDateTime.class), rs.getString("status"),
                        rs.getString("who"), rs.getString("waiting_for")))
                .list();
    }
}
