package com.homeification.service.security;

import com.homeification.config.ApiErrors.Refused;
import com.homeification.model.sales.Customer;
import com.homeification.model.security.Account;
import com.homeification.model.security.LinkRequests;
import com.homeification.repository.sales.CustomerRepository;
import com.homeification.repository.security.AccountLinkRepository;
import com.homeification.repository.security.AccountRepository;
import com.homeification.repository.security.SessionRepository;
import com.homeification.service.shared.Details;
import com.homeification.service.technology.CompanyClock;
import com.homeification.service.technology.EmailService;
import com.homeification.service.technology.HistoryService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * A customer's account, and the private link with which they choose its password.
 * The link is a random token in an email. The database keeps only its fingerprint, as it does for
 * sessions, so someone who reads the links table can't open anyone's page with what they find.
 */
@Service
public class CustomerAccountService {

    /** Where a customer's own page is. Only that customer can open it, signed in. */
    public static final String PAGE = "/portal/customer";
    public static final String CHOOSE_PASSWORD = "/choose-password#";

    /** A link works once, and for seven days on the company's clock. */
    public static final Duration VALID_FOR = Duration.ofDays(7);

    public static final String LINK_DOES_NOT_WORK =
            "This link doesn't work anymore. A link works once, and only for 7 days. Ask for a new one below.";
    public static final String SENT_IF_KNOWN =
            "If we have a page for this email address, we've sent a new link to it. It works once, and for 7 days.";

    private static final int SHORTEST_PASSWORD = 12;
    /** BCrypt, which scrambles the passwords, reads no more than this and refuses a longer one. */
    private static final int LONGEST_PASSWORD_BYTES = 72;

    /** Where an email sends the customer, and whether they choose a password there first. */
    public record Link(String address, boolean choosesPassword) {
    }

    private final AccountRepository accounts;
    private final AccountLinkRepository links;
    private final SessionRepository sessions;
    private final CustomerRepository customers;
    private final EmailService emails;
    private final HistoryService history;
    private final PasswordEncoder passwords;
    private final CompanyClock clock;
    private final SecureRandom random = new SecureRandom();

    public CustomerAccountService(AccountRepository accounts, AccountLinkRepository links, SessionRepository sessions,
            CustomerRepository customers, EmailService emails, HistoryService history, PasswordEncoder passwords, CompanyClock clock) {
        this.accounts = accounts;
        this.links = links;
        this.sessions = sessions;
        this.customers = customers;
        this.emails = emails;
        this.history = history;
        this.passwords = passwords;
        this.clock = clock;
    }

    /** The customer's own page, if they have an account to open it with. */
    public Optional<String> pageOf(long customerId) {
        return accounts.byCustomer(customerId).filter(Account::open).filter(Account::passwordChosen).map(a -> PAGE);
    }

    /**
     * The private link for an email. A customer without an account gets one now, and a link to choose
     * its password. A customer who has a password already gets the address of their page, and signs in.
     */
    @Transactional
    public Link linkFor(Customer customer) {
        Optional<Account> known = accounts.byCustomer(customer.id());
        if (known.isPresent() && known.get().passwordChosen()) {
            return new Link(PAGE, false);
        }
        long accountId = known.map(Account::id).orElseGet(() -> {
            long id = accounts.createForCustomer(customer.id(), customer.email(), passwords.encode(newToken()));
            history.recordUnknown("Homeification", "Made an account for a customer", "Customer " + customer.id());
            return id;
        });
        return new Link(CHOOSE_PASSWORD + newLink(accountId), true);
    }

    private String newLink(long accountId) {
        String token = newToken();
        OffsetDateTime now = clock.now();
        links.endUnused(accountId);
        links.add(accountId, fingerprint(token), now, now.plus(VALID_FOR));
        return token;
    }

    /** Whether a link still works. Nothing else about it is told. */
    public boolean works(String token) {
        return readable(token) && links.works(fingerprint(token), clock.now());
    }

