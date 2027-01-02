package com.homeification.model.security;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DemoSignInRequest(@NotBlank(message = "Say which demo account.") @Size(max = 60, message = "There is no demo account with that name.") String key) {
}
