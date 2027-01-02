package com.homeification.controller.security;

import com.homeification.config.SessionCookie;
import com.homeification.model.security.AccountSummary;
import com.homeification.model.security.SecurityViews.CloseIncident;
import com.homeification.model.security.SecurityViews.HistoryPage;
import com.homeification.model.security.SecurityViews.Incident;
import com.homeification.model.security.SecurityViews.NewIncident;
import com.homeification.model.security.SecurityViews.RoleAccess;
import com.homeification.model.security.SecurityViews.SignedIn;
import com.homeification.model.security.SignedInUser;
import com.homeification.service.security.AccessService;
import com.homeification.service.security.CustomerAccountService;
import com.homeification.service.security.SecurityDeskService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Security's pages: the accounts, what each role may do, who is signed in, the history and the
 * incidents. Each address checks its own permission, and a refusal is written in the history.
 */
@RestController
@RequestMapping("/api/security")
public class AccountController {

    private final SecurityDeskService desk;
    private final CustomerAccountService customerAccounts;
    private final AccessService access;

    public AccountController(SecurityDeskService desk, CustomerAccountService customerAccounts, AccessService access) {
        this.desk = desk;
        this.customerAccounts = customerAccounts;
        this.access = access;
    }

    @GetMapping("/accounts")
    List<AccountSummary> accounts(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, SecurityDeskService.ACCOUNTS, "see the accounts", null);
        return desk.accounts();
    }

    @PostMapping("/accounts/{id}/close")
    List<AccountSummary> close(@PathVariable long id, @AuthenticationPrincipal SignedInUser user) {
        access.need(user, SecurityDeskService.ACCOUNTS, "close an account", "Account " + id);
        desk.close(user, id);
        return desk.accounts();
    }

    @PostMapping("/accounts/{id}/reopen")
    List<AccountSummary> reopen(@PathVariable long id, @AuthenticationPrincipal SignedInUser user) {
        access.need(user, SecurityDeskService.ACCOUNTS, "reopen an account", "Account " + id);
        desk.reopen(user, id);
        return desk.accounts();
    }

    @PostMapping("/accounts/{id}/new-link")
    List<AccountSummary> newLink(@PathVariable long id, @AuthenticationPrincipal SignedInUser user) {
        access.need(user, SecurityDeskService.ACCOUNTS, "send a customer a new link", "Account " + id);
        customerAccounts.sendNewLink(user, id);
        return desk.accounts();
    }

    @GetMapping("/role-access")
    List<RoleAccess> whoMayDoWhat(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, SecurityDeskService.ACCESS, "see what each role may do", null);
        return desk.whoMayDoWhat();
    }

    @GetMapping("/sessions")
    List<SignedIn> signedIn(@AuthenticationPrincipal SignedInUser user, HttpServletRequest request) {
        access.need(user, SecurityDeskService.SESSIONS, "see who is signed in", null);
        return desk.signedIn(SessionCookie.tokenIn(request).orElse(null));
    }

    @PostMapping("/sessions/{id}/end")
    List<SignedIn> signOut(@PathVariable long id, @AuthenticationPrincipal SignedInUser user, HttpServletRequest request) {
        access.need(user, SecurityDeskService.SESSIONS, "sign someone out", null);
        String token = SessionCookie.tokenIn(request).orElse(null);
        desk.signOut(user, id, token);
        return desk.signedIn(token);
    }

    @GetMapping("/history")
    HistoryPage history(@RequestParam(required = false) String who, @RequestParam(required = false) String role,
            @RequestParam(required = false) String what, @RequestParam(required = false) String day,
            @RequestParam(required = false) Boolean refused, @RequestParam(required = false) Integer page,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, SecurityDeskService.HISTORY, "read the history", null);
        return desk.history(who, role, what, day, Boolean.TRUE.equals(refused), page);
    }

    @GetMapping("/incidents")
    List<Incident> incidents(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, SecurityDeskService.INCIDENTS, "see the incidents", null);
        return desk.incidents();
    }

    @PostMapping("/incidents")
    List<Incident> enter(@Valid @RequestBody NewIncident body, @AuthenticationPrincipal SignedInUser user) {
        access.need(user, SecurityDeskService.INCIDENTS, "enter an incident", null);
        desk.enter(user, body.whatHappened(), body.happenedAt(), body.whatWeDid(), body.incidents());
        return desk.incidents();
    }

    @PostMapping("/incidents/{id}/close")
    List<Incident> close(@PathVariable long id, @Valid @RequestBody CloseIncident body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, SecurityDeskService.INCIDENTS, "close an incident", "Incident " + id);
        desk.closeIncident(user, id, body.whatWeDid());
        return desk.incidents();
    }
}