    /**
     * Chooses the password with a link, and returns the account, which is then signed in.
     * The password is checked first, so a password that is too weak doesn't use the link up.
     * Every session of the account ends: whoever was signed in with the old password is signed out.
     */
    @Transactional
    public long choosePassword(String token, String password) {
        if (!works(token)) {
            throw new Refused(LINK_DOES_NOT_WORK);
        }
        strongEnough(password);
        long accountId = links.use(fingerprint(token), clock.now()).orElseThrow(() -> new Refused(LINK_DOES_NOT_WORK));
        Account account = accounts.byId(accountId).filter(Account::open).orElseThrow(() -> new Refused(LINK_DOES_NOT_WORK));
        if (account.email().equalsIgnoreCase(password.strip())) {
            throw new Refused("Please choose a password that isn't your email address.");
        }
        accounts.choosePassword(accountId, passwords.encode(password));
        sessions.endAllOf(accountId);
        history.recordUnknown("A customer", "Chose a password with a private link", "Account " + accountId);
        return accountId;
    }

    /**
     * Sends a new link to a customer who lost theirs, or whose link is too old. The page answers the
     * same whether we know the address or not, so it can't be used to find out who our customers are.
     */
    @Transactional
    public void sendAgain(String typedEmail) {
        String email = Details.email(typedEmail);
        Optional<Account> account = accounts.byEmail(email).filter(Account::isCustomer).filter(Account::open)
                .filter(a -> !accounts.isDemo(a.id()));
        if (account.isEmpty()) {
            return;
        }
        Customer customer = customers.byId(account.get().customerId()).orElseThrow();
        emailNewLink(customer, account.get().id());
        history.recordUnknown("Homeification", "Sent a customer a new private link", "Customer " + customer.id());
    }

    /**
     * Security sends a customer a new link to choose a password, from the list of accounts. The link
     * goes to the customer's own address, and whoever sent it never sees it.
     */
    @Transactional
    public void sendNewLink(com.homeification.model.security.SignedInUser by, long accountId) {
        Account account = accounts.byId(accountId)
                .orElseThrow(() -> new com.homeification.config.ApiErrors.NotFound("There is no account with this number."));
        if (!account.isCustomer()) {
            throw new Refused("Only a customer chooses a password with a link.");
        }
        if (accounts.isDemo(accountId)) {
            throw new Refused("This account is on the sign-in page. It keeps its password.");
        }
        if (!account.open()) {
            throw new Refused("This account is closed. Reopen it first.");
        }
        Customer customer = customers.byId(account.customerId()).orElseThrow();
        emailNewLink(customer, accountId);
        history.record(by, "Sent a customer a new link to choose a password", "Account " + accountId);
    }

    private void emailNewLink(Customer customer, long accountId) {
        emails.send(customer.id(), null, "link", null, customer.email(), customer.firstName(), "Your private link",
                "Here is a new link to your own page. Choose a password with it. It works once, and for 7 days.",
                CHOOSE_PASSWORD + newLink(accountId));
    }

    private static void strongEnough(String password) {
        if (password == null || password.length() < SHORTEST_PASSWORD) {
            throw new Refused("Please choose a password with at least " + SHORTEST_PASSWORD + " characters.");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > LONGEST_PASSWORD_BYTES) {
            throw new Refused(LinkRequests.PASSWORD_TOO_LONG);
        }
        boolean letter = password.chars().anyMatch(Character::isLetter);
        boolean number = password.chars().anyMatch(Character::isDigit);
        if (!letter || !number) {
            throw new Refused("Please use at least one letter and one number in your password.");
        }
        if (password.toLowerCase(Locale.ROOT).chars().distinct().count() < 5) {
            throw new Refused("That password is too easy to guess. Please use more different characters.");
        }
    }

    private static boolean readable(String token) {
        return token != null && !token.isBlank() && token.length() <= 100;
    }

    private String newToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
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
