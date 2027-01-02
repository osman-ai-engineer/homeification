package com.homeification.service.technology;

import com.homeification.model.operations.Job;
import com.homeification.model.operations.OperationsRequests.ArrivedLine;
import com.homeification.model.operations.OperationsRequests.PieceEntry;
import com.homeification.model.operations.OperationsRequests.SignList;
import com.homeification.model.operations.OperationsRequests.TestAnswer;
import com.homeification.model.operations.Order;
import com.homeification.model.operations.Testing;
import com.homeification.model.sales.HomeCheck.CheckRoom;
import com.homeification.model.sales.Quote;
import com.homeification.model.sales.SalesRequests.Confirm;
import com.homeification.model.sales.SalesRequests.ElectricianRoom;
import com.homeification.model.sales.SalesRequests.QuoteLineEntry;
import com.homeification.model.sales.SalesRequests.RoomEntry;
import com.homeification.model.sales.SalesRequests.Sign;
import com.homeification.model.sales.SalesRequests.WantLine;
import com.homeification.model.sales.SalesRequests.WriteQuote;
import com.homeification.model.security.SignedInUser;
import com.homeification.repository.people.CompanyRepository;
import com.homeification.service.customerservice.ChatbotService;
import com.homeification.service.finance.PaymentService;
import com.homeification.service.finance.SupplierBillService;
import com.homeification.service.operations.InstallingService;
import com.homeification.service.operations.OrderService;
import com.homeification.service.operations.TeamService;
import com.homeification.service.operations.TestingService;
import com.homeification.service.product.PriceGuideService;
import com.homeification.service.projects.ProjectService;
import com.homeification.service.sales.AskingService;
import com.homeification.service.sales.CallingService;
import com.homeification.service.sales.HomeCheckService;
import com.homeification.service.sales.QuoteService;
import com.homeification.service.sales.RequestService;
import com.homeification.service.sales.SigningService;
import com.homeification.service.security.SessionService;
import com.homeification.service.shared.FollowUpService;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * The demo state "a-busy-week": Friday, March 5, 2027, with fifteen customers at different steps.
 * "One happy customer doesn't show that the company works", so the results need more than Maya.
 * Maya's whole journey is here, and fourteen invented customers beside her: some new, some with a
 * price, some signed, some finished, and some closed, each for another reason.
 *
 * Nothing is loaded as rows. Everything that happens is put in the order of its time, and played with
 * the same services the pages use, with the clock at that moment, and the company's follow-ups run
 * every working morning. So every row fits the code.
 */
@Service
public class BusyWeek {

    public static final String STATE = "a-busy-week";

    /** The state ends here: Friday afternoon, when the chief executive officer reads the week's results. */
    private static final ZonedDateTime TODAY = at(3, 5, 16, 0);

    private static final String DANA = "dana.brooks@homeification.example";

    /** A small made-up photo of a wall outlet, as every list needs one. */
    private static final String PHOTO = "kitchen-outlet.png";

    /** One room of an invented home: its name, its outlets and lights, and what is plugged in and controlled. */
    private record Room(String name, boolean outside, int outlets, int lights, String pluggedIn, String toControl) {
    }

    private static final List<Room> APARTMENT = List.of(
            new Room("Bedroom", false, 4, 2, "Lamp, fan", "Lamp, fan"),
            new Room("Living room", false, 5, 3, "TV, lamp, Wi-Fi router", "TV, lamp"),
            new Room("Kitchen", false, 4, 2, "Fridge, coffee machine", "Coffee machine"),
            new Room("Bathroom", false, 2, 2, "", ""));

    private static final List<Room> TOWNHOUSE = List.of(
            new Room("Bedroom 1", false, 4, 3, "TV, lamp", "TV, lamp"),
            new Room("Bedroom 2", false, 4, 2, "Lamp", "Lamp"),
            new Room("Living room", false, 6, 4, "TV, two lamps, Wi-Fi router", "TV, left lamp, right lamp"),
            new Room("Kitchen", false, 5, 3, "Fridge, coffee machine, radio", "Coffee machine, radio"),
            new Room("Bathroom", false, 2, 2, "", ""),
            new Room("Patio", true, 2, 1, "String lights", "String lights"));

