package com.homeification.model.product;

import jakarta.validation.constraints.Size;

/** A kind of machine for the outlet guide, and the column it belongs in. */
public record MachineRequest(
        @Size(max = 300, message = "That is too long.") String name,
        @Size(max = 60, message = "That is too long.") String behaviour) {
}
