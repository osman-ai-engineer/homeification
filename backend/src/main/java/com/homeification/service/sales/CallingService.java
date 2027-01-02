package com.homeification.service.sales;

import com.homeification.config.ApiErrors.NotFound;
import com.homeification.config.ApiErrors.Refused;
import com.homeification.model.sales.Customer;
import com.homeification.model.sales.RequestRow;
import com.homeification.model.sales.SalesRequests.Confirm;
import com.homeification.model.sales.SalesRequests.WantLine;
import com.homeification.model.sales.Seen;
import com.homeification.model.sales.Want;
import com.homeification.model.security.SignedInUser;
import com.homeification.repository.sales.CallRepository;
import com.homeification.repository.sales.HomeRepository;
import com.homeification.repository.sales.NoteRepository;
import com.homeification.repository.sales.RequestRepository;
import com.homeification.repository.sales.RequirementsRepository;
import com.homeification.service.security.CustomerAccountService;
import com.homeification.service.shared.StatusService;
import com.homeification.service.shared.Words;
import com.homeification.service.technology.CompanyClock;
import com.homeification.service.technology.EmailService;
import com.homeification.service.technology.HistoryService;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Step 3 of the journey: a sales specialist takes a request, calls the customer, writes down what
 * they want, reads it back, and emails the private link.
 */
@Service
public class CallingService {

    /** While a request has one of these statuses, Sales and Marketing can take it, take it over or close it. */
    public static final List<String> BEFORE_SIGNING = List.of(StatusService.NEW, StatusService.CALLED_NO_ANSWER,
            StatusService.CALL_AGREED, StatusService.REQUIREMENTS_CONFIRMED, StatusService.WAITING_FOR_PHOTOS,
            StatusService.VISIT_REQUESTED, StatusService.VISIT_BOOKED, StatusService.PHOTOS_RECEIVED,
            StatusService.QUOTE_SENT);

    /** While a request has one of these, we have not talked with the customer yet. */
    public static final List<String> NOT_TALKED = List.of(StatusService.NEW, StatusService.CALLED_NO_ANSWER,
            StatusService.CALL_AGREED);

    public static final String CUSTOMER_CHECKS = "Customer";
    public static final String WE_VISIT = "Visit";
    public static final String CHANGED_THEIR_MIND = "changed their mind";

    /** A visit costs $199, and we take it off the price if the customer goes ahead. */
    public static final long VISIT_FEE_CENTS = 199_00;

    public static final String CHANGED = "This request changed while you were looking at it. Look at it again, then decide.";

    private static final int MOST_ROOMS = 40;
    private static final int MOST_WANTS = 12;
    private static final int FURTHEST_CALL_DAYS = 60;

    private final RequestRepository requests;
    private final CallRepository calls;
    private final HomeRepository homes;
    private final NoteRepository notes;
    private final RequirementsRepository requirements;
    private final StatusService statuses;
    private final EmailService emails;
    private final CustomerAccountService accounts;
    private final HistoryService history;
    private final CompanyClock clock;

    public CallingService(RequestRepository requests, CallRepository calls, HomeRepository homes, NoteRepository notes,
            RequirementsRepository requirements, StatusService statuses, EmailService emails,
            CustomerAccountService accounts, HistoryService history, CompanyClock clock) {
        this.requests = requests;
        this.calls = calls;
        this.homes = homes;
        this.notes = notes;
        this.requirements = requirements;
        this.statuses = statuses;
        this.emails = emails;
        this.accounts = accounts;
        this.history = history;
        this.clock = clock;
    }

    /** What a page should send back with its next action on this request. */
    public Seen seen(long requestId) {
        RequestRow request = requests.byId(requestId).orElseThrow(CallingService::noSuchRequest);
        return new Seen(request.statusId(), request.calls());
    }

    // ------------------------------------------------------------------ who has it

