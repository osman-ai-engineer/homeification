package com.homeification.service.technology;

import com.homeification.model.sales.HomeCheck.CheckRoom;
import com.homeification.model.sales.Quote;
import com.homeification.model.sales.SalesRequests.ElectricianRoom;
import com.homeification.model.sales.SalesRequests.QuoteLineEntry;
import com.homeification.model.sales.SalesRequests.RoomEntry;
import com.homeification.model.sales.SalesRequests.Sign;
import com.homeification.service.sales.SigningService;
import java.util.Base64;
import com.homeification.model.operations.Job;
import com.homeification.model.operations.OperationsRequests.ArrivedLine;
import com.homeification.model.operations.OperationsRequests.DoFix;
import com.homeification.model.operations.OperationsRequests.PieceEntry;
import com.homeification.model.operations.OperationsRequests.PlanFix;
import com.homeification.model.operations.OperationsRequests.SignList;
import com.homeification.model.operations.OperationsRequests.TestAnswer;
import com.homeification.model.operations.Order;
import com.homeification.model.operations.Testing;
import com.homeification.service.finance.SupplierBillService;
import com.homeification.service.operations.InstallingService;
import com.homeification.service.operations.OrderService;
import com.homeification.service.operations.TeamService;
import com.homeification.service.operations.TestingService;
import com.homeification.service.product.PriceGuideService;
import com.homeification.service.projects.ProjectService;
import com.homeification.model.sales.SalesRequests.WriteQuote;
import com.homeification.service.sales.HomeCheckService;
import com.homeification.service.sales.QuoteService;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.json.JsonParserFactory;
import com.homeification.model.sales.SalesRequests.Confirm;
import com.homeification.model.sales.SalesRequests.WantLine;
import com.homeification.model.security.SignedInUser;
import com.homeification.repository.people.CompanyRepository;
import com.homeification.model.customerservice.Ticket;
import com.homeification.model.customerservice.TicketRequests.HappyAnswer;
import com.homeification.model.customerservice.TicketRequests.NewTicket;
import com.homeification.service.customerservice.ChatbotService;
import com.homeification.service.customerservice.HappyService;
import com.homeification.service.customerservice.MyHelpService;
import com.homeification.service.customerservice.TicketService;
import com.homeification.service.sales.AskingService;
import com.homeification.service.sales.CallingService;
import com.homeification.service.sales.RequestService;
import com.homeification.service.security.SessionService;
import com.homeification.service.shared.FollowUpService;
import java.time.ZonedDateTime;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Maya's journey, replayed with the same services the pages use, each step at the journey's own day
 * and time. A demo state is a point on this path, so it always fits the code.
 */
@Service
public class MayasJourney {

    public static final String NEW_REQUEST = "new-request";
    public static final String WAITING_FOR_PHOTOS = "waiting-for-photos";
    public static final String PHOTOS_RECEIVED = "photos-received";
    public static final String QUOTE_SENT = "quote-sent";
    public static final String SIGNED_AND_PAID = "signed-and-paid";
    public static final String ORDERED = "ordered";
    public static final String READY_TO_INSTALL = "ready-to-install";
    public static final String INSTALLING = "installing";
    public static final String TESTING = "testing";
    public static final String SOMETHING_TO_FIX = "something-to-fix";
    public static final String TESTING_AGAIN = "testing-again";
    public static final String FINISHED = "finished";
    public static final String NEEDS_HELP = "needs-help";
    public static final String TICKET_SOLVED = "ticket-solved";
    public static final String NO_MORE_ROUNDS = "no-more-rounds";

    /** Step 8, word for word. */
    public static final String MAYAS_TICKET = "The living room light goes off while I'm reading.";
    public static final String SAMS_ANSWER = "Hi Maya. Your sensor looks for movement, and when you read, you hardly "
            + "move. So it thinks the room is empty. In the app, open Living room, then Sensor, and change 10 minutes "
            + "to 30. If that doesn't help, write back, and I'll call you.";
    public static final String IT_WORKS = "It works. Thank you.";
    public static final String WHAT_HAPPENED = "A customer read in her living room, and the light went off every ten "
            + "minutes. The sensor looks for movement, and someone who reads hardly moves, so it thought the room was "
            + "empty. Changing 10 minutes to 30 solved it.";
    public static final String WHAT_WE_DO = "From now on, Dana asks every customer: \"Where do you sit still?\" Those "
            + "rooms get 30 minutes from the first day.";
    /** Step 9, word for word. */
    public static final String MAYAS_ANSWER = "Yes. I don't walk around at night anymore.";

