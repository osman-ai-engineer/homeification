package com.homeification.model.product;

import java.util.List;

/** "Check your home yourself": the steps of the home check, in order. Anyone can read it. */
public record HomeCheckGuide(List<Step> steps) {

    public record Step(int id, int position, String whatToDo, String whatToPhotograph) {
    }
}
