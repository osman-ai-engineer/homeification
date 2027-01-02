package com.homeification.service.security;

import com.homeification.config.ApiErrors.NotFound;
import com.homeification.config.ApiErrors.Refused;
import com.homeification.model.security.Account;
import com.homeification.model.security.AccountSummary;
import com.homeification.model.security.SecurityViews.HistoryPage;
import com.homeification.model.security.SecurityViews.Incident;
import com.homeification.model.security.SecurityViews.RoleAccess;
import com.homeification.model.security.SecurityViews.SignedIn;
import com.homeification.model.security.SignedInUser;
import com.homeification.repository.security.AccountRepository;
import com.homeification.repository.security.IncidentRepository;
import com.homeification.repository.security.SessionRepository;
import com.homeification.repository.technology.HistoryRepository;
import com.homeification.service.shared.Words;
import com.homeification.service.technology.CompanyClock;
import com.homeification.service.technology.HistoryService;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Security's simple pages: the accounts, what each role may do, who is signed in, the history and
 * the incidents. Every change is written in the history with the role that made it.
 */
@Service
public class SecurityDeskService {

    public static final String ACCOUNTS = "security.accounts.manage";
    public static final String ACCESS = "security.access.read";
    public static final String SESSIONS = "security.sessions.manage";
    public static final String HISTORY = "security.history.read";
    public static final String INCIDENTS = "security.incidents.manage";

    /** How many sessions "Who is signed in" shows: the newest ones. */
    public static final int SESSIONS_SHOWN = 200;

    /** How many lines of the history one page shows. */
    public static final int LINES_A_PAGE = 50;

    private final AccountRepository accounts;
    private final SessionRepository sessions;
    private final SessionService sessionService;
    private final IncidentRepository incidents;
    private final HistoryRepository lines;
    private final HistoryService history;
    private final CompanyClock clock;

    public SecurityDeskService(AccountRepository accounts, SessionRepository sessions, SessionService sessionService,
            IncidentRepository incidents, HistoryRepository lines, HistoryService history, CompanyClock clock) {
        this.accounts = accounts;
        this.sessions = sessions;
        this.sessionService = sessionService;
        this.incidents = incidents;
        this.lines = lines;
        this.history = history;
        this.clock = clock;
    }

    // ------------------------------------------------------------------ accounts

    public List<AccountSummary> accounts() {
        return accounts.all(clock.today());
    }

    /**
     * Closes an account: nobody can sign in with it, and whoever is signed in with it is signed out
     * at once. An account of the sign-in page stays open, because the demo needs it, and nobody
     * closes the account they are signed in with.
     */
    @Transactional
    public void close(SignedInUser by, long accountId) {
        Account account = account(accountId);
        // Asked first: the admin's own account can be on the sign-in page too, and "your own" says more.
        if (account.id() == by.accountId()) {
            throw new Refused("This is your own account. Someone else has to close it.");
        }
        if (accounts.isDemo(accountId)) {
            throw new Refused("This account is on the sign-in page. The demo needs it, so it stays open.");
        }
        if (!accounts.setOpen(accountId, false)) {
            throw new Refused("This account is closed already.");
        }
        int ended = sessions.endAllOf(accountId);
        history.record(by, "Closed an account" + (ended > 0 ? ", and signed its owner out" : ""), "Account " + accountId);
    }

    @Transactional
    public void reopen(SignedInUser by, long accountId) {
        account(accountId);
        if (!accounts.setOpen(accountId, true)) {
            throw new Refused("This account is open already.");
        }
        history.record(by, "Reopened an account", "Account " + accountId);
    }

    private Account account(long accountId) {
        return accounts.byId(accountId).orElseThrow(() -> new NotFound("There is no account with this number."));
    }

    // ------------------------------------------------------------------ what each role may do

    public List<RoleAccess> whoMayDoWhat() {
        return incidents.whoMayDoWhat();
    }

    // ------------------------------------------------------------------ who is signed in

    /** Who is signed in now, the newest first. `token` is the reader's own session, which the list marks. */
    public List<SignedIn> signedIn(String token) {
        Long mine = sessionService.sessionIdOf(token).orElse(null);
        return sessions.running(clock.today(), SESSIONS_SHOWN).stream()
                .map(session -> mine != null && session.id() == mine ? session.yours() : session).toList();
    }

