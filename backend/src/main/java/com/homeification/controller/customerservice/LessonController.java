package com.homeification.controller.customerservice;

import com.homeification.model.customerservice.Help;
import com.homeification.model.customerservice.Ticket;
import com.homeification.model.security.SignedInUser;
import com.homeification.service.customerservice.LessonService;
import com.homeification.service.customerservice.PackageService;
import com.homeification.service.security.AccessService;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * What other departments read of Customer Service's work: "What we learned" on the portals of
 * Operations and of Product and Services, and the support packages Product and Services offers.
 */
@RestController
@RequestMapping("/api")
public class LessonController {

    private final LessonService lessons;
    private final PackageService packages;
    private final AccessService access;

    public LessonController(LessonService lessons, PackageService packages, AccessService access) {
        this.lessons = lessons;
        this.packages = packages;
        this.access = access;
    }

    @GetMapping("/lessons")
    List<Ticket.Lesson> lessons(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, LessonService.READ, "read what the tickets taught us", null);
        return lessons.all(user);
    }

    @PostMapping("/lessons/{id}/taken-up")
    List<Ticket.Lesson> takenUp(@PathVariable long id, @AuthenticationPrincipal SignedInUser user) {
        access.need(user, LessonService.TAKE_UP, "say a department took a lesson up", "Lesson " + id);
        lessons.takeUp(user, id);
        return lessons.all(user);
    }

    @GetMapping("/product/package-guide")
    List<Help.Offer> packageGuide(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, PackageService.READ_GUIDE, "read the support packages we offer", null);
        return packages.offers();
    }
}
