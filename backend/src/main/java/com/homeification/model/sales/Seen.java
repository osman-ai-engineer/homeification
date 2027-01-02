package com.homeification.model.sales;

/**
 * What the page showed when someone pressed a button: the status the request had, and how many calls.
 * If either has changed since, the request changed under them, and the backend refuses. That keeps a
 * double click, or two people at once, from doing the same thing twice.
 */
public record Seen(Long statusId, Integer calls) {
}
