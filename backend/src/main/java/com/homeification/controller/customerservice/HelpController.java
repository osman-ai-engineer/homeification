package com.homeification.controller.customerservice;

import com.homeification.model.customerservice.Article;
import com.homeification.model.customerservice.ArticleSummary;
import com.homeification.service.customerservice.HelpService;
import com.homeification.service.security.RateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The help center. Anyone can read and search it. */
@RestController
@RequestMapping("/api/help")
public class HelpController {

    private final HelpService help;
    private final RateLimiter limiter;

    public HelpController(HelpService help, RateLimiter limiter) {
        this.help = help;
        this.limiter = limiter;
    }

    @GetMapping("/articles")
    List<ArticleSummary> articles(@RequestParam(name = "q", required = false) String query, HttpServletRequest request) {
        limiter.check(request, RateLimiter.HELP);
        return help.search(query);
    }

    @GetMapping("/articles/{slug}")
    Article article(@PathVariable String slug, HttpServletRequest request) {
        limiter.check(request, RateLimiter.HELP);
        return help.article(slug);
    }
}
