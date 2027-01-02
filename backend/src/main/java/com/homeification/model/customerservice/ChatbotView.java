package com.homeification.model.customerservice;

import java.util.List;

/** What the chatbot says first, and the only choices it offers. */
public record ChatbotView(String greeting, List<String> choices) {
}
