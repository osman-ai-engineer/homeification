package com.homeification.model.technology;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;

/** One run of the tests: which tests, of which version, when, and how many passed and failed. */
public record TestResult(long id, String suite, String version, OffsetDateTime ranAt, int passed, int failed) {

    /** What a run sends when it is over. */
    public record Entry(
            @NotBlank(message = "Say which tests ran: Backend, Pages or Browser.") @Size(max = 20, message = "That is too long.") String suite,
            @NotBlank(message = "Say which version was tested.") @Size(max = 100, message = "The version is too long.") String version,
            @NotNull(message = "Say how many tests passed.") @Min(value = 0, message = "A number of tests is 0 or more.") Integer passed,
            @NotNull(message = "Say how many tests failed.") @Min(value = 0, message = "A number of tests is 0 or more.") Integer failed) {
    }
}
