package com.homeification.controller.sales;

import com.homeification.model.sales.CustomerRecord;
import com.homeification.model.sales.SalesRequests.Act;
import com.homeification.model.sales.SalesRequests.Answer;
import com.homeification.model.sales.SalesRequests.AskAgain;
import com.homeification.model.sales.SalesRequests.Electrician;
import com.homeification.model.sales.SalesRequests.PhoneCall;
import com.homeification.model.sales.SalesRequests.ProductQuestion;
import com.homeification.model.sales.SalesRequests.UnsafeOutlet;
import com.homeification.model.sales.SalesRequests.WriteQuote;
import com.homeification.model.security.SignedInUser;
import com.homeification.repository.sales.RequestRepository;
import com.homeification.service.sales.CallingService;
import com.homeification.service.sales.CustomerRecordService;
import com.homeification.service.sales.HomeCheckService;
import com.homeification.service.sales.QuoteService;
import com.homeification.service.security.AccessService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Step 4 on a request: a sales specialist goes through the list and photos, asks Product and
 * Services, and writes the quote. Every one answers with the customer's record as it is afterwards.
 */
@RestController
@RequestMapping("/api/sales/requests/{id}")
public class StepFourController {

    private static final String CALLS = CustomerRecordService.MAKE_CALLS;
    private static final String QUOTES = CustomerRecordService.WRITE_QUOTES;

    private final CallingService calling;
    private final HomeCheckService homeCheck;
    private final QuoteService quotes;
    private final CustomerRecordService records;
    private final RequestRepository requests;
    private final AccessService access;

    public StepFourController(CallingService calling, HomeCheckService homeCheck, QuoteService quotes,
            CustomerRecordService records, RequestRepository requests, AccessService access) {
        this.calling = calling;
        this.homeCheck = homeCheck;
        this.quotes = quotes;
        this.records = records;
        this.requests = requests;
        this.access = access;
    }

    @PostMapping("/call")
    CustomerRecord call(@PathVariable long id, @Valid @RequestBody PhoneCall body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, CALLS, "save a call", record(id));
        calling.call(user, id, body.seen(), body.answered(), body.about());
        return after(id, user);
    }

    @PostMapping("/ask-again")
    CustomerRecord askAgain(@PathVariable long id, @Valid @RequestBody AskAgain body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, CALLS, "ask for a photo or a room again", record(id));
        homeCheck.askAgain(user, id, body.seen(), body.photoId(), body.roomId(), body.what());
        return after(id, user);
    }

    @PostMapping("/unsafe-outlet")
    CustomerRecord unsafeOutlet(@PathVariable long id, @Valid @RequestBody UnsafeOutlet body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, CALLS, "save the call about an unsafe outlet", record(id));
        homeCheck.unsafeOutlet(user, id, body.seen(), body.photoId(), body.where());
        return after(id, user);
    }

    @PostMapping("/electrician")
    CustomerRecord electrician(@PathVariable long id, @Valid @RequestBody Electrician body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, CALLS, "mark the outlets that need an electrician", record(id));
        homeCheck.forElectrician(user, id, body.seen(), body.rooms());
        return after(id, user);
    }

    @PostMapping("/list-complete")
    CustomerRecord listComplete(@PathVariable long id, @RequestBody(required = false) Act body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, CALLS, "mark the list and photos as complete", record(id));
        homeCheck.listComplete(user, id, body == null ? null : body.seen());
        return after(id, user);
    }

    /** "Something isn't in the price guide: the specialist asks Product and Services, and never guesses." */
    @PostMapping("/product-question")
    CustomerRecord productQuestion(@PathVariable long id, @Valid @RequestBody ProductQuestion body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, CALLS, "ask Product and Services about the price guide", record(id));
        quotes.askProduct(user, id, body.seen(), body.question());
        return after(id, user);
    }

    @PostMapping("/quote")
    CustomerRecord quote(@PathVariable long id, @Valid @RequestBody WriteQuote body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, QUOTES, "write a quote", record(id));
        quotes.write(user, id, body);
        return after(id, user);
    }

    @PostMapping("/quote-take-back")
    CustomerRecord takeBack(@PathVariable long id, @RequestBody(required = false) Act body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, QUOTES, "take a quote back", record(id));
        quotes.takeBack(user, id, body == null ? null : body.seen());
        return after(id, user);
    }

    @PostMapping("/answer-question")
    CustomerRecord answerQuestion(@PathVariable long id, @Valid @RequestBody Answer body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, CALLS, "answer a question about the price", record(id));
        quotes.answer(user, id, body.seen(), body.text());
        return after(id, user);
    }

    private CustomerRecord after(long requestId, SignedInUser user) {
        return records.of(requests.customerOf(requestId).orElseThrow(), user);
    }

    private static String record(long requestId) {
        return "Request " + requestId;
    }
}
