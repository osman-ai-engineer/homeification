package com.homeification.service.technology;

import com.homeification.model.customerservice.Ticket;
import com.homeification.model.operations.Installation;
import com.homeification.model.operations.Testing;
import com.homeification.model.projects.Project;
import com.homeification.model.sales.RequestRow;
import com.homeification.model.security.SignedInUser;
import com.homeification.model.technology.JourneyNow;
import com.homeification.repository.customerservice.HappyRepository;
import com.homeification.repository.customerservice.TicketRepository;
import com.homeification.repository.operations.InstallationRepository;
import com.homeification.repository.operations.TestingRepository;
import com.homeification.repository.operations.VisitRepository;
import com.homeification.repository.projects.ProjectRepository;
import com.homeification.repository.sales.RequestRepository;
import com.homeification.service.customerservice.HappyService;
import com.homeification.service.sales.SalesToDo;
import com.homeification.service.security.SessionService;
import com.homeification.service.shared.StatusService;
import com.homeification.service.shared.Words;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Follows one customer, Maya, through the journey's steps 0 to 9, and says which role acts next.
 * It reads what the departments wrote and decides nothing. The "Follow Maya's journey" page is open to anyone, so
 * it only ever tells about the demo's own customer, and never what somebody wrote.
 */
@Service
public class JourneyNowService {

    private static final String MAYA = "maya";
    private static final String SALES_SPECIALIST = "sales-specialist";
    private static final String SALES_MANAGER = "sales-manager";
    private static final String PROJECT_SPECIALIST = "project-specialist";
    private static final String SUPPLY_CHAIN = "supply-chain-specialist";
    private static final String INSTALLATION_MANAGER = "installation-manager";
    private static final String INSTALLATION_SPECIALIST = "installation-specialist";
    private static final String SUPPORT_SPECIALIST = "customer-support-specialist";
    private static final String CHIEF = "ceo";
    /** The cyber security specialist, who may move the company's clock. */
    private static final String ADMIN = "admin";

    private final SessionService sessions;
    private final RequestRepository requests;
    private final SalesToDo sales;
    private final VisitRepository visits;
    private final ProjectRepository projects;
    private final InstallationRepository installations;
    private final TestingRepository testing;
    private final TicketRepository tickets;
    private final HappyRepository happy;
    private final HappyService asking;
    private final CompanyClock clock;

