package com.homeification.service.sales;

import com.homeification.config.ApiErrors.NotFound;
import com.homeification.config.ApiErrors.Refused;
import com.homeification.model.product.PriceGuide.Piece;
import com.homeification.model.sales.HomeCheck.CheckRoom;
import com.homeification.model.sales.Quote;
import com.homeification.model.sales.Quote.Line;
import com.homeification.model.sales.Quote.Suggested;
import com.homeification.model.sales.RequestRow;
import com.homeification.model.sales.Requirements;
import com.homeification.model.sales.SalesRequests.QuoteLineEntry;
import com.homeification.model.sales.SalesRequests.WriteQuote;
import com.homeification.model.sales.Seen;
import com.homeification.model.sales.Want;
import com.homeification.model.security.SignedInUser;
import com.homeification.repository.operations.VisitRepository;
import com.homeification.repository.sales.HomeRepository;
import com.homeification.repository.sales.NoteRepository;
import com.homeification.repository.sales.QuoteRepository;
import com.homeification.repository.sales.QuoteRepository.Saved;
import com.homeification.repository.sales.RequestRepository;
import com.homeification.service.product.PriceGuideService;
import com.homeification.service.security.CustomerAccountService;
import com.homeification.service.shared.StatusService;
import com.homeification.service.shared.Words;
import com.homeification.service.technology.CompanyClock;
import com.homeification.service.technology.EmailService;
import com.homeification.service.technology.HistoryService;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Step 4 of the journey: the quote. A fixed price, built only from the price guide's smart devices at the
 * guide's prices, sent after the three questions of the check, and valid for 30 days. A quote that
 * was sent never changes: a new quote replaces it. A quote above $5,000 is sent only after someone
 * else, the sales manager, has checked it.
 */
@Service
public class QuoteService {

    /** "A quote is above $5,000: the sales manager checks it before it is sent." Exactly $5,000 needs no check. */
    public static final long CHECK_ABOVE_CENTS = 5_000_00;

    /** "Our prices go up the next week: Maya keeps hers for 30 days." */
    public static final int VALID_DAYS = 30;

    public static final String CHECK = "sales.quotes.check";
    public static final String SAID_NO = "said no";

    private static final List<String> CAN_WRITE = List.of(StatusService.PHOTOS_RECEIVED, StatusService.QUOTE_SENT);
    private static final int MOST_OF_A_PIECE = 1000;
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy", Locale.US);
    private static final String[] NUMBERS = {"No", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight",
            "Nine", "Ten", "Eleven", "Twelve"};

    private final QuoteRepository quotes;
    private final RequestRepository requests;
    private final HomeRepository homes;
    private final NoteRepository notes;
    private final VisitRepository visits;
    private final RequirementsService requirements;
    private final PriceGuideService priceGuide;
    private final HomeCheckService homeCheck;
    private final CallingService calling;
    private final StatusService statuses;
    private final EmailService emails;
    private final CustomerAccountService accounts;
    private final HistoryService history;
    private final CompanyClock clock;

    public QuoteService(QuoteRepository quotes, RequestRepository requests, HomeRepository homes, NoteRepository notes,
            VisitRepository visits, RequirementsService requirements, PriceGuideService priceGuide,
            HomeCheckService homeCheck, CallingService calling, StatusService statuses, EmailService emails,
            CustomerAccountService accounts, HistoryService history, CompanyClock clock) {
        this.quotes = quotes;
        this.requests = requests;
        this.homes = homes;
        this.notes = notes;
        this.visits = visits;
        this.requirements = requirements;
        this.priceGuide = priceGuide;
        this.homeCheck = homeCheck;
        this.calling = calling;
        this.statuses = statuses;
        this.emails = emails;
        this.accounts = accounts;
        this.history = history;
        this.clock = clock;
    }

    // ------------------------------------------------------------------ what the quote form starts from

    /**
     * The smart devices we sell, and what the customer's list suggests: a plug for each thing they want to
     * control, a bulb for each light, a sensor for each room inside when they want the lights to go
     * off by themselves, one hub and one installation. The specialist changes what doesn't fit.
     */
    public Quote.Draft draft(long requestId) {
        return draft(requests.byId(requestId).orElseThrow(QuoteService::noSuchRequest));
    }

