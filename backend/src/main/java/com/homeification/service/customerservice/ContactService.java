package com.homeification.service.customerservice;

import com.homeification.config.ApiErrors.Refused;
import com.homeification.model.customerservice.Question;
import com.homeification.repository.customerservice.TicketRepository;
import com.homeification.service.shared.Details;
import com.homeification.service.technology.CompanyClock;
import com.homeification.service.technology.HistoryService;
import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The contact form. Anyone can use it, so we don't know who is asking, and we never talk about
 * anyone's home there. A question becomes a ticket for Customer Service.
 */
@Service
public class ContactService {

    public static final String NEW = "New";
    public static final String CUSTOMER_SERVICE = "Customer Service";
    private static final String DEPARTMENT_KEY = "service";

    private final TicketRepository tickets;
    private final HistoryService history;
    private final CompanyClock clock;
    private final SecureRandom random = new SecureRandom();

    public ContactService(TicketRepository tickets, HistoryService history, CompanyClock clock) {
        this.tickets = tickets;
        this.history = history;
        this.clock = clock;
    }

    /** Saves the question as a new ticket, and returns what the page answers. */
    @Transactional
    public String ask(String name, String email, String text) {
        String cleanName = Details.name(name, "name", 120);
        String cleanEmail = Details.email(email);
        String question = text == null ? "" : text.strip();
        if (question.isEmpty()) {
            throw new Refused("Please write your question.");
        }
        if (question.length() > 4000) {
            throw new Refused("Please keep your question under 4,000 letters.");
        }
        OffsetDateTime now = clock.now();
        long ticketId = tickets.open(null, null, cleanName, cleanEmail, DEPARTMENT_KEY, secretLink(), now);
        tickets.addMessage(ticketId, null, question, now);
        tickets.addStatus(ticketId, NEW, now, null, CUSTOMER_SERVICE, null);
        history.recordUnknown("The contact form", "Saved a new question", "Ticket " + ticketId);
        return "Thank you, " + cleanName.split(" ")[0] + ". A team member will answer you on the next working day.";
    }

    public List<Question> questions() {
        return tickets.fromTheContactForm();
    }

    /** The secret part of the address of a ticket's own page: long and random, so it can't be guessed. */
    private String secretLink() {
        byte[] bytes = new byte[24];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