    /** An invented customer, with the numbers the replay learns on the way. */
    private static final class Customer {
        private final String firstName;
        private final String lastName;
        private final String phone;
        private final String zipCode;
        private final int choice;
        private final List<Room> home;
        private final String kind;
        private final String heardFrom;
        private long id;
        private long request;

        private Customer(String firstName, String lastName, String phone, String zipCode, int choice, List<Room> home,
                String kind, String heardFrom) {
            this.firstName = firstName;
            this.lastName = lastName;
            this.phone = phone;
            this.zipCode = zipCode;
            this.choice = choice;
            this.home = home;
            this.kind = kind;
            this.heardFrom = heardFrom;
        }

        private String name() {
            return firstName + " " + lastName;
        }

        private String email() {
            return (firstName + "." + lastName).toLowerCase(java.util.Locale.ROOT) + "@example.com";
        }
    }

    /** One thing that happens, at one moment. */
    private record Event(ZonedDateTime at, int order, Runnable what) {
    }

    private final MayasJourney maya;
    private final ChatbotService chatbot;
    private final CallingService calling;
    private final RequestService requests;
    private final SessionService sessions;
    private final CompanyRepository company;
    private final FollowUpService followUps;
    private final CompanyClock clock;
    private final HomeCheckService homeCheck;
    private final QuoteService quotes;
    private final SigningService signing;
    private final ProjectService projects;
    private final OrderService orders;
    private final SupplierBillService bills;
    private final PaymentService payments;
    private final TeamService team;
    private final InstallingService installing;
    private final TestingService testing;
    private final Path seed;

    private final List<Event> events = new ArrayList<>();

    public BusyWeek(MayasJourney maya, ChatbotService chatbot, CallingService calling, RequestService requests,
            SessionService sessions, CompanyRepository company, FollowUpService followUps, CompanyClock clock,
            HomeCheckService homeCheck, QuoteService quotes, SigningService signing, ProjectService projects,
            OrderService orders, SupplierBillService bills, PaymentService payments, TeamService team,
            InstallingService installing, TestingService testing,
            @Value("${homeification.database-dir}") String databaseDir) {
        this.maya = maya;
        this.chatbot = chatbot;
        this.calling = calling;
        this.requests = requests;
        this.sessions = sessions;
        this.company = company;
        this.followUps = followUps;
        this.clock = clock;
        this.homeCheck = homeCheck;
        this.quotes = quotes;
        this.signing = signing;
        this.projects = projects;
        this.orders = orders;
        this.bills = bills;
        this.payments = payments;
        this.team = team;
        this.installing = installing;
        this.testing = testing;
        this.seed = Path.of(databaseDir, "seed");
    }

    /** Plays the eight weeks from an empty company, and leaves the clock on Friday, March 5, at 4:00 pm. */
    public synchronized void play() {
        events.clear();
        mayasJourney();
        everyWorkingMorning();

        // Three homes finished: one last week, and two this week. Dana installs each of them.
        finished(new Customer("Daniel", "Kowalczyk", "717-555-0104", "17602", 0, TOWNHOUSE,
                "A townhouse with two bedrooms", "A neighbor"), LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 24), "birch.dunmore");
        finished(new Customer("Tomasz", "Zielinski", "717-555-0102", "17101", 2, APARTMENT,
                "An apartment with one bedroom", "Billboard"), LocalDate.of(2027, 2, 8), LocalDate.of(2027, 3, 2), "briar.eastfield");
        finished(new Customer("Zuri", "Adebayo", "717-555-0103", "17201", 1, TOWNHOUSE,
                "A townhouse with two bedrooms", "From Maya"), LocalDate.of(2027, 2, 10), LocalDate.of(2027, 3, 4), "cedar.fairweather");

