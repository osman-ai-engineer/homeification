package com.homeification.controller.sales;

import com.homeification.model.sales.WaitingRequest;
import com.homeification.model.security.SignedInUser;
import com.homeification.service.sales.RequestService;
import com.homeification.service.security.AccessService;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Sales and Marketing's lists: who to call today, who we wait for, and who has waited too long. */
@RestController
@RequestMapping("/api/sales")
public class RequestController {

    public static final String PERMISSION = "sales.requests.work";
    public static final String OVERSEE = "sales.requests.oversee";

    private final RequestService requests;
    private final AccessService access;

    public RequestController(RequestService requests, AccessService access) {
        this.requests = requests;
        this.access = access;
    }

    @GetMapping("/requests")
    List<WaitingRequest> waiting(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "see the customers waiting", null);
        return requests.waiting();
    }

    @GetMapping("/requests/with-the-customer")
    List<WaitingRequest> withTheCustomer(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "see the requests that wait for the customer", null);
        return requests.withTheCustomer();
    }

    @GetMapping("/requests/late")
    List<WaitingRequest> late(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, OVERSEE, "see the requests that have waited too long", null);
        return requests.late();
    }
}
