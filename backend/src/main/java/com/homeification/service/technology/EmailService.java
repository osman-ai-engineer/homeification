package com.homeification.service.technology;

import com.homeification.model.technology.Email;
import com.homeification.repository.technology.EmailRepository;
import java.util.List;
import org.springframework.stereotype.Service;

/** Sends the company's emails to the test inbox. Nothing ever leaves the computer. */
@Service
public class EmailService {

    private final EmailRepository emails;
    private final CompanyClock clock;

    public EmailService(EmailRepository emails, CompanyClock clock) {
        this.emails = emails;
        this.clock = clock;
    }

    /**
     * Saves one email. `kind` says what sort it is, such as "late call".
     * With `once`, an email of this kind about the same thing is never sent twice: the answer is then false.
     */
    public boolean send(Long customerId, Long requestId, String kind, String once, String address,
            String firstName, String subject, String body, String link) {
        return emails.add(customerId, requestId, kind, once, address, subject,
                "Hi " + firstName + ". " + body, link, clock.now(), null);
    }

    /** As `send`, with the drawn picture of one of our people in it, so the customer knows who is at the door. */
    public boolean sendWithPicture(Long customerId, Long requestId, String kind, String once, String address,
            String firstName, String subject, String body, String link, long pictureOf) {
        return emails.add(customerId, requestId, kind, once, address, subject,
                "Hi " + firstName + ". " + body, link, clock.now(), pictureOf);
    }

    /** When the email of this kind about this thing went out, or nothing if it didn't. */
    public java.util.Optional<java.time.OffsetDateTime> sentAt(String kind, String once) {
        return emails.sentAt(kind, once);
    }

    public List<Email> ofCustomer(long customerId) {
        return emails.ofCustomer(customerId);
    }

    /** The newest emails, for the page that shows the test inbox. */
    public List<Email> newest() {
        return emails.newest(200);
    }
}
