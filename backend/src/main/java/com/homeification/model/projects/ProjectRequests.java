package com.homeification.model.projects;

import jakarta.validation.constraints.Size;

/** What Project Management's pages send. */
public final class ProjectRequests {

    private static final String TOO_LONG = "That is too long.";

    private ProjectRequests() {
    }

    /** "The order is late": what is late or missing, in words the customer reads. */
    public record OrderLate(@Size(max = 2000, message = TOO_LONG) String what) {
    }

    /** The team of an installation: an installation specialist and one more installer. */
    public record Team(Long installationSpecialistId, Long installerId) {
    }

    public record NewIssue(@Size(max = 20, message = TOO_LONG) String kind,
            @Size(max = 2000, message = TOO_LONG) String what,
            @Size(max = 2000, message = TOO_LONG) String whatWeDo) {
    }
}
