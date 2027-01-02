package com.homeification.model.technology;

import jakarta.validation.constraints.Size;

/** Which state to start the demo in. Empty means brand new. */
public record StartOverRequest(@Size(max = 60, message = "That is too long.") String state) {
}