    /** The supplier's bill for Maya's order. The journey names no amount, so this one is made up. */
    private static final long SUPPLIERS_BILL_CENTS = 1_400_00;
    /** "Dana and one more team member": the one more, an installation associate of Dana's crew. */
    private static final String ONE_MORE = "birch.dunmore@homeification.example";
    private static final String DANA = "dana.brooks@homeification.example";

    /** The signature Maya draws with her finger: a made-up scribble, never a real one. */
    private static final String MAYAS_SIGNATURE = "maya-signature.png";

    /** What Maya sends on Thursday night: her rooms with their counts, and which photos. */
    private static final String MAYAS_LIST = "maya-rooms.json";

    private static final String MAYA = "maya.okafor@example.com";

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
    private final TeamService team;
    private final InstallingService installing;
    private final TestingService testing;
    private final TicketService tickets;
    private final MyHelpService help;
    private final HappyService happy;
    private final Path seed;

    public MayasJourney(ChatbotService chatbot, CallingService calling, RequestService requests,
            SessionService sessions, CompanyRepository company, FollowUpService followUps, CompanyClock clock,
            HomeCheckService homeCheck, QuoteService quotes, SigningService signing, ProjectService projects,
            OrderService orders, SupplierBillService bills, TeamService team, InstallingService installing, TestingService testing,
            TicketService tickets, MyHelpService help, HappyService happy,
            @Value("${homeification.database-dir}") String databaseDir) {
        this.tickets = tickets;
        this.help = help;
        this.happy = happy;
        this.testing = testing;
        this.signing = signing;
        this.projects = projects;
        this.orders = orders;
        this.bills = bills;
        this.team = team;
        this.installing = installing;
        this.homeCheck = homeCheck;
        this.quotes = quotes;
        this.seed = Path.of(databaseDir, "seed");
        this.chatbot = chatbot;
        this.calling = calling;
        this.requests = requests;
        this.sessions = sessions;
        this.company = company;
        this.followUps = followUps;
        this.clock = clock;
    }

    /** Plays the journey from an empty company up to one state, and leaves the clock there. */
    public void playTo(String state) {
        sheAsks();
        if (NEW_REQUEST.equals(state)) {
            // The office opens on Wednesday morning, and her row is on the list.
            arriveAt(moment(13, 9, 0));
            return;
        }
        weCall();
        if (WAITING_FOR_PHOTOS.equals(state)) {
            arriveAt(moment(14, 12, 45));
            return;
        }
        sheSendsHerList();
        if (PHOTOS_RECEIVED.equals(state)) {
            // Friday morning: her list and photos are the first thing on the list.
            arriveAt(moment(15, 9, 0));
            return;
        }
        weSendThePrice();
        if (QUOTE_SENT.equals(state)) {
            arriveAt(moment(15, 11, 0));
            return;
        }
        sheSaysYes();
        if (SIGNED_AND_PAID.equals(state)) {
            arriveAt(moment(15, 21, 20));
            return;
        }
        weOrder();
        if (ORDERED.equals(state)) {
            arriveAt(moment(18, 9, 0));
            return;
        }
        everythingArrives();
        if (READY_TO_INSTALL.equals(state)) {
            arriveAt(moment(21, 15, 0));
            return;
        }
        weArrive();
        if (INSTALLING.equals(state)) {
            arriveAt(moment(26, 9, 0));
            return;
        }
        weInstall();
        if (TESTING.equals(state)) {
            arriveAt(moment(26, 15, 0));
            return;
        }
        sheFindsSomething();
        if (SOMETHING_TO_FIX.equals(state)) {
            arriveAt(moment(26, 22, 0));
            return;
        }
        weFixIt();
        if (TESTING_AGAIN.equals(state)) {
            arriveAt(moment(28, 17, 30));
            return;
        }
        sheSignsAndPays();
        if (FINISHED.equals(state)) {
            arriveAt(moment(28, 21, 30));
            return;
        }
        sheNeedsHelp();
        if (NEEDS_HELP.equals(state)) {
            arriveAt(on(2, 9, 20, 40));
            return;
        }
        weAnswerAndSheSaysItWorks();
        if (TICKET_SOLVED.equals(state)) {
            arriveAt(on(2, 11, 9, 0));
            return;
        }
        weAskAndSheAnswers();
        if (NO_MORE_ROUNDS.equals(state)) {
            arriveAt(on(3, 1, 22, 0));
            return;
        }
        throw new IllegalArgumentException("The journey has no state called " + state + ".");
    }

