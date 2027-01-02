package com.homeification.model.customerservice;

import jakarta.validation.constraints.Size;

/** What the chatbot's steps send. The lengths are limits against abuse: the rules are in the services. */
public final class ChatRequests {

    private static final String TOO_LONG = "That is too long.";

    private ChatRequests() {
    }

    public record Open(@Size(max = 100, message = TOO_LONG) String picked) {
    }

    public record ZipCode(@Size(max = 20, message = TOO_LONG) String zipCode) {
    }

    public record LeaveDetails(
            Long chatId,
            @Size(max = 100, message = TOO_LONG) String picked,
            @Size(max = 20, message = TOO_LONG) String zipCode,
            @Size(max = 200, message = TOO_LONG) String firstName,
            @Size(max = 200, message = TOO_LONG) String lastName,
            @Size(max = 40, message = TOO_LONG) String phone,
            @Size(max = 254, message = TOO_LONG) String email) {
    }
}
