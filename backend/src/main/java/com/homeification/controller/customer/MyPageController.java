package com.homeification.controller.customer;

import com.homeification.config.ApiErrors.NotFound;
import com.homeification.config.ApiErrors.Refused;
import com.homeification.controller.shared.Files;
import com.homeification.model.sales.MyRequest;
import com.homeification.model.sales.Agreement;
import com.homeification.model.sales.SalesRequests.BookVisit;
import com.homeification.model.sales.SalesRequests.Cancel;
import com.homeification.model.sales.SalesRequests.FewerRooms;
import com.homeification.model.sales.SalesRequests.Sign;
import com.homeification.service.sales.SigningService;
import com.homeification.model.sales.SalesRequests.Question;
import com.homeification.model.sales.SalesRequests.RoomList;
import com.homeification.model.sales.SalesRequests.SayNo;
import com.homeification.model.operations.OperationsRequests.AnswerExtra;
import com.homeification.model.operations.OperationsRequests.NewDay;
import com.homeification.model.operations.OperationsRequests.PayLast;
import com.homeification.model.operations.OperationsRequests.SignList;
import com.homeification.model.operations.OperationsRequests.SomethingNew;
import com.homeification.model.operations.OperationsRequests.TestAnswers;
import com.homeification.model.operations.Testing;
import com.homeification.service.operations.InstallingService;
import com.homeification.service.operations.TestingService;
import com.homeification.service.operations.VisitService;
import com.homeification.service.sales.HomeCheckService;
import com.homeification.service.sales.QuoteService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import com.homeification.model.sales.SalesRequests.GoodTime;
import com.homeification.model.security.SignedInUser;
import com.homeification.model.technology.Email;
import com.homeification.service.people.CompanyService;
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
 * The customer's own page. Whose data it shows comes from the session, never from the request,
 * so nobody can ask for someone else's.
 */
@RestController
@RequestMapping("/api/my")
public class MyPageController {

    private static final String PERMISSION = CompanyService.portalPermission(CompanyService.CUSTOMER_PORTAL);

    private final RequestService requests;
    private final AccessService access;

    private final HomeCheckService homeCheck;
    private final VisitService visits;
    private final QuoteService quotes;
    private final SigningService signing;
    private final InstallingService installing;
    private final TestingService testing;

    public MyPageController(RequestService requests, AccessService access, HomeCheckService homeCheck,
            VisitService visits, QuoteService quotes, SigningService signing, InstallingService installing,
            TestingService testing) {
        this.testing = testing;
        this.installing = installing;
        this.signing = signing;
        this.requests = requests;
        this.access = access;
        this.homeCheck = homeCheck;
        this.visits = visits;
        this.quotes = quotes;
    }

    @GetMapping("/requests")
    List<MyRequest> requests(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "open a customer's own page", null);
        return requests.of(user.customerId());
    }

    /** The emails we sent this customer, newest first. Nothing really leaves the computer, so they are read here. */
    @GetMapping("/emails")
    List<Email> emails(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "read a customer's own emails", null);
        return requests.emailsOf(user.customerId());
    }

    /** The answer to "We tried to call you. When is a good time?". */
    @PostMapping("/requests/{id}/good-time")
    List<MyRequest> goodTime(@PathVariable long id, @Valid @RequestBody GoodTime body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "answer for a customer", null);
        requests.answerGoodTime(user, id, body.text());
        return requests.of(user.customerId());
    }

