package com.homeification.controller.sales;

import com.homeification.model.sales.CustomerRecord;
import com.homeification.model.sales.SalesRequests.Act;
import com.homeification.model.sales.SalesRequests.AgreeTime;
import com.homeification.model.sales.SalesRequests.Close;
import com.homeification.model.sales.SalesRequests.Confirm;
import com.homeification.model.security.SignedInUser;
import com.homeification.repository.sales.RequestRepository;
import com.homeification.service.sales.CallingService;
import com.homeification.service.sales.CustomerRecordService;
import com.homeification.service.security.AccessService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Sales and Marketing's part of a request: taking it, the calls, the requirements, the private link,
 * and closing it. Every one needs the permission to call customers, and answers with the customer's
 * record as it is afterwards.
 */
@RestController
@RequestMapping("/api/sales/requests/{id}")
public class CallingController {

    public static final String PERMISSION = CustomerRecordService.MAKE_CALLS;

    private final CallingService calling;
    private final CustomerRecordService records;
    private final RequestRepository requests;
    private final AccessService access;

    public CallingController(CallingService calling, CustomerRecordService records, RequestRepository requests,
            AccessService access) {
        this.calling = calling;
        this.records = records;
        this.requests = requests;
        this.access = access;
    }

    @PostMapping("/take")
    CustomerRecord take(@PathVariable long id, @RequestBody(required = false) Act body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "take a request", record(id));
        calling.take(user, id, body == null ? null : body.seen());
        return after(id, user);
    }

    @PostMapping("/take-over")
    CustomerRecord takeOver(@PathVariable long id, @RequestBody(required = false) Act body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "take a request over", record(id));
        calling.takeOver(user, id, body == null ? null : body.seen());
        return after(id, user);
    }

    @PostMapping("/no-answer")
    CustomerRecord noAnswer(@PathVariable long id, @RequestBody(required = false) Act body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "save a call", record(id));
        calling.noAnswer(user, id, body == null ? null : body.seen());
        return after(id, user);
    }

    @PostMapping("/call-time")
    CustomerRecord agreeTime(@PathVariable long id, @Valid @RequestBody AgreeTime body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "agree a time for a call", record(id));
        calling.agreeTime(user, id, body.seen(), body.words(), body.at());
        return after(id, user);
    }

    @PostMapping("/requirements")
    CustomerRecord confirm(@PathVariable long id, @Valid @RequestBody Confirm body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "confirm a customer's requirements", record(id));
        calling.confirm(user, id, body);
        return after(id, user);
    }

    @PostMapping("/link")
    CustomerRecord sendLink(@PathVariable long id, @RequestBody(required = false) Act body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "email the private link", record(id));
        calling.sendLink(user, id, body == null ? null : body.seen());
        return after(id, user);
    }

    @PostMapping("/close")
    CustomerRecord close(@PathVariable long id, @Valid @RequestBody Close body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "close a request", record(id));
        calling.close(user, id, body.seen(), body.reason(), body.said());
        return after(id, user);
    }

    private CustomerRecord after(long requestId, SignedInUser user) {
        return records.of(requests.customerOf(requestId).orElseThrow(), user);
    }

    private static String record(long requestId) {
        return "Request " + requestId;
    }
}
