package com.homeification.controller.customerservice;

import com.homeification.model.customerservice.ArticleToEdit;
import com.homeification.model.customerservice.Help;
import com.homeification.model.customerservice.Ticket;
import com.homeification.model.customerservice.TicketRequests.ArticleText;
import com.homeification.model.customerservice.TicketRequests.AskRefund;
import com.homeification.model.customerservice.TicketRequests.JustSeen;
import com.homeification.model.customerservice.TicketRequests.ReviewCall;
import com.homeification.model.customerservice.TicketRequests.SaveCall;
import com.homeification.model.customerservice.TicketRequests.TellLesson;
import com.homeification.model.customerservice.TicketRequests.ToOperations;
import com.homeification.model.customerservice.TicketRequests.Write;
import com.homeification.model.security.SignedInUser;
import com.homeification.service.customerservice.HappyService;
import com.homeification.service.customerservice.HelpService;
import com.homeification.service.customerservice.PackageService;
import com.homeification.service.customerservice.RefundService;
import com.homeification.service.customerservice.TicketService;
import com.homeification.service.security.AccessService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Customer Service's working pages of step 8 and step 9: the tickets, the packages customers have,
 * their answers to "Are you happy with your home?", and the help articles. All of Customer Service
 * reads the tickets. The Customer support team answers them, and the Customer experience team keeps
 * the help articles.
 */
@RestController
@RequestMapping("/api/service")
public class TicketController {

    private static final String READ_RECORDS = "customers.record.read";

    private final TicketService tickets;
    private final PackageService packages;
    private final HappyService happy;
    private final HelpService help;
    private final AccessService access;

    public TicketController(TicketService tickets, PackageService packages, HappyService happy, HelpService help,
            AccessService access) {
        this.tickets = tickets;
        this.packages = packages;
        this.happy = happy;
        this.help = help;
        this.access = access;
    }

    private static String record(long ticketId) {
        return "Ticket " + ticketId;
    }

    // ------------------------------------------------------------------ tickets

    @GetMapping("/tickets")
    List<Ticket.Row> tickets(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, TicketService.SEE, "see the tickets", null);
        return tickets.rows(user);
    }

    @GetMapping("/tickets/{id}")
    Ticket.Page ticket(@PathVariable long id, @AuthenticationPrincipal SignedInUser user) {
        access.need(user, TicketService.SEE, "open a ticket", record(id));
        return tickets.page(user, id);
    }

    @PostMapping("/tickets/{id}/take")
    Ticket.Page take(@PathVariable long id, @Valid @RequestBody JustSeen body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, TicketService.WORK, "take a ticket", record(id));
        tickets.take(user, id, body.seen());
        return tickets.page(user, id);
    }

    @PostMapping("/tickets/{id}/take-over")
    Ticket.Page takeOver(@PathVariable long id, @Valid @RequestBody JustSeen body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, TicketService.WORK, "take over a ticket", record(id));
        tickets.takeOver(user, id, body.seen());
        return tickets.page(user, id);
    }

    @PostMapping("/tickets/{id}/answer")
    Ticket.Page answer(@PathVariable long id, @Valid @RequestBody Write body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, TicketService.WORK, "answer a ticket", record(id));
        tickets.answer(user, id, body.seen(), body.text());
        return tickets.page(user, id);
    }

    @PostMapping("/tickets/{id}/call")
    Ticket.Page call(@PathVariable long id, @Valid @RequestBody SaveCall body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, TicketService.WORK, "save a call about a ticket", record(id));
        tickets.call(user, id, body.seen(), body.answered(), body.about());
        return tickets.page(user, id);
    }

    @PostMapping("/tickets/{id}/to-operations")
    Ticket.Page toOperations(@PathVariable long id, @Valid @RequestBody ToOperations body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, TicketService.WORK, "hand a ticket's problem to Operations", record(id));
        tickets.toOperations(user, id, body.seen(), body.why());
        return tickets.page(user, id);
    }

    /**
     * A refund from a ticket. Within $100 for one customer in all, a customer support specialist
     * approves it alone. Above that it waits on "Refunds to decide" for someone else.
     */
    @PostMapping("/tickets/{id}/refund")
    Ticket.Page refund(@PathVariable long id, @Valid @RequestBody AskRefund body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, RefundService.ASK, "ask for a refund in a ticket", record(id));
        tickets.refund(user, id, body.seen(), body.amountCents(), body.why());
        return tickets.page(user, id);
    }

    @PostMapping("/tickets/{id}/lesson")
    Ticket.Page lesson(@PathVariable long id, @Valid @RequestBody TellLesson body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, TicketService.WORK, "tell the other departments what a ticket taught us", record(id));
        tickets.lesson(user, id, body.seen(), body.whatHappened(), body.whatWeDo());
        return tickets.page(user, id);
    }

    // ------------------------------------------------------------------ packages and answers

    @GetMapping("/packages")
    List<Help.Sold> packages(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, PackageService.SEE, "see the packages customers have", null);
        return packages.sold(user);
    }

    @PostMapping("/packages/{id}/review-call")
    List<Help.Sold> reviewCall(@PathVariable long id, @Valid @RequestBody ReviewCall body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PackageService.WORK, "save a yearly review call", "Package " + id);
        packages.reviewCall(user, id, body.nextReviewOn(), body.answered(), body.about());
        return packages.sold(user);
    }

    @GetMapping("/happy-answers")
    Help.Week answers(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, HappyService.SEE, "see the customers' answers", null);
        return happy.week(user.may(READ_RECORDS));
    }

    // ------------------------------------------------------------------ help articles

    @GetMapping("/articles")
    List<ArticleToEdit> articles(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, HelpService.EDIT, "edit the help articles", null);
        return help.toEdit();
    }

    @PostMapping("/articles")
    List<ArticleToEdit> add(@Valid @RequestBody ArticleText body, @AuthenticationPrincipal SignedInUser user) {
        access.need(user, HelpService.EDIT, "add a help article", null);
        help.add(user, body);
        return help.toEdit();
    }

    @PostMapping("/articles/{id}")
    List<ArticleToEdit> change(@PathVariable int id, @Valid @RequestBody ArticleText body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, HelpService.EDIT, "change a help article", "Article " + id);
        help.change(user, id, body);
        return help.toEdit();
    }

    @DeleteMapping("/articles/{id}")
    List<ArticleToEdit> remove(@PathVariable int id, @AuthenticationPrincipal SignedInUser user) {
        access.need(user, HelpService.EDIT, "take out a help article", "Article " + id);
        help.remove(user, id);
        return help.toEdit();
    }
}
