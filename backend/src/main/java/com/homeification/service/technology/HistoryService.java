package com.homeification.service.technology;

import com.homeification.model.security.SignedInUser;
import com.homeification.repository.technology.HistoryRepository;
import org.springframework.stereotype.Service;

/** Records who did what. Every page and message can then show which role did it. */
@Service
public class HistoryService {

    private final HistoryRepository history;

    public HistoryService(HistoryRepository history) {
        this.history = history;
    }

    public void record(SignedInUser user, String what, String record) {
        history.add(user.accountId(), user.name(), user.roleTitles(), what, record);
    }

    /** For things nobody signed in did, such as a failed sign-in. */
    public void recordUnknown(String who, String what, String record) {
        history.add(null, who, null, what, record);
    }
}
