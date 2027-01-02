package com.homeification.model.customerservice;

import jakarta.validation.constraints.Size;

/** What the contact form sends. The lengths are limits against abuse: the rules are in the service. */
public record ContactRequest(
        @Size(max = 200, message = "That is too long.") String name,
        @Size(max = 254, message = "That is too long.") String email,
        @Size(max = 4000, message = "Please keep your question under 4,000 letters.") String text) {
}
