package com.homeification.service.security;

import com.homeification.model.people.RoleView;
import com.homeification.model.security.Account;
import com.homeification.model.security.DemoAccount;
import com.homeification.model.security.SessionView;
import com.homeification.model.security.SignedInUser;
import com.homeification.repository.people.CompanyRepository;
import com.homeification.repository.security.AccountRepository;
import com.homeification.repository.security.SessionRepository;
import com.homeification.service.people.CompanyService;
import com.homeification.service.technology.HistoryService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * Sign-in, sign-out, and who is behind a request.
 * A session is a random token in the browser's cookie. The database keeps only its fingerprint,
 * so someone who reads the sessions table can't sign in with what they find.
 */
@Service
public class SessionService {

    private static final String WRONG = "That email and password don't match.";

    /** Five wrong passwords in a row for one account pause sign-in for that account for 15 minutes. */
    public static final int WRONG_PASSWORDS = 5;
    public static final Duration PAUSE = Duration.ofMinutes(15);
    public static final String PAUSED = "Too many wrong passwords. Sign-in for this account is paused for 15 minutes. "
            + "Please try again later.";

    private final AccountRepository accounts;
    private final SessionRepository sessions;
    private final CompanyRepository company;
    private final CompanyService companyService;
    private final HistoryService history;
    private final PasswordEncoder passwords;
    private final Duration length;
    private final SecureRandom random = new SecureRandom();
    private final String decoyHash;
    private final com.homeification.service.technology.CompanyClock clock;

    public SessionService(AccountRepository accounts, SessionRepository sessions, CompanyRepository company,
            CompanyService companyService, HistoryService history, PasswordEncoder passwords,
            com.homeification.service.technology.CompanyClock clock,
            @Value("${homeification.session-hours}") long sessionHours) {
        this.clock = clock;
        this.accounts = accounts;
        this.sessions = sessions;
        this.company = company;
        this.companyService = companyService;
        this.history = history;
        this.passwords = passwords;
        this.length = Duration.ofHours(sessionHours);
        this.decoyHash = passwords.encode("no account has this password");
    }

    public Duration length() {
        return length;
    }

    /**
     * Signs in with an email address and a password, and returns the new session's token.
     * `before` is the token this browser held until now, if any: a browser has one session at a time,
     * so that one ends. A sign-in that is refused leaves it running.
     */
    public String signIn(String email, String password, Optional<String> before) {
        Optional<Account> found = accounts.byEmail(email.strip());
        // Check a password even when no account matches, so the answer takes the same time either way.
        boolean matches = passwords.matches(password, found.map(Account::passwordHash).orElse(decoyHash));
        // The pause counts in the computer's own time, like the limits of the public pages: moving the
        // company to the next day must not end it. While it lasts, even the right password is refused.
        if (found.isPresent() && accounts.isPaused(found.get().id())) {
            history.recordUnknown("Someone", "Tried to sign in while sign-in was paused, and was refused",
                    "Account " + found.get().id());
            throw new com.homeification.config.ApiErrors.TooMany(PAUSED);
        }
        if (found.isEmpty() || !matches || !found.get().open()) {
            history.recordUnknown("Someone", "Tried to sign in, and was refused", null);
            if (found.isPresent() && !matches && accounts.wrongPassword(found.get().id(), WRONG_PASSWORDS, PAUSE)) {
                history.recordUnknown("Homeification", "Paused sign-in for 15 minutes after " + WRONG_PASSWORDS
                        + " wrong passwords in a row", "Account " + found.get().id());
                throw new com.homeification.config.ApiErrors.TooMany(PAUSED);
            }
            throw new BadCredentialsException(WRONG);
        }
        accounts.rightPassword(found.get().id());
        return start(found.get(), before);
    }

    /**
     * Signs in as one of the accounts the sign-in page shows. The admin is one of them only while
     * HOMEIFICATION_DEMO_ADMIN_BUTTON is on (DemoAccountSeeder).
     */
    public Optional<String> signInAsDemo(String key, Optional<String> before) {
        return accounts.byDemoKey(key).filter(Account::open).map(account -> start(account, before));
    }

    public List<DemoAccount> demoAccounts() {
        return accounts.demoAccounts(clock.today());
    }

    /** Starts a session for an account that has just proved itself another way, such as with a link from an email. */
    public String startFor(long accountId, Optional<String> before) {
        return start(accounts.byId(accountId).filter(Account::open).orElseThrow(), before);
    }

    /** A customer who has an account, for replaying a journey as that customer. */
    public Optional<SignedInUser> customerUser(long customerId) {
        return accounts.byCustomer(customerId).map(this::load);
    }

    /** The number of the running session behind a token. */
    public Optional<Long> sessionIdOf(String token) {
        if (token == null || token.isBlank() || token.length() > 100) {
            return Optional.empty();
        }
        return sessions.idOf(fingerprint(token));
    }

    /** The person behind one of the demo accounts, for replaying the journey as that role. */
    public Optional<SignedInUser> demoUser(String key) {
        return accounts.byDemoKey(key).map(this::load);
    }

    private String start(Account account, Optional<String> before) {
        // Without this, changing from one role to another leaves the first one signed in for hours.
        before.ifPresent(this::signOut);
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        sessions.start(account.id(), fingerprint(token), OffsetDateTime.now().plus(length));
        history.record(load(account), "Signed in", null);
        return token;
    }

    public void signOut(String token) {
        userFor(token).ifPresent(user -> history.record(user, "Signed out", null));
        sessions.end(fingerprint(token));
    }

    /** Who a session token belongs to, if the session is still running and the account is open. */
    public Optional<SignedInUser> userFor(String token) {
        if (token == null || token.isBlank() || token.length() > 100) {
            return Optional.empty();
        }
        return sessions.accountOf(fingerprint(token))
                .flatMap(accounts::byId)
                .filter(Account::open)
                .map(this::load);
    }

    public SessionView view(SignedInUser user) {
        return new SessionView(true, user.kind(), user.name(), user.email(), user.roles(),
                companyService.portalsFor(user), List.copyOf(new TreeSet<>(user.permissions())));
    }

    private SignedInUser load(Account account) {
        if (account.isCustomer()) {
            String name = company.customerName(account.customerId()).orElse(account.email());
            return new SignedInUser(account.id(), null, account.customerId(), SignedInUser.CUSTOMER, name, account.email(), List.of(),
                    Set.of(CompanyService.portalPermission(CompanyService.CUSTOMER_PORTAL)));
        }
        String name = company.personName(account.personId()).orElse(account.email());
        java.time.LocalDate today = clock.today();
        List<RoleView> roles = company.rolesOf(account.personId(), today);
        return new SignedInUser(account.id(), account.personId(), null, SignedInUser.STAFF, name, account.email(), roles,
                accounts.permissionsOf(account.personId(), today));
    }

    private static String fingerprint(String token) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
