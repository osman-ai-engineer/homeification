package com.homeification.service.operations;

import com.homeification.config.ApiErrors.NotFound;
import com.homeification.config.ApiErrors.Refused;
import com.homeification.model.finance.SupplierBill;
import com.homeification.model.operations.Installation;
import com.homeification.model.operations.OperationsRequests.ArrivedLine;
import com.homeification.model.operations.Order;
import com.homeification.model.projects.Project;
import com.homeification.model.sales.RequestRow;
import com.homeification.model.sales.Seen;
import com.homeification.model.security.SignedInUser;
import com.homeification.repository.finance.SupplierBillRepository;
import com.homeification.repository.operations.OrderRepository;
import com.homeification.repository.operations.OrderRepository.Sold;
import com.homeification.repository.projects.ProjectRepository;
import com.homeification.repository.sales.NoteRepository;
import com.homeification.repository.sales.RequestRepository;
import com.homeification.service.product.PriceGuideService;
import com.homeification.service.sales.CallingService;
import com.homeification.service.security.CustomerAccountService;
import com.homeification.service.shared.StatusService;
import com.homeification.service.shared.Words;
import com.homeification.service.technology.CompanyClock;
import com.homeification.service.technology.EmailService;
import com.homeification.service.technology.HistoryService;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Supply Chain's orders. The project specialist asks for an order, and a supply chain role places it
 * from the lines of the quote the customer signed, plus one switch cover with a button for each room
 * with a sensor. Supply Chain ticks off what arrived. Only when everything has arrived is the request
 * "Smart devices arrived", and the project specialist schedules the installation.
 */
@Service
public class OrderService {

    public static final String SEE = "operations.orders.see";
    public static final String WORK = "operations.orders.work";

    private static final long HIGHEST_BILL_CENTS = 100_000_00;

    private final OrderRepository orders;
    private final SupplierBillRepository bills;
    private final ProjectRepository projects;
    private final RequestRepository requests;
    private final NoteRepository notes;
    private final CallingService calling;
    private final StatusService statuses;
    private final InstallationService installations;
    private final EmailService emails;
    private final CustomerAccountService accounts;
    private final HistoryService history;
    private final CompanyClock clock;

    public OrderService(OrderRepository orders, SupplierBillRepository bills, ProjectRepository projects,
            RequestRepository requests, NoteRepository notes, CallingService calling, StatusService statuses,
            InstallationService installations, EmailService emails, CustomerAccountService accounts,
            HistoryService history, CompanyClock clock) {
        this.orders = orders;
        this.bills = bills;
        this.projects = projects;
        this.requests = requests;
        this.notes = notes;
        this.calling = calling;
        this.statuses = statuses;
        this.installations = installations;
        this.emails = emails;
        this.accounts = accounts;
        this.history = history;
        this.clock = clock;
    }

    /**
     * What we order for a request: every smart device of the signed quote, and one switch cover with a button
     * for each room with a sensor, right after the sensors. The installation itself is our own work,
     * so it is not ordered.
     */
    public List<Order.Line> toOrder(long requestId) {
        List<Order.Line> lines = new ArrayList<>();
        for (Sold sold : orders.sold(requestId)) {
            if (PriceGuideService.INSTALLATION.equals(sold.pieceKey())) {
                continue;
            }
            lines.add(new Order.Line(null, sold.pieceKey(), sold.piece(), sold.howMany(), 0));
            if (PriceGuideService.SENSOR.equals(sold.pieceKey())) {
                lines.add(new Order.Line(null, Order.SWITCH_COVER, Order.SWITCH_COVER_NAME, sold.howMany(), 0));
            }
        }
        return lines;
    }

