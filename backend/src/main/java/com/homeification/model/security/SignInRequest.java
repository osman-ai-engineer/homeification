package com.homeification.model.security;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SignInRequest(
        @NotBlank(message = "Enter your email address.") @Email(message = "That doesn't look like an email address.") @Size(max = 254, message = "That email address is too long.") String email,
        @NotBlank(message = "Enter your password.") @Size(max = 200, message = "That password is too long.") String password) {

    /** A password must never end up in a log, so the record doesn't print it. */
    @Override
    public String toString() {
        return "SignInRequest[email=…, password=…]";
    }
}