    /** Step 2. Tuesday, January 12, 7:42 pm: Maya picks a choice, types her zip code and leaves her details. */
    void sheAsks() {
        clock.at(moment(12, 19, 42), () -> {
            Long chat = chatbot.open(AskingService.CHOICES.get(0)).chatId();
            chatbot.leaveDetails(chat, AskingService.CHOICES.get(0), "17011", "Maya", "Okafor", "717-555-0101", MAYA);
        });
    }

    /** Step 3. The missed call on Wednesday, her answer, the agreed time, and the call on Thursday at 12:30. */
    void weCall() {
        SignedInUser priya = sessions.demoUser("sales-specialist").orElseThrow();
        SignedInUser maya = sessions.demoUser("maya").orElseThrow();
        long request = requests.of(company.customerIdByEmail(MAYA).orElseThrow()).get(0).id();

        clock.at(moment(13, 10, 15), () -> {
            calling.take(priya, request, calling.seen(request));
            calling.noAnswer(priya, request, calling.seen(request));
        });
        clock.at(moment(13, 10, 25), () -> requests.answerGoodTime(maya, request, "Tomorrow, at lunchtime"));
        clock.at(moment(13, 10, 40), () ->
                calling.agreeTime(priya, request, calling.seen(request), "Thursday, lunchtime", "2027-01-14T12:30"));
        clock.at(moment(14, 12, 30), () -> calling.confirm(priya, request, new Confirm(calling.seen(request),
                "Owns",
                "123 Example Street, 17011",
                "Switch everything on and off from a phone app, with smart plugs in the outlets she has",
                "Lights that go off by themselves when nobody is in the room",
                "The iron, the TV and the lamps",
                "The fridge and the Wi-Fi router",
                "A single-family home with four bedrooms and two bathrooms",
                List.of("Bedroom 1", "Bedroom 2", "Bedroom 3", "Bedroom 4", "Bathroom 1", "Bathroom 2",
                        "Living room", "Kitchen", "Pantry", "Finished basement", "Storage room", "Attached garage"),
                List.of("Front yard", "Backyard"),
                "Maya will count them, inside and outside",
                CallingService.CUSTOMER_CHECKS,
                "Billboard",
                List.of(
                        new WantLine("Switch things on and off from her phone",
                                "Turn each plug and light on and off in the app"),
                        new WantLine("Lights off when nobody is in the room", "Leave each room, and wait ten minutes"),
                        new WantLine("The iron, the TV and the lamps go off by themselves",
                                "Leave the iron on in an empty room, and press Goodnight for the rest"),
                        new WantLine("The fridge and the Wi-Fi router never go off", "Press Goodnight, and check them")),
                true)));
        clock.at(moment(14, 12, 45), () -> calling.sendLink(priya, request, calling.seen(request)));
    }

    /** Step 4. Thursday, January 14, 9:30 pm: Maya sends her list and photos. 50 outlets: 45 inside and 5 outside. */
    @SuppressWarnings("unchecked")
    void sheSendsHerList() {
        SignedInUser maya = sessions.demoUser("maya").orElseThrow();
        long request = mayasRequest();
        Map<String, Object> list;
        try {
            list = JsonParserFactory.getJsonParser().parseMap(Files.readString(seed.resolve(MAYAS_LIST)));
        } catch (IOException e) {
            throw new IllegalStateException("Maya's list can't be read: " + seed.resolve(MAYAS_LIST), e);
        }
        clock.at(moment(14, 21, 30), () -> {
            Map<String, Long> rooms = new HashMap<>();
            for (CheckRoom room : homeCheck.of(request, HomeCheckService::mine).orElseThrow().rooms()) {
                rooms.put(room.name(), room.id());
            }
            List<RoomEntry> counted = new ArrayList<>();
            for (Map<String, Object> room : (List<Map<String, Object>>) list.get("rooms")) {
                counted.add(new RoomEntry(rooms.get((String) room.get("name")), null, null,
                        ((Number) room.get("outlets")).intValue(), ((Number) room.get("lights")).intValue(),
                        (String) room.get("pluggedIn"), (String) room.get("toControl")));
            }
            for (Map<String, Object> photo : (List<Map<String, Object>>) list.get("photos")) {
                String file = (String) photo.get("file");
                byte[] content;
                try {
                    content = Files.readAllBytes(seed.resolve("photos").resolve(file));
                } catch (IOException e) {
                    throw new IllegalStateException("One of Maya's photos can't be read: " + file, e);
                }
                homeCheck.addMyPhotos(maya, request, (String) photo.get("kind"), rooms.get((String) photo.get("room")),
                        List.of(new HomeCheckService.Sent(file, content)));
            }
            homeCheck.sendMyList(maya, request, counted);
        });
    }

