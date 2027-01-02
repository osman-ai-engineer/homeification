package com.homeification.controller.legal;

import com.homeification.model.legal.AgreementTerms;
import com.homeification.model.security.SignedInUser;
import com.homeification.service.legal.AgreementTermsService;
import com.homeification.service.security.AccessService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Legal and Compliance's terms of the customer agreement: every version, and adding a new one. */
@RestController
@RequestMapping("/api/legal")
public class AgreementTermsController {

    public static final String READ = AgreementTermsService.READ;
    public static final String WRITE = AgreementTermsService.WRITE;

    private final AgreementTermsService terms;
    private final AccessService access;

    public AgreementTermsController(AgreementTermsService terms, AccessService access) {
        this.terms = terms;
        this.access = access;
    }

    @GetMapping("/agreement-terms")
    AgreementTerms.Page terms(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, READ, "read the agreement's terms", null);
        return terms.page(user);
    }

    @PostMapping("/agreement-terms")
    AgreementTerms.Page add(@Valid @RequestBody AgreementTerms.NewVersion body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, WRITE, "add a version of the agreement's terms", "Agreement terms");
        terms.add(user, body.text(), body.validFrom());
        return terms.page(user);
    }
}
