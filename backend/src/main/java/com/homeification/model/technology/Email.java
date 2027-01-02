package com.homeification.model.technology;

import java.time.OffsetDateTime;

/**
 * An email in the test inbox. It was saved, never sent. `picture` is the drawn picture of one of our
 * people, when the email shows who is coming.
 */
public record Email(long id, Long requestId, String kind, String address, String subject, String body, String link,
        OffsetDateTime sentAt, Picture picture) {

    /** Who the picture shows. `avatar` says how to draw it: it is never a real photo. */
    public record Picture(String name, String avatar) {
    }

    public Email withoutLink() {
        return new Email(id, requestId, kind, address, subject, body, null, sentAt, picture);
    }
}