    /**
     * Step 4. Friday morning: Priya goes through the list and the photos. Two outlets in the storage
     * room have only two holes. At 11:00 she sends the price: the journey's six lines, $3,000.
     */
    void weSendThePrice() {
        SignedInUser priya = sessions.demoUser("sales-specialist").orElseThrow();
        long request = mayasRequest();
        clock.at(moment(15, 10, 30), () -> {
            List<ElectricianRoom> marks = homeCheck.of(request, HomeCheckService::mine).orElseThrow().rooms().stream()
                    .map(room -> "Storage room".equals(room.name())
                            ? new ElectricianRoom(room.id(), 2, "only two holes")
                            : new ElectricianRoom(room.id(), 0, null))
                    .toList();
            homeCheck.forElectrician(priya, request, calling.seen(request), marks);
            homeCheck.listComplete(priya, request, calling.seen(request));
        });
        clock.at(moment(15, 11, 0), () -> {
            Quote.Draft draft = quotes.draft(request);
            quotes.write(priya, request, new WriteQuote(calling.seen(request),
                    draft.suggested().stream().map(line -> new QuoteLineEntry(line.pieceId(), line.howMany())).toList(),
                    draft.electrician(), true, true, true));
        });
    }

    /**
     * Step 5. Friday, January 15, 9:20 pm: Maya chooses "Yes, go ahead", picks Tuesday, January 26,
     * signs with her finger and pays $1,500. From now on, Project Management has her request.
     */
    void sheSaysYes() {
        SignedInUser maya = sessions.demoUser("maya").orElseThrow();
        long request = mayasRequest();
        byte[] signature;
        try {
            signature = Files.readAllBytes(seed.resolve(MAYAS_SIGNATURE));
        } catch (IOException e) {
            throw new IllegalStateException("Maya's signature can't be read: " + seed.resolve(MAYAS_SIGNATURE), e);
        }
        clock.at(moment(15, 21, 20), () -> {
            long quote = quotes.mine(request).orElseThrow().id();
            if (!signing.sign(maya, request, new Sign(quote, "2027-01-26", true, null,
                    Base64.getEncoder().encodeToString(signature), null, true))) {
                throw new IllegalStateException("Maya's first payment didn't work.");
            }
        });
    }

    /**
     * Step 6. Monday, January 18: Elena takes Maya's project and orders the smart devices. At
     * 9:00 Omar places the order: 20 smart plugs for inside, 2 for outside, 40 bulbs, 12 sensors, 12 switch
     * covers with a button, and the hub.
     */
    void weOrder() {
        SignedInUser elena = sessions.demoUser("project-specialist").orElseThrow();
        SignedInUser omar = sessions.demoUser("supply-chain-specialist").orElseThrow();
        long request = mayasRequest();
        clock.at(moment(18, 8, 45), () -> {
            projects.take(elena, request);
            projects.askForOrder(elena, request);
        });
        clock.at(moment(18, 9, 0), () -> orders.place(omar, request, calling.seen(request), SUPPLIERS_BILL_CENTS));
    }

    /**
     * Step 6. Finance pays the supplier. On Thursday, January 21, at 2:00 pm Omar ticks off the last
     * smart devices: "Smart devices arrived". Elena schedules the installation, and at 3:00 pm Luis, the
     * installation manager, chooses the team: Dana and one more. "Ready to install".
     */
    void everythingArrives() {
        SignedInUser elena = sessions.demoUser("project-specialist").orElseThrow();
        SignedInUser omar = sessions.demoUser("supply-chain-specialist").orElseThrow();
        SignedInUser amara = sessions.demoUser("accounting-associate").orElseThrow();
        SignedInUser luis = sessions.demoUser("installation-manager").orElseThrow();
        long request = mayasRequest();
        clock.at(moment(18, 11, 0), () -> bills.rows(amara).forEach(bill -> bills.pay(amara, bill.id())));
        clock.at(moment(21, 14, 0), () -> {
            Order.OnRecord order = orders.ofRequest(request).orElseThrow();
            orders.arrived(omar, order.id(), order.lines().stream()
                    .map(line -> new ArrivedLine(line.id(), line.howMany())).toList());
            projects.scheduleInstallation(elena, request);
        });
        clock.at(moment(21, 15, 0), () -> team.choose(luis, request,
                company.personIdByEmail(DANA).orElseThrow(), company.personIdByEmail(ONE_MORE).orElseThrow()));
    }

