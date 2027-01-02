package com.homeification.controller.customer;

import com.homeification.config.ApiErrors.Refused;
import com.homeification.model.customerservice.Help;
import com.homeification.model.customerservice.Ticket;
import com.homeification.model.customerservice.TicketRequests.HappyAnswer;
import com.homeification.model.customerservice.TicketRequests.NewTicket;
import com.homeification.model.customerservice.TicketRequests.PayMonth;
import com.homeification.model.customerservice.TicketRequests.TakePackage;
import com.homeification.model.customerservice.TicketRequests.Write;
import com.homeification.model.security.SignedInUser;
import com.homeification.service.customerservice.HappyService;
import com.homeification.service.customerservice.MyHelpService;
import com.homeification.service.customerservice.PackageService;
import com.homeification.service.customerservice.TicketService;
import com.homeification.service.people.CompanyService;
import com.homeification.service.security.AccessService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Help on the customer's own page, once a home is finished: their tickets, their support package,
 * and "Are you happy with your home?". Whose data it is comes from the session, never from the
 * request: another customer's ticket is answered exactly like one that doesn't exist.
 */
@RestController
@RequestMapping("/api/my")
public class MyHelpController {

    private static final String PERMISSION = CompanyService.portalPermission(CompanyService.CUSTOMER_PORTAL);
    private static final String NOT_PAID = "The payment didn't work, so nothing was paid and nothing changed. Please try again.";

    private final MyHelpService help;
    private final TicketService tickets;
    private final PackageService packages;
    private final HappyService happy;
    private final AccessService access;

    public MyHelpController(MyHelpService help, TicketService tickets, PackageService packages, HappyService happy,
            AccessService access) {
        this.help = help;
        this.tickets = tickets;
        this.packages = packages;
        this.happy = happy;
        this.access = access;
    }

    @GetMapping("/help")
    Help.Mine help(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "open a customer's own help", null);
        return help.of(user.customerId());
    }

    @PostMapping("/tickets")
    Help.Mine open(@Valid @RequestBody NewTicket body, @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "open a ticket for a customer", null);
        String says = tickets.open(user, body);
        return help.of(user.customerId()).saying(says);
    }

    @GetMapping("/tickets/{id}")
    Ticket.Conversation ticket(@PathVariable long id, @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "open a customer's own ticket", null);
        return tickets.conversation(user, id);
    }

    @PostMapping("/tickets/{id}/messages")
    Ticket.Conversation write(@PathVariable long id, @Valid @RequestBody Write body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "write in a customer's own ticket", null);
        return tickets.write(user, id, body.seen(), body.text());
    }

    /** "This solved it". Only the customer says so. */
    @PostMapping("/tickets/{id}/solved")
    Ticket.Conversation solved(@PathVariable long id, @Valid @RequestBody Write body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "say a customer's own ticket is solved", null);
        return tickets.solved(user, id, body.seen(), body.text());
    }

    /** Takes a package and pays the first month with the pretend button. No card is asked for, and none is saved. */
    @PostMapping("/package")
    Help.Mine take(@Valid @RequestBody TakePackage body, @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "take a support package for a customer", null);
        if (!packages.take(user, body)) {
            throw new Refused(NOT_PAID);
        }
        return help.of(user.customerId()).saying("Thank you. Your package starts today.");
    }

    @PostMapping("/package/pay")
    Help.Mine pay(@Valid @RequestBody PayMonth body, @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "pay a month of a customer's package", null);
        if (!packages.payMonth(user, body)) {
            throw new Refused(NOT_PAID);
        }
        return help.of(user.customerId()).saying("Thank you. The next month is paid.");
    }

    @PostMapping("/package/stop")
    Help.Mine stop(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "stop a customer's package", null);
        String says = packages.stop(user);
        return help.of(user.customerId()).saying(says);
    }

    /** The answer to "Are you happy with your home?". */
    @PostMapping("/requests/{id}/happy")
    Help.Mine happy(@PathVariable long id, @Valid @RequestBody HappyAnswer body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "answer for a customer", null);
        String says = happy.answer(user, id, body);
        return help.of(user.customerId()).saying(says);
    }
}
