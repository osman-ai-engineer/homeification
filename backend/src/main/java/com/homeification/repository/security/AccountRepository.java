package com.homeification.repository.security;

import com.homeification.model.security.Account;
import com.homeification.model.security.AccountSummary;
import com.homeification.model.security.DemoAccount;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Reads and writes Security's accounts, and what each role may do. */
@Repository
public class AccountRepository {

    private static final String ACCOUNT = "select id, person_id, customer_id, email, password_hash, open, password_chosen from accounts ";

    private final JdbcClient jdbc;

    public AccountRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private static Account account(ResultSet rs, int n) throws SQLException {
        return new Account(
                rs.getLong("id"),
                (Long) rs.getObject("person_id"),
                (Long) rs.getObject("customer_id"),
                rs.getString("email"),
                rs.getString("password_hash"),
                rs.getBoolean("open"),
                rs.getBoolean("password_chosen"));
    }

    public Optional<Account> byId(long id) {
        return jdbc.sql(ACCOUNT + "where id = :id").param("id", id).query(AccountRepository::account).optional();
    }

    public Optional<Account> byEmail(String email) {
        return jdbc.sql(ACCOUNT + "where lower(email) = lower(:email)")
                .param("email", email).query(AccountRepository::account).optional();
    }

    public Optional<Account> byCustomer(long customerId) {
        return jdbc.sql(ACCOUNT + "where customer_id = :customer")
                .param("customer", customerId).query(AccountRepository::account).optional();
    }

    /** The accounts the sign-in page shows keep the password they were set up with: nobody chooses a new one. */
    public boolean isDemo(long accountId) {
        return jdbc.sql("select count(*) from demo_accounts where account_id = :id")
                .param("id", accountId).query(Long.class).single() == 1;
    }

    /**
     * Makes an account for a customer who has not chosen a password yet. The scrambled password saved
     * here matches nothing anyone could type, so the account opens only with the link.
     */
    public long createForCustomer(long customerId, String email, String unusableHash) {
        return jdbc.sql("""
                insert into accounts (customer_id, email, password_hash, password_chosen)
                values (:customer, :email, :hash, false)
                returning id
                """)
                .param("customer", customerId).param("email", email).param("hash", unusableHash)
                .query(Long.class).single();
    }

    public void choosePassword(long accountId, String passwordHash) {
        jdbc.sql("update accounts set password_hash = :hash, password_chosen = true where id = :id")
                .param("hash", passwordHash).param("id", accountId).update();
    }

    public Optional<Account> byDemoKey(String key) {
        return jdbc.sql(ACCOUNT + "where id = (select account_id from demo_accounts where key = :key)")
                .param("key", key).query(AccountRepository::account).optional();
    }

    /**
     * The buttons of the sign-in page, each with the department of the role its person fills on this
     * day. Someone with roles in several departments is shown under the first, in the company's order.
     */
    public List<DemoAccount> demoAccounts(java.time.LocalDate today) {
        return jdbc.sql("""
                select d.key, d.label, d.what_it_opens, dep.name as department, dep.key as department_key
                from demo_accounts d
                join accounts acc on acc.id = d.account_id
                left join lateral (
                    select dp.name, dp.key
                    from role_assignments a
                    join roles r on r.id = a.role_id
                    join departments dp on dp.id = r.department_id
                    where a.person_id = acc.person_id
                      and""" + com.homeification.repository.people.PeopleRepository.FILLS_ON + """
                    order by dp.position, r.id
                    limit 1
                ) dep on true
                where acc.open
                order by d.position
                """)
                .param("today", today)
                .query((rs, n) -> new DemoAccount(rs.getString("key"), rs.getString("label"), rs.getString("what_it_opens"),
                        rs.getString("department"), rs.getString("department_key")))
                .list();
    }

    /** Everything the roles a person fills today may see or do. */
    public Set<String> permissionsOf(long personId, java.time.LocalDate today) {
        return new HashSet<>(jdbc.sql("""
                select distinct x.permission
                from role_assignments a
                join role_access x on x.role_id = a.role_id
                where a.person_id = :person
                  and a.starts_on <= :today
                  and (a.ends_on is null or a.ends_on > :today)
                """)
                .param("person", personId).param("today", today).query(String.class).list());
    }