        // Signed last week: every smart device has arrived, and the team is chosen for Tuesday, March 9.
        Customer lucas = new Customer("Lucas", "Ferreira", "717-555-0105", "17011", 0, APARTMENT,
                "An apartment with one bedroom", "Website");
        asks(lucas, at(2, 15, 18, 20));
        talks(lucas, at(2, 16, 10, 0));
        sendsTheList(lucas, at(2, 17, 20, 15));
        getsAPrice(lucas, at(2, 18, 11, 30));
        signs(lucas, at(2, 25, 19, 45), LocalDate.of(2027, 3, 9));
        isOrdered(lucas, at(2, 26, 9, 15), 420_00);
        billIsPaid(lucas, at(2, 26, 14, 0));
        everythingArrives(lucas, at(3, 3, 11, 0));
        teamIsChosen(lucas, at(3, 3, 13, 30), "clove.greenhollow");

        // Signed this week: ordered on Thursday, and waiting for the supplier.
        Customer aiko = new Customer("Aiko", "Nakamura", "717-555-0106", "17013", 0, TOWNHOUSE,
                "A townhouse with two bedrooms", "A friend");
        asks(aiko, at(2, 22, 12, 40));
        talks(aiko, at(2, 23, 14, 0));
        sendsTheList(aiko, at(3, 1, 21, 0));
        getsAPrice(aiko, at(3, 2, 10, 0));
        signs(aiko, at(3, 3, 20, 0), LocalDate.of(2027, 3, 16));
        isOrdered(aiko, at(3, 4, 9, 30), 780_00);
        billIsPaid(aiko, at(3, 4, 14, 0));

        // A price sent this week, and one sent last week that still waits for an answer.
        Customer hannah = new Customer("Hannah", "Schmidt", "717-555-0107", "17050", 1, APARTMENT,
                "An apartment with one bedroom", "Billboard");
        asks(hannah, at(2, 24, 9, 30));
        talks(hannah, at(2, 25, 11, 0));
        sendsTheList(hannah, at(3, 1, 19, 30));
        getsAPrice(hannah, at(3, 2, 15, 0));

        Customer mateo = new Customer("Mateo", "Alvarez", "717-555-0108", "17111", 0, TOWNHOUSE,
                "A townhouse with two bedrooms", "Website");
        asks(mateo, at(2, 17, 16, 5));
        talks(mateo, at(2, 18, 9, 30));
        sendsTheList(mateo, at(2, 22, 20, 0));
        getsAPrice(mateo, at(2, 23, 13, 0));

        // New this week: one from this morning, one we couldn't reach, and one with a time for the call.
        Customer chloe = new Customer("Chloe", "Dubois", "717-555-0109", "17011", 0, APARTMENT, null, null);
        asks(chloe, at(3, 5, 8, 30));

        Customer ravi = new Customer("Ravi", "Menon", "717-555-0110", "17036", 1, APARTMENT, null, null);
        asks(ravi, at(3, 4, 17, 10));
        then(at(3, 5, 10, 0), () -> {
            calling.take(priya(), ravi.request, calling.seen(ravi.request));
            calling.noAnswer(priya(), ravi.request, calling.seen(ravi.request));
        });

        Customer sofia = new Customer("Sofia", "Rossi", "717-555-0111", "17402", 2, APARTMENT, null, null);
        asks(sofia, at(3, 3, 13, 15));
        then(at(3, 4, 9, 40), () -> {
            calling.take(priya(), sofia.request, calling.seen(sofia.request));
            calling.noAnswer(priya(), sofia.request, calling.seen(sofia.request));
        });
        then(at(3, 4, 15, 20), () -> calling.agreeTime(priya(), sofia.request, calling.seen(sofia.request),
                "Monday, after work", "2027-03-08T17:30"));

