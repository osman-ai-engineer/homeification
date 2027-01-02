package com.homeification.repository.technology;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Empties what customers created, so the demo can start over. */
@Repository
public class DemoStateRepository {

    /** A customer's account that was made during the demo. The accounts the sign-in page shows are not. */
    private static final String MADE_IN_THE_DEMO = """
            a.customer_id is not null and not exists (select 1 from demo_accounts d where d.account_id = a.id)
            """;

    private final JdbcClient jdbc;

    public DemoStateRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Removes every request with its statuses, calls, requirements, rooms, photos, quotes, visits,
     * payments, installation days, signed agreements and refunds, projects with their teams and problems,
     * orders, supplier bills, installed smart devices, extras and days away, the test answers, signed test lists, fixes and ways to pay in parts, the tickets with their lessons, the support packages customers took with the months they paid, the answers to "Are you happy with your home?", the agreement's terms, the open days, every note, chat, question and email, every link to choose a password, and every customer and customer's account made during
     * the demo. The company, its people, the demo accounts, the packages we offer, the zip codes we serve
     * and the history stay.
     *
     * Statuses refuse UPDATE and DELETE (the refuse_change trigger). TRUNCATE is the one deliberate way
     * through: row triggers do not stop it. A table added later that points to one of these must be
     * added to this list, or PostgreSQL refuses the whole statement.
     */
    public void emptyWhatCustomersCreated() {
        jdbc.sql("""
                truncate table emails, messages, refunds_paid, refund_requests, agreements, agreement_terms,
                    installations, ticket_statuses, tickets, chats, outside_area,
                    notes, statuses, calls, wants, requirements, photos, quote_lines, quotes, price_questions,
                    visits, payments, open_days, rooms, requests, homes, account_links,
                    projects, project_team, project_issues, orders, order_lines, supplier_bills, pieces, extras,
                    days_away, test_answers, test_lists, fixes, payment_plans, payment_parts,
                    lessons, lesson_taken_up, packages, package_payments, happy_answers
                restart identity
                """).update();
        // Security's incidents and the goals someone set during the demo go too, and nobody stays paused
        // after wrong passwords. The goal the company started with stays.
        jdbc.sql("truncate table incidents restart identity").update();
        jdbc.sql("delete from goals where set_by is not null").update();
        jdbc.sql("update accounts set wrong_passwords = 0, paused_until = null where wrong_passwords > 0 or paused_until is not null")
                .update();
        jdbc.sql("delete from sessions where account_id in (select a.id from accounts a where " + MADE_IN_THE_DEMO + ")")
                .update();
        jdbc.sql("delete from accounts a where " + MADE_IN_THE_DEMO).update();
        jdbc.sql("""
                delete from customers c
                where not exists (select 1 from accounts a where a.customer_id = c.id)
                """).update();
    }
}
