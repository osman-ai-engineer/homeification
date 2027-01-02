package com.homeification.model.security;

import jakarta.validation.constraints.Size;

/** What the page for choosing a password sends. A password is never written down anywhere but scrambled. */
public final class LinkRequests {

    public static final String PASSWORD_TOO_LONG = "That password is too long. Please choose a shorter one.";

    private LinkRequests() {
    }

    public record Check(@Size(max = 200, message = "That is too long.") String token) {

        /** Whoever holds the link can choose the password, so the record doesn't print it. */
        @Override
        public String toString() {
            return "Check[token=…]";
        }
    }

    public record Choose(
            @Size(max = 200, message = "That is too long.") String token,
            @Size(max = 200, message = PASSWORD_TOO_LONG) String password) {

        /** A password must never end up in a log, so the record doesn't print it. */
        @Override
        public String toString() {
            return "Choose[token=…, password=…]";
        }
    }

    public record Again(@Size(max = 254, message = "That is too long.") String email) {
    }

    public record Valid(boolean valid) {
    }
}