    public JourneyNowService(SessionService sessions, RequestRepository requests, SalesToDo sales, VisitRepository visits,
            ProjectRepository projects, InstallationRepository installations, TestingRepository testing,
            TicketRepository tickets, HappyRepository happy, HappyService asking, CompanyClock clock) {
        this.sessions = sessions;
        this.requests = requests;
        this.sales = sales;
        this.visits = visits;
        this.projects = projects;
        this.installations = installations;
        this.testing = testing;
        this.tickets = tickets;
        this.happy = happy;
        this.asking = asking;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public JourneyNow now() {
        return sessions.demoUser(MAYA).map(SignedInUser::customerId)
                .flatMap(requests::newestOf)
                .map(this::of)
                .orElseGet(() -> new JourneyNow(0, "Nobody has asked for anything yet",
                        "Maya finds Homeification, and asks the chatbot for help.", JourneyNow.ASK, null));
    }

    private JourneyNow of(RequestRow request) {
        String status = request.status();
        switch (status) {
            case StatusService.NEW, StatusService.REQUIREMENTS_CONFIRMED, StatusService.CALLED_NO_ANSWER,
                    StatusService.CALL_AGREED -> {
                if (sales.of(request).ours()) {
                    return role(3, status, StatusService.REQUIREMENTS_CONFIRMED.equals(status)
                            ? "A sales specialist emails Maya what she needs for the home check."
                            : "A sales specialist calls Maya.", SALES_SPECIALIST);
                }
                return StatusService.CALL_AGREED.equals(status)
                        ? clock(3, status, "The call is agreed for " + Words.when(request.callAt()) + ".")
                        : role(3, status, "Maya answers our email, and says when we can call.", MAYA);
            }
            case StatusService.WAITING_FOR_PHOTOS -> {
                return role(4, status, "Maya checks her home, and sends her list and photos.", MAYA);
            }
            case StatusService.VISIT_REQUESTED -> {
                return role(4, status, "Maya picks a day for the visit.", MAYA);
            }
            case StatusService.VISIT_BOOKED -> {
                LocalDate day = visits.booked(request.id()).map(VisitRepository.Saved::day).orElse(clock.today());
                return onTheDay(4, status, "The visit", day, "An installation specialist visits Maya's home.");
            }
            case StatusService.PHOTOS_RECEIVED -> {
                return request.quoteWaitingCents() != null
                        ? role(4, status, "The sales manager checks the price.", SALES_MANAGER)
                        : role(4, status, "A sales specialist goes through the list, and sends the price.", SALES_SPECIALIST);
            }
            case StatusService.QUOTE_SENT -> {
                if (request.quoteWaitingCents() != null) {
                    return role(4, status, "The sales manager checks the new price.", SALES_MANAGER);
                }
                return sales.of(request).ours()
                        ? role(4, status, "Maya's price needs a sales specialist.", SALES_SPECIALIST)
                        : role(5, status, "Maya reads her price, picks a day, signs and pays half.", MAYA);
            }
            case StatusService.SIGNED_AND_PAID, StatusService.ORDERED, StatusService.SMART_DEVICES_ARRIVED,
                    StatusService.READY_TO_INSTALL -> {
                return beforeInstalling(request);
            }
            case StatusService.INSTALLING -> {
                return role(6, status, "An installation specialist installs every smart device in Maya's home.", INSTALLATION_SPECIALIST);
            }
            case StatusService.TESTING -> {
                return role(7, status, "Maya tries everything on her list.", MAYA);
            }
            case StatusService.SOMETHING_TO_FIX -> {
                return fix(7, status, request.id());
            }
            case StatusService.FINISHED -> {
                return afterwards(request);
            }
            default -> {
                return new JourneyNow(2, status, "This request is over. Maya can ask again.", JourneyNow.ASK, null);
            }
        }
    }

    private JourneyNow beforeInstalling(RequestRow request) {
        String status = request.status();
        Optional<Project.Saved> project = projects.ofRequest(request.id());
        Optional<Installation.Saved> installation = installations.newest(request.id());
        if (installation.isPresent() && installation.get().mayMove()) {
            return role(6, status, "Maya picks a new day for her installation.", MAYA);
        }
        if (project.isEmpty()) {
            return role(6, status, "A project specialist takes Maya's project.", PROJECT_SPECIALIST);
        }
        if (StatusService.SIGNED_AND_PAID.equals(status)) {
            return project.get().orderAskedAt() == null
                    ? role(6, status, "A project specialist orders the smart devices.", PROJECT_SPECIALIST)
                    : role(6, status, "A supply chain specialist orders the smart devices.", SUPPLY_CHAIN);
        }
        if (StatusService.ORDERED.equals(status)) {
            return role(6, status, "A supply chain specialist marks what has arrived.", SUPPLY_CHAIN);
        }
        if (StatusService.SMART_DEVICES_ARRIVED.equals(status) && project.get().teamAskedAt() == null) {
            return role(6, status, "A project specialist schedules the installation.", PROJECT_SPECIALIST);
        }
        boolean hasTeam = projects.team(project.get().id()).stream().filter(member -> member.day() != null).count() >= 2;
        if (!hasTeam) {
            return role(6, status, "The installation manager chooses the team.", INSTALLATION_MANAGER);
        }
        LocalDate day = installation.map(Installation.Saved::day).orElse(clock.today());
        return onTheDay(6, status, "The installation", day, "The installation specialist starts in Maya's home.");
    }

    /** A fix is planned first, on a call with Maya. Then we go back on that day. */
    private JourneyNow fix(int step, String status, long requestId) {
        Optional<Testing.Fix> open = testing.fixes(requestId).stream().filter(each -> each.doneAt() == null).findFirst();
        LocalDate day = open.map(Testing.Fix::day).orElse(null);
        return day == null
                ? role(step, status, "An installation specialist calls Maya, and plans the fix.", INSTALLATION_SPECIALIST)
                : onTheDay(step, status, "The fix", day, "An installation specialist fixes it, for free.");
    }

    /** After the home is finished: a ticket if Maya has one, then our question whether she is happy. */
    private JourneyNow afterwards(RequestRow request) {
        String finished = StatusService.FINISHED;
        List<Ticket.Saved> hers = tickets.ofCustomer(request.customerId());
        Optional<Ticket.Saved> open = hers.stream().filter(Ticket.Saved::open).findFirst();
        if (open.isPresent()) {
            String waitingFor = open.get().waitingFor();
            String status = finished + ", with an open ticket";
            if (StatusService.OPERATIONS.equals(waitingFor)) {
                return fix(8, status, request.id());
            }
            return StatusService.CUSTOMER.equals(waitingFor)
                    ? role(8, status, "Maya reads our answer, and says whether it solved it.", MAYA)
                    : role(8, status, "A customer support specialist answers Maya.", SUPPORT_SPECIALIST);
        }
        if (happy.ofRequest(request.id()).isPresent()) {
            return role(9, finished, "Maya said how it went. The chief executive officer sees the results.", CHIEF);
        }
        if (asking.wasAsked(request.id())) {
            return role(9, finished, "We asked Maya if she is happy with her home. She answers.", MAYA);
        }
        if (hers.isEmpty()) {
            return role(8, finished, "Everything works. When something annoys Maya, she asks for help.", MAYA);
        }
        LocalDate until = happy.finished().stream().filter(home -> home.requestId() == request.id())
                .map(HappyRepository.Finished::freeHelpUntil).findFirst().orElse(clock.today());
        return clock(9, finished, "Maya's free help ends on " + Words.day(until)
                + ". On the next working day we ask if she is happy.");
    }

    /** Something that waits for its day: the clock first, and on the day the installation specialist. */
    private JourneyNow onTheDay(int step, String status, String what, LocalDate day, String then) {
        LocalDate today = clock.today();
        return day.isAfter(today)
                ? clock(step, status, what + " is on " + Words.day(day) + ". Today is " + Words.day(today) + ".")
                : role(step, status, then, INSTALLATION_SPECIALIST);
    }

    private static JourneyNow role(int step, String status, String waits, String key) {
        return new JourneyNow(step, status, waits, JourneyNow.ROLE, key);
    }

    private static JourneyNow clock(int step, String status, String waits) {
        return new JourneyNow(step, status, waits, JourneyNow.CLOCK, ADMIN);
    }
}
