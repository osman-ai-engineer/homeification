package com.homeification.controller.projects;

import com.homeification.model.projects.NewProject;
import com.homeification.model.projects.Project;
import com.homeification.model.projects.ProjectRequests.NewIssue;
import com.homeification.model.projects.ProjectRequests.OrderLate;
import com.homeification.model.security.SignedInUser;
import com.homeification.service.projects.ProjectService;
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
 * Project Management's projects: the new ones, the list with what is due, and the project page.
 * A project is known by the number of its request.
 */
@RestController
@RequestMapping("/api/projects")
public class ProjectController {

    public static final String SEE_NEW = ProjectService.SEE_NEW;
    public static final String SEE = ProjectService.SEE;
    public static final String RUN = ProjectService.RUN;

    private final ProjectService projects;
    private final AccessService access;

    public ProjectController(ProjectService projects, AccessService access) {
        this.projects = projects;
        this.access = access;
    }

    @GetMapping("/new")
    List<NewProject> newOnes(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, SEE_NEW, "see the new projects", null);
        return projects.newOnes();
    }

    @GetMapping
    List<Project.Listed> list(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, SEE, "see the projects", null);
        return projects.list(user);
    }

    @GetMapping("/{requestId}")
    Project.View page(@PathVariable long requestId, @AuthenticationPrincipal SignedInUser user) {
        access.need(user, SEE, "open a project", record(requestId));
        return projects.page(requestId, user);
    }

    @PostMapping("/{requestId}/take")
    Project.View take(@PathVariable long requestId, @AuthenticationPrincipal SignedInUser user) {
        access.need(user, RUN, "take a project", record(requestId));
        projects.take(user, requestId);
        return projects.page(requestId, user);
    }

    @PostMapping("/{requestId}/take-over")
    Project.View takeOver(@PathVariable long requestId, @AuthenticationPrincipal SignedInUser user) {
        access.need(user, RUN, "take a project over", record(requestId));
        projects.takeOver(user, requestId);
        return projects.page(requestId, user);
    }

    @PostMapping("/{requestId}/ask-for-order")
    Project.View askForOrder(@PathVariable long requestId, @AuthenticationPrincipal SignedInUser user) {
        access.need(user, RUN, "ask for an order", record(requestId));
        projects.askForOrder(user, requestId);
        return projects.page(requestId, user);
    }

    /** "The order is late": the customer is told, and picks a new day for free. */
    @PostMapping("/{requestId}/order-late")
    Project.View orderLate(@PathVariable long requestId, @Valid @RequestBody OrderLate body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, RUN, "tell a customer that the order is late", record(requestId));
        projects.orderLate(user, requestId, body.what());
        return projects.page(requestId, user);
    }

    /** "Schedule the installation": from here the installation manager chooses the team. */
    @PostMapping("/{requestId}/schedule-installation")
    Project.View scheduleInstallation(@PathVariable long requestId, @AuthenticationPrincipal SignedInUser user) {
        access.need(user, RUN, "schedule an installation", record(requestId));
        projects.scheduleInstallation(user, requestId);
        return projects.page(requestId, user);
    }

    @PostMapping("/{requestId}/issues")
    Project.View addIssue(@PathVariable long requestId, @Valid @RequestBody NewIssue body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, RUN, "add a risk or a problem to a project", record(requestId));
        projects.addIssue(user, requestId, body.kind(), body.what(), body.whatWeDo());
        return projects.page(requestId, user);
    }

    @PostMapping("/{requestId}/issues/{issueId}/solve")
    Project.View solveIssue(@PathVariable long requestId, @PathVariable long issueId,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, RUN, "mark a risk or a problem as solved", record(requestId));
        projects.solveIssue(user, requestId, issueId);
        return projects.page(requestId, user);
    }

    /** "Elena closes the project": only once the customer signed the test list. */
    @PostMapping("/{requestId}/close")
    Project.View close(@PathVariable long requestId, @AuthenticationPrincipal SignedInUser user) {
        access.need(user, RUN, "close a project", record(requestId));
        projects.close(user, requestId);
        return projects.page(requestId, user);
    }

    private static String record(long requestId) {
        return "Request " + requestId;
    }
}
