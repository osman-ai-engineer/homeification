package com.homeification.controller.technology;

import com.homeification.model.security.SignedInUser;
import com.homeification.model.technology.Email;
import com.homeification.service.security.AccessService;
import com.homeification.service.technology.EmailService;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The test inbox: every email the company "sent". Nothing ever leaves the computer. */
@RestController
@RequestMapping("/api/technology")
public class EmailController {

    public static final String PERMISSION = "technology.emails.read";

    private final EmailService emails;
    private final AccessService access;

    public EmailController(EmailService emails, AccessService access) {
        this.emails = emails;
        this.access = access;
    }

    @GetMapping("/emails")
    List<Email> emails(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "read the emails sent", null);
        return emails.newest();
    }
}
