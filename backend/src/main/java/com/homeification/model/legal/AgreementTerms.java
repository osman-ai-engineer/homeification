package com.homeification.model.legal;

import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/** The terms of the customer agreement, as Legal and Compliance keeps them. */
public final class AgreementTerms {

    private AgreementTerms() {
    }

    /** One version. `current` marks the one a customer signs today. `writtenBy` is empty for the first one. */
    public record Version(int id, int version, String text, LocalDate validFrom, String writtenBy,
            OffsetDateTime writtenAt, boolean current) {
    }

    /** Every version, the newest first. `youMayWrite` says whether the reader may add a new one. */
    public record Page(List<Version> versions, boolean youMayWrite, LocalDate today) {
    }

    public record NewVersion(@Size(max = 30000, message = "That is too long.") String text,
            @Size(max = 20, message = "That is too long.") String validFrom) {
    }
}
