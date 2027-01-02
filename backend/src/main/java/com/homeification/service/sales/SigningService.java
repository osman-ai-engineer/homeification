package com.homeification.service.sales;

import com.homeification.config.ApiErrors.NotFound;
import com.homeification.config.ApiErrors.Refused;
import com.homeification.model.customerservice.Refund;
import com.homeification.model.finance.Payment;
import com.homeification.model.legal.AgreementTerms.Version;
import com.homeification.model.operations.Installation;
import com.homeification.model.sales.Agreement;
import com.homeification.model.sales.Agreement.ReceiptLine;
import com.homeification.model.sales.Customer;
import com.homeification.model.sales.Home;
import com.homeification.model.sales.Quote;
import com.homeification.model.sales.RequestRow;
import com.homeification.model.sales.SalesRequests.Sign;
import com.homeification.model.security.SignedInUser;
import com.homeification.repository.operations.VisitRepository;
import com.homeification.repository.sales.AgreementRepository;
import com.homeification.repository.sales.CustomerRepository;
import com.homeification.repository.sales.HomeRepository;
import com.homeification.repository.sales.NoteRepository;
import com.homeification.repository.sales.RequestRepository;
import com.homeification.service.customerservice.RefundService;
import com.homeification.service.finance.PaymentService;
import com.homeification.service.legal.AgreementTermsService;
import com.homeification.service.operations.InstallationService;
import com.homeification.service.product.PriceGuideService;
import com.homeification.service.security.CustomerAccountService;
import com.homeification.service.shared.StatusService;
import com.homeification.service.shared.Words;
import com.homeification.service.technology.CompanyClock;
import com.homeification.service.technology.EmailService;
import com.homeification.service.technology.HistoryService;
import com.homeification.service.technology.WorkingDays;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Step 5 of the journey: the customer says yes. A request moves on only with three things: a
 * signature, the first payment and the day. They are saved in one piece of work, or none of them is.
 * A signed agreement is never changed. The customer can cancel: up to two working days before the
 * installation they get the whole first payment back, and later the customer support manager decides.
 */
@Service
public class SigningService {

    public static final String CANCELLED = "cancelled";

    /** "Project cancelled at least two working days before installation: full refund." */
    public static final int FREE_CANCEL_WORKING_DAYS = 2;

    /** A customer can cancel on their own page until the team is in their home. */
    private static final List<String> CAN_CANCEL = List.of(StatusService.SIGNED_AND_PAID, StatusService.ORDERED,
            StatusService.SMART_DEVICES_ARRIVED, StatusService.READY_TO_INSTALL);

