package com.homeification.controller.operations;

import com.homeification.model.operations.Calendar;
import com.homeification.model.operations.Job;
import com.homeification.model.operations.OperationsRequests.AnswersWithCustomer;
import com.homeification.model.operations.OperationsRequests.Arrived;
import com.homeification.model.operations.OperationsRequests.DoFix;
import com.homeification.model.operations.OperationsRequests.HubMoved;
import com.homeification.model.operations.OperationsRequests.JobAct;
import com.homeification.model.operations.OperationsRequests.JobCall;
import com.homeification.model.operations.OperationsRequests.JobNote;
import com.homeification.model.operations.OperationsRequests.MarkPieces;
import com.homeification.model.operations.OperationsRequests.NobodyHome;
import com.homeification.model.operations.OperationsRequests.OfferExtra;
import com.homeification.model.operations.OperationsRequests.PlaceOrder;
import com.homeification.model.operations.OperationsRequests.PlanFix;
import com.homeification.model.operations.OperationsRequests.UnsafeOutlet;
import com.homeification.model.operations.Order;
import com.homeification.model.projects.ProjectRequests.Team;
import com.homeification.model.security.SignedInUser;
import com.homeification.service.operations.InstallingService;
import com.homeification.service.operations.OrderService;
import com.homeification.service.operations.TeamService;
import com.homeification.service.operations.TestingService;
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
 * Operations in step 6: Supply Chain's orders, the installation manager's calendar, and the jobs of
 * the people who install. Only the installation specialist of a job works on it.
 */
@RestController
@RequestMapping("/api/operations")
public class InstallingController {

    private final OrderService orders;
    private final TeamService team;
    private final InstallingService installing;
    private final TestingService testing;
    private final AccessService access;

    public InstallingController(OrderService orders, TeamService team, InstallingService installing,
            TestingService testing, AccessService access) {
        this.testing = testing;
        this.orders = orders;
        this.team = team;
        this.installing = installing;
        this.access = access;
    }

    // ------------------------------------------------------------------ Supply Chain

