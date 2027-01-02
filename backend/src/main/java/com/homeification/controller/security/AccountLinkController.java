package com.homeification.controller.security;

import com.homeification.config.SessionCookie;
import com.homeification.model.customerservice.Said;
import com.homeification.model.security.LinkRequests.Again;
import com.homeification.model.security.LinkRequests.Check;
import com.homeification.model.security.LinkRequests.Choose;
import com.homeification.model.security.LinkRequests.Valid;
import com.homeification.model.security.SessionView;
import com.homeification.model.security.SignedInUser;
import com.homeification.service.security.CustomerAccountService;
import com.homeification.service.security.RateLimiter;
import com.homeification.service.security.SessionService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The private link from an email: a customer chooses a password with it, and is then signed in.
 * Anyone can ask, so each address has a limit, and nothing about any customer is told.
 * The link travels in the body of the request, never in an address, so it stays out of logs.
 */
@RestController
@RequestMapping("/api/account-links")
public class AccountLinkController {

    private final CustomerAccountService accounts;
    private final SessionService sessions;
    private final SessionCookie cookie;
    private final RateLimiter limiter;

    public AccountLinkController(CustomerAccountService accounts, SessionService sessions, SessionCookie cookie,
            RateLimiter limiter) {
        this.accounts = accounts;
        this.sessions = sessions;
        this.cookie = cookie;
        this.limiter = limiter;
    }

    @PostMapping("/check")
    Valid check(@jakarta.validation.Valid @RequestBody Check body, HttpServletRequest request) {
        limiter.check(request, RateLimiter.LINKS);
        return new Valid(accounts.works(body.token()));
    }

    @PostMapping("/use")
    ResponseEntity<SessionView> choose(@jakarta.validation.Valid @RequestBody Choose body, HttpServletRequest request) {
        limiter.check(request, RateLimiter.LINKS);
        long accountId = accounts.choosePassword(body.token(), body.password());
        String token = sessions.startFor(accountId, SessionCookie.tokenIn(request));
        SignedInUser user = sessions.userFor(token).orElseThrow();
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.with(token, sessions.length()))
                .body(sessions.view(user));
    }

    @PostMapping("/again")
    Said again(@jakarta.validation.Valid @RequestBody Again body, HttpServletRequest request) {
        limiter.check(request, RateLimiter.NEW_LINKS);
        accounts.sendAgain(body.email());
        return new Said(CustomerAccountService.SENT_IF_KNOWN);
    }
}
