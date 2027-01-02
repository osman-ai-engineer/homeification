package com.homeification.model.customerservice;

/** One article in the list of the help center. */
public record ArticleSummary(String slug, String title, String category, String summary) {
}
