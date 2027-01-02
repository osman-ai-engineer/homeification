package com.homeification.controller.customerservice;

import com.homeification.model.customerservice.ContactRequest;
import com.homeification.model.customerservice.Said;
import com.homeification.model.customerservice.Ticket;
import com.homeification.model.customerservice.TicketRequests.ByLink;
import com.homeification.model.customerservice.TicketRequests.Link;
import com.homeification.service.customerservice.ContactService;
import com.homeification.service.customerservice.TicketService;
import com.homeification.service.security.RateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The contact form on the public pages. Anyone can use it, so each address has a limit. */
@RestController
@RequestMapping("/api/contact")
public class ContactController {

    private final ContactService contact;
    private final TicketService tickets;
    private final RateLimiter limiter;

    public ContactController(ContactService contact, TicketService tickets, RateLimiter limiter) {
        this.tickets = tickets;
        this.contact = contact;
        this.limiter = limiter;
    }

    @PostMapping
    Said ask(@Valid @RequestBody ContactRequest body, HttpServletRequest request) {
        limiter.check(request, RateLimiter.QUESTIONS);
        return new Said(contact.ask(body.name(), body.email(), body.text()));
    }

    /**
     * The page of a question, for whoever holds the secret link from our email. It shows the question
     * and our answers, and never anything about a customer: a question from the contact form has none.
     */
    @PostMapping("/question")
    Ticket.Conversation question(@Valid @RequestBody Link body, HttpServletRequest request) {
        limiter.check(request, RateLimiter.LINKS);
        return tickets.byLink(body.link());
    }

    @PostMapping("/question/messages")
    Ticket.Conversation write(@Valid @RequestBody ByLink body, HttpServletRequest request) {
        limiter.check(request, RateLimiter.QUESTIONS);
        return tickets.writeByLink(body.link(), body.seen(), body.text());
    }

    @PostMapping("/question/solved")
    Ticket.Conversation solved(@Valid @RequestBody ByLink body, HttpServletRequest request) {
        limiter.check(request, RateLimiter.QUESTIONS);
        return tickets.solvedByLink(body.link(), body.seen(), body.text());
    }
}
