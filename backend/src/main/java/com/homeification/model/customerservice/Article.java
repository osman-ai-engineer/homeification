package com.homeification.model.customerservice;

import java.time.LocalDate;
import java.util.List;

/** A help article, with its text as paragraphs. */
public record Article(String slug, String title, String category, String summary, List<String> body, LocalDate updatedOn) {
}