    /** Supply Chain's page: the orders to place, the ones we wait for, and the ones that arrived. */
    @Transactional(readOnly = true)
    public List<Order.Row> rows(SignedInUser reader) {
        boolean mayWork = reader.may(WORK);
        List<Order.Row> rows = new ArrayList<>();
        for (long requestId : orders.toPlace()) {
            RequestRow request = requests.byId(requestId).orElseThrow();
            if (!StatusService.SIGNED_AND_PAID.equals(request.status())) {
                continue;
            }
            Project.Saved project = projects.ofRequest(requestId).orElseThrow();
            rows.add(new Order.Row(requestId, request.customerId(), request.customer(), dayOf(requestId),
                    Order.TO_PLACE, project.orderAskedAt(), project.orderAskedBy(), null, null, null, toOrder(requestId),
                    null, null, new Seen(request.statusId(), request.calls()), mayWork));
        }
        for (Order.Saved order : orders.all()) {
            RequestRow request = requests.byId(order.requestId()).orElseThrow();
            boolean arrived = order.arrivedAt() != null;
            // An order of a request that was closed before it arrived is nobody's work any more.
            if (!arrived && StatusService.isOver(request.status())) {
                continue;
            }
            Optional<Project.Saved> project = projects.ofRequest(order.requestId());
            Optional<SupplierBill> bill = bills.ofOrder(order.id());
            rows.add(new Order.Row(order.requestId(), request.customerId(), request.customer(), dayOf(order.requestId()),
                    arrived ? Order.ARRIVED : Order.WAITING, project.map(Project.Saved::orderAskedAt).orElse(null),
                    project.map(Project.Saved::orderAskedBy).orElse(null), order.id(), order.orderedAt(),
                    order.arrivedAt(), orders.linesOf(order.id()), bill.map(SupplierBill::amountCents).orElse(null),
                    bill.map(SupplierBill::paidAt).orElse(null), null, mayWork && !arrived));
        }
        return rows;
    }

    private java.time.LocalDate dayOf(long requestId) {
        return installations.of(requestId).map(Installation.Saved::day).orElse(null);
    }

    /** The order of a request, for the project page, the record and the customer's page. */
    public Optional<Order.OnRecord> ofRequest(long requestId) {
        return orders.ofRequest(requestId).map(order -> {
            Optional<SupplierBill> bill = bills.ofOrder(order.id());
            return new Order.OnRecord(order.id(), order.orderedAt(), order.placedBy(), order.arrivedAt(),
                    orders.linesOf(order.id()), bill.map(SupplierBill::amountCents).orElse(null),
                    bill.map(SupplierBill::paidAt).orElse(null));
        });
    }

    /**
     * "Place the order". The request is held and must still be as the page showed it, so a double
     * click, or two people at once, never orders twice: the second finds the status "Ordered". The
     * supplier's bill goes to Finance with the amount typed here.
     */
    @Transactional
    public void place(SignedInUser by, long requestId, Seen seen, Long billCents) {
        RequestRow request = calling.held(requestId, seen, List.of(StatusService.SIGNED_AND_PAID));
        Project.Saved project = projects.ofRequest(requestId).filter(open -> open.closedAt() == null)
                .orElseThrow(() -> new Refused("No project specialist has taken this project yet."));
        if (project.orderAskedAt() == null) {
            throw new Refused("The project specialist hasn't asked for this order yet.");
        }
        if (orders.ofRequest(requestId).isPresent()) {
            throw new Refused("This order is placed already.");
        }
        if (by.personId() == null) {
            throw new Refused("Only someone who works here places an order.");
        }
        if (billCents == null || billCents < 1 || billCents > HIGHEST_BILL_CENTS) {
            throw new Refused("Type the amount of the supplier's bill, from $0.01 to "
                    + PriceGuideService.dollars(HIGHEST_BILL_CENTS) + ".");
        }
        List<Order.Line> lines = toOrder(requestId);
        if (lines.isEmpty()) {
            throw new Refused("This quote has no smart devices to order.");
        }
        OffsetDateTime now = clock.now();
        long orderId = orders.add(requestId, by.personId(), now);
        List<Sold> sold = orders.sold(requestId);
        int position = 0;
        for (Order.Line line : lines) {
            Integer pieceId = sold.stream().filter(each -> each.pieceKey().equals(line.pieceKey()))
                    .map(Sold::pieceId).findFirst().orElse(null);
            orders.line(orderId, ++position, pieceId, line.pieceKey(), line.piece(), line.howMany());
        }
        bills.add(orderId, billCents, now);
        statuses.set(requestId, StatusService.ORDERED, StatusService.SUPPLIER);
        notes.add(request.customerId(), "Ordered from the supplier: " + inWords(lines) + ".", by.personId(), now);
        history.record(by, "Placed the order: " + inWords(lines) + ". The supplier's bill is "
                + PriceGuideService.dollars(billCents), record(requestId));
    }