    public Quote.Draft draft(RequestRow request) {
        List<Piece> pieces = priceGuide.sold();
        List<CheckRoom> rooms = homes.listOf(request.homeId());
        int plugsInside = 0;
        int plugsOutside = 0;
        int bulbs = 0;
        int roomsWithLights = 0;
        for (CheckRoom room : rooms) {
            int toControl = HomeCheckService.things(room.toControl()).size();
            int lights = room.lights() == null ? 0 : room.lights();
            if (room.outside()) {
                plugsOutside += toControl;
            } else {
                plugsInside += toControl;
                roomsWithLights += lights > 0 ? 1 : 0;
            }
            bulbs += lights;
        }
        Map<String, Integer> byKey = new LinkedHashMap<>();
        byKey.put(PriceGuideService.PLUG_INSIDE, plugsInside);
        byKey.put(PriceGuideService.PLUG_OUTSIDE, plugsOutside);
        byKey.put(PriceGuideService.BULB, bulbs);
        byKey.put(PriceGuideService.SENSOR, wantsLightsOff(request.id()) ? roomsWithLights : 0);
        byKey.put(PriceGuideService.HUB, 1);
        byKey.put(PriceGuideService.INSTALLATION, 1);
        List<Suggested> suggested = new ArrayList<>();
        for (Piece piece : pieces) {
            int howMany = byKey.getOrDefault(piece.key(), 0);
            if (howMany > 0) {
                suggested.add(new Suggested(piece.id(), Math.min(howMany, MOST_OF_A_PIECE)));
            }
        }
        return new Quote.Draft(pieces, suggested, electricianSentence(rooms), credit(request.id()), CHECK_ABOVE_CENTS);
    }

    private boolean wantsLightsOff(long requestId) {
        Optional<Requirements> confirmed = requirements.of(requestId);
        if (confirmed.isEmpty()) {
            return false;
        }
        StringBuilder all = new StringBuilder();
        all.append(confirmed.get().ownWords()).append(' ').append(confirmed.get().whatElse());
        for (Want want : confirmed.get().wants()) {
            all.append(' ').append(want.what());
        }
        String text = all.toString().toLowerCase(Locale.ROOT);
        return text.contains("light") && (text.contains("by themselves") || text.contains("nobody")
                || text.contains("sensor") || text.contains("motion") || text.contains("empty room"));
    }

    /**
     * The sentence under the total, from the outlets the specialist marked for an electrician.
     * For outlets with only two holes it is the journey's sentence, word for word.
     */
    static String electricianSentence(List<CheckRoom> rooms) {
        int all = 0;
        boolean onlyTwoHoles = true;
        for (CheckRoom room : rooms) {
            if (room.forElectrician() > 0) {
                all += room.forElectrician();
                String why = room.forElectricianWhy() == null ? "" : room.forElectricianWhy().toLowerCase(Locale.ROOT);
                onlyTwoHoles &= why.contains("two holes");
            }
        }
        if (all == 0) {
            return "";
        }
        String number = all < NUMBERS.length ? NUMBERS[all] : String.valueOf(all);
        if (onlyTwoHoles) {
            return all == 1
                    ? "One of your outlets has only two holes, so our plugs won't fit. If you want to use it, a licensed "
                            + "electrician has to change it first. That isn't in our price."
                    : number + " of your outlets have only two holes, so our plugs won't fit. If you want to use them, "
                            + "a licensed electrician has to change them first. That isn't in our price.";
        }
        return all == 1
                ? "One of your outlets needs a licensed electrician before our plugs can be used in it. That isn't in our price."
                : number + " of your outlets need a licensed electrician before our plugs can be used in them. "
                        + "That isn't in our price.";
    }

    /** The $199 of a visit we made: it is taken off what the customer pays when they sign. */
    private long credit(long requestId) {
        return visits.made(requestId) ? CallingService.VISIT_FEE_CENTS : 0;
    }

    /** "Something isn't in the price guide: the specialist asks Product and Services, and never guesses." */
    @Transactional
    public void askProduct(SignedInUser by, long requestId, Seen seen, String question) {
        calling.mine(by, requestId, seen, CAN_WRITE);
        priceGuide.ask(by, requestId, question);
    }

    // ------------------------------------------------------------------ writing and sending

