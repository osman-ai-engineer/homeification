package com.homeification.model.operations;

import java.time.LocalDate;

/**
 * A working day, and how much room Operations has on it. `visits` is the room in each half of the day.
 * `installationsTaken` counts the days customers picked or that we keep for them.
 */
public record OpenDay(LocalDate day, int installations, int visits, int morningBooked, int afternoonBooked,
        int installationsTaken) {
}
