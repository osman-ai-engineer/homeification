package com.homeification.model.customerservice;

/**
 * What the chatbot says next. `chatId` comes back when a chat opens.
 * `served` comes back when a zip code was checked.
 */
public record ChatbotAnswer(String says, Long chatId, Boolean served) {
}
