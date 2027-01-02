package com.homeification.controller.technology;

import com.homeification.model.security.SignedInUser;
import com.homeification.model.technology.TestResult;
import com.homeification.service.security.AccessService;
import com.homeification.service.technology.TestResultService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Technology's "Test results": the runs of the tests, newest first. */
@RestController
@RequestMapping("/api/technology/test-results")
public class TestResultController {

    private final TestResultService results;
    private final AccessService access;

    public TestResultController(TestResultService results, AccessService access) {
        this.results = results;
        this.access = access;
    }

    @GetMapping
    List<TestResult> newest(@AuthenticationPrincipal SignedInUser user) {
        access.need(user, TestResultService.READ, "read the test results", null);
        return results.newest();
    }

    @PostMapping
    List<TestResult> add(@Valid @RequestBody TestResult.Entry entry, @AuthenticationPrincipal SignedInUser user) {
        access.need(user, TestResultService.ADD, "add the result of a test run", null);
        return results.add(user, entry);
    }
}
