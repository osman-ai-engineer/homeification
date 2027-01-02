package com.homeification.controller.technology;

import com.homeification.model.security.SignedInUser;
import com.homeification.model.technology.ClockView;
import com.homeification.model.technology.DemoState;
import com.homeification.model.technology.InstallationDayRequest;
import com.homeification.model.technology.MoveToDayRequest;
import com.homeification.model.technology.StartOverRequest;
import com.homeification.service.security.AccessService;
import com.homeification.service.technology.DayMove;
import com.homeification.service.technology.DayToMoveTo;
import com.homeification.service.technology.DemoStateService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The demo controls: the company's clock, and starting the demo over. */
@RestController
@RequestMapping("/api/technology")
public class DemoController {

    public static final String PERMISSION = "technology.demo.run";

    private final DemoStateService demo;
    private final AccessService access;
    private final DayMove move;

    public DemoController(DemoStateService demo, AccessService access, DayMove move) {
        this.move = move;
        this.demo = demo;
        this.access = access;
    }

    @GetMapping("/clock")
    ClockView clock(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "see the company's clock", null);
        return demo.clock();
    }

    @PostMapping("/clock/next-working-day")
    ClockView nextWorkingDay(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "move the company to the next working day", null);
        demo.moveToNextWorkingDay(user);
        return demo.clock();
    }

    /** Goes to the next installation day, one working day at a time. The body says which day the page showed. */
    @PostMapping("/clock/installation-day")
    ClockView installationDay(@Valid @RequestBody InstallationDayRequest request, @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "move the company to the next installation day", null);
        move.run(user, DayToMoveTo.INSTALLATION_DAY, request.day());
        return demo.clock();
    }

    /** Goes to the first working day after a finished home's free help ends, one working day at a time. */
    @PostMapping("/clock/end-of-free-help")
    ClockView endOfFreeHelp(@Valid @RequestBody MoveToDayRequest request, @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "move the company to the end of the free help", null);
        move.run(user, DayToMoveTo.END_OF_FREE_HELP, request.day());
        return demo.clock();
    }

    /** Goes to the first working day after a finished home's warranty ends, one working day at a time. */
    @PostMapping("/clock/end-of-warranty")
    ClockView endOfWarranty(@Valid @RequestBody MoveToDayRequest request, @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "move the company to the end of the warranty", null);
        move.run(user, DayToMoveTo.END_OF_WARRANTY, request.day());
        return demo.clock();
    }

    @GetMapping("/demo/states")
    List<DemoState> states(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "see the demo's states", null);
        return demo.states();
    }

    @PostMapping("/demo/start-over")
    ClockView startOver(@Valid @RequestBody(required = false) StartOverRequest request,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "start the demo over", null);
        demo.startOver(request == null ? null : request.state(), user);
        return demo.clock();
    }
}
