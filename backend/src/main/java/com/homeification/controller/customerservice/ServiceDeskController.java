package com.homeification.controller.customerservice;

import com.homeification.model.customerservice.ChatWeek;
import com.homeification.model.customerservice.Question;
import com.homeification.model.operations.Testing;
import com.homeification.model.security.SignedInUser;
import com.homeification.service.customerservice.ChatbotService;
import com.homeification.service.customerservice.ContactService;
import com.homeification.service.operations.TestingService;
import com.homeification.service.security.AccessService;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * What Customer Service sees: the questions from the contact form, the chatbot's counts, and the
 * finished customers Operations handed over.
 */
@RestController
@RequestMapping("/api/service")
public class ServiceDeskController {

    public static final String SEE_TICKETS = "service.tickets.see";
    public static final String SEE_CHATS = "service.chats.see";
    public static final String SEE_CUSTOMERS = TestingService.SEE_CUSTOMERS;

    private final ContactService contact;
    private final ChatbotService chatbot;
    private final TestingService testing;
    private final AccessService access;

    public ServiceDeskController(ContactService contact, ChatbotService chatbot, TestingService testing,
            AccessService access) {
        this.testing = testing;
        this.contact = contact;
        this.chatbot = chatbot;
        this.access = access;
    }

    @GetMapping("/questions")
    List<Question> questions(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, SEE_TICKETS, "see the questions from the contact form", null);
        return contact.questions();
    }

    @GetMapping("/chats")
    List<ChatWeek> chats(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, SEE_CHATS, "see the chatbot's counts", null);
        return chatbot.weeks();
    }

    /** The customers whose installation is finished, with their free help, their warranty, and what is in their home. */
    @GetMapping("/customers")
    List<Testing.Handed> customers(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, SEE_CUSTOMERS, "see the customers handed over to Customer Service", null);
        return testing.handedOver();
    }
}
