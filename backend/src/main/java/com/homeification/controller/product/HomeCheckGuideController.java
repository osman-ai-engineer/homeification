package com.homeification.controller.product;

import com.homeification.model.product.HomeCheckGuide;
import com.homeification.model.product.ProductRequests.StepRequest;
import com.homeification.model.security.SignedInUser;
import com.homeification.service.product.HomeCheckGuideService;
import com.homeification.service.security.AccessService;
import com.homeification.service.security.RateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** "Check your home yourself". Anyone can read the guide; only Product and Services changes it. */
@RestController
public class HomeCheckGuideController {

    public static final String EDIT = "product.home-check-guide.edit";
    private static final String RECORD = "Home-check guide";

    private final HomeCheckGuideService guide;
    private final AccessService access;
    private final RateLimiter limiter;

    public HomeCheckGuideController(HomeCheckGuideService guide, AccessService access, RateLimiter limiter) {
        this.guide = guide;
        this.access = access;
        this.limiter = limiter;
    }

    /** The public page. It gives no customer's details out. */
    @GetMapping("/api/home-check-guide")
    HomeCheckGuide guide(HttpServletRequest request) {
        limiter.check(request, RateLimiter.HELP);
        return guide.guide();
    }

    @PostMapping("/api/product/home-check-guide")
    HomeCheckGuide add(@Valid @RequestBody StepRequest body, @AuthenticationPrincipal SignedInUser user) {
        access.need(user, EDIT, "add a step to the home-check guide", RECORD);
        guide.add(user, body.whatToDo(), body.whatToPhotograph());
        return guide.guide();
    }

    @PostMapping("/api/product/home-check-guide/{id}")
    HomeCheckGuide change(@PathVariable int id, @Valid @RequestBody StepRequest body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, EDIT, "change the home-check guide", RECORD);
        guide.change(user, id, body.whatToDo(), body.whatToPhotograph(), body.position());
        return guide.guide();
    }

    @DeleteMapping("/api/product/home-check-guide/{id}")
    HomeCheckGuide remove(@PathVariable int id, @AuthenticationPrincipal SignedInUser user) {
        access.need(user, EDIT, "take a step out of the home-check guide", RECORD);
        guide.remove(user, id);
        return guide.guide();
    }
}