    /**
     * Writes the quote. Up to $5,000 it is sent at once. Above $5,000 it waits for the sales
     * manager's check, and the request keeps its status until then.
     */
    @Transactional
    public void write(SignedInUser by, long requestId, WriteQuote typed) {
        RequestRow request = calling.mine(by, requestId, typed.seen(), CAN_WRITE);
        if (StatusService.PHOTOS_RECEIVED.equals(request.status()) && !request.listChecked()) {
            throw new Refused("Go through the list and photos first, and mark them as complete.");
        }
        if (request.quoteWaitingCents() != null) {
            throw new Refused("A quote waits for the sales manager's check already. Take it back first.");
        }
        if (StatusService.QUOTE_SENT.equals(request.status()) && !newQuoteNeeded(request)) {
            throw new Refused("The quote is sent. Write a new one when the customer asks for a change.");
        }
        homeCheck.needsDocument(request);
        if (!Boolean.TRUE.equals(typed.askedFor()) || !Boolean.TRUE.equals(typed.numbersMatch())
                || !Boolean.TRUE.equals(typed.fitsPhotos())) {
            throw new Refused("Answer the three questions of the check with yes before you send the price.");
        }
        String electrician = Words.tidy(typed.electrician());
        if (electrician != null && electrician.length() > 600) {
            throw new Refused("Please keep what an electrician must do first under 600 letters.");
        }
        // A quote can only contain the price guide's smart devices, at the guide's prices of this moment.
        Map<Integer, Piece> sold = new HashMap<>();
        List<Piece> inOrder = priceGuide.sold();
        for (Piece piece : inOrder) {
            sold.put(piece.id(), piece);
        }
        Map<Integer, Integer> howMany = new HashMap<>();
        for (QuoteLineEntry line : typed.lines() == null ? List.<QuoteLineEntry>of() : typed.lines()) {
            if (line == null || line.howMany() == null || line.howMany() == 0) {
                continue;
            }
            if (line.pieceId() == null || !sold.containsKey(line.pieceId())) {
                throw new Refused("One of the smart devices isn't in the price guide. If something is missing, ask Product "
                        + "and Services, and never guess.");
            }
            if (line.howMany() < 0 || line.howMany() > MOST_OF_A_PIECE) {
                throw new Refused("How many: " + sold.get(line.pieceId()).name() + "? Type a number from 0 to "
                        + String.format(Locale.US, "%,d", MOST_OF_A_PIECE) + ".");
            }
            if (howMany.put(line.pieceId(), line.howMany()) != null) {
                throw new Refused(sold.get(line.pieceId()).name() + " is in the quote twice. Put it on one line.");
            }
        }
        if (howMany.isEmpty()) {
            throw new Refused("The quote is empty. Say how many of each smart device the customer gets.");
        }
        long total = 0;
        for (Piece piece : inOrder) {
            total += piece.priceCents() * howMany.getOrDefault(piece.id(), 0);
        }
        OffsetDateTime now = clock.now();
        long quoteId = quotes.write(requestId, total, credit(requestId), electrician, by.personId(), now);
        int position = 1;
        for (Piece piece : inOrder) {
            if (howMany.containsKey(piece.id())) {
                quotes.line(quoteId, position++, piece.id(), piece.name(), piece.unit(), piece.priceCents(),
                        howMany.get(piece.id()));
            }
        }
        if (total > CHECK_ABOVE_CENTS) {
            history.record(by, "Wrote a quote of " + PriceGuideService.dollars(total)
                    + ": it waits for the sales manager's check", record(requestId));
            return;
        }
        quotes.send(quoteId, now, validUntil());
        sent(request, total);
        history.record(by, "Sent a quote of " + PriceGuideService.dollars(total), record(requestId));
    }

    /**
     * Whether a sent quote may be replaced: the customer asked for fewer rooms or has an open question
     * about the price, or the price is no longer valid. Otherwise the quote is done.
     */
    public boolean newQuoteNeeded(RequestRow request) {
        return request.fewerRooms() != null || request.openQuestion() != null
                || (request.quoteValidUntil() != null && clock.today().isAfter(request.quoteValidUntil()));
    }

    private LocalDate validUntil() {
        return clock.today().plusDays(VALID_DAYS);
    }

    private void sent(RequestRow request, long total) {
        statuses.set(request.id(), StatusService.QUOTE_SENT, StatusService.CUSTOMER);
        // Each quote gets its own email, also a new one that replaces an older one.
        emails.send(request.customerId(), request.id(), "quote", null, request.email(), request.firstName(),
                "Your price is ready",
                "Your price is " + PriceGuideService.dollars(total) + ". It's one fixed price, with every smart device "
                        + "listed, and it's valid until " + DAY.format(validUntil()) + ".",
                accounts.pageOf(request.customerId()).orElse(null));
    }

    /** The writer changes their mind while the quote waits: it will never be sent, and a new one can be written. */
    @Transactional
    public void takeBack(SignedInUser by, long requestId, Seen seen) {
        calling.mine(by, requestId, seen, CAN_WRITE);
        Saved waiting = quotes.waiting(requestId)
                .orElseThrow(() -> new Refused("No quote waits for the sales manager's check."));
        quotes.sendBack(waiting.id(), by.personId(), clock.now(), null);
        history.record(by, "Took back a quote of " + PriceGuideService.dollars(waiting.totalCents()), record(requestId));
    }

