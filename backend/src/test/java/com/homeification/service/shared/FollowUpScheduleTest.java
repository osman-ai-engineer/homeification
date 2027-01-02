package com.homeification.service.shared;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.homeification.service.customerservice.HappyService;
import com.homeification.service.customerservice.TicketService;
import com.homeification.service.operations.InstallationService;
import com.homeification.service.operations.OpenDayService;
import com.homeification.service.operations.TeamService;
import com.homeification.service.operations.TestingService;
import com.homeification.service.sales.SalesFollowUps;
import org.junit.jupiter.api.Test;

/** The follow-ups of every quarter of an hour. Nobody is there to see one fail, so the others must still run. */
class FollowUpScheduleTest {

    @Test
    void aFollowUpThatFailsHoldsUpNoneOfTheOthers() {
        SalesFollowUps sales = mock(SalesFollowUps.class);
        OpenDayService openDays = mock(OpenDayService.class);
        InstallationService installations = mock(InstallationService.class);
        TeamService team = mock(TeamService.class);
        TestingService testing = mock(TestingService.class);
        TicketService tickets = mock(TicketService.class);
        HappyService happy = mock(HappyService.class);
        doThrow(new IllegalStateException("made to fail")).when(openDays).keepOpen();
        doThrow(new IllegalStateException("made to fail")).when(sales).run();

        new FollowUpService(sales, openDays, installations, team, testing, tickets, happy).onSchedule();

        verify(installations).freeWhatWeKeptTooLong();
        verify(sales).run();
        verify(team).sayWhichTeamsAreLate();
        verify(team).tellWhoIsComing();
        verify(testing).followUp();
        verify(tickets).followUp();
        verify(happy).followUp();
    }
}