    /**
     * Step 6. Monday, January 25: Maya gets "Dana and one more team member will be with you tomorrow".
     * Tuesday, January 26, 9:00 am: the team is in her home.
     */
    void weArrive() {
        SignedInUser dana = sessions.demoUser("installation-specialist").orElseThrow();
        long request = mayasRequest();
        clock.at(moment(25, 9, 0), followUps::run);
        clock.at(moment(26, 9, 0), () -> installing.start(dana, request, installing.job(dana, request).seen()));
    }

    /**
     * Step 6. Dana starts with the hub, then goes from room to room and marks each smart device with what it
     * controls. She sets up Goodnight, and at 3:00 pm she finishes: Maya gets her list of things to try.
     */
    void weInstall() {
        SignedInUser dana = sessions.demoUser("installation-specialist").orElseThrow();
        long request = mayasRequest();
        clock.at(moment(26, 9, 15), () -> {
            Job.View job = installing.job(dana, request);
            long livingRoom = job.rooms().stream().filter(room -> "Living room".equals(room.name())).findFirst()
                    .orElseThrow().id();
            installing.mark(dana, request, job.seen(), livingRoom,
                    List.of(new PieceEntry(PriceGuideService.HUB, 1, null)));
        });
        List<Job.RoomToDo> rooms = installing.job(dana, request).rooms();
        for (int i = 0; i < rooms.size(); i++) {
            Job.RoomToDo room = rooms.get(i);
            if (room.suggested().isEmpty()) {
                continue;
            }
            clock.at(moment(26, 9, 30).plusMinutes(20L * i), () -> installing.mark(dana, request,
                    installing.job(dana, request).seen(), room.id(), room.suggested().stream()
                            .map(piece -> new PieceEntry(piece.pieceKey(), piece.howMany(), piece.controls())).toList()));
        }
        clock.at(moment(26, 14, 45), () -> installing.note(dana, request, installing.job(dana, request).seen(),
                "Set up Goodnight: one button turns everything off, except the fridge and the Wi-Fi router."));
        clock.at(moment(26, 15, 0), () -> installing.finish(dana, request, installing.job(dana, request).seen()));
    }

    /**
     * Step 7. Tuesday, January 26, 10:00 pm: Maya has tried everything. Three things work, and one
     * doesn't: the lights in one of the kids' rooms stay on.
     */
    void sheFindsSomething() {
        SignedInUser maya = sessions.demoUser("maya").orElseThrow();
        long request = mayasRequest();
        clock.at(moment(26, 22, 0), () -> {
            Testing.Mine list = mayasList();
            testing.answer(maya, request, list.nextRound(), list.lines().stream()
                    .map(line -> line.what().startsWith("Lights off")
                            ? new TestAnswer(line.wantId(), false, "Not in one of the kids' rooms.")
                            : new TestAnswer(line.wantId(), true, null))
                    .toList());
        });
    }

    /**
     * Step 7. Wednesday morning Dana calls: only the curtain moves in that room, above the heater. On
     * Thursday at 5:30 pm she moves the sensor to another wall. Ten minutes, and it costs Maya nothing.
     */
    void weFixIt() {
        SignedInUser dana = sessions.demoUser("installation-specialist").orElseThrow();
        long request = mayasRequest();
        clock.at(moment(27, 9, 30), () -> {
            testing.call(dana, request, installing.job(dana, request).seen(), true,
                    "\"Is there anything in that room that moves?\" \"Only the curtain. It's above the heater.\"");
            Job.View job = installing.job(dana, request);
            testing.planFix(dana, request, new PlanFix(job.seen(), job.testing().fixes().get(0).id(), "2027-01-28",
                    "17:30", dana.personId()));
        });
        clock.at(moment(28, 17, 30), () -> {
            Job.View job = installing.job(dana, request);
            testing.doFix(dana, request, new DoFix(job.seen(), job.testing().fixes().get(0).id(),
                    "Moved the sensor to another wall, away from the curtain above the heater. It took ten minutes.",
                    Testing.FIXED, null, null));
        });
    }

