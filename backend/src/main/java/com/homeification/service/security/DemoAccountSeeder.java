package com.homeification.service.security;

import com.homeification.model.security.Account;
import com.homeification.repository.people.CompanyRepository;
import com.homeification.repository.security.AccountRepository;
import com.homeification.repository.security.SessionRepository;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.json.JsonParserFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates the demo accounts when the backend starts, from database/seed/demo-accounts.json.
 * SQL can't do this part, because a password is saved only in its scrambled form.
 *
 * Every account in the file gets a button on the sign-in page. The admin's button gives anyone the admin's
 * powers without a password, which is right for a class and wrong for a public website, so
 * HOMEIFICATION_DEMO_ADMIN_BUTTON=off takes it away: the admin then signs in with the password only.
 * That password is never in a file: it comes from HOMEIFICATION_ADMIN_PASSWORD. Without one, the button
 * still works, and the password form refuses the admin.
 */
@Component
public class DemoAccountSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoAccountSeeder.class);

    private final AccountRepository accounts;
    private final SessionRepository sessions;
    private final CompanyRepository company;
    private final PasswordEncoder passwords;
    private final Path file;
    private final String adminPassword;
    private final boolean adminButton;

    public DemoAccountSeeder(AccountRepository accounts, SessionRepository sessions, CompanyRepository company,
            PasswordEncoder passwords,
            @Value("${homeification.database-dir}") String databaseDir,
            @Value("${homeification.admin-password}") String adminPassword,
            @Value("${homeification.demo-admin-button}") String adminButton) {
        this.accounts = accounts;
        this.sessions = sessions;
        this.company = company;
        this.passwords = passwords;
        this.file = Path.of(databaseDir, "seed", "demo-accounts.json");
        this.adminPassword = adminPassword;
        this.adminButton = onOrOff(adminButton);
    }

    /**
     * Only "on" and "off" are understood. A misspelled "off" must not leave the admin open to
     * everyone without anybody noticing, so any other word stops the backend from starting.
     */
    private static boolean onOrOff(String setting) {
        String word = setting == null ? "" : setting.strip().toLowerCase(java.util.Locale.ROOT);
        if (word.equals("on")) {
            return true;
        }
        if (word.equals("off")) {
            return false;
        }
        throw new IllegalStateException("HOMEIFICATION_DEMO_ADMIN_BUTTON must be on or off.");
    }

    @Override
    @Transactional
    @SuppressWarnings("unchecked")
    public void run(ApplicationArguments args) throws IOException {
        Map<String, Object> json = JsonParserFactory.getJsonParser().parseMap(Files.readString(file));
        List<Map<String, Object>> entries = (List<Map<String, Object>>) json.get("accounts");
        int position = 0;
        for (Map<String, Object> entry : entries) {
            position++;
            boolean admin = Boolean.TRUE.equals(entry.get("admin"));
            Long personId = null;
            Long customerId = null;
            String email;
            if (entry.get("customerEmail") != null) {
                email = (String) entry.get("customerEmail");
                customerId = company.customerIdByEmail(email)
                        .orElseThrow(() -> new IllegalStateException("No customer has the email of demo account " + entry.get("key")));
            } else {
                email = (String) entry.get("personEmail");
                personId = company.personIdByEmail(email)
                        .orElseThrow(() -> new IllegalStateException("No person has the email of demo account " + entry.get("key")));
            }
            String password = admin ? adminPassword : (String) entry.get("password");
            boolean noPassword = password == null || password.isBlank();
            if (noPassword && admin && adminButton) {
                // Nobody knows this one, so the button is the only way in. An older password stops working.
                password = UUID.randomUUID().toString();
            } else if (noPassword) {
                log.warn("The admin has no button and no password, so nobody can sign in as the admin. Set HOMEIFICATION_ADMIN_PASSWORD.");
                // An account left from an earlier start keeps no button, and its old password stops working.
                accounts.byEmail(email).ifPresent(left -> {
                    accounts.hideOnSignIn(left.id());
                    newPassword(left.id(), UUID.randomUUID().toString());
                });
                continue;
            }
            Optional<Account> existing = accounts.byEmail(email);
            long id;
            if (existing.isEmpty()) {
                id = accounts.create(personId, customerId, email, passwords.encode(password));
            } else {
                id = existing.get().id();
                if (!passwords.matches(password, existing.get().passwordHash())) {
                    newPassword(id, password);
                }
            }
            if (admin && !adminButton) {
                // Also takes away a button left from an earlier start with the setting on.
                accounts.hideOnSignIn(id);
            } else {
                accounts.showOnSignIn(id, (String) entry.get("key"), (String) entry.get("label"),
                        (String) entry.get("opens"), position);
            }
        }
    }

    /** Whoever signed in with the old password is signed out. */
    private void newPassword(long accountId, String password) {
        accounts.changePassword(accountId, passwords.encode(password));
        sessions.endAllOf(accountId);
    }
}
