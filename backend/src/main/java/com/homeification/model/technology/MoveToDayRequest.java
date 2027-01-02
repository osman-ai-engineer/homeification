package com.homeification.model.technology;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

/**
 * The day the page showed on the button that was pressed: the end of the free help, or of the
 * warranty. A second click, or a page that is out of date, then never moves the company further.
 */
public record MoveToDayRequest(@NotNull(message = "Say which day.") LocalDate day) {
}
