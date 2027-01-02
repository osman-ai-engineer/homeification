package com.homeification.controller.people;

import com.homeification.model.people.DayAway;
import com.homeification.model.security.SignedInUser;
import com.homeification.service.people.DaysAwayService;
import com.homeification.service.security.AccessService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** People's days away: who is away on which day, and why. */
@RestController
@RequestMapping("/api/people/days-away")
public class DaysAwayController {

    private final DaysAwayService daysAway;
    private final AccessService access;

    public DaysAwayController(DaysAwayService daysAway, AccessService access) {
        this.daysAway = daysAway;
        this.access = access;
    }

    @GetMapping
    DayAway.Page page(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, DaysAwayService.SEE, "see the days away", null);
        return daysAway.page(user);
    }

    @PostMapping
    DayAway.Page enter(@Valid @RequestBody DayAway.Enter body, @AuthenticationPrincipal SignedInUser user) {
        access.need(user, DaysAwayService.ENTER, "enter a day away", null);
        daysAway.enter(user, body.personId(), body.day(), body.reason());
        return daysAway.page(user);
    }

    @DeleteMapping("/{id}")
    DayAway.Page remove(@PathVariable long id, @AuthenticationPrincipal SignedInUser user) {
        access.need(user, DaysAwayService.ENTER, "take back a day away", "Day away " + id);
        daysAway.remove(user, id);
        return daysAway.page(user);
    }
}