    // ------------------------------------------------------------------ the sales manager's check

    /**
     * Nobody checks their own quote. This is asked before the check itself, so the refusal is
     * written in the history and stays there.
     */
    public void notTheWriter(SignedInUser by, long quoteId) {
        Saved quote = quotes.byId(quoteId).orElseThrow(QuoteService::noSuchQuote);
        if (by.personId() == null || by.personId() == quote.writtenById()) {
            history.record(by, "Refused: tried to check a quote they wrote themselves", record(quote.requestId()));
            throw new Refused("You wrote this quote, so someone else has to check it.");
        }
    }

    /** The check: someone else looked at the quote, and it is sent in the same step. */
    @Transactional
    public long check(SignedInUser by, long quoteId) {
        Saved quote = waitingQuote(quoteId);
        if (by.personId() == null || by.personId() == quote.writtenById()) {
            throw new Refused("You wrote this quote, so someone else has to check it.");
        }
        RequestRow request = requests.byId(quote.requestId()).orElseThrow();
        // We asked for something again while the quote waited, so it was written from an older list.
        if (quote.writtenAt().isBefore(request.since())) {
            throw new Refused("The list changed after this quote was written. Send it back, so a new one is written.");
        }
        quotes.checkAndSend(quoteId, by.personId(), clock.now(), validUntil());
        sent(request, quote.totalCents());
        history.record(by, "Checked and sent a quote of " + PriceGuideService.dollars(quote.totalCents()),
                record(request.id()));
        return request.customerId();
    }

    /** The check found something: the quote goes back to its writer with the reason, and is never sent. */
    @Transactional
    public long sendBack(SignedInUser by, long quoteId, String typed) {
        Saved quote = waitingQuote(quoteId);
        String why = Words.tidy(typed);
        if (why == null) {
            throw new Refused("Write what has to change, so the specialist can write a new quote.");
        }
        if (why.length() > 500) {
            throw new Refused("Please keep it under 500 letters.");
        }
        RequestRow request = requests.byId(quote.requestId()).orElseThrow();
        quotes.sendBack(quoteId, by.personId(), clock.now(), why);
        notes.add(request.customerId(), "The quote of " + PriceGuideService.dollars(quote.totalCents())
                + " was sent back: " + why, by.personId(), clock.now());
        history.record(by, "Sent a quote back", record(request.id()));
        return request.customerId();
    }

    /** Holds the quote's request, so a check and a take-back at the same moment go one after the other. */
    private Saved waitingQuote(long quoteId) {
        long requestId = quotes.byId(quoteId).orElseThrow(QuoteService::noSuchQuote).requestId();
        requests.hold(requestId);
        Saved quote = quotes.byId(quoteId).orElseThrow(QuoteService::noSuchQuote);
        RequestRow request = requests.byId(requestId).orElseThrow();
        if (!quote.waits()) {
            throw new Refused("This quote doesn't wait for a check any more. Look at the record again.");
        }
        if (!CAN_WRITE.contains(request.status())) {
            throw new Refused("This request is " + request.status().toLowerCase(Locale.ROOT)
                    + ". Its quote can't be sent any more.");
        }
        return quote;
    }

    /** The quotes that wait for a check, for the sales manager's page. */
    public List<Quote.ToCheck> toCheck(SignedInUser reader) {
        return quotes.toCheck(reader.personId());
    }

    // ------------------------------------------------------------------ reading

    /** Every quote of a request, oldest first, as the person reading the record sees them. */
    public List<Quote> onRecord(RequestRow request, SignedInUser reader) {
        List<Saved> all = quotes.ofRequest(request.id());
        Long current = quotes.current(request.id()).map(Saved::id).orElse(null);
        boolean open = CAN_WRITE.contains(request.status());
        List<Quote> shown = new ArrayList<>();
        for (Saved quote : all) {
            String state = quote.sentAt() != null ? Quote.SENT
                    : quote.sentBackAt() == null ? Quote.WAITING
                    : quote.sentBackWhy() == null ? Quote.TAKEN_BACK : Quote.SENT_BACK;
            boolean youMayCheck = quote.waits() && open && reader != null && reader.may(CHECK)
                    && reader.personId() != null && reader.personId() != quote.writtenById();
            shown.add(new Quote(quote.id(), state, current != null && current == quote.id(), quotes.linesOf(quote.id()),
                    quote.totalCents(), quote.visitCreditCents(), quote.electrician(), quote.writtenBy(),
                    quote.writtenAt(), quote.checkedBy(), quote.checkedAt(), quote.sentAt(), quote.validUntil(),
                    quote.sentBackWhy(), youMayCheck));
        }
        return shown;
    }