    /** Signs someone out by ending one session. Your own session ends with "Sign out". */
    @Transactional
    public void signOut(SignedInUser by, long sessionId, String token) {
        if (sessionService.sessionIdOf(token).filter(mine -> mine == sessionId).isPresent()) {
            throw new Refused("This is you. To sign out yourself, choose \"Sign out\" at the top of the page.");
        }
        long account = sessions.endById(sessionId)
                .orElseThrow(() -> new Refused("This person isn't signed in any more."));
        history.record(by, "Signed someone out", "Account " + account);
    }

    // ------------------------------------------------------------------ the history

    /**
     * One page of the history, the newest first. Each filter may be empty: part of a name, part of a
     * role, part of what was done, and a day. The history keeps the computer's own time, so a day is
     * a day on the office clock by that time.
     */
    public HistoryPage history(String who, String role, String what, String typedDay, boolean refusedOnly, Integer page) {
        OffsetDateTime from = null;
        OffsetDateTime to = null;
        String day = Words.tidy(typedDay);
        if (day != null) {
            try {
                LocalDate chosen = LocalDate.parse(day);
                from = chosen.atStartOfDay(CompanyClock.ZONE).toOffsetDateTime();
                to = chosen.plusDays(1).atStartOfDay(CompanyClock.ZONE).toOffsetDateTime();
            } catch (DateTimeParseException e) {
                throw new Refused("Choose the day as a date, such as 2027-01-12.");
            }
        }
        String name = filter(who);
        String title = filter(role);
        String action = filter(what);
        long found = lines.count(name, title, action, from, to, refusedOnly);
        int pages = (int) Math.max(1, (found + LINES_A_PAGE - 1) / LINES_A_PAGE);
        int wanted = page == null ? 1 : Math.min(Math.max(page, 1), pages);
        return new HistoryPage(lines.page(name, title, action, from, to, refusedOnly, LINES_A_PAGE,
                (long) (wanted - 1) * LINES_A_PAGE), wanted, pages, found);
    }

    private static String filter(String typed) {
        String text = Words.tidy(typed);
        if (text != null && text.length() > 100) {
            throw new Refused("Please search for fewer than 100 letters.");
        }
        return text;
    }

    // ------------------------------------------------------------------ incidents

    public List<Incident> incidents() {
        return incidents.all();
    }

    /**
     * Enters an incident: what happened and when. What we did can be written now, or when it is closed.
     * `shown` is how many incidents the page showed, so a double click enters one.
     */
    @Transactional
    public void enter(SignedInUser by, String typedWhat, String typedWhen, String typedDid, Integer shown) {
        String what = Words.tidy(typedWhat);
        if (what == null) {
            throw new Refused("Write what happened.");
        }
        OffsetDateTime now = clock.now();
        OffsetDateTime happened;
        try {
            String typed = Words.tidy(typedWhen);
            happened = typed == null ? now : LocalDateTime.parse(typed).atZone(CompanyClock.ZONE).toOffsetDateTime();
        } catch (DateTimeParseException e) {
            throw new Refused("Choose the day and the time it happened.");
        }
        if (happened.isAfter(now.plusMinutes(1))) {
            throw new Refused("That moment hasn't come yet. Choose when it happened.");
        }
        incidents.hold();
        if (shown != null && incidents.count() != shown) {
            throw new Refused("The list changed while you were writing. Look at it again, then enter the incident.");
        }
        incidents.add(what, happened, Words.tidy(typedDid), by.personId(), by.name(), now);
        history.record(by, "Entered a security incident", null);
    }

    /** Closes an incident, with what we did about it. */
    @Transactional
    public void closeIncident(SignedInUser by, long id, String typedDid) {
        String did = Words.tidy(typedDid);
        if (did == null) {
            throw new Refused("Write what we did, then close the incident.");
        }
        if (!incidents.exists(id)) {
            throw new NotFound("There is no incident with this number.");
        }
        if (!incidents.close(id, did, by.personId(), by.name(), clock.now())) {
            throw new Refused("This incident is closed already.");
        }
        history.record(by, "Closed a security incident", "Incident " + id);
    }
}
