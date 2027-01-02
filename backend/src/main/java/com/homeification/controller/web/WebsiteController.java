package com.homeification.controller.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * The website is one page that draws its own screens. When someone opens or reloads one of its
 * addresses directly, the backend hands over that one page, and the page shows the right screen.
 */
@Controller
public class WebsiteController {

    @GetMapping({"/sign-in", "/portal", "/portal/**", "/how-it-works", "/pricing", "/help", "/help/**", "/contact", "/contact/question", "/choose-password", "/check-your-home"})
    String website() {
        return "forward:/index.html";
    }
}