    @GetMapping("/orders")
    List<Order.Row> orders(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, OrderService.SEE, "see the orders", null);
        return orders.rows(user);
    }

    @PostMapping("/orders/{requestId}/place")
    List<Order.Row> place(@PathVariable long requestId, @Valid @RequestBody PlaceOrder body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, OrderService.WORK, "place an order", record(requestId));
        orders.place(user, requestId, body.seen(), body.billCents());
        return orders.rows(user);
    }

    @PostMapping("/orders/{orderId}/arrived")
    List<Order.Row> arrived(@PathVariable long orderId, @Valid @RequestBody Arrived body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, OrderService.WORK, "tick off what arrived", "Order " + orderId);
        orders.arrived(user, orderId, body.lines());
        return orders.rows(user);
    }

    // ------------------------------------------------------------------ the installation manager

    @GetMapping("/calendar")
    Calendar calendar(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, TeamService.SEE_CALENDAR, "see the calendar", null);
        return team.calendar(user);
    }

    /** The installations that wait for the installation manager to choose their team. */
    @GetMapping("/installations/to-schedule")
    List<Calendar.ToSchedule> toSchedule(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, TeamService.PLAN, "see the installations to schedule", null);
        return team.toSchedule(user);
    }

    /** The installation manager chooses, or changes, who goes: when someone is sick, someone else is sent. */
    @PostMapping("/installations/{requestId}/team")
    Calendar team(@PathVariable long requestId, @Valid @RequestBody Team body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, TeamService.PLAN, "choose who goes to an installation", record(requestId));
        team.choose(user, requestId, body.installationSpecialistId(), body.installerId());
        return team.calendar(user);
    }

    /** Nobody is free: the customer picks a new day for free, or gets their money back. */
    @PostMapping("/installations/{requestId}/cannot-come")
    Calendar cannotCome(@PathVariable long requestId, @AuthenticationPrincipal SignedInUser user) {
        access.need(user, TeamService.PLAN, "tell a customer that nobody is free", record(requestId));
        team.cannotCome(user, requestId);
        return team.calendar(user);
    }

    // ------------------------------------------------------------------ the people who install

    @GetMapping("/jobs")
    List<Job.Row> jobs(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, InstallingService.SEE, "see the jobs", null);
        return installing.jobs(user);
    }

    @GetMapping("/jobs/{requestId}")
    Job.View job(@PathVariable long requestId, @AuthenticationPrincipal SignedInUser user) {
        access.need(user, InstallingService.SEE, "open a job", record(requestId));
        return installing.job(user, requestId);
    }

    @PostMapping("/jobs/{requestId}/start")
    Job.View start(@PathVariable long requestId, @Valid @RequestBody JobAct body,
            @AuthenticationPrincipal SignedInUser user) {
        mayWork(user, requestId, "start an installation");
        installing.start(user, requestId, body.seen());
        return installing.job(user, requestId);
    }

    @PostMapping("/jobs/{requestId}/nobody-home")
    Job.View nobodyHome(@PathVariable long requestId, @Valid @RequestBody NobodyHome body,
            @AuthenticationPrincipal SignedInUser user) {
        mayWork(user, requestId, "record that nobody was home");
        installing.nobodyHome(user, requestId, body.seen(), body.called(), body.waited());
        return installing.job(user, requestId);
    }

    @PostMapping("/jobs/{requestId}/pieces")
    Job.View pieces(@PathVariable long requestId, @Valid @RequestBody MarkPieces body,
            @AuthenticationPrincipal SignedInUser user) {
        mayWork(user, requestId, "mark smart devices as installed");
        installing.mark(user, requestId, body.seen(), body.roomId(), body.pieces());
        return installing.job(user, requestId);
    }

    @PostMapping("/jobs/{requestId}/pieces/{pieceId}/take-back")
    Job.View takeBack(@PathVariable long requestId, @PathVariable long pieceId, @Valid @RequestBody JobAct body,
            @AuthenticationPrincipal SignedInUser user) {
        mayWork(user, requestId, "take back a smart device");
        installing.takeBack(user, requestId, body.seen(), pieceId);
        return installing.job(user, requestId);
    }

    @PostMapping("/jobs/{requestId}/extras")
    Job.View extra(@PathVariable long requestId, @Valid @RequestBody OfferExtra body,
            @AuthenticationPrincipal SignedInUser user) {
        mayWork(user, requestId, "offer an extra");
        installing.offerExtra(user, requestId, body.seen(), body.pieceId(), body.howMany());
        return installing.job(user, requestId);
    }

    @PostMapping("/jobs/{requestId}/unsafe-outlet")
    Job.View unsafeOutlet(@PathVariable long requestId, @Valid @RequestBody UnsafeOutlet body,
            @AuthenticationPrincipal SignedInUser user) {
        mayWork(user, requestId, "save an outlet that is not safe");
        installing.unsafeOutlet(user, requestId, body.seen(), body.roomId(), body.controls(), body.what());
        return installing.job(user, requestId);
    }

    @PostMapping("/jobs/{requestId}/hub-moved")
    Job.View hubMoved(@PathVariable long requestId, @Valid @RequestBody HubMoved body,
            @AuthenticationPrincipal SignedInUser user) {
        mayWork(user, requestId, "move the hub");
        installing.hubMoved(user, requestId, body.seen(), body.roomId(), body.why());
        return installing.job(user, requestId);
    }

    @PostMapping("/jobs/{requestId}/note")
    Job.View note(@PathVariable long requestId, @Valid @RequestBody JobNote body,
            @AuthenticationPrincipal SignedInUser user) {
        mayWork(user, requestId, "write a note about a job");
        installing.note(user, requestId, body.seen(), body.text());
        return installing.job(user, requestId);
    }

    @PostMapping("/jobs/{requestId}/finish")
    Job.View finish(@PathVariable long requestId, @Valid @RequestBody JobAct body,
            @AuthenticationPrincipal SignedInUser user) {
        mayWork(user, requestId, "finish an installation");
        installing.finish(user, requestId, body.seen());
        return installing.job(user, requestId);
    }

    // ------------------------------------------------------------------ the test list and the fixes

    /** A call about the test list or about a fix. It is saved as a call. */
    @PostMapping("/jobs/{requestId}/call")
    Job.View call(@PathVariable long requestId, @Valid @RequestBody JobCall body,
            @AuthenticationPrincipal SignedInUser user) {
        mayWork(user, requestId, "save a call about a job");
        testing.call(user, requestId, body.seen(), body.answered(), body.about());
        return installing.job(user, requestId);
    }

    /** The customer's answers, typed by the installation specialist with the customer on the phone. */
    @PostMapping("/jobs/{requestId}/answers")
    Job.View answers(@PathVariable long requestId, @Valid @RequestBody AnswersWithCustomer body,
            @AuthenticationPrincipal SignedInUser user) {
        mayWork(user, requestId, "enter a customer's test answers");
        testing.answersWithCustomer(user, requestId, body.seen(), body.answers());
        return installing.job(user, requestId);
    }

    @PostMapping("/jobs/{requestId}/plan-fix")
    Job.View planFix(@PathVariable long requestId, @Valid @RequestBody PlanFix body,
            @AuthenticationPrincipal SignedInUser user) {
        mayWork(user, requestId, "plan a fix");
        testing.planFix(user, requestId, body);
        return installing.job(user, requestId);
    }

    @PostMapping("/jobs/{requestId}/do-fix")
    Job.View doFix(@PathVariable long requestId, @Valid @RequestBody DoFix body,
            @AuthenticationPrincipal SignedInUser user) {
        mayWork(user, requestId, "save what a fix did");
        testing.doFix(user, requestId, body);
        return installing.job(user, requestId);
    }

    /** The role must be an installation specialist, and the job must be theirs. Both refusals go in the history. */
    private void mayWork(SignedInUser user, long requestId, String tried) {
        access.need(user, InstallingService.DO, tried, record(requestId));
        installing.theirs(user, requestId);
    }

    private static String record(long requestId) {
        return "Request " + requestId;
    }
}
