package com.homeification;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** An address that always breaks, so a test can see what a visitor gets when something nobody expected happens. */
@RestController
class BrokenForTests {

    static final String SECRET = "the-inside-of-the-backend";

    @GetMapping("/api/help/broken-for-tests")
    String broken() {
        throw new IllegalStateException(SECRET);
    }
}