    /**
     * Step 7. Thursday, January 28, 9:30 pm: every answer is Yes. Maya signs the list and pays the
     * last $1,500. Her free help and her warranty start, and Elena closes the project.
     */
    void sheSignsAndPays() {
        SignedInUser maya = sessions.demoUser("maya").orElseThrow();
        SignedInUser elena = sessions.demoUser("project-specialist").orElseThrow();
        long request = mayasRequest();
        byte[] signature;
        try {
            signature = Files.readAllBytes(seed.resolve(MAYAS_SIGNATURE));
        } catch (IOException e) {
            throw new IllegalStateException("Maya's signature can't be read: " + seed.resolve(MAYAS_SIGNATURE), e);
        }
        clock.at(moment(28, 21, 30), () -> {
            Testing.Mine list = mayasList();
            testing.answer(maya, request, list.nextRound(), list.lines().stream()
                    .map(line -> new TestAnswer(line.wantId(), true, null)).toList());
            if (!testing.sign(maya, request, new SignList(list.nextRound(), null,
                    Base64.getEncoder().encodeToString(signature), true))) {
                throw new IllegalStateException("Maya's last payment didn't work.");
            }
            projects.close(elena, request);
        });
    }

    /** Step 8. Tuesday, February 9, 8:40 pm: Maya chooses Help on her page, and writes in her own words. */
    void sheNeedsHelp() {
        SignedInUser maya = sessions.demoUser("maya").orElseThrow();
        long request = mayasRequest();
        clock.at(on(2, 9, 20, 40), () -> tickets.open(maya, new NewTicket(request, Ticket.QUESTION, MAYAS_TICKET, 0)));
    }

    /**
     * Step 8. Wednesday, 9:05 am: Sam, a customer support specialist, answers. That evening, at 9:00 pm,
     * Maya writes that it works: only then is the ticket solved. On Thursday morning Sam tells
     * Operations and Product and Services what happened.
     */
    void weAnswerAndSheSaysItWorks() {
        SignedInUser sam = sessions.demoUser("customer-support-specialist").orElseThrow();
        SignedInUser maya = sessions.demoUser("maya").orElseThrow();
        long ticket = help.of(maya.customerId()).tickets().get(0).id();
        clock.at(on(2, 10, 9, 5), () -> {
            tickets.take(sam, ticket, tickets.page(sam, ticket).seen());
            tickets.answer(sam, ticket, tickets.page(sam, ticket).seen(), SAMS_ANSWER);
        });
        clock.at(on(2, 10, 21, 0), () -> tickets.solved(maya, ticket, tickets.conversation(maya, ticket).seen(), IT_WORKS));
        clock.at(on(2, 11, 9, 0), () -> tickets.lesson(sam, ticket, tickets.page(sam, ticket).seen(), WHAT_HAPPENED,
                WHAT_WE_DO));
    }

    /**
     * Step 9. Maya's 30 days of free help ended on Saturday, February 27. On the next working day,
     * Monday, March 1, the company asks by itself in the morning. She answers at ten, in the dark.
     */
    void weAskAndSheAnswers() {
        SignedInUser maya = sessions.demoUser("maya").orElseThrow();
        long request = mayasRequest();
        clock.at(on(3, 1, 9, 0), followUps::run);
        clock.at(on(3, 1, 22, 0), () -> happy.answer(maya, request, new HappyAnswer(true, MAYAS_ANSWER)));
    }

    private Testing.Mine mayasList() {
        return requests.of(company.customerIdByEmail(MAYA).orElseThrow()).get(0).testing();
    }

    private long mayasRequest() {
        return requests.of(company.customerIdByEmail(MAYA).orElseThrow()).get(0).id();
    }

    /** The company's clock goes to this moment and runs on from there, and that day's follow-ups are done. */
    private void arriveAt(ZonedDateTime moment) {
        clock.setTo(moment);
        followUps.run();
    }

    /** A moment of 2027 after January: steps 8 and 9 are in February and March. */
    private static ZonedDateTime on(int month, int day, int hour, int minute) {
        return ZonedDateTime.of(2027, month, day, hour, minute, 0, 0, CompanyClock.ZONE);
    }

    private static ZonedDateTime moment(int dayOfJanuary, int hour, int minute) {
        return ZonedDateTime.of(2027, 1, dayOfJanuary, hour, minute, 0, 0, CompanyClock.ZONE);
    }
}
