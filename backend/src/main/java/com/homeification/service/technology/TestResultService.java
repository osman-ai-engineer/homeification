package com.homeification.service.technology;

import com.homeification.config.ApiErrors;
import com.homeification.model.security.SignedInUser;
import com.homeification.model.technology.TestResult;
import com.homeification.repository.technology.TestResultRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The results of the test runs: "every step of Maya's journey and every 'what if' is tested
 * automatically before a new version goes live". A run adds one row when it is over, and the page
 * shows the newest first. A result is never changed.
 */
@Service
public class TestResultService {

    public static final String READ = "technology.test-results.read";
    public static final String ADD = "technology.test-results.add";

    /** The three kinds of tests the project has. */
    public static final List<String> SUITES = List.of("Backend", "Pages", "Browser");

    private static final int SHOWN = 100;

    private final TestResultRepository results;
    private final HistoryService history;

    public TestResultService(TestResultRepository results, HistoryService history) {
        this.results = results;
        this.history = history;
    }

    public List<TestResult> newest() {
        return results.newest(SHOWN);
    }

    @Transactional
    public List<TestResult> add(SignedInUser by, TestResult.Entry entry) {
        String suite = entry.suite().strip();
        if (!SUITES.contains(suite)) {
            throw new ApiErrors.Refused("Say which tests ran: Backend, Pages or Browser.");
        }
        if (entry.passed() + entry.failed() == 0) {
            throw new ApiErrors.Refused("A run with no tests is not a result.");
        }
        long id = results.add(suite, entry.version().strip(), entry.passed(), entry.failed());
        history.record(by, "Added the result of a test run: " + suite + ", " + entry.passed() + " passed, "
                + entry.failed() + " failed", "Test result " + id);
        return newest();
    }
}