    private static final int LONGEST_NAME = 100;
    private static final int LONGEST_ADDRESS = 200;
    private static final int BIGGEST_PICTURE = 200 * 1024;
    private static final int WIDEST_PICTURE = 1600;
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};
    private static final String PNG_DATA = "data:image/png;base64,";

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy", Locale.US);
    private static final DateTimeFormatter WEEKDAY = DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.US);
    private static final DateTimeFormatter SHORT_DAY = DateTimeFormatter.ofPattern("MMMM d", Locale.US);

    private final HomeCheckService homeCheck;
    private final RequestRepository requests;
    private final QuoteService quotes;
    private final HomeRepository homes;
    private final CustomerRepository customers;
    private final NoteRepository notes;
    private final VisitRepository visits;
    private final AgreementRepository agreements;
    private final AgreementTermsService terms;
    private final InstallationService installations;
    private final PaymentService payments;
    private final RefundService refunds;
    private final StatusService statuses;
    private final EmailService emails;
    private final CustomerAccountService accounts;
    private final HistoryService history;
    private final CompanyClock clock;

    public SigningService(HomeCheckService homeCheck, RequestRepository requests, QuoteService quotes,
            HomeRepository homes, CustomerRepository customers, NoteRepository notes, VisitRepository visits,
            AgreementRepository agreements, AgreementTermsService terms, InstallationService installations,
            PaymentService payments, RefundService refunds, StatusService statuses, EmailService emails,
            CustomerAccountService accounts, HistoryService history, CompanyClock clock) {
        this.homeCheck = homeCheck;
        this.requests = requests;
        this.quotes = quotes;
        this.homes = homes;
        this.customers = customers;
        this.notes = notes;
        this.visits = visits;
        this.agreements = agreements;
        this.terms = terms;
        this.installations = installations;
        this.payments = payments;
        this.refunds = refunds;
        this.statuses = statuses;
        this.emails = emails;
        this.accounts = accounts;
        this.history = history;
        this.clock = clock;
    }

    // ------------------------------------------------------------------ what the customer needs to say yes

    /** The days, the agreement and the first payment, while the customer has a price they can say yes to. */
    public Optional<Agreement.ToSign> toSign(long requestId) {
        RequestRow request = requests.byId(requestId).orElseThrow();
        if (!StatusService.QUOTE_SENT.equals(request.status())) {
            return Optional.empty();
        }
        return quotes.mine(requestId).map(quote -> {
            Home home = homes.byId(request.homeId()).orElseThrow();
            Optional<Installation.Saved> kept = installations.of(requestId);
            List<LocalDate> days = new ArrayList<>(installations.daysToPickFrom());
            // The day we keep for them is theirs to pick again, also when nobody else can pick it any more.
            kept.map(Installation.Saved::day).filter(day -> !days.contains(day))
                    .ifPresent(day -> {
                        days.add(day);
                        days.sort(null);
                    });
            String whyNot = whyNot(request, quote, days.isEmpty());
            return new Agreement.ToSign(quote.id(), days, kept.map(Installation.Saved::day).orElse(null),
                    kept.map(Installation.Saved::heldUntil).orElse(null),
                    text(request, home.address(), quote, terms.current(), null),
                    isEmpty(home.address()), quote.atSigningCents(), whyNot);
        });
    }

    private static String whyNot(RequestRow request, Quote.Mine quote, boolean noDays) {
        if (request.quoteWaitingCents() != null) {
            return "We're writing you a new price. We email you when it's ready, and then you can say yes here.";
        }
        if (!quote.valid()) {
            return "This price was valid until " + DAY.format(quote.validUntil()) + ". A sales specialist writes you "
                    + "a new one, and we email you when it's ready.";
        }
        if (noDays) {
            return "We have no free day for your installation right now. Please contact us, and we'll find one together.";
        }
        return null;
    }

    /**
     * The agreement, in plain words. Its first lines say what the customer gets, what it costs, when
     * they pay and how they can cancel. Then come Legal and Compliance's terms, in the version that
     * is valid today. Before a day is picked, the page shows where the day will stand.
     */
    private String text(RequestRow request, String address, Quote.Mine quote, Version version, LocalDate day) {
        StringBuilder text = new StringBuilder();
        text.append("YOUR AGREEMENT WITH HOMEIFICATION\n");
        text.append("Homeification is a fictional company, made for teaching. This agreement is part of a demo: "
                + "nothing is really sold, installed or paid.\n");
        text.append("This is an agreement between Homeification and ").append(request.customer()).append(".\n\n");

        text.append("WHAT YOU GET\n");
        for (Quote.Line line : quote.lines()) {
            text.append(line.howMany()).append(" x ").append(line.piece()).append(", ")
                    .append(PriceGuideService.dollars(line.priceCents())).append(' ').append(line.unit()).append(": ")
                    .append(PriceGuideService.dollars(line.totalCents())).append('\n');
        }
        text.append("We bring every smart device, install it, and test it together with you.\n");
        if (!isEmpty(quote.electrician())) {
            text.append(quote.electrician()).append('\n');
        }

        text.append("\nWHAT IT COSTS\n");
        text.append(PriceGuideService.dollars(quote.totalCents()))
                .append(" in total. It is one fixed price, and it doesn't go up.\n");

        text.append("\nWHEN YOU PAY\n");
        if (quote.atSigningCents() > 0) {
            text.append(PriceGuideService.dollars(quote.atSigningCents())).append(" today, when you sign.");
        } else {
            text.append("Nothing today.");
        }
        if (quote.visitCreditCents() > 0) {
            text.append(" You paid ").append(PriceGuideService.dollars(quote.visitCreditCents()))
                    .append(" for our visit, and we took it off.");
        }
        text.append('\n').append(PriceGuideService.dollars(quote.afterTestingCents()))
                .append(" after the installation, only once you have tested everything and it works.\n");

        text.append("\nHOW YOU CAN CANCEL\n");
        text.append("You can cancel on your page. If you cancel two working days or more before your installation "
                + "day, you get back everything you paid when you signed.");
        if (quote.visitCreditCents() > 0) {
            text.append(" The ").append(PriceGuideService.dollars(quote.visitCreditCents()))
                    .append(" for the visit we made isn't paid back.");
        }
        text.append("\nIf you cancel later than that, our customer support manager decides what you get back, and "
                + "tells you why.\n");

        text.append("\nYOUR INSTALLATION DAY\n");
        text.append(day == null ? "The day you pick on this page" : DAY.format(day));
        text.append(isEmpty(address) ? ", at the address you type on this page.\n" : ", at " + address + ".\n");

        text.append('\n').append(version.text()).append("\n\n");
        text.append("These are version ").append(version.version()).append(" of our terms, valid from ")
                .append(DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.US).format(version.validFrom())).append('.');
        return text.toString();
    }

    // ------------------------------------------------------------------ "It costs too much"

    /**
     * The customer asks for a price with fewer rooms. The price they have stays as it is, and a sales
     * specialist writes a new quote: "a quote that was sent never changes".
     */
    @Transactional
    public void fewerRooms(SignedInUser customer, long requestId, String typed) {
        RequestRow request = homeCheck.own(customer, requestId);
        if (!StatusService.QUOTE_SENT.equals(request.status())) {
            throw new Refused("You can ask for a smaller price once we have sent you one.");
        }
        if (request.fewerRooms() != null || request.quoteWaitingCents() != null) {
            throw new Refused("We're writing you a new price already. We email you when it's ready.");
        }
        String which = Words.tidy(typed);
        if (which == null) {
            throw new Refused("Tell us which rooms matter most to you, so we know where to start.");
        }
        if (which.length() > 500) {
            throw new Refused("Please keep it under 500 letters.");
        }
        notes.addFromCustomer(request.customerId(), RequestRepository.FEWER_ROOMS + which, clock.now());
        history.record(customer, "Asked for a price with fewer rooms", record(requestId));
    }

    // ------------------------------------------------------------------ "Yes, go ahead"

    /**
     * The customer picks a day, signs and pays, in one step. When the payment works, the signature,
     * the payment and the day are saved together, and the request goes to Project Management. When
     * the payment fails, nothing is signed and nothing is ordered: the failed payment is saved, the
     * day is kept for 24 hours, and the answer is false.
     */
    @Transactional
    public boolean sign(SignedInUser customer, long requestId, Sign body) {
        RequestRow request = homeCheck.own(customer, requestId);
        if (!StatusService.QUOTE_SENT.equals(request.status())) {
            throw new Refused(agreements.ofRequest(requestId).isPresent()
                    ? "You signed and paid already. Look at your page again."
                    : "There is no price to say yes to right now.");
        }
        Quote.Mine quote = quotes.mine(requestId)
                .orElseThrow(() -> new Refused("There is no price to say yes to right now."));
        if (body.quoteId() == null || body.quoteId() != quote.id()) {
            throw new Refused("Your price changed while you were looking at it. Look at your page again.");
        }
        String whyNot = whyNot(request, quote, false);
        if (whyNot != null) {
            // Sales and Marketing sees an old price on its list, and writes a new quote.
            throw new Refused(whyNot);
        }
        Home home = homes.byId(request.homeId()).orElseThrow();
        String address = home.address();
        if (isEmpty(address)) {
            address = Words.tidy(body.address());
            if (address == null) {
                throw new Refused("Type the address of your home. We can't come without it.");
            }
            if (address.length() > LONGEST_ADDRESS) {
                throw new Refused("Please keep your address under " + LONGEST_ADDRESS + " letters.");
            }
        }
        LocalDate day;
        try {
            day = LocalDate.parse(body.day() == null ? "" : body.day().strip());
        } catch (DateTimeParseException e) {
            throw new Refused("Pick a day for your installation.");
        }
        if (!Boolean.TRUE.equals(body.agreed())) {
            throw new Refused("Tick the box to say that you read the agreement and agree to it.");
        }
        String name = typedName(body.typedName(), request.customer());
        byte[] picture = picture(body.drawn());
        if (name == null && picture == null) {
            throw new Refused("Sign the agreement: draw your signature, or type your name.");
        }

        if (isEmpty(home.address())) {
            homes.address(home.id(), address);
        }
        Installation.Saved installation = installations.take(requestId, day);
        Long payment;
        if (quote.atSigningCents() > 0) {
            boolean works = !Boolean.FALSE.equals(body.paymentWorks());
            payment = payments.pay(requestId, PaymentService.FIRST, quote.atSigningCents(), works);
            if (!works) {
                history.record(customer, "The first payment failed: the day is kept until "
                        + Words.when(installation.heldUntil()), record(requestId));
                return false;
            }
        } else {
            // The visit they paid for covers the whole first payment, so that payment stands for it.
            payment = visits.paymentOfMade(requestId)
                    .orElseThrow(() -> new IllegalStateException("A first payment of nothing, without a visit."));
        }
        Version version = terms.current();
        OffsetDateTime now = clock.now();
        agreements.add(requestId, quote.id(), version.id(), text(request, address, quote, version, day), name, picture,
                now, payment, installation.id());
        installations.confirm(installation);
        statuses.handOver(requestId, StatusService.SIGNED_AND_PAID, StatusService.PROJECTS);
        String paid = quote.atSigningCents() > 0 ? ", and paid " + PriceGuideService.dollars(quote.atSigningCents()) : "";
        notes.addFromCustomer(request.customerId(), "Said yes: signed the agreement" + paid + ". The installation is on "
                + WEEKDAY.format(day) + ".", now);
        emails.send(request.customerId(), requestId, "signed", null, request.email(), request.firstName(),
                "Thank you, " + request.firstName() + ". We'll see you on " + SHORT_DAY.format(day) + ".",
                "We have your signed agreement" + (quote.atSigningCents() > 0
                        ? " and your first payment of " + PriceGuideService.dollars(quote.atSigningCents()) : "")
                        + ". Your installation is on " + WEEKDAY.format(day) + ". Your agreement and your receipt "
                        + "are on your page, and you can print them there.",
                accounts.pageOf(request.customerId()).orElse(null));
        history.record(customer, "Signed the agreement, paid, and picked " + day + " for the installation",
                record(requestId));
        return true;
    }

    /**
     * A typed signature is the customer's own name: at least two letters, and the name we know them
     * by. Capitals and extra spaces don't matter. Nothing typed is nothing: they can draw instead.
     */
    public static String typedName(String typed, String customer) {
        String name = Words.tidy(typed);
        if (name == null) {
            return null;
        }
        if (name.length() > LONGEST_NAME) {
            throw new Refused("Please keep your name under " + LONGEST_NAME + " letters.");
        }
        String known = customer.strip().replaceAll("\\s+", " ");
        if (name.codePoints().filter(Character::isLetter).count() < 2) {
            throw new Refused("Type your full name to sign: " + known + ". Or draw your signature.");
        }
        String tidy = name.replaceAll("\\s+", " ");
        if (!tidy.equalsIgnoreCase(known)) {
            throw new Refused("Type your own name to sign: " + known + ". Or draw your signature.");
        }
        return tidy;
    }

    /**
     * The drawn signature as a small PNG picture, or nothing when none was drawn. Only a real PNG of
     * a small size is kept, and an empty drawing is no signature.
     */
    public static byte[] picture(String drawn) {
        if (drawn == null || drawn.isBlank()) {
            return null;
        }
        Refused unreadable = new Refused("We couldn't read your drawn signature. Please draw it again, or type your name.");
        String data = drawn.strip();
        if (data.startsWith("data:")) {
            if (!data.startsWith(PNG_DATA)) {
                throw unreadable;
            }
            data = data.substring(PNG_DATA.length());
        }
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(data);
        } catch (IllegalArgumentException e) {
            throw unreadable;
        }
        if (bytes.length > BIGGEST_PICTURE) {
            throw new Refused("Your drawn signature is too big to save. Please draw it again, or type your name.");
        }
        if (bytes.length < PNG.length || !java.util.Arrays.equals(bytes, 0, PNG.length, PNG, 0, PNG.length)) {
            throw unreadable;
        }
        BufferedImage image;
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            Iterator<ImageReader> readers = ImageIO.getImageReadersByFormatName("png");
            if (in == null || !readers.hasNext()) {
                throw unreadable;
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(in);
                // The size is read first, so a picture that only pretends to be small is never opened.
                if (reader.getWidth(0) > WIDEST_PICTURE || reader.getHeight(0) > WIDEST_PICTURE) {
                    throw unreadable;
                }
                image = reader.read(0);
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException e) {
            throw unreadable;
        }
        int first = image.getRGB(0, 0);
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                if (image.getRGB(x, y) != first) {
                    return bytes;
                }
            }
        }
        throw new Refused("Your signature is empty. Draw it, or type your name.");
    }

    // ------------------------------------------------------------------ after signing

    /** The customer's day and what they paid, from the moment they signed. */
    public Optional<Agreement.Mine> mine(long requestId, String status) {
        return agreements.ofRequest(requestId).map(agreement -> {
            LocalDate day = installations.newestDay(requestId);
            boolean canCancel = CAN_CANCEL.contains(status);
            // When we couldn't come, cancelling gives everything back, however near the day is.
            boolean moneyBack = installations.of(requestId).map(Installation.Saved::moneyBack).orElse(false);
            return new Agreement.Mine(day, agreement.signedAt(), payments.firstPaymentOf(requestId), canCancel,
                    canCancel && (moneyBack || freeToCancel(day)), lastFreeDay(day), refunds.mine(requestId));
        });
    }

    /** "Cancelled at least two working days before installation: full refund." */
    private boolean freeToCancel(LocalDate installationDay) {
        return WorkingDays.between(clock.today(), installationDay) >= FREE_CANCEL_WORKING_DAYS;
    }

    /** The last day on which cancelling still gives everything back. */
    private static LocalDate lastFreeDay(LocalDate installationDay) {
        LocalDate day = installationDay;
        while (WorkingDays.between(day, installationDay) < FREE_CANCEL_WORKING_DAYS) {
            day = day.minusDays(1);
        }
        return day;
    }

    /**
     * "Cancel my installation". Two working days or more before the day, the refund policy approves
     * the whole first payment by itself, and Finance pays it. Later, the customer support manager
     * decides. `saidFullRefund` is what the page told the customer: if that is no longer true, nothing
     * is cancelled, and they look again.
     */
    @Transactional
    public void cancel(SignedInUser customer, long requestId, Boolean saidFullRefund) {
        RequestRow request = homeCheck.own(customer, requestId);
        if (!CAN_CANCEL.contains(request.status())) {
            throw new Refused(StatusService.CLOSED.equals(request.status())
                    ? "This request is closed already."
                    : "You can't cancel on this page right now. Please contact us.");
        }
        Installation.Saved installation = installations.of(requestId)
                .orElseThrow(() -> new IllegalStateException("A signed request without a day."));
        boolean couldNotCome = installation.moneyBack();
        boolean free = couldNotCome || freeToCancel(installation.day());
        if (saidFullRefund == null || saidFullRefund != free) {
            throw new Refused("What you get back changed while you were looking at this page. Look at it again, then decide.");
        }
        long paid = payments.firstPaymentOf(requestId) - refunds.approvedOf(requestId);
        String when = WEEKDAY.format(installation.day());
        String back;
        if (paid <= 0) {
            back = "Nothing was paid when you signed, so there is nothing to pay back.";
        } else if (free) {
            refunds.approvedByPolicy(requestId, null, paid, couldNotCome
                    ? "We couldn't come on " + when + ", and the customer cancelled: the whole first payment goes back."
                    : "Cancelled two working days or more before the installation on " + when
                            + ": the whole first payment goes back.", null);
            back = "You get back the " + PriceGuideService.dollars(paid) + " you paid when you signed. Our Finance team "
                    + "pays it, and we email you when it's done.";
        } else {
            refunds.toDecide(requestId, null, null, paid, "Cancelled less than two working days before the installation on "
                    + when + ". The first payment was " + PriceGuideService.dollars(paid) + ".", null);
            back = "You cancelled less than two working days before the installation, so our customer support manager "
                    + "decides what you get back. We email you the decision, with the reason.";
        }
        statuses.close(requestId, CANCELLED);
        notes.addFromCustomer(request.customerId(), "Cancelled the installation on " + when + ".", clock.now());
        emails.send(request.customerId(), requestId, "cancelled", null, request.email(), request.firstName(),
                "We cancelled your installation",
                "Your installation on " + when + " is cancelled, and nobody comes to your home. " + back,
                accounts.pageOf(request.customerId()).orElse(null));
        history.record(customer, "Cancelled the installation on " + installation.day()
                + (free ? ": full refund by the policy" : ": the customer support manager decides the refund"),
                record(requestId));
    }

    // ------------------------------------------------------------------ the agreement and the receipt

    /** The signed agreement of a customer's own request. Someone else's is answered like one that doesn't exist. */
    public Agreement.Signed agreementOf(SignedInUser customer, long requestId) {
        theirs(customer, requestId);
        return onRecord(requestId).orElseThrow(() -> new NotFound("This request has no signed agreement."));
    }

    /** The signed agreement, for the customer's record. */
    public Optional<Agreement.Signed> onRecord(long requestId) {
        return agreements.ofRequest(requestId).map(agreement -> {
            Customer customer = customers.byId(requests.customerOf(requestId).orElseThrow()).orElseThrow();
            String image = agreement.signatureImage() == null ? null
                    : PNG_DATA + Base64.getEncoder().encodeToString(agreement.signatureImage());
            return new Agreement.Signed(requestId, customer.name(), agreement.termsVersion(), agreement.text(),
                    agreement.signedName(), image, agreement.signedAt());
        });
    }

    /** The receipt of a customer's own request: every payment that worked, and every refund we paid. */
    public Agreement.Receipt receiptOf(SignedInUser customer, long requestId) {
        theirs(customer, requestId);
        Customer who = customers.byId(customer.customerId()).orElseThrow();
        List<ReceiptLine> paid = new ArrayList<>();
        for (Payment payment : payments.ofRequest(requestId)) {
            if (payment.worked()) {
                paid.add(new ReceiptLine(PaymentService.FIRST.equals(payment.whatFor())
                        ? "First payment, when you signed" : PaymentService.VISIT.equals(payment.whatFor())
                        ? "Our visit to check your home" : PaymentService.LAST.equals(payment.whatFor())
                        ? "Last payment, after you tested everything" : payment.whatFor(), payment.amountCents(),
                        payment.paidAt()));
            }
        }
        List<ReceiptLine> paidBack = new ArrayList<>();
        for (Refund.Mine refund : refunds.mine(requestId)) {
            if (refund.paidAt() != null) {
                paidBack.add(new ReceiptLine("Refund", refund.approvedCents(), refund.paidAt()));
            }
        }
        if (paid.isEmpty()) {
            throw new NotFound("This request has no receipt yet.");
        }
        return new Agreement.Receipt(requestId, who.name(), paid, paidBack);
    }

    private void theirs(SignedInUser customer, long requestId) {
        Long customerId = customer.customerId();
        if (customerId == null || requests.customerOf(requestId).filter(owner -> owner.equals(customerId)).isEmpty()) {
            throw new NotFound("You have no request with this number.");
        }
    }

    private static boolean isEmpty(String text) {
        return text == null || text.isBlank();
    }

    private static String record(long requestId) {
        return "Request " + requestId;
    }
}
