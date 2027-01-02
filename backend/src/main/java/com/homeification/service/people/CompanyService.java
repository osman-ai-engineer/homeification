package com.homeification.service.people;

import com.homeification.model.people.DepartmentView;
import com.homeification.model.people.PortalView;
import com.homeification.model.security.SessionView.PortalLink;
import com.homeification.model.security.SignedInUser;
import com.homeification.repository.people.CompanyRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;

/** What the company looks like: its departments, their teams and their roles. */
@Service
public class CompanyService {

    public static final String CUSTOMER_PORTAL = "customer";
    private static final String PORTAL = "portal.";

    private final CompanyRepository company;

    public CompanyService(CompanyRepository company) {
        this.company = company;
    }

    public static String portalPermission(String key) {
        return PORTAL + key;
    }

    /** The portals someone may open, in the order of the departments. */
    public List<PortalLink> portalsFor(SignedInUser user) {
        List<PortalLink> portals = new ArrayList<>();
        if (user.may(portalPermission(CUSTOMER_PORTAL))) {
            portals.add(new PortalLink(CUSTOMER_PORTAL, "Your home"));
        }
        for (DepartmentView d : company.departments()) {
            if (user.may(portalPermission(d.key()))) {
                portals.add(new PortalLink(d.key(), d.name()));
            }
        }
        return portals;
    }

    /** A portal by its key, or nothing if no such portal exists. */
    public Optional<PortalView> portal(String key) {
        if (CUSTOMER_PORTAL.equals(key)) {
            return Optional.of(new PortalView(CUSTOMER_PORTAL, "Your home", null, List.of()));
        }
        return company.department(key)
                .map(d -> new PortalView(d.key(), d.name(), company.ledBy(d.key()), company.teams(d.key())));
    }
}
