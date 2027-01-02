package com.homeification;

import static org.assertj.core.api.Assertions.assertThat;

import com.homeification.service.security.RateLimiter;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/**
 * Part 9: the package behind a load balancer that ends the encrypted connection, as a cloud runs it.
 * With the two settings on, the backend believes the balancer's headers. The tests talk from this
 * computer, which is a private address, as a balancer's is.
 */
@TestPropertySource(properties = {"server.forward-headers-strategy=native", "homeification.cookie-secure=true"})
class BehindALoadBalancerTest extends TestBase {

    @Test
    void aVisitorWhoCameOverHttpsIsToldToAlwaysDoSoAndTheCookiesAreForHttpsOnly() throws Exception {
        Browser visitor = browser().with("X-Forwarded-Proto", "https").with("X-Forwarded-For", "203.0.113.7");
        Opened first = visitor.send("GET", "/api/session", null);
        assertThat(first.header("Strict-Transport-Security")).contains("max-age=31536000").contains("includeSubDomains");
        assertThat(first.header("Set-Cookie")).contains("XSRF-TOKEN").contains("Secure");

        sendTheTokenCookieAsABrowserOnHttpsWould(visitor);
        Opened signedIn = visitor.send("POST", "/api/session/demo", "{\"key\":\"maya\"}");
        assertThat(signedIn.status()).isEqualTo(200);
        assertThat(signedIn.header("Set-Cookie")).contains("HOMEIFICATION_SESSION").contains("Secure").contains("HttpOnly")
                .contains("SameSite=Strict");
    }

    @Test
    void theLimitsCountTheVisitorsOwnAddressNotTheBalancers() throws Exception {
        // One visitor uses up their five questions.
        for (int i = 0; i < RateLimiter.QUESTIONS.times(); i++) {
            assertThat(ask("203.0.113.7")).isEqualTo(200);
        }
        assertThat(ask("203.0.113.7")).isEqualTo(429);
        // Another visitor, through the same balancer, is not held up by the first.
        assertThat(ask("203.0.113.8")).isEqualTo(200);
    }

    /**
     * The token's cookie is now for HTTPS only, and the tests' own connection to the backend is plain
     * HTTP (the balancer's side), so the test hands the cookie over itself.
     */
    private static void sendTheTokenCookieAsABrowserOnHttpsWould(Browser visitor) {
        visitor.with("Cookie", "XSRF-TOKEN=" + visitor.cookie("XSRF-TOKEN"));
    }

    private int ask(String address) throws Exception {
        Browser visitor = browser().with("X-Forwarded-For", address).with("X-Forwarded-Proto", "https");
        visitor.get("/api/session");
        sendTheTokenCookieAsABrowserOnHttpsWould(visitor);
        return visitor.post("/api/contact",
                "{\"name\":\"Alex\",\"email\":\"alex@example.com\",\"text\":\"Do you work in apartments?\"}").status();
    }
}
