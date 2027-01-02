package com.homeification.model.technology;

import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * The company's date and time, and the demo state it last started in. `nextInstallationDay` is the
 * nearest booked installation day after today of a request that is still running, or nothing.
 * `afterFreeHelp` and `afterWarranty` are the nearest first working day after a finished home's free
 * help, and after its warranty, ends, or nothing.
 */
public record ClockView(OffsetDateTime now, LocalDate today, boolean workingDay, String startedAs,
        LocalDate nextInstallationDay, LocalDate afterFreeHelp, LocalDate afterWarranty) {
}
