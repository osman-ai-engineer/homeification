package com.homeification.model.technology;

/**
 * Where Maya's journey is now, for the "Follow Maya's journey" page. `step` is the journey's step, 0 to 9, `status`
 * says where it is and `waits` what happens next. `action` is what the page's button does: "role" opens the
 * demo account `next`, "clock" opens the demo controls with it, and "ask" goes to the chatbot, with no account.
 */
public record JourneyNow(int step, String status, String waits, String action, String next) {

    public static final String ROLE = "role";
    public static final String CLOCK = "clock";
    public static final String ASK = "ask";
}
