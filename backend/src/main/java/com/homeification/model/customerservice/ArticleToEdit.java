package com.homeification.model.customerservice;

import java.time.LocalDate;

/** A help article as its editor sees it: the whole text in one piece, with the words it is found by. */
public record ArticleToEdit(int id, String slug, String title, String category, String summary, String body,
        String keywords, LocalDate updatedOn) {
}
