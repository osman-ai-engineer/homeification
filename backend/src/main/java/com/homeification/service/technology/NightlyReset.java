package com.homeification.service.technology;

import com.homeification.repository.security.SessionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * "The site goes back to a clean state every night." At the time in `homeification.nightly-reset-cron`
 * the demo starts over as brand new, and the sessions that ended or ran out are removed. The history
 * stays: it is never emptied.
 */
@Service
public class NightlyReset {

    private static final Logger log = LoggerFactory.getLogger(NightlyReset.class);

    private final DemoStateService demo;
    private final SessionRepository sessions;
    private final HistoryService history;

    public NightlyReset(DemoStateService demo, SessionRepository sessions, HistoryService history) {
        this.demo = demo;
        this.sessions = sessions;
        this.history = history;
    }

    /** Unless the setting says "-". A night that fails is logged, and the next night tries again. */
    @Scheduled(cron = "${homeification.nightly-reset-cron}", zone = "America/New_York")
    void onSchedule() {
        try {
            run();
        } catch (RuntimeException e) {
            log.error("The demo could not start over tonight", e);
        }
    }

    /** What the night does. Safe to run at any time, and twice. */
    public void run() {
        demo.startOver(DemoStateService.BRAND_NEW, null);
        int removed = sessions.removeEnded();
        history.recordUnknown("Homeification", "Started the demo over for the night, and removed "
                + removed + (removed == 1 ? " session that had ended" : " sessions that had ended"), DemoStateService.BRAND_NEW);
        log.info("The demo started over for the night; {} ended sessions removed", removed);
    }
}