        // Closed, each for another reason. "Closed" always has a reason, so we can count why people leave.
        // Nobody answered for thirty days: the company closes it by itself on Monday morning.
        Customer olga = new Customer("Olga", "Novak", "717-555-0112", "17110", 2, APARTMENT, null, null);
        asks(olga, at(1, 28, 11, 0));
        then(at(1, 29, 10, 0), () -> {
            calling.take(priya(), olga.request, calling.seen(olga.request));
            calling.noAnswer(priya(), olga.request, calling.seen(olga.request));
        });

        // Said no to the price, in his own words.
        Customer noah = new Customer("Noah", "Williams", "717-555-0113", "17404", 0, TOWNHOUSE,
                "A townhouse with two bedrooms", "Billboard");
        asks(noah, at(2, 16, 10, 10));
        talks(noah, at(2, 17, 11, 0));
        sendsTheList(noah, at(2, 18, 21, 10));
        getsAPrice(noah, at(2, 19, 10, 30));
        then(at(3, 1, 18, 30), () -> quotes.sayNo(user(noah), noah.request, "It's more than we can spend this year."));

        // Signed, then cancelled a week before the day: the refund policy gives the first payment back.
        Customer fatima = new Customer("Fatima", "Rahman", "717-555-0114", "17325", 0, APARTMENT,
                "An apartment with one bedroom", "A friend");
        asks(fatima, at(2, 18, 9, 0));
        talks(fatima, at(2, 19, 9, 30));
        sendsTheList(fatima, at(2, 19, 20, 0));
        getsAPrice(fatima, at(2, 22, 10, 0));
        signs(fatima, at(2, 23, 20, 30), LocalDate.of(2027, 3, 10));
        then(at(3, 2, 8, 15), () -> signing.cancel(user(fatima), fatima.request, true));
        then(at(3, 3, 10, 0), () -> payments.refunds(amara()).stream()
                .filter(refund -> refund.requestId() == fatima.request && refund.paidAt() == null)
                .forEach(refund -> payments.payRefund(amara(), refund.id())));

        // Changed his mind on the first call: closed by the sales specialist, with what he said.
        Customer liam = new Customer("Liam", "Connor", "717-555-0115", "17257", 2, APARTMENT, null, null);
        asks(liam, at(2, 22, 15, 0));
        then(at(2, 23, 10, 20), () -> {
            calling.take(priya(), liam.request, calling.seen(liam.request));
            calling.close(priya(), liam.request, calling.seen(liam.request), CallingService.CHANGED_THEIR_MIND,
                    "We decided to wait until next year.");
        });