    /** Takes a request, so the others know not to call. The first to take it has it. */
    @Transactional
    public void take(SignedInUser by, long requestId, Seen seen) {
        RequestRow request = held(requestId, seen, BEFORE_SIGNING);
        if (request.ownerId() == null) {
            give(by, request);
        } else if (!request.ownerId().equals(by.personId())) {
            throw new Refused(request.ownerName() + " already has this customer.");
        }
    }

    /** When a colleague is away, another sales specialist or the sales manager takes their customer. */
    @Transactional
    public void takeOver(SignedInUser by, long requestId, Seen seen) {
        RequestRow request = held(requestId, seen, BEFORE_SIGNING);
        if (request.ownerId() == null) {
            give(by, request);
            return;
        }
        if (request.ownerId().equals(by.personId())) {
            return;
        }
        requests.giveTo(requestId, by.personId());
        notes.add(request.customerId(), by.name() + " took over from " + request.ownerName() + ".", by.personId(),
                clock.now());
        history.record(by, "Took a request over from " + request.ownerName(), record(requestId));
    }

    // ------------------------------------------------------------------ the calls

    /** "Called, no answer": saves the call, and the first time also emails "We tried to call you. When is a good time?". */
    @Transactional
    public void noAnswer(SignedInUser by, long requestId, Seen seen) {
        RequestRow request = mine(by, requestId, seen, NOT_TALKED);
        boolean again = StatusService.CALLED_NO_ANSWER.equals(request.status());
        calls.add(requestId, by.personId(), clock.now(), false, about(request.status()));
        if (!again) {
            // A time that was agreed and missed is over. The customer tells us a new one.
            requests.callAt(requestId, null, null);
            statuses.set(requestId, StatusService.CALLED_NO_ANSWER, StatusService.CUSTOMER);
            emails.send(request.customerId(), requestId, "missed-call", null, request.email(), request.firstName(),
                    "We tried to call you. When is a good time?",
                    "We called you today about your home. Tell us a day and a time that suit you, and we'll call you then.",
                    accounts.pageOf(request.customerId()).orElse(null));
        }
        history.record(by, "Called a customer, who did not answer", record(requestId));
    }

    /**
     * "Call agreed": saves the time in the customer's words, such as "Thursday, lunchtime", and as a
     * day and a time on the office clock, such as 2027-01-14T12:30.
     */
    @Transactional
    public void agreeTime(SignedInUser by, long requestId, Seen seen, String words, String at) {
        mine(by, requestId, seen, NOT_TALKED);
        String theirWords = Words.tidy(words);
        if (theirWords == null) {
            throw new Refused("Write the time in the customer's words, such as \"Thursday, lunchtime\".");
        }
        if (theirWords.length() > 80) {
            throw new Refused("Please keep the customer's words under 80 letters.");
        }
        ZonedDateTime moment;
        try {
            moment = LocalDateTime.parse(at == null ? "" : at.strip()).atZone(CompanyClock.ZONE);
        } catch (DateTimeParseException e) {
            throw new Refused("Choose a day and a time for the call.");
        }
        OffsetDateTime callAt = moment.toOffsetDateTime();
        if (callAt.isBefore(clock.now())) {
            throw new Refused("Choose a time that is still to come.");
        }
        if (callAt.isAfter(clock.now().plusDays(FURTHEST_CALL_DAYS))) {
            throw new Refused("Choose a time within the next " + FURTHEST_CALL_DAYS + " days.");
        }
        requests.callAt(requestId, callAt, theirWords);
        statuses.set(requestId, StatusService.CALL_AGREED, theirWords);
        history.record(by, "Agreed a time for a call: " + Words.when(callAt), record(requestId));
    }

    /** While a request has one of these, we have talked with the customer, and any later call is saved as it was. */
    public static final List<String> TALKED = List.of(StatusService.REQUIREMENTS_CONFIRMED,
            StatusService.WAITING_FOR_PHOTOS, StatusService.VISIT_REQUESTED, StatusService.VISIT_BOOKED,
            StatusService.PHOTOS_RECEIVED, StatusService.QUOTE_SENT);

