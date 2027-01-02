package com.homeification.controller.technology;

import com.homeification.model.technology.JourneyNow;
import com.homeification.service.technology.JourneyNowService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** The strip on the "Follow Maya's journey" page. Anyone may read it: it is about the demo's made-up customer only. */
@RestController
public class JourneyController {

    private final JourneyNowService journey;

    public JourneyController(JourneyNowService journey) {
        this.journey = journey;
    }

    @GetMapping("/api/demo-journey")
    JourneyNow journey() {
        return journey.now();
    }
}