        events.sort(Comparator.comparing(Event::at).thenComparingInt(Event::order));
        for (Event event : List.copyOf(events)) {
            event.what().run();
        }
        events.clear();
        clock.setTo(TODAY);
        followUps.run();
    }

    // ------------------------------------------------------------------ Maya, and the company by itself

    /** Maya's journey, step by step, each at the moment it starts. */
    private void mayasJourney() {
        events.add(new Event(at(1, 12, 19, 42), events.size(), maya::sheAsks));
        events.add(new Event(at(1, 13, 10, 15), events.size(), maya::weCall));
        events.add(new Event(at(1, 14, 21, 30), events.size(), maya::sheSendsHerList));
        events.add(new Event(at(1, 15, 10, 30), events.size(), maya::weSendThePrice));
        events.add(new Event(at(1, 15, 21, 20), events.size(), maya::sheSaysYes));
        events.add(new Event(at(1, 18, 8, 45), events.size(), maya::weOrder));
        events.add(new Event(at(1, 18, 11, 0), events.size(), maya::everythingArrives));
        events.add(new Event(at(1, 25, 9, 0), events.size(), maya::weArrive));
        events.add(new Event(at(1, 26, 9, 15), events.size(), maya::weInstall));
        events.add(new Event(at(1, 26, 22, 0), events.size(), maya::sheFindsSomething));
        events.add(new Event(at(1, 27, 9, 30), events.size(), maya::weFixIt));
        events.add(new Event(at(1, 28, 21, 30), events.size(), maya::sheSignsAndPays));
        events.add(new Event(at(2, 9, 20, 40), events.size(), maya::sheNeedsHelp));
        events.add(new Event(at(2, 10, 9, 5), events.size(), maya::weAnswerAndSheSaysItWorks));
        events.add(new Event(at(3, 1, 9, 0), events.size(), maya::weAskAndSheAnswers));
    }

    /** The reminders, the email the day before an installation, and closing what nobody answered. */
    private void everyWorkingMorning() {
        for (LocalDate day = LocalDate.of(2027, 1, 13); day.isBefore(TODAY.toLocalDate()); day = day.plusDays(1)) {
            if (WorkingDays.isWorkingDay(day)) {
                then(ZonedDateTime.of(day, java.time.LocalTime.of(9, 0), CompanyClock.ZONE), followUps::run);
            }
        }
    }

    // ------------------------------------------------------------------ the steps of an invented customer

    private void then(ZonedDateTime at, Runnable work) {
        events.add(new Event(at, events.size(), () -> clock.at(at, work)));
    }

    /** Step 2: the chatbot. A choice, a zip code in our area, and their details. */
    private void asks(Customer customer, ZonedDateTime at) {
        then(at, () -> {
            String picked = AskingService.CHOICES.get(customer.choice);
            Long chat = chatbot.open(picked).chatId();
            chatbot.leaveDetails(chat, picked, customer.zipCode, customer.firstName, customer.lastName, customer.phone,
                    customer.email());
            customer.id = company.customerIdByEmail(customer.email()).orElseThrow();
            customer.request = requests.of(customer.id).get(0).id();
        });
    }

    /** Step 3: the first call is answered. The requirements are confirmed, and the private link goes out. */
    private void talks(Customer customer, ZonedDateTime at) {
        then(at, () -> {
            calling.take(priya(), customer.request, calling.seen(customer.request));
            calling.confirm(priya(), customer.request, new Confirm(calling.seen(customer.request),
                    "Owns",
                    null,
                    "Switch the lights and the plugs on and off from a phone",
                    "Lights that go off by themselves when nobody is in the room",
                    "The TV and the lamps",
                    "The fridge and the Wi-Fi router",
                    customer.kind,
                    customer.home.stream().filter(room -> !room.outside()).map(Room::name).toList(),
                    customer.home.stream().filter(Room::outside).map(Room::name).toList(),
                    null,
                    CallingService.CUSTOMER_CHECKS,
                    customer.heardFrom,
                    List.of(new WantLine("Switch things on and off from a phone",
                                    "Turn each plug and light on and off in the app"),
                            new WantLine("Lights off when nobody is in the room", "Leave each room, and wait ten minutes")),
                    true));
        });
        then(at.plusMinutes(15), () -> calling.sendLink(priya(), customer.request, calling.seen(customer.request)));
    }

    /** Step 4: the customer counts their outlets and lights, and sends the list with a photo. */
    private void sendsTheList(Customer customer, ZonedDateTime at) {
        byte[] photo;
        try {
            photo = Files.readAllBytes(seed.resolve("photos").resolve(PHOTO));
        } catch (IOException e) {
            throw new IllegalStateException("The photo for the demo can't be read: " + PHOTO, e);
        }
        then(at, () -> {
            Map<String, Long> rooms = new HashMap<>();
            for (CheckRoom room : homeCheck.of(customer.request, HomeCheckService::mine).orElseThrow().rooms()) {
                rooms.put(room.name(), room.id());
            }
            List<RoomEntry> counted = customer.home.stream().map(room -> new RoomEntry(rooms.get(room.name()), null,
                    null, room.outlets(), room.lights(), room.pluggedIn(), room.toControl())).toList();
            homeCheck.addMyPhotos(user(customer), customer.request, HomeCheckService.OUTLET,
                    rooms.get(customer.home.get(0).name()), List.of(new HomeCheckService.Sent(PHOTO, photo)));
            homeCheck.sendMyList(user(customer), customer.request, counted);
        });
    }

    /** Step 4: the sales specialist goes through the list and the photos, and sends the price half an hour later. */
    private void getsAPrice(Customer customer, ZonedDateTime at) {
        then(at.minusMinutes(30), () -> {
            List<ElectricianRoom> marks = homeCheck.of(customer.request, HomeCheckService::mine).orElseThrow().rooms()
                    .stream().map(room -> new ElectricianRoom(room.id(), 0, null)).toList();
            homeCheck.forElectrician(priya(), customer.request, calling.seen(customer.request), marks);
            homeCheck.listComplete(priya(), customer.request, calling.seen(customer.request));
        });
        then(at, () -> {
            Quote.Draft draft = quotes.draft(customer.request);
            quotes.write(priya(), customer.request, new WriteQuote(calling.seen(customer.request),
                    draft.suggested().stream().map(line -> new QuoteLineEntry(line.pieceId(), line.howMany())).toList(),
                    draft.electrician(), true, true, true));
        });
    }

    /** Step 5: "Yes, go ahead". A day, a typed name as the signature, and the first half. */
    private void signs(Customer customer, ZonedDateTime at, LocalDate day) {
        then(at, () -> {
            long quote = quotes.mine(customer.request).orElseThrow().id();
            if (!signing.sign(user(customer), customer.request, new Sign(quote, day.toString(), true, customer.name(),
                    null, customer.firstName.length() + " Example Street, " + customer.zipCode, true))) {
                throw new IllegalStateException("A first payment of the demo didn't work.");
            }
        });
    }

    /** Step 6: a project specialist takes the project, and Supply Chain places the order. */
    private void isOrdered(Customer customer, ZonedDateTime at, long billCents) {
        then(at.minusMinutes(15), () -> {
            projects.take(elena(), customer.request);
            projects.askForOrder(elena(), customer.request);
        });
        then(at, () -> orders.place(omar(), customer.request, calling.seen(customer.request), billCents));
    }

    private void billIsPaid(Customer customer, ZonedDateTime at) {
        then(at, () -> {
            long order = orders.ofRequest(customer.request).orElseThrow().id();
            bills.rows(amara()).stream().filter(bill -> bill.orderId() == order && bill.paidAt() == null)
                    .forEach(bill -> bills.pay(amara(), bill.id()));
        });
    }

    /** Step 6: the installation manager chooses Dana, and one installation associate of her crew. */
    private void teamIsChosen(Customer customer, ZonedDateTime at, String oneMore) {
        then(at, () -> team.choose(luis(), customer.request, company.personIdByEmail(DANA).orElseThrow(),
                company.personIdByEmail(oneMore + "@homeification.example").orElseThrow()));
    }

    /** Step 6: everything arrives, and half an hour later the project specialist schedules the installation. */
    private void everythingArrives(Customer customer, ZonedDateTime at) {
        then(at, () -> {
            Order.OnRecord order = orders.ofRequest(customer.request).orElseThrow();
            orders.arrived(omar(), order.id(), order.lines().stream()
                    .map(line -> new ArrivedLine(line.id(), line.howMany())).toList());
        });
        then(at.plusMinutes(30), () -> projects.scheduleInstallation(elena(), customer.request));
    }

    /**
     * A whole journey in three or four weeks: asks on `asked`, gets a price two days later, signs that
     * evening, and has everything installed on `day`. That evening every answer on the test list is
     * Yes: the customer signs, pays the last half, and the project is closed.
     */
    private void finished(Customer customer, LocalDate asked, LocalDate day, String oneMore) {
        asks(customer, ZonedDateTime.of(asked, java.time.LocalTime.of(10, 5), CompanyClock.ZONE));
        LocalDate next = WorkingDays.next(asked);
        talks(customer, ZonedDateTime.of(next, java.time.LocalTime.of(10, 0), CompanyClock.ZONE));
        sendsTheList(customer, ZonedDateTime.of(next, java.time.LocalTime.of(20, 0), CompanyClock.ZONE));
        LocalDate priced = WorkingDays.next(next);
        getsAPrice(customer, ZonedDateTime.of(priced, java.time.LocalTime.of(11, 0), CompanyClock.ZONE));
        signs(customer, ZonedDateTime.of(priced, java.time.LocalTime.of(19, 30), CompanyClock.ZONE), day);
        LocalDate ordered = WorkingDays.next(priced);
        isOrdered(customer, ZonedDateTime.of(ordered, java.time.LocalTime.of(9, 30), CompanyClock.ZONE), 600_00);
        billIsPaid(customer, ZonedDateTime.of(ordered, java.time.LocalTime.of(14, 0), CompanyClock.ZONE));
        // The supplier needs three working days.
        LocalDate arrived = WorkingDays.next(WorkingDays.next(WorkingDays.next(ordered)));
        everythingArrives(customer, ZonedDateTime.of(arrived, java.time.LocalTime.of(11, 0), CompanyClock.ZONE));
        teamIsChosen(customer, ZonedDateTime.of(arrived, java.time.LocalTime.of(13, 30), CompanyClock.ZONE), oneMore);

        ZonedDateTime morning = ZonedDateTime.of(day, java.time.LocalTime.of(9, 0), CompanyClock.ZONE);
        then(morning, () -> installing.start(dana(), customer.request, installing.job(dana(), customer.request).seen()));
        then(morning.plusMinutes(15), () -> {
            Job.View job = installing.job(dana(), customer.request);
            long hubRoom = job.rooms().stream().filter(room -> "Living room".equals(room.name())).findFirst()
                    .orElseThrow().id();
            installing.mark(dana(), customer.request, job.seen(), hubRoom,
                    List.of(new PieceEntry(PriceGuideService.HUB, 1, null)));
        });
        // The rooms are known only once the job is read, so each room looks for itself when its time comes.
        for (int i = 0; i < customer.home.size(); i++) {
            String name = customer.home.get(i).name();
            then(morning.plusMinutes(30 + 25L * i), () -> {
                Job.View job = installing.job(dana(), customer.request);
                Job.RoomToDo room = job.rooms().stream().filter(each -> each.name().equals(name)).findFirst().orElseThrow();
                if (!room.suggested().isEmpty()) {
                    installing.mark(dana(), customer.request, job.seen(), room.id(), room.suggested().stream()
                            .map(piece -> new PieceEntry(piece.pieceKey(), piece.howMany(), piece.controls())).toList());
                }
            });
        }
        then(morning.plusHours(4), () -> installing.finish(dana(), customer.request,
                installing.job(dana(), customer.request).seen()));
        then(morning.plusHours(11), () -> {
            Testing.Mine list = requests.of(customer.id).get(0).testing();
            testing.answer(user(customer), customer.request, list.nextRound(), list.lines().stream()
                    .map(line -> new TestAnswer(line.wantId(), true, null)).toList());
            if (!testing.sign(user(customer), customer.request, new SignList(list.nextRound(), customer.name(), null, true))) {
                throw new IllegalStateException("A last payment of the demo didn't work.");
            }
            projects.close(elena(), customer.request);
        });
    }

    // ------------------------------------------------------------------ who does it

    private SignedInUser user(Customer customer) {
        return sessions.customerUser(customer.id).orElseThrow();
    }

    private SignedInUser priya() {
        return sessions.demoUser("sales-specialist").orElseThrow();
    }

    private SignedInUser elena() {
        return sessions.demoUser("project-specialist").orElseThrow();
    }

    private SignedInUser luis() {
        return sessions.demoUser("installation-manager").orElseThrow();
    }

    private SignedInUser omar() {
        return sessions.demoUser("supply-chain-specialist").orElseThrow();
    }

    private SignedInUser amara() {
        return sessions.demoUser("accounting-associate").orElseThrow();
    }

    private SignedInUser dana() {
        return sessions.demoUser("installation-specialist").orElseThrow();
    }

    private static ZonedDateTime at(int month, int day, int hour, int minute) {
        return ZonedDateTime.of(2027, month, day, hour, minute, 0, 0, CompanyClock.ZONE);
    }
}