// ------------------------------------------------------------------ the list and photos

    /** "Save my list for later": the rooms with what is counted so far. */
    @PostMapping("/requests/{id}/rooms")
    List<MyRequest> rooms(@PathVariable long id, @Valid @RequestBody RoomList body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "save a customer's list", null);
        homeCheck.saveMyRooms(user, id, body.rooms());
        return requests.of(user.customerId());
    }

    @PostMapping(path = "/requests/{id}/photos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    List<MyRequest> photos(@PathVariable long id, @RequestParam(name = "kind", required = false) String kind,
            @RequestParam(name = "roomId", required = false) String roomId,
            @RequestParam(name = "files", required = false) List<MultipartFile> files,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "send a customer's photos", null);
        homeCheck.addMyPhotos(user, id, kind, Files.room(roomId), Files.sent(files));
        return requests.of(user.customerId());
    }

    @DeleteMapping("/requests/{id}/photos/{photoId}")
    List<MyRequest> removePhoto(@PathVariable long id, @PathVariable long photoId,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "take out a customer's photo", null);
        homeCheck.removeMyPhoto(user, id, photoId);
        return requests.of(user.customerId());
    }

    @PostMapping("/requests/{id}/send-list")
    List<MyRequest> sendList(@PathVariable long id, @Valid @RequestBody RoomList body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "send a customer's list and photos", null);
        homeCheck.sendMyList(user, id, body.rooms());
        return requests.of(user.customerId());
    }

    /** A customer's own photo or document. Someone else's is answered exactly like one that doesn't exist. */
    @GetMapping("/files/{photoId}")
    ResponseEntity<byte[]> file(@PathVariable long photoId, @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "open a customer's own file", null);
        Long customerId = user.customerId();
        return homeCheck.file(photoId).filter(file -> customerId != null && file.customerId() == customerId)
                .map(Files::serve).orElseThrow(() -> new NotFound("You have no file with this number."));
    }

    // ------------------------------------------------------------------ the visit

    @PostMapping("/requests/{id}/want-visit")
    List<MyRequest> wantVisit(@PathVariable long id, @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "switch a customer to the visit", null);
        homeCheck.wantVisit(user, id);
        return requests.of(user.customerId());
    }

    @PostMapping("/requests/{id}/own-check")
    List<MyRequest> ownCheck(@PathVariable long id, @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "switch a customer to their own check", null);
        homeCheck.checkMyself(user, id);
        return requests.of(user.customerId());
    }

    /** Books the visit and pays the $199 with the pretend button. No card is asked for, and none is saved. */
    @PostMapping("/requests/{id}/visit")
    List<MyRequest> bookVisit(@PathVariable long id, @Valid @RequestBody BookVisit body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "book a customer's visit", null);
        if (!visits.book(user, id, body.day(), body.part(), !Boolean.FALSE.equals(body.paymentWorks()))) {
            throw new Refused("The payment didn't work, so nothing is booked and nothing was paid. Please try again.");
        }
        return requests.of(user.customerId());
    }

    // ------------------------------------------------------------------ the price

    @PostMapping("/requests/{id}/question")
    List<MyRequest> question(@PathVariable long id, @Valid @RequestBody Question body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "ask about a customer's price", null);
        quotes.ask(user, id, body.text());
        return requests.of(user.customerId());
    }

    @PostMapping("/requests/{id}/say-no")
    List<MyRequest> sayNo(@PathVariable long id, @Valid @RequestBody SayNo body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "say no to a customer's price", null);
        quotes.sayNo(user, id, body.reason());
        return requests.of(user.customerId());
    }

    /** "It costs too much": a sales specialist writes a new price with fewer rooms. */
    @PostMapping("/requests/{id}/fewer-rooms")
    List<MyRequest> fewerRooms(@PathVariable long id, @Valid @RequestBody FewerRooms body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "ask for a customer's smaller price", null);
        signing.fewerRooms(user, id, body.text());
        return requests.of(user.customerId());
    }

    // ------------------------------------------------------------------ signing, paying and the day

    /**
     * "Yes, go ahead": the day, the signature and the first payment in one step, with the pretend
     * button. No card is asked for, and none is saved. A payment that fails signs nothing.
     */
    @PostMapping("/requests/{id}/sign")
    List<MyRequest> sign(@PathVariable long id, @Valid @RequestBody Sign body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "sign a customer's agreement", null);
        if (!signing.sign(user, id, body)) {
            throw new Refused("The payment didn't work, so nothing is signed, nothing is ordered and nothing was paid. "
                    + "We keep your day for 24 hours. Please try again.");
        }
        return requests.of(user.customerId());
    }

    @PostMapping("/requests/{id}/cancel")
    List<MyRequest> cancel(@PathVariable long id, @Valid @RequestBody Cancel body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "cancel a customer's installation", null);
        signing.cancel(user, id, body.fullRefund());
        return requests.of(user.customerId());
    }

    // ------------------------------------------------------------------ the installation

    /** A new day for the installation, for free, when we said the day can't stay. */
    @PostMapping("/requests/{id}/new-day")
    List<MyRequest> newDay(@PathVariable long id, @Valid @RequestBody NewDay body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "pick a customer's new installation day", null);
        installing.pickNewDay(user, id, body.day());
        return requests.of(user.customerId());
    }

    /** Yes or no to an extra. A yes is signed, like the agreement, and only then is anything added. */
    @PostMapping("/requests/{id}/extras/{extraId}/answer")
    List<MyRequest> answerExtra(@PathVariable long id, @PathVariable long extraId, @Valid @RequestBody AnswerExtra body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "answer a customer's extra", null);
        installing.answerExtra(user, id, extraId, body.yes(), body.typedName(), body.drawn());
        return requests.of(user.customerId());
    }

    // ------------------------------------------------------------------ the test list and the last payment

    /** The customer sends their test list: Yes or No for every line, and with a No their own words. */
    @PostMapping("/requests/{id}/test-list")
    List<MyRequest> answerTestList(@PathVariable long id, @Valid @RequestBody TestAnswers body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "answer a customer's test list", null);
        testing.answer(user, id, body.round(), body.answers());
        return requests.of(user.customerId());
    }

    /**
     * Signs the test list and pays the last payment, with the pretend button. Only when every answer
     * is Yes. A payment that fails still signs the list: the page then shows the payment as open.
     */
    @PostMapping("/requests/{id}/sign-test-list")
    List<MyRequest> signTestList(@PathVariable long id, @Valid @RequestBody SignList body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "sign a customer's test list", null);
        testing.sign(user, id, body);
        return requests.of(user.customerId());
    }

    /** The pretend button for a last payment that is still open: all of it, or the next part. */
    @PostMapping("/requests/{id}/last-payment")
    List<MyRequest> payLast(@PathVariable long id, @Valid @RequestBody PayLast body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "pay a customer's last payment", null);
        testing.payLast(user, id, body);
        return requests.of(user.customerId());
    }

    /** "I want something new": a new request for a new quote. This one goes on as it is. */
    @PostMapping("/requests/{id}/something-new")
    List<MyRequest> somethingNew(@PathVariable long id, @Valid @RequestBody SomethingNew body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "ask for something new for a customer", null);
        testing.somethingNew(user, id, body.text());
        return requests.of(user.customerId());
    }

    /** The customer's own signed test list, to read and print. */
    @GetMapping("/requests/{id}/test-list")
    Testing.SignedList testList(@PathVariable long id, @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "open a customer's own signed test list", null);
        return testing.signedList(user, id);
    }

    /** The customer's own signed agreement, word for word, to read and print. */
    @GetMapping("/requests/{id}/agreement")
    Agreement.Signed agreement(@PathVariable long id, @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "open a customer's own agreement", null);
        return signing.agreementOf(user, id);
    }

    /** The customer's own receipt: what they paid, and what we paid back. */
    @GetMapping("/requests/{id}/receipt")
    Agreement.Receipt receipt(@PathVariable long id, @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "open a customer's own receipt", null);
        return signing.receiptOf(user, id);
    }
}
