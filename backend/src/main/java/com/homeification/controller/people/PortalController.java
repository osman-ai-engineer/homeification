package com.homeification.controller.people;

import com.homeification.config.ApiErrors;
import com.homeification.model.people.PortalView;
import com.homeification.model.security.SignedInUser;
import com.homeification.service.people.CompanyService;
import com.homeification.service.technology.HistoryService;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** A department's part of the admin portal, or the customer's portal. Each role opens only its own. */
@RestController
@RequestMapping("/api/portals")
public class PortalController {

    private final CompanyService company;
    private final HistoryService history;

    public PortalController(CompanyService company, HistoryService history) {
        this.company = company;
        this.history = history;
    }

    @GetMapping("/{key}")
    PortalView portal(@PathVariable String key, @AuthenticationPrincipal SignedInUser user) {
        PortalView portal = company.portal(key)
                .orElseThrow(() -> new ApiErrors.NotFound("There is no such portal."));
        if (!user.may(CompanyService.portalPermission(key))) {
            history.record(user, "Tried to open a portal, and was refused", portal.name());
            throw new AccessDeniedException("This portal belongs to another role.");
        }
        return portal;
    }
}