    /**
     * A call after the first one: the reminder call on day 7 when the photos don't come, or the call
     * when the customer didn't see the email with the price. It is saved with what it was about.
     */
    @Transactional
    public void call(SignedInUser by, long requestId, Seen seen, Boolean answered, String typed) {
        mine(by, requestId, seen, TALKED);
        if (answered == null) {
            throw new Refused("Did the customer answer the call?");
        }
        String what = Words.tidy(typed);
        if (what == null) {
            throw new Refused("Write what the call was about.");
        }
        if (what.length() > 200) {
            throw new Refused("Please keep what the call was about under 200 letters.");
        }
        calls.add(requestId, by.personId(), clock.now(), answered, what);
        history.record(by, answered ? "Called a customer" : "Called a customer, who did not answer", record(requestId));
    }

    // ------------------------------------------------------------------ the requirements

    /**
     * The answered call. Saves the answers to the journey's twelve questions, but only when the
     * customer said "Yes" to the read-back.
     */
    @Transactional
    public void confirm(SignedInUser by, long requestId, Confirm said) {
        RequestRow request = mine(by, requestId, said.seen(), NOT_TALKED);
        if (!Boolean.TRUE.equals(said.saidYes())) {
            throw new Refused("Read everything back first. We save it only when the customer says yes.");
        }
        String ownsOrRents = Words.tidy(said.ownsOrRents());
        if (!"Owns".equals(ownsOrRents) && !"Rents".equals(ownsOrRents)) {
            throw new Refused("Do they own or rent their home?");
        }
        // "She doesn't want to give her address yet. That's fine. We ask again when she signs."
        String address = text(said.address(), 200, "the street address");
        String ownWords = needed(said.ownWords(), 2000, "their own words", "What do they want? Write it in their own words.");
        String whatElse = text(said.whatElse(), 2000, "what else they want");
        String plugsOff = text(said.plugsOff(), 300, "the plugs that go off by themselves");
        String neverOff = text(said.neverOff(), 300, "what must never go off");
        String kind = needed(said.kind(), 200, "the kind of home", "What kind of home is it?");
        List<String> inside = names(said.roomsInside(), "room");
        if (inside.isEmpty()) {
            throw new Refused("Which rooms are inside? Write one on each line.");
        }
        List<String> outside = names(said.outside(), "place outside");
        if (inside.size() + outside.size() > MOST_ROOMS) {
            throw new Refused("That is more than " + MOST_ROOMS + " rooms. Please check the list.");
        }
        notTwice(inside, outside);
        String firstCheck = Words.tidy(said.firstCheck());
        if (!CUSTOMER_CHECKS.equals(firstCheck) && !WE_VISIT.equals(firstCheck)) {
            throw new Refused("Who does the first check: the customer with our guide, or our visit?");
        }
        String counts = text(said.counts(), 200, "the outlets and lights");
        if (counts == null) {
            counts = CUSTOMER_CHECKS.equals(firstCheck)
                    ? "The customer will count them, inside and outside"
                    : "We count them at the visit";
        }
        String heardFrom = needed(said.heardFrom(), 120, "how they heard about us", "How did they hear about us?");
        List<Want> wants = wants(said.wants());

        OffsetDateTime now = clock.now();
        homes.describe(request.homeId(), ownsOrRents, address, kind);
        homes.rooms(request.homeId(), inside, outside);
        requests.heardFrom(requestId, heardFrom);
        requirements.add(requestId, ownWords, whatElse, plugsOff, neverOff, counts, firstCheck, by.personId(), now);
        requirements.wants(requestId, wants);
        calls.add(requestId, by.personId(), now, true, about(request.status()) + ": the requirements");
        requests.callAt(requestId, null, null);
        statuses.set(requestId, StatusService.REQUIREMENTS_CONFIRMED, StatusService.SALES);
        history.record(by, "Confirmed a customer's requirements", record(requestId));
    }