    public long create(Long personId, Long customerId, String email, String passwordHash) {
        return jdbc.sql("""
                insert into accounts (person_id, customer_id, email, password_hash)
                values (:person, :customer, :email, :hash)
                returning id
                """)
                .param("person", personId).param("customer", customerId)
                .param("email", email).param("hash", passwordHash)
                .query(Long.class).single();
    }

    public void changePassword(long accountId, String passwordHash) {
        jdbc.sql("update accounts set password_hash = :hash where id = :id")
                .param("hash", passwordHash).param("id", accountId).update();
    }

    public void showOnSignIn(long accountId, String key, String label, String opens, int position) {
        jdbc.sql("""
                insert into demo_accounts (account_id, key, label, what_it_opens, position)
                values (:id, :key, :label, :opens, :position)
                on conflict (account_id) do update
                    set key = excluded.key, label = excluded.label,
                        what_it_opens = excluded.what_it_opens, position = excluded.position
                """)
                .param("id", accountId).param("key", key).param("label", label)
                .param("opens", opens).param("position", position).update();
    }

    /** Takes an account's button off the sign-in page. */
    public void hideOnSignIn(long accountId) {
        jdbc.sql("delete from demo_accounts where account_id = :id").param("id", accountId).update();
    }

    public List<AccountSummary> all(java.time.LocalDate today) {
        return jdbc.sql("""
                select a.id, a.email, a.open,
                       coalesce(p.first_name || ' ' || p.last_name, c.first_name || ' ' || c.last_name) as name,
                       case when a.customer_id is null then 'staff' else 'customer' end as kind,
                       (select string_agg(r.title, ', ' order by r.title)
                        from role_assignments ra
                        join roles r on r.id = ra.role_id
                        where ra.person_id = a.person_id
                          and ra.starts_on <= :today
                          and (ra.ends_on is null or ra.ends_on > :today)) as roles,
                       exists (select 1 from demo_accounts d where d.account_id = a.id) as shown,
                       case when a.paused_until > now() then a.paused_until end as paused_until,
                       (select count(*) from sessions s
                        where s.account_id = a.id and s.ended_at is null and s.expires_at > now()) as signed_in
                from accounts a
                left join people p on p.id = a.person_id
                left join customers c on c.id = a.customer_id
                order by kind desc, name, a.id
                """)
                .param("today", today)
                .query((rs, n) -> new AccountSummary(
                        rs.getLong("id"), rs.getString("email"), rs.getString("name"), rs.getString("kind"),
                        rs.getString("roles"), rs.getBoolean("open"), rs.getBoolean("shown"),
                        rs.getObject("paused_until", java.time.OffsetDateTime.class), rs.getInt("signed_in")))
                .list();
    }

    /** Closes or reopens an account. The answer is false when it was so already. */
    public boolean setOpen(long accountId, boolean open) {
        return jdbc.sql("update accounts set open = :open where id = :id and open <> :open")
                .param("id", accountId).param("open", open).update() == 1;
    }

    /**
     * Counts one more wrong password for an account, in one step in the database, so two tries at the
     * same moment count as two. At `limit` in a row the account is paused, and the count starts again.
     * The answer says whether this try paused it.
     */
    public boolean wrongPassword(long accountId, int limit, java.time.Duration pause) {
        return jdbc.sql("""
                update accounts
                set wrong_passwords = case when wrong_passwords + 1 >= :limit then 0 else wrong_passwords + 1 end,
                    paused_until = case when wrong_passwords + 1 >= :limit
                                        then now() + :seconds * interval '1 second' else paused_until end
                where id = :id
                returning wrong_passwords = 0
                """)
                .param("id", accountId).param("limit", limit).param("seconds", pause.toSeconds())
                .query(Boolean.class).single();
    }

    /** A right password: the count of wrong ones starts again. */
    public void rightPassword(long accountId) {
        jdbc.sql("update accounts set wrong_passwords = 0, paused_until = null where id = :id and (wrong_passwords > 0 or paused_until is not null)")
                .param("id", accountId).update();
    }

    /** Whether sign-in is paused for an account at this moment, by the computer's own time. */
    public boolean isPaused(long accountId) {
        return jdbc.sql("select coalesce(paused_until > now(), false) from accounts where id = :id")
                .param("id", accountId).query(Boolean.class).single();
    }
}
