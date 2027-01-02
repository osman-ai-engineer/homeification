package com.homeification.controller.people;

import com.homeification.model.people.Change;
import com.homeification.model.people.Company;
import com.homeification.model.people.DayAway;
import com.homeification.model.people.Person;
import com.homeification.model.security.SignedInUser;
import com.homeification.service.people.PeopleChangeService;
import com.homeification.service.people.PeopleService;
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
 * People's simple pages: the company, who is who, a person, "My page", and the changes to roles and
 * pay. What is private has its own address, and is checked there: hiding it on a page is never the protection.
 */
@RestController
@RequestMapping("/api/people")
public class PeopleController {

    private final PeopleService people;
    private final PeopleChangeService changes;
    private final AccessService access;

    public PeopleController(PeopleService people, PeopleChangeService changes, AccessService access) {
        this.people = people;
        this.changes = changes;
        this.access = access;
    }

    @GetMapping("/company")
    Company company(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, PeopleService.COMPANY, "see who fills each role", null);
        return people.company();
    }

    @GetMapping("/directory")
    List<Person.Card> directory(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, PeopleService.DIRECTORY, "see who is who", null);
        return people.directory();
    }

    @GetMapping("/me")
    Person.Mine mine(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, PeopleService.DIRECTORY, "open a page of their own in the company", null);
        return people.mine(user);
    }

    @GetMapping("/{id}")
    Person.Page person(@PathVariable long id, @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PeopleService.DIRECTORY, "see a person", "Person " + id);
        return people.page(id, user);
    }

    @GetMapping("/{id}/private")
    Person.PrivateData privateData(@PathVariable long id, @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PeopleService.DIRECTORY, "see a person's address, phone and emergency contact", "Person " + id);
        return people.privateData(id, user);
    }

    @GetMapping("/{id}/pay")
    Person.Pay pay(@PathVariable long id, @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PeopleService.DIRECTORY, "see a person's pay", "Person " + id);
        return people.pay(id, user);
    }

    @GetMapping("/{id}/days-away")
    List<DayAway> daysAway(@PathVariable long id, @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PeopleService.DIRECTORY, "see a person's days away", "Person " + id);
        return people.daysAway(id, user);
    }

    @GetMapping("/changes")
    Change.Page changes(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, PeopleChangeService.READ, "see the changes to roles and pay", null);
        return changes.page(user);
    }

    /** Proposes a role, a promotion, the end of a role or a raise. The answer is the person's page. */
    @PostMapping("/changes")
    Person.Page propose(@Valid @RequestBody Person.Propose body, @AuthenticationPrincipal SignedInUser user) {
        changes.mayPropose(user, body);
        changes.propose(user, body);
        return people.page(body.personId(), user);
    }

    /** Approves or refuses a change. The answer is "My page", where the changes to decide are. */
    @PostMapping("/changes/{id}/decide")
    Person.Mine decide(@PathVariable long id, @RequestBody Person.Decide body, @AuthenticationPrincipal SignedInUser user) {
        changes.mayDecide(user, id);
        changes.decide(user, id, body.approve());
        return people.mine(user);
    }
}
