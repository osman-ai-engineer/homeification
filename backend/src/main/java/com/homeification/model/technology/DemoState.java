package com.homeification.model.technology;

/**
 * A point the demo can start in. `step` is the step of Maya's journey the company is at then, 0 to 9,
 * the same as on the strip of the "Follow Maya's journey" page. The busy week isn't on her journey: `null`.
 */
public record DemoState(String key, Integer step, String name, String day) {
}
