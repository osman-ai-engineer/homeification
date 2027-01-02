package com.homeification.config;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/**
 * The cookie that holds a session token.
 * HttpOnly: scripts in the page can't read it. SameSite=Strict: other websites can't send it.
 */
@Component
public class SessionCookie {

    public static final String NAME = "HOMEIFICATION_SESSION";

    private final boolean secure;

    public SessionCookie(@Value("${homeification.cookie-secure}") boolean secure) {
        this.secure = secure;
    }

    public String with(String token, Duration length) {
        return build(token, length);
    }

    public String cleared() {
        return build("", Duration.ZERO);
    }

    private String build(String value, Duration maxAge) {
        return ResponseCookie.from(NAME, value)
                .httpOnly(true).secure(secure).sameSite("Strict").path("/").maxAge(maxAge)
                .build().toString();
    }

    public static Optional<String> tokenIn(HttpServletRequest request) {
        if (request.getCookies() == null) {
            return Optional.empty();
        }
        for (Cookie cookie : request.getCookies()) {
            if (NAME.equals(cookie.getName()) && !cookie.getValue().isBlank()) {
                return Optional.of(cookie.getValue());
            }
        }
        return Optional.empty();
    }
}
