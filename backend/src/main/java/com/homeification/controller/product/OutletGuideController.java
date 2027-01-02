package com.homeification.controller.product;

import com.homeification.model.product.MachineRequest;
import com.homeification.model.product.OutletGuide;
import com.homeification.model.security.SignedInUser;
import com.homeification.service.product.OutletGuideService;
import com.homeification.service.security.AccessService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Product and Services' outlet guide. Sales and Marketing reads it; only Product and Services changes it. */
@RestController
@RequestMapping("/api/product/outlet-guide")
public class OutletGuideController {

    public static final String READ = "product.outlet-guide.read";
    public static final String EDIT = "product.outlet-guide.edit";
    private static final String RECORD = "Outlet guide";

    private final OutletGuideService guide;
    private final AccessService access;

    public OutletGuideController(OutletGuideService guide, AccessService access) {
        this.guide = guide;
        this.access = access;
    }

    @GetMapping
    OutletGuide guide(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, READ, "read the outlet guide", RECORD);
        return guide.guide();
    }

    @PostMapping
    OutletGuide add(@Valid @RequestBody MachineRequest body, @AuthenticationPrincipal SignedInUser user) {
        access.need(user, EDIT, "add to the outlet guide", RECORD);
        guide.add(user, body.name(), body.behaviour());
        return guide.guide();
    }

    @PostMapping("/{id}")
    OutletGuide change(@PathVariable int id, @Valid @RequestBody MachineRequest body,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, EDIT, "change the outlet guide", RECORD);
        guide.change(user, id, body.name(), body.behaviour());
        return guide.guide();
    }

    @DeleteMapping("/{id}")
    OutletGuide remove(@PathVariable int id, @AuthenticationPrincipal SignedInUser user) {
        access.need(user, EDIT, "take a machine out of the outlet guide", RECORD);
        guide.remove(user, id);
        return guide.guide();
    }
}
