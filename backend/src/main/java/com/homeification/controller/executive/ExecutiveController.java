package com.homeification.controller.executive;

import com.homeification.model.customerservice.Help;
import com.homeification.model.executive.Results;
import com.homeification.model.security.SignedInUser;
import com.homeification.service.customerservice.HappyService;
import com.homeification.service.executive.ResultsService;
import com.homeification.service.security.AccessService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Executive Leadership's pages. "The results of each week" are counted from the other departments'
 * data. "What customers say": "Every week, Nora, who started the company, reads what the customers
 * say." It shows a first name and the customer's own words, and opens no record.
 */
@RestController
@RequestMapping("/api/executive")
public class ExecutiveController {

    private final HappyService happy;
    private final ResultsService results;
    private final AccessService access;

    public ExecutiveController(HappyService happy, ResultsService results, AccessService access) {
        this.happy = happy;
        this.results = results;
        this.access = access;
    }

    @GetMapping("/what-customers-say")
    Help.Week whatCustomersSay(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, HappyService.READ, "read what customers say", null);
        return happy.week(false);
    }

    /** The results of a week: the funnel, the money, how long customers wait, the goals, and the last eight weeks. */
    @GetMapping("/results")
    Results.Page results(@RequestParam(required = false) String week, @AuthenticationPrincipal SignedInUser user) {
        access.need(user, ResultsService.READ, "read the results of a week", null);
        return results.page(week, user);
    }

    /** Sets a goal. The answer is the results again, of the week the page showed. */
    @PostMapping("/goals")
    Results.Page setGoal(@RequestParam(required = false) String week, @Valid @RequestBody Results.SetGoal body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, ResultsService.SET_GOALS, "set a goal", null);
        results.setGoal(user, body);
        return results.page(week, user);
    }
}