    /** The price as its customer sees it: the newest quote we sent. Half when they sign, half after testing. */
    public Optional<Quote.Mine> mine(long requestId) {
        return quotes.current(requestId).map(quote -> {
            List<Line> lines = quotes.linesOf(quote.id());
            long atSigning = Math.max(0, quote.totalCents() / 2 - quote.visitCreditCents());
            // When the visit cost more than the first half, the rest of it comes off the second half.
            long afterTesting = Math.max(0, quote.totalCents() - quote.visitCreditCents() - atSigning);
            return new Quote.Mine(quote.id(), lines, quote.totalCents(), quote.visitCreditCents(),
                    atSigning, afterTesting, quote.electrician(),
                    quote.sentAt(), quote.validUntil(), !clock.today().isAfter(quote.validUntil()));
        });
    }

    // ------------------------------------------------------------------ the customer and their price

    /** "Ask a question about your price": Sales and Marketing sees it on the record, and answers. */
    @Transactional
    public void ask(SignedInUser customer, long requestId, String typed) {
        RequestRow request = homeCheck.own(customer, requestId);
        if (!StatusService.QUOTE_SENT.equals(request.status())) {
            throw new Refused("You can ask about your price once we have sent it.");
        }
        String question = Words.tidy(typed);
        if (question == null) {
            throw new Refused("Please write your question.");
        }
        if (question.length() > 1000) {
            throw new Refused("Please keep your question under 1,000 letters.");
        }
        String note = RequestRepository.PRICE_QUESTION + question;
        if (note.equals(request.openQuestion())) {
            throw new Refused("We have this question already. A sales specialist will answer you.");
        }
        notes.addFromCustomer(request.customerId(), note, clock.now());
        history.record(customer, "Asked a question about the price", record(requestId));
    }

    /** The answer goes to the customer by email, and the question is then answered. */
    @Transactional
    public void answer(SignedInUser by, long requestId, Seen seen, String typed) {
        RequestRow request = calling.mine(by, requestId, seen, List.of(StatusService.QUOTE_SENT));
        if (request.openQuestion() == null) {
            throw new Refused("The customer has no question that waits for an answer.");
        }
        String answer = Words.tidy(typed);
        if (answer == null) {
            throw new Refused("Write your answer.");
        }
        if (answer.length() > 1000) {
            throw new Refused("Please keep your answer under 1,000 letters.");
        }
        String asked = request.openQuestion().substring(RequestRepository.PRICE_QUESTION.length());
        emails.send(request.customerId(), requestId, "price-answer", null, request.email(), request.firstName(),
                "About your price",
                "You asked: \"" + asked + "\" Our answer: " + answer,
                accounts.pageOf(request.customerId()).orElse(null));
        notes.add(request.customerId(), "We answered the question about the price: " + answer, by.personId(),
                clock.now());
        history.record(by, "Answered a question about the price", record(requestId));
    }

    /** The customer says no. We thank them, and save their reason, so later we can count why people leave. */
    @Transactional
    public void sayNo(SignedInUser customer, long requestId, String typed) {
        RequestRow request = homeCheck.own(customer, requestId);
        if (!StatusService.QUOTE_SENT.equals(request.status())) {
            throw new Refused("There is no price to say no to right now.");
        }
        String reason = Words.tidy(typed);
        if (reason == null) {
            throw new Refused("Please tell us why. It helps us do better.");
        }
        if (reason.length() > 500) {
            throw new Refused("Please keep your reason under 500 letters.");
        }
        requests.callAt(requestId, null, null);
        statuses.close(requestId, SAID_NO);
        notes.addFromCustomer(request.customerId(), "Said no to the price. Their reason: \"" + reason + "\"",
                clock.now());
        emails.send(request.customerId(), requestId, "said-no", null, request.email(), request.firstName(),
                "Thank you for telling us",
                "Thank you for looking at our price, and for telling us why it isn't right for you. We've closed "
                        + "your request. If you'd like our help again, ask us any time.",
                accounts.pageOf(request.customerId()).orElse(null));
        history.record(customer, "Said no to the price", record(requestId));
    }

    private static String record(long requestId) {
        return "Request " + requestId;
    }

    private static NotFound noSuchRequest() {
        return new NotFound("There is no request with this number.");
    }

    private static NotFound noSuchQuote() {
        return new NotFound("There is no quote with this number.");
    }
}
