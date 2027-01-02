package com.homeification.service.shared;

import com.homeification.service.customerservice.HappyService;
import com.homeification.service.customerservice.TicketService;
import com.homeification.service.operations.InstallationService;
import com.homeification.service.operations.TeamService;
import com.homeification.service.operations.TestingService;
import com.homeification.service.operations.OpenDayService;
import com.homeification.service.sales.SalesFollowUps;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * What the company does by itself when days pass: reminders, late notices, and closing what nobody
 * answered. Each department adds its own follow-ups here. They all ask the company's clock, and every
 * one is safe to run twice, so this runs when the clock moves to the next working day and also on a
 * schedule.
 */
@Service
public class FollowUpService {

    private static final Logger log = LoggerFactory.getLogger(FollowUpService.class);

    /** One follow-up. `name` finishes the log line "The follow-up … could not run". */
    private record FollowUp(String name, Runnable work) {
    }

    /** In the order they run. */
    private final List<FollowUp> all;

    public FollowUpService(SalesFollowUps sales, OpenDayService openDays, InstallationService installations,
            TeamService team, TestingService testing, TicketService tickets, HappyService happy) {
        this.all = List.of(
                new FollowUp("open days", openDays::keepOpen),
                new FollowUp("days kept too long", installations::freeWhatWeKeptTooLong),
                new FollowUp("sales", sales::run),
                new FollowUp("late teams", team::sayWhichTeamsAreLate),
                new FollowUp("who is coming", team::tellWhoIsComing),
                new FollowUp("testing and last payments", testing::followUp),
                new FollowUp("tickets", tickets::followUp),
                new FollowUp("are you happy", happy::followUp));
    }

    /** All of them as one piece of work, when the company's clock moves. */
    @Transactional
    public void run() {
        all.forEach(each -> each.work().run());
    }

    /**
     * Every quarter of an hour, unless the setting says "-". Each one is saved on its own, so one that
     * fails holds up none of the others. It is tried again the next time.
     */
    @Scheduled(cron = "${homeification.follow-ups-cron}")
    void onSchedule() {
        for (FollowUp each : all) {
            try {
                each.work().run();
            } catch (RuntimeException e) {
                log.error("The follow-up \"{}\" could not run this time", each.name(), e);
            }
        }
    }
}