    /**
     * Ticks off how many of each smart device have arrived so far. Only when every smart device has arrived is the
     * request "Smart devices arrived", and then it waits for the project specialist to schedule the
     * installation.
     */
    @Transactional
    public void arrived(SignedInUser by, long orderId, List<ArrivedLine> counted) {
        Order.Saved order = orders.byId(orderId).orElseThrow(OrderService::noSuchOrder);
        if (!requests.hold(order.requestId())) {
            throw noSuchOrder();
        }
        order = orders.byId(orderId).orElseThrow(OrderService::noSuchOrder);
        RequestRow request = requests.byId(order.requestId()).orElseThrow();
        if (order.arrivedAt() != null) {
            throw new Refused("Everything of this order has arrived already.");
        }
        if (!StatusService.ORDERED.equals(request.status())) {
            throw new Refused(StatusService.isOver(request.status()) ? "This request is closed."
                    : "This can't be done while the status is \"" + request.status() + "\".");
        }
        List<Order.Line> lines = orders.linesOf(orderId);
        if (counted == null || counted.isEmpty()) {
            throw new Refused("Type how many of each smart device have arrived.");
        }
        for (ArrivedLine each : counted) {
            Order.Line line = lines.stream()
                    .filter(l -> each != null && each.lineId() != null && l.id().equals(each.lineId()))
                    .findFirst().orElseThrow(() -> new Refused("This order has no such line. Look at the page again."));
            if (each.arrived() == null || each.arrived() < 0 || each.arrived() > line.howMany()) {
                throw new Refused("We ordered " + line.howMany() + " of \"" + line.piece() + "\". Type a number from 0 to "
                        + line.howMany() + ".");
            }
            orders.arrived(line.id(), each.arrived());
        }
        lines = orders.linesOf(orderId);
        List<Order.Line> missing = lines.stream().filter(line -> line.arrived() < line.howMany()).toList();
        if (!missing.isEmpty()) {
            history.record(by, "Ticked off what arrived. Still missing: " + missing.stream()
                    .map(line -> (line.howMany() - line.arrived()) + " x " + line.piece())
                    .collect(Collectors.joining(", ")), record(order.requestId()));
            return;
        }
        OffsetDateTime now = clock.now();
        orders.allArrived(orderId, now);
        statuses.set(order.requestId(), StatusService.SMART_DEVICES_ARRIVED, StatusService.PROJECTS);
        notes.add(request.customerId(), "Every smart device of the order has arrived.", by.personId(), now);
        Optional<Installation.Saved> installation = installations.of(order.requestId());
        boolean dayStays = installation.isPresent() && !installation.get().mayMove();
        emails.send(request.customerId(), order.requestId(), "arrived", null, request.email(), request.firstName(),
                "Everything for your home has arrived",
                "Every smart device for your home has arrived." + (dayStays
                        ? " We'll see you on " + Words.day(installation.get().day()) + "."
                        : " Pick your new installation day on your page."),
                accounts.pageOf(request.customerId()).orElse(null));
        history.record(by, "Ticked off the last smart devices: everything arrived", record(order.requestId()));
    }

    private static String inWords(List<Order.Line> lines) {
        return lines.stream().map(line -> line.howMany() + " x " + line.piece()).collect(Collectors.joining(", "));
    }

    private static String record(long requestId) {
        return "Request " + requestId;
    }

    private static NotFound noSuchOrder() {
        return new NotFound("There is no order with this number.");
    }
}
