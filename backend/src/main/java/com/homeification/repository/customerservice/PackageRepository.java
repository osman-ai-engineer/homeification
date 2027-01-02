package com.homeification.repository.customerservice;

import com.homeification.model.customerservice.Help;
import com.homeification.model.sales.Customer;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Reads Product and Services' support packages, and reads and writes the packages customers have
 * with the months they paid. A customer has one package at a time: the database refuses a second.
 */
@Repository
public class PackageRepository {

    /** A package a customer has, as the rules need it. */
    public record Saved(long id, long customerId, String key, String name, long priceCents, OffsetDateTime startedAt,
            LocalDate paidUntil, LocalDate nextReviewOn, OffsetDateTime endedAt, boolean answeredFirst,
            boolean yearlyReview) {
    }

    /** A package with the customer who has it, and how many months they paid. */
    public record Sold(Saved has, Customer customer, int monthsPaid) {
    }

    private static final String COLUMNS = """
            select p.id, p.customer_id, g.key, p.name, p.price_cents, p.started_at, p.paid_until, p.next_review_on,
                   p.ended_at, g.answered_first, g.yearly_review
            """;

    private static final String SAVED = COLUMNS + """
            from packages p join package_guide g on g.id = p.package_id
            """;

    private static final String SOLD = COLUMNS + """
                   , c.first_name, c.last_name, c.phone, c.email,
                   (select count(*) from package_payments m where m.package_id = p.id) as months_paid
            from packages p
            join package_guide g on g.id = p.package_id
            join customers c on c.id = p.customer_id
            """;

    private final JdbcClient jdbc;

    public PackageRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private static Saved saved(ResultSet rs, int n) throws SQLException {
        return new Saved(rs.getLong("id"), rs.getLong("customer_id"), rs.getString("key"), rs.getString("name"),
                rs.getLong("price_cents"), rs.getObject("started_at", OffsetDateTime.class),
                rs.getObject("paid_until", LocalDate.class), rs.getObject("next_review_on", LocalDate.class),
                rs.getObject("ended_at", OffsetDateTime.class), rs.getBoolean("answered_first"),
                rs.getBoolean("yearly_review"));
    }

    private static Sold sold(ResultSet rs, int n) throws SQLException {
        return new Sold(saved(rs, n), new Customer(rs.getLong("customer_id"), rs.getString("first_name"),
                rs.getString("last_name"), rs.getString("phone"), rs.getString("email")), rs.getInt("months_paid"));
    }

    /** The packages we offer, in the guide's order. */
    public List<Help.Offer> offers() {
        return jdbc.sql("""
                select id, key, name, price_cents, what_is_in_it, answered_first, yearly_review
                from package_guide order by position
                """)
                .query((rs, n) -> new Help.Offer(rs.getInt("id"), rs.getString("key"), rs.getString("name"),
                        rs.getLong("price_cents"), rs.getString("what_is_in_it"), rs.getBoolean("answered_first"),
                        rs.getBoolean("yearly_review")))
                .list();
    }

    /** The package a customer has now: the one that was not stopped. */
    public Optional<Saved> ofCustomer(long customerId) {
        return jdbc.sql(SAVED + "where p.customer_id = :customer and p.ended_at is null").param("customer", customerId)
                .query(PackageRepository::saved).optional();
    }

    /** Every package that was not stopped. A customer has at most one. */
    public List<Saved> running() {
        return jdbc.sql(SAVED + "where p.ended_at is null").query(PackageRepository::saved).list();
    }

    public Optional<Saved> byId(long id) {
        return jdbc.sql(SAVED + "where p.id = :id").param("id", id).query(PackageRepository::saved).optional();
    }

    /** Every package a customer has or had, oldest first. */
    public List<Sold> everyOf(long customerId) {
        return jdbc.sql(SOLD + "where p.customer_id = :customer order by p.id").param("customer", customerId)
                .query(PackageRepository::sold).list();
    }

    /** Every package, the ones that run first, then the newest. */
    public List<Sold> all() {
        return jdbc.sql(SOLD + "order by (p.ended_at is not null), p.id desc limit 500").query(PackageRepository::sold)
                .list();
    }

    public long add(long customerId, int offerId, String name, long priceCents, OffsetDateTime startedAt,
            LocalDate paidUntil, LocalDate nextReviewOn) {
        return jdbc.sql("""
                insert into packages (customer_id, package_id, name, price_cents, started_at, paid_until, next_review_on)
                values (:customer, :offer, :name, :price, :started, :until, :review)
                returning id
                """)
                .param("customer", customerId).param("offer", offerId).param("name", name).param("price", priceCents)
                .param("started", startedAt).param("until", paidUntil).param("review", nextReviewOn, Types.DATE)
                .query(Long.class).single();
    }

    /** One more month that was paid, and how far the package is paid now. */
    public void addMonth(long packageId, long paymentId, LocalDate from, LocalDate until) {
        jdbc.sql("insert into package_payments (package_id, payment_id, from_day, until_day) values (:package, :payment, :from, :until)")
                .param("package", packageId).param("payment", paymentId).param("from", from).param("until", until)
                .update();
        jdbc.sql("update packages set paid_until = :until where id = :id").param("until", until).param("id", packageId)
                .update();
    }

    public void nextReview(long packageId, LocalDate day) {
        jdbc.sql("update packages set next_review_on = :day where id = :id").param("day", day).param("id", packageId)
                .update();
    }

    public void end(long packageId, OffsetDateTime at) {
        jdbc.sql("update packages set ended_at = :at where id = :id and ended_at is null").param("at", at)
                .param("id", packageId).update();
    }

    /** The customer's newest finished home: a package is paid on its request. */
    public Optional<Long> newestFinishedRequest(long customerId) {
        return jdbc.sql("""
                select l.request_id from test_lists l join requests r on r.id = l.request_id
                where r.customer_id = :customer order by l.signed_at desc, l.id desc limit 1
                """)
                .param("customer", customerId).query(Long.class).optional();
    }

    /** The months of a package that were paid, oldest first. */
    public List<Help.Month> months(long packageId) {
        return jdbc.sql("""
                select m.from_day, m.until_day, y.amount_cents, y.paid_at
                from package_payments m join payments y on y.id = m.payment_id
                where m.package_id = :package order by m.id
                """)
                .param("package", packageId)
                .query((rs, n) -> new Help.Month(rs.getObject("from_day", LocalDate.class),
                        rs.getObject("until_day", LocalDate.class), rs.getLong("amount_cents"),
                        rs.getObject("paid_at", OffsetDateTime.class)))
                .list();
    }
}