    private static List<Want> wants(List<WantLine> typed) {
        List<Want> wants = new ArrayList<>();
        Set<String> known = new HashSet<>();
        for (WantLine line : typed == null ? List.<WantLine>of() : typed) {
            String what = line == null ? null : Words.tidy(line.what());
            String how = line == null ? null : Words.tidy(line.howToTry());
            if (what == null && how == null) {
                continue;
            }
            if (what == null) {
                throw new Refused("One of the things they ask for is empty. Write what it is.");
            }
            if (how == null) {
                throw new Refused("How do they try \"" + shortened(what) + "\" at the end? Each thing they ask for needs a way to try it.");
            }
            if (what.length() > 300 || how.length() > 300) {
                throw new Refused("Please keep each thing they ask for, and how to try it, under 300 letters.");
            }
            if (known.add(what.toLowerCase(Locale.ROOT))) {
                wants.add(new Want(what, how));
            }
        }
        if (wants.isEmpty()) {
            throw new Refused("What do they ask for? Choose at least one thing.");
        }
        if (wants.size() > MOST_WANTS) {
            throw new Refused("That is more than " + MOST_WANTS + " things. Put the small ones together.");
        }
        return wants;
    }

    private static String shortened(String text) {
        return text.length() <= 60 ? text : text.substring(0, 57) + "…";
    }

    /** Room names with their spaces tidied, and the empty lines left out. */
    private static List<String> names(List<String> typed, String which) {
        List<String> names = new ArrayList<>();
        for (String each : typed == null ? List.<String>of() : typed) {
            String name = each == null ? "" : String.join(" ", each.strip().split("\\s+"));
            if (name.isEmpty()) {
                continue;
            }
            if (name.length() > 80) {
                throw new Refused("Please keep the name of each " + which + " under 80 letters.");
            }
            names.add(name);
        }
        return names;
    }

    /** Each room needs its own name, because the customer counts the outlets room by room. */
    private static void notTwice(List<String> inside, List<String> outside) {
        Set<String> known = new HashSet<>();
        for (List<String> names : List.of(inside, outside)) {
            for (String name : names) {
                if (!known.add(name.toLowerCase(Locale.ROOT))) {
                    throw new Refused("\"" + name + "\" is on the list twice. Give each room its own name, such as Bedroom 2.");
                }
            }
        }
    }

    private static String text(String typed, int longest, String which) {
        String text = Words.tidy(typed);
        if (text != null && text.length() > longest) {
            throw new Refused("Please keep " + which + " under " + String.format(Locale.US, "%,d", longest) + " letters.");
        }
        return text;
    }

    private static String needed(String typed, int longest, String which, String ask) {
        String text = text(typed, longest, which);
        if (text == null) {
            throw new Refused(ask);
        }
        return text;
    }

    // ------------------------------------------------------------------ the private link

    /**
     * The email with the private link. If the customer does the first check, the request then waits
     * for their photos. If they chose our visit, they pick a day.
     */
    @Transactional
    public void sendLink(SignedInUser by, long requestId, Seen seen) {
        RequestRow request = mine(by, requestId, seen, List.of(StatusService.REQUIREMENTS_CONFIRMED));
        Customer customer = new Customer(request.customerId(), request.firstName(), request.lastName(), request.phone(),
                request.email());
        boolean rents = homes.byId(request.homeId()).map(home -> "Rents".equals(home.ownsOrRents())).orElse(false);
        String lease = rents ? " You rent your home, so please also send us a document such as your lease." : "";
        CustomerAccountService.Link link = accounts.linkFor(customer);
        String first = link.choosesPassword() ? " First, choose a password for your own page." : "";
        if (WE_VISIT.equals(request.firstCheck())) {
            statuses.set(requestId, StatusService.VISIT_REQUESTED, StatusService.CUSTOMER);
            emails.send(request.customerId(), requestId, "visit-link", null, request.email(), request.firstName(),
                    "Pick a day for your home visit",
                    "Here is your private link." + first + " Then pick a day for our visit. It costs $"
                            + VISIT_FEE_CENTS / 100 + ", and we take it off the price if you go ahead." + lease,
                    link.address());
        } else {
            statuses.set(requestId, StatusService.WAITING_FOR_PHOTOS, StatusService.CUSTOMER);
            emails.send(request.customerId(), requestId, "check-guide", null, request.email(), request.firstName(),
                    "Check your home yourself",
                    "Here is your private link." + first + " The guide is on the page. Go from room to room, count "
                            + "your outlets and lights, and take a few photos. If an outlet is burnt, broken or hot, "
                            + "stop using it and call us." + lease,
                    link.address());
        }
        history.record(by, "Emailed the private link", record(requestId));
    }

