package com.homeification.model.technology;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

/**
 * The installation day the page showed when the button was pressed. A second click, or a page that
 * is out of date, then never moves the company to another customer's later day.
 */
public record InstallationDayRequest(@NotNull(message = "Say which installation day.") LocalDate day) {
}
