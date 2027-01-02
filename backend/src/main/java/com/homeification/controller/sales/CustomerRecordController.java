package com.homeification.controller.sales;

import com.homeification.config.ApiErrors.NotFound;
import com.homeification.controller.shared.Files;
import com.homeification.model.sales.CustomerRecord;
import com.homeification.service.sales.HomeCheckService;
import org.springframework.http.ResponseEntity;
import com.homeification.model.security.SignedInUser;
import com.homeification.service.sales.CustomerRecordService;
import com.homeification.service.security.AccessService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The customer's record, read by every department that works for customers. It says what the reader may do. */
@RestController
@RequestMapping("/api/customers")
public class CustomerRecordController {

    public static final String PERMISSION = "customers.record.read";

    private final CustomerRecordService records;
    private final AccessService access;

    private final HomeCheckService homeCheck;

    public CustomerRecordController(CustomerRecordService records, AccessService access, HomeCheckService homeCheck) {
        this.records = records;
        this.access = access;
        this.homeCheck = homeCheck;
    }

    /** A photo or a document on a customer's record, for the staff who may read that record. */
    @GetMapping("/{id}/files/{photoId}")
    ResponseEntity<byte[]> file(@PathVariable long id, @PathVariable long photoId,
            @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "open a file on a customer's record", "Customer " + id);
        return homeCheck.file(photoId).filter(file -> file.customerId() == id).map(Files::serve)
                .orElseThrow(() -> new NotFound("This customer has no file with this number."));
    }

    @GetMapping("/{id}/record")
    CustomerRecord record(@PathVariable long id, @AuthenticationPrincipal SignedInUser user) {
        access.need(user, PERMISSION, "read a customer's record", "Customer " + id);
        return records.of(id, user);
    }
}
