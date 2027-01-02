package com.homeification.model.sales;

/** What happens next on a request: what, whether it is ours to do now, and whether it is late. */
public record ToDo(String what, boolean ours, boolean late) {
}
