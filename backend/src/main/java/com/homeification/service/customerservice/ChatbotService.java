package com.homeification.service.customerservice;

import com.homeification.config.ApiErrors.Refused;
import com.homeification.model.customerservice.ChatWeek;
import com.homeification.model.customerservice.ChatbotAnswer;
import com.homeification.model.customerservice.ChatbotView;
import com.homeification.repository.customerservice.ChatRepository;
import com.homeification.repository.customerservice.ServiceAreaRepository;
import com.homeification.service.sales.AskingService;
import com.homeification.service.shared.Details;
import com.homeification.service.technology.CompanyClock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The chatbot, which Customer Service runs. It is the fixed one from step 2 of the journey:
 * three choices, a zip code, then the details. Its words are the journey's, and it never promises a date.
 */
@Service
public class ChatbotService {

    public static final String GREETING = "Hi! I'm Homeification's Customer Support ChatBot. What can we help you with?";
    public static final String ASKS_ZIP_CODE = "Great! First, what's your zip code?";
    public static final String IN_OUR_AREA =
            "Good news, we work in your area. Please leave your details, and our sales team will call you.";
    private static final String THANK_YOU =
            "Thank you, %s. Our sales team will call you, usually within two working days. If it takes longer, we'll email you.";

    private final ChatRepository chats;
    private final ServiceAreaRepository area;
    private final AskingService asking;
    private final CompanyClock clock;

    public ChatbotService(ChatRepository chats, ServiceAreaRepository area, AskingService asking, CompanyClock clock) {
        this.chats = chats;
        this.area = area;
        this.asking = asking;
        this.clock = clock;
    }

    public ChatbotView start() {
        return new ChatbotView(GREETING, AskingService.CHOICES);
    }

    /** Someone picked a choice. If they leave no details, this count is all we keep. */
    public ChatbotAnswer open(String picked) {
        if (picked == null || !AskingService.CHOICES.contains(picked)) {
            throw new Refused("Please pick one of the choices.");
        }
        return new ChatbotAnswer(ASKS_ZIP_CODE, chats.open(clock.now()), null);
    }

    /** Checks the zip code against the areas we serve. Outside them, we say so at once and save only the zip code. */
    public ChatbotAnswer checkZipCode(String typed) {
        String zipCode = Details.zipCode(typed);
        if (area.serves(zipCode)) {
            return new ChatbotAnswer(IN_OUR_AREA, null, true);
        }
        area.addOutside(zipCode, clock.now());
        return new ChatbotAnswer(AskingService.OUTSIDE_OUR_AREA, null, false);
    }

    /** Saves the request, and thanks them by their first name. */
    @Transactional
    public ChatbotAnswer leaveDetails(Long chatId, String picked, String zipCode, String firstName, String lastName,
            String phone, String email) {
        String first = asking.ask(picked, zipCode, firstName, lastName, phone, email, "The chatbot");
        if (chatId != null) {
            chats.leftDetails(chatId);
        }
        return new ChatbotAnswer(THANK_YOU.formatted(first), null, null);
    }

    /** This week and the week before, counted. A week starts on Monday, in the company's own time. */
    public List<ChatWeek> weeks() {
        LocalDate monday = clock.today().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        return List.of(week(monday), week(monday.minusWeeks(1)));
    }

    private ChatWeek week(LocalDate monday) {
        OffsetDateTime from = monday.atStartOfDay(CompanyClock.ZONE).toOffsetDateTime();
        OffsetDateTime to = monday.plusWeeks(1).atStartOfDay(CompanyClock.ZONE).toOffsetDateTime();
        return chats.week(monday, from, to);
    }
}