    // ------------------------------------------------------------------ closing

    /** Closes a request before the customer signs, with the reason. `said` is the reason in the customer's words. */
    @Transactional
    public void close(SignedInUser by, long requestId, Seen seen, String reason, String said) {
        RequestRow request = mine(by, requestId, seen, BEFORE_SIGNING);
        String why = Words.tidy(reason);
        if (why == null) {
            throw new Refused("Closed always comes with a reason.");
        }
        if (why.length() > 80) {
            throw new Refused("Please keep the reason under 80 letters. Their own words go in the box below it.");
        }
        String theirWords = text(said, 500, "what they said");
        if (CHANGED_THEIR_MIND.equals(why) && theirWords == null) {
            throw new Refused("What did they say? We save their reason, so later we can count why people leave.");
        }
        requests.callAt(requestId, null, null);
        statuses.close(requestId, why);
        if (theirWords != null) {
            notes.add(request.customerId(), "Closed: " + why + ". They said: \"" + theirWords + "\"", by.personId(),
                    clock.now());
        }
        history.record(by, "Closed a request: " + why, record(requestId));
    }

    // ------------------------------------------------------------------ what every action checks

    /**
     * Holds the request, and checks that it is still as the page showed it and that this may be done
     * at its status. Holding it makes two people who press at the same moment go one after the other.
     */
    public RequestRow held(long requestId, Seen seen, List<String> statuses) {
        if (!requests.hold(requestId)) {
            throw noSuchRequest();
        }
        RequestRow request = requests.byId(requestId).orElseThrow(CallingService::noSuchRequest);
        if (seen == null || seen.statusId() == null || seen.calls() == null
                || seen.statusId() != request.statusId() || seen.calls() != request.calls()) {
            throw new Refused(CHANGED);
        }
        if (!statuses.contains(request.status())) {
            throw new Refused(StatusService.isOver(request.status())
                    ? "This request is " + request.status().toLowerCase(Locale.ROOT) + ". Nothing more can be done with it."
                    : "This can't be done while the status is \"" + request.status() + "\".");
        }
        return request;
    }

    /** As `held`, and the request must be this person's. If nobody has it yet, they take it by acting. */
    public RequestRow mine(SignedInUser by, long requestId, Seen seen, List<String> statuses) {
        RequestRow request = held(requestId, seen, statuses);
        if (request.ownerId() == null) {
            give(by, request);
        } else if (!request.ownerId().equals(by.personId())) {
            throw new Refused(request.ownerName() + " has this customer. Take over first.");
        }
        return request;
    }

    private void give(SignedInUser to, RequestRow request) {
        if (to.personId() == null) {
            throw new Refused("Only someone who works here can take a request.");
        }
        requests.giveTo(request.id(), to.personId());
        history.record(to, "Took a request", record(request.id()));
    }

    private static String about(String status) {
        return switch (status) {
            case StatusService.NEW -> "First call";
            case StatusService.CALL_AGREED -> "The agreed call";
            default -> "Called again";
        };
    }

    private static String record(long requestId) {
        return "Request " + requestId;
    }

    private static NotFound noSuchRequest() {
        return new NotFound("There is no request with this number.");
    }
}
