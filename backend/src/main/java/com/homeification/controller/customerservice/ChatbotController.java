package com.homeification.controller.customerservice;

import com.homeification.model.customerservice.ChatRequests;
import com.homeification.model.customerservice.ChatbotAnswer;
import com.homeification.model.customerservice.ChatbotView;
import com.homeification.service.customerservice.ChatbotService;
import com.homeification.service.security.RateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The chatbot on the public pages. Anyone can use it, so each address has a limit. */
@RestController
@RequestMapping("/api/chatbot")
public class ChatbotController {

    private final ChatbotService chatbot;
    private final RateLimiter limiter;

    public ChatbotController(ChatbotService chatbot, RateLimiter limiter) {
        this.chatbot = chatbot;
        this.limiter = limiter;
    }

    @GetMapping
    ChatbotView start() {
        return chatbot.start();
    }

    @PostMapping("/chats")
    ChatbotAnswer open(@Valid @RequestBody ChatRequests.Open body, HttpServletRequest request) {
        limiter.check(request, RateLimiter.CHATS);
        return chatbot.open(body.picked());
    }

    @PostMapping("/zip-code")
    ChatbotAnswer zipCode(@Valid @RequestBody ChatRequests.ZipCode body, HttpServletRequest request) {
        limiter.check(request, RateLimiter.ZIP_CODES);
        return chatbot.checkZipCode(body.zipCode());
    }

    @PostMapping("/details")
    ChatbotAnswer details(@Valid @RequestBody ChatRequests.LeaveDetails body, HttpServletRequest request) {
        limiter.check(request, RateLimiter.DETAILS);
        return chatbot.leaveDetails(body.chatId(), body.picked(), body.zipCode(), body.firstName(), body.lastName(),
                body.phone(), body.email());
    }
}
