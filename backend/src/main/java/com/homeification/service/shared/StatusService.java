package com.homeification.service.shared;

import com.homeification.config.ApiErrors.Refused;
import com.homeification.model.shared.StatusRow;
import com.homeification.repository.operations.InstallationRepository;
import com.homeification.repository.projects.ProjectRepository;
import com.homeification.repository.sales.RequestRepository;
import com.homeification.repository.shared.StatusRepository;
import com.homeification.service.technology.CompanyClock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * The statuses of a request. Each department adds its own: a status is never changed, a new one is added.
 * "Status" says where the request is. "Waiting for" says who has to act next.
 */
@Service
public class StatusService {

    public static final String NEW = "New";
    public static final String CALLED_NO_ANSWER = "Called, no answer";
    public static final String CALL_AGREED = "Call agreed";
    public static final String REQUIREMENTS_CONFIRMED = "Requirements confirmed";
    public static final String WAITING_FOR_PHOTOS = "Waiting for photos";
    public static final String VISIT_REQUESTED = "Visit requested";
    public static final String VISIT_BOOKED = "Visit booked";
    public static final String PHOTOS_RECEIVED = "Photos received";
    public static final String QUOTE_SENT = "Quote sent";
    public static final String SIGNED_AND_PAID = "Signed and paid";
    public static final String ORDERED = "Ordered";
    /** Everything of the order is here. The project specialist schedules the installation, and Operations chooses the team. */
    public static final String SMART_DEVICES_ARRIVED = "Smart devices arrived";
    public static final String READY_TO_INSTALL = "Ready to install";
    public static final String INSTALLING = "Installing";
    public static final String TESTING = "Testing";
    /** The customer answered No to something on the test list. We go back, for free. */
    public static final String SOMETHING_TO_FIX = "Something to fix";
    public static final String FINISHED = "Finished";
    public static final String CLOSED = "Closed";

    /** Who we can wait for. A page shows the customer's first name in place of "The customer". */
    public static final String SALES = "Sales and Marketing";
    public static final String CUSTOMER = "The customer";
    public static final String OPERATIONS = "Operations";
    public static final String PROJECTS = "Project Management";
    public static final String SUPPLIER = "The supplier";
    public static final String CUSTOMER_SERVICE = "Customer Service";
    /** A page shows the customer's first name here too: "The day Maya picked". */
    public static final String PICKED_DAY = "The day the customer picked";

    /** Who a page says we wait for, with the customer's first name in place of "the customer". */
    public static String waitingFor(String waitingFor, String firstName) {
        if (CUSTOMER.equals(waitingFor)) {
            return firstName;
        }
        return PICKED_DAY.equals(waitingFor) ? "The day " + firstName + " picked" : waitingFor;
    }

    private final StatusRepository statuses;
    private final RequestRepository requests;
    private final InstallationRepository installations;
    private final ProjectRepository projects;
    private final CompanyClock clock;

    public StatusService(StatusRepository statuses, RequestRepository requests, InstallationRepository installations,
            ProjectRepository projects,
            CompanyClock clock) {
        this.projects = projects;
        this.statuses = statuses;
        this.requests = requests;
        this.installations = installations;
        this.clock = clock;
    }

    /** Adds a status, now. Who has it is whoever has the request at this moment. */
    public void set(long requestId, String status, String waitingFor) {
        if (CLOSED.equals(status)) {
            throw new IllegalArgumentException("Closed always has a reason: use close.");
        }
        statuses.add(requestId, status, clock.now(), requests.ownerOf(requestId).orElse(null),
                statuses.departmentOf(requestId).orElse(null), waitingFor, null);
    }

    /**
     * The handover to a department: nobody in particular has the request any more, the department
     * has it, and it waits for that department until one of its people takes it.
     */
    public void handOver(long requestId, String status, String department) {
        requests.giveToNobody(requestId);
        statuses.add(requestId, status, clock.now(), null, department, department, null);
    }

    /**
     * "Finished": the customer signed the test list. Operations hands the customer over to Customer
     * Service, and the request waits for nobody.
     */
    public void finish(long requestId) {
        requests.giveToNobody(requestId);
        statuses.add(requestId, FINISHED, clock.now(), null, CUSTOMER_SERVICE, null, null);
    }

    /** Closes a request. "Closed" always comes with a reason, so later we can count why people leave. */
    public void close(long requestId, String reason) {
        if (reason == null || reason.isBlank()) {
            throw new Refused("Closed always comes with a reason.");
        }
        // A closed request keeps no day: someone else can pick it.
        installations.free(requestId, clock.now());
        // Its project closes with it, and nobody is kept for an installation that will not happen.
        projects.close(requestId, clock.now());
        statuses.add(requestId, CLOSED, clock.now(), requests.ownerOf(requestId).orElse(null),
                statuses.departmentOf(requestId).orElse(null), null, reason.strip());
    }

    public static boolean isOver(String status) {
        return FINISHED.equals(status) || CLOSED.equals(status);
    }

    /** Every status of a request, oldest first, each with how long it lasted. */
    public List<StatusRow> of(long requestId) {
        List<StatusRow> rows = statuses.ofRequest(requestId);
        OffsetDateTime now = clock.now();
        List<StatusRow> timed = new ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            StatusRow row = rows.get(i);
            boolean last = i == rows.size() - 1;
            if (last && isOver(row.status())) {
                timed.add(row);
            } else {
                OffsetDateTime until = last ? now : rows.get(i + 1).since();
                timed.add(row.lasting(Math.max(0, Duration.between(row.since(), until).getSeconds())));
            }
        }
        return timed;
    }
}
