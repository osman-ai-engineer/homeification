package com.homeification.controller.security;

import com.homeification.config.ApiErrors;
import com.homeification.config.SessionCookie;
import com.homeification.model.security.DemoAccount;
import com.homeification.model.security.DemoSignInRequest;
import com.homeification.model.security.SessionView;
import com.homeification.model.security.SignInRequest;
import com.homeification.model.security.SignedInUser;
import com.homeification.service.security.RateLimiter;
import com.homeification.service.security.SessionService;
import com.homeification.service.technology.HistoryService;
import org.springframework.security.authentication.BadCredentialsException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Sign-in and sign-out. */
@RestController
@RequestMapping("/api")
public class SessionController {

    private final SessionService sessions;
    private final SessionCookie cookie;
    private final RateLimiter limiter;
    private final HistoryService history;

    public SessionController(SessionService sessions, SessionCookie cookie, RateLimiter limiter, HistoryService history) {
        this.sessions = sessions;
        this.cookie = cookie;
        this.limiter = limiter;
        this.history = history;
    }

    /** Who is signed in. The website asks this first, on every visit. */
    @GetMapping("/session")
    SessionView current(@AuthenticationPrincipal SignedInUser user) {
        return user == null ? SessionView.nobody() : sessions.view(user);
    }

    @PostMapping("/session")
    ResponseEntity<SessionView> signIn(@Valid @RequestBody SignInRequest request, HttpServletRequest from) {
        // One account is paused after five wrong passwords (SessionService). This limit is for one
        // address that tries many accounts: it counts only what was refused, so signing in right
        // any number of times never reaches it.
        try {
            limiter.checkOnly(from, RateLimiter.WRONG_SIGN_INS);
        } catch (ApiErrors.TooMany e) {
            history.recordUnknown("Someone", "Tried to sign in after too many wrong sign-ins from one address, and was refused", null);
            throw e;
        }
        try {
            return started(sessions.signIn(request.email(), request.password(), SessionCookie.tokenIn(from)));
        } catch (BadCredentialsException | ApiErrors.TooMany e) {
            limiter.note(from, RateLimiter.WRONG_SIGN_INS);
            throw e;
        }
    }

    /** The buttons of the sign-in page. Only the accounts the sign-in page shows can be opened this way. */
    @PostMapping("/session/demo")
    ResponseEntity<SessionView> signInAsDemo(@Valid @RequestBody DemoSignInRequest request, HttpServletRequest from) {
        limiter.check(from, RateLimiter.DEMO_SIGN_INS);
        String token = sessions.signInAsDemo(request.key(), SessionCookie.tokenIn(from))
                .orElseThrow(() -> new ApiErrors.NotFound("There is no demo account with that name."));
        return started(token);
    }

    @DeleteMapping("/session")
    ResponseEntity<SessionView> signOut(HttpServletRequest request) {
        SessionCookie.tokenIn(request).ifPresent(sessions::signOut);
        return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE, cookie.cleared()).body(SessionView.nobody());
    }

    @GetMapping("/demo-accounts")
    List<DemoAccount> demoAccounts() {
        return sessions.demoAccounts();
    }

    private ResponseEntity<SessionView> started(String token) {
        SignedInUser user = sessions.userFor(token).orElseThrow();
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.with(token, sessions.length()))
                .body(sessions.view(user));
    }
}
