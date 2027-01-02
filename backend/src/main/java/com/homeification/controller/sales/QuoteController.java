package com.homeification.controller.sales;

import com.homeification.model.sales.CustomerRecord;
import com.homeification.model.sales.Quote;
import com.homeification.model.sales.SalesRequests.SendBack;
import com.homeification.model.sales.WaitingRequest;
import com.homeification.model.security.SignedInUser;
import com.homeification.service.sales.CustomerRecordService;
import com.homeification.service.sales.QuoteService;
import com.homeification.service.sales.RequestService;
import com.homeification.service.security.AccessService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The sales manager's part of the quotes: the check of every quote above $5,000 before it is sent,
 * and the quotes that take longer than two working days.
 */
@RestController
@RequestMapping("/api/sales/quotes")
public class QuoteController {

    private static final String CHECK = QuoteService.CHECK;

    private final QuoteService quotes;
    private final RequestService requests;
    private final CustomerRecordService records;
    private final AccessService access;

    public QuoteController(QuoteService quotes, RequestService requests, CustomerRecordService records,
            AccessService access) {
        this.quotes = quotes;
        this.requests = requests;
        this.records = records;
        this.access = access;
    }

    @GetMapping("/to-check")
    List<Quote.ToCheck> toCheck(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, CHECK, "see the quotes to check", null);
        return quotes.toCheck(user);
    }

    @GetMapping("/late")
    List<WaitingRequest> late(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, RequestController.OVERSEE, "see the quotes that are late", null);
        return requests.quotesLate();
    }

    /** The check, and the sending that follows it. Never by the person who wrote the quote. */
    @PostMapping("/{quoteId}/check")
    CustomerRecord check(@PathVariable long quoteId, @AuthenticationPrincipal SignedInUser user) {
        access.need(user, CHECK, "check a quote", "Quote " + quoteId);
        quotes.notTheWriter(user, quoteId);
        return records.of(quotes.check(user, quoteId), user);
    }

    @PostMapping("/{quoteId}/send-back")
    CustomerRecord sendBack(@PathVariable long quoteId, @Valid @RequestBody SendBack body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, CHECK, "send a quote back", "Quote " + quoteId);
        return records.of(quotes.sendBack(user, quoteId, body.why()), user);
    }
}
