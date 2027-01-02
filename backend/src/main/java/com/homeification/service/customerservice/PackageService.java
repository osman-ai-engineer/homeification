package com.homeification.service.customerservice;

import com.homeification.config.ApiErrors.NotFound;
import com.homeification.config.ApiErrors.Refused;
import com.homeification.model.customerservice.Help;
import com.homeification.model.customerservice.TicketRequests.PayMonth;
import com.homeification.model.customerservice.TicketRequests.TakePackage;
import com.homeification.model.sales.Customer;
import com.homeification.model.security.SignedInUser;
import com.homeification.repository.customerservice.PackageRepository;
import com.homeification.repository.customerservice.PackageRepository.Saved;
import com.homeification.repository.sales.CallRepository;
import com.homeification.repository.sales.CustomerRepository;
import com.homeification.service.finance.PaymentService;
import com.homeification.service.product.PriceGuideService;
import com.homeification.service.security.CustomerAccountService;
import com.homeification.service.shared.Words;
import com.homeification.service.technology.CompanyClock;
import com.homeification.service.technology.EmailService;
import com.homeification.service.technology.HistoryService;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Support packages. Product and Services decides which ones we offer: Plus and Care. A customer
 * whose home is finished can take one on their own page, pays it month by month with the pretend
 * button, and can stop it whenever they like. They don't have to take one: the help articles and
 * the 12-month warranty are theirs anyway. A package gives personal help only while its month is paid.
 */
@Service
public class PackageService {

    public static final String WHAT_FOR = "Support package";
    public static final String READ_GUIDE = "product.package-guide.read";
    public static final String SEE = "service.customers.see";
    public static final String WORK = "service.tickets.work";

    /** Nobody pays further ahead than this. */
    private static final int MOST_DAYS_AHEAD = 60;

    private final PackageRepository packages;
    private final PaymentService payments;
    private final CustomerRepository customers;
    private final CallRepository calls;
    private final EmailService emails;
    private final CustomerAccountService accounts;
    private final HistoryService history;
    private final CompanyClock clock;

    public PackageService(PackageRepository packages, PaymentService payments, CustomerRepository customers,
            CallRepository calls, EmailService emails, CustomerAccountService accounts, HistoryService history,
            CompanyClock clock) {
        this.packages = packages;
        this.payments = payments;
        this.customers = customers;
        this.calls = calls;
        this.emails = emails;
        this.accounts = accounts;
        this.history = history;
        this.clock = clock;
    }

    /** The packages we offer, from Product and Services' guide. */
    public List<Help.Offer> offers() {
        return packages.offers();
    }

    /** The package that gives this customer personal help today: one that runs, with its month paid. */
    public Optional<Saved> active(long customerId) {
        LocalDate today = clock.today();
        return packages.ofCustomer(customerId).filter(has -> paidOn(has, today));
    }

    /** The packages that give personal help today, by the customer's number, for a page that lists many customers. */
    public Map<Long, Saved> activeOfAll() {
        LocalDate today = clock.today();
        return packages.running().stream().filter(has -> paidOn(has, today))
                .collect(Collectors.toMap(Saved::customerId, has -> has));
    }

    private static boolean paidOn(Saved has, LocalDate day) {
        return !has.paidUntil().isBefore(day);
    }

    /** The package a customer has, as their own page shows it, or nothing. */
    public Help.Package mine(long customerId) {
        LocalDate today = clock.today();
        return packages.ofCustomer(customerId)
                .map(has -> new Help.Package(has.id(), has.key(), has.name(), has.priceCents(), has.startedAt(),
                        has.paidUntil(), paidOn(has, today), has.nextReviewOn(),
                        packages.months(has.id())))
                .orElse(null);
    }

    /** Every package a customer has or had, for their record. */
    public List<Help.Sold> ofCustomer(long customerId, SignedInUser reader) {
        LocalDate today = clock.today();
        return packages.everyOf(customerId).stream().map(sold -> sold(sold, today, reader)).toList();
    }

    /** Customer Service's "Packages sold": the ones that run first. */
    @Transactional(readOnly = true)
    public List<Help.Sold> sold(SignedInUser reader) {
        LocalDate today = clock.today();
        return packages.all().stream().map(sold -> sold(sold, today, reader)).toList();
    }

    private static Help.Sold sold(PackageRepository.Sold sold, LocalDate today, SignedInUser reader) {
        Saved has = sold.has();
        Customer customer = sold.customer();
        boolean runs = has.endedAt() == null;
        boolean due = runs && has.nextReviewOn() != null && !has.nextReviewOn().isAfter(today);
        return new Help.Sold(has.id(), customer.id(), customer.name(), customer.phone(), has.name(), has.priceCents(),
                has.startedAt(), has.paidUntil(), runs && paidOn(has, today), has.nextReviewOn(), due,
                has.endedAt(), sold.monthsPaid(), due && reader != null && reader.may(WORK));
    }

    // ------------------------------------------------------------------ the customer

    /**
     * Takes a package and pays its first month with the pretend button. The answer is false when
     * the payment didn't work: then the payment is kept as one that failed, and there is no package.
     */
    @Transactional
    public boolean take(SignedInUser customer, TakePackage body) {
        Customer who = held(customer);
        long requestId = packages.newestFinishedRequest(who.id())
                .orElseThrow(() -> new Refused("You can take a package once your home is finished."));
        packages.ofCustomer(who.id()).ifPresent(has -> {
            throw new Refused("You have the " + has.name() + " package already. To change, stop it first.");
        });
        Help.Offer offer = packages.offers().stream().filter(each -> each.key().equals(body.packageKey())).findFirst()
                .orElseThrow(() -> new Refused("Choose a package: Plus or Care."));
        boolean works = !Boolean.FALSE.equals(body.paymentWorks());
        long payment = payments.pay(requestId, WHAT_FOR, offer.priceCents(), works);
        String price = PriceGuideService.dollars(offer.priceCents());
        if (!works) {
            history.record(customer, "A payment of " + price + " for the " + offer.name() + " package failed",
                    "Request " + requestId);
            return false;
        }
        LocalDate today = clock.today();
        LocalDate until = today.plusMonths(1).minusDays(1);
        long id = packages.add(who.id(), offer.id(), offer.name(), offer.priceCents(), clock.now(), until,
                offer.yearlyReview() ? today.plusYears(1) : null);
        packages.addMonth(id, payment, today, until);
        emails.send(who.id(), requestId, "package-taken", null, who.email(), who.firstName(),
                "You have the " + offer.name() + " package",
                "Thank you. You have the " + offer.name() + " package now, for " + price + " a month. It's paid until "
                        + Words.date(until) + ". You can stop it on your page whenever you like.",
                accounts.pageOf(who.id()).orElse(null));
        history.record(customer, "Took the " + offer.name() + " package, and paid " + price + " for the first month",
                "Request " + requestId);
        return true;
    }

    /** Pays the next month. `paidUntil` is what the page showed, so a double click pays once. */
    @Transactional
    public boolean payMonth(SignedInUser customer, PayMonth body) {
        Customer who = held(customer);
        Saved has = packages.ofCustomer(who.id()).orElseThrow(() -> new Refused("You have no package to pay for."));
        if (body.paidUntil() == null || !has.paidUntil().toString().equals(body.paidUntil().strip())) {
            throw new Refused("Your page is out of date. Look at it again before you pay.");
        }
        LocalDate today = clock.today();
        if (has.paidUntil().isAfter(today.plusDays(MOST_DAYS_AHEAD))) {
            throw new Refused("Your package is paid until " + Words.date(has.paidUntil()) + ". You can pay the next "
                    + "month later.");
        }
        long requestId = packages.newestFinishedRequest(who.id()).orElseThrow();
        boolean works = !Boolean.FALSE.equals(body.paymentWorks());
        long payment = payments.pay(requestId, WHAT_FOR, has.priceCents(), works);
        String price = PriceGuideService.dollars(has.priceCents());
        if (!works) {
            history.record(customer, "A payment of " + price + " for the " + has.name() + " package failed",
                    "Request " + requestId);
            return false;
        }
        // A month that ran out starts again today: nobody pays for days that are over.
        LocalDate from = has.paidUntil().isBefore(today) ? today : has.paidUntil().plusDays(1);
        LocalDate until = from.plusMonths(1).minusDays(1);
        packages.addMonth(has.id(), payment, from, until);
        emails.send(who.id(), requestId, "package-paid", null, who.email(), who.firstName(),
                "We have your payment of " + price,
                "Thank you. Your " + has.name() + " package is paid until " + Words.date(until) + ".",
                accounts.pageOf(who.id()).orElse(null));
        history.record(customer, "Paid " + price + " for a month of the " + has.name() + " package",
                "Request " + requestId);
        return true;
    }

    /** Stops the package. Nothing more is paid, and the help articles and the warranty stay. */
    @Transactional
    public String stop(SignedInUser customer) {
        Customer who = held(customer);
        Saved has = packages.ofCustomer(who.id()).orElseThrow(() -> new Refused("You have no package to stop."));
        packages.end(has.id(), clock.now());
        Long requestId = packages.newestFinishedRequest(who.id()).orElse(null);
        emails.send(who.id(), requestId, "package-stopped", null, who.email(), who.firstName(),
                "Your " + has.name() + " package is stopped",
                "We stopped your " + has.name() + " package, as you asked. You pay nothing more. Our help articles "
                        + "and your warranty are still yours, and you can take a package again whenever you like.",
                accounts.pageOf(who.id()).orElse(null));
        history.record(customer, "Stopped the " + has.name() + " package", "Customer " + who.id());
        return "Your " + has.name() + " package is stopped. You pay nothing more.";
    }

    private Customer held(SignedInUser customer) {
        if (customer.customerId() == null) {
            throw new Refused("Only a customer has a package.");
        }
        // Two clicks at the same moment go one after the other.
        customers.hold(customer.customerId());
        return customers.byId(customer.customerId()).orElseThrow();
    }

    // ------------------------------------------------------------------ Customer Service

    /**
     * Care's yearly review call. It is saved as a call, like every call to a customer. When the
     * customer answered, the next review is a year from today. `nextReviewOn` is what the page showed.
     */
    @Transactional
    public void reviewCall(SignedInUser by, long packageId, String nextReviewOn, Boolean answered, String typed) {
        Saved found = packages.byId(packageId).orElseThrow(() -> new NotFound("There is no package with this number."));
        customers.hold(found.customerId());
        Saved has = packages.byId(packageId).orElseThrow();
        if (has.endedAt() != null || has.nextReviewOn() == null) {
            throw new Refused("This package has no review call.");
        }
        if (nextReviewOn == null || !has.nextReviewOn().toString().equals(nextReviewOn.strip())) {
            throw new Refused("This list changed while you were looking at it. Look at it again.");
        }
        LocalDate today = clock.today();
        if (has.nextReviewOn().isAfter(today)) {
            throw new Refused("The review call is due on " + Words.date(has.nextReviewOn()) + ".");
        }
        if (answered == null) {
            throw new Refused("Choose: the customer answered, or didn't.");
        }
        String about = Words.tidy(typed);
        if (answered && about == null) {
            throw new Refused("Write what you talked about.");
        }
        if (about != null && about.length() > 1000) {
            throw new Refused("Please keep it under 1,000 letters.");
        }
        long requestId = packages.newestFinishedRequest(has.customerId()).orElseThrow();
        OffsetDateTime now = clock.now();
        calls.add(requestId, by.personId(), now, answered, "The yearly review: " + (about == null ? "no answer." : about));
        if (answered) {
            packages.nextReview(has.id(), today.plusYears(1));
        }
        history.record(by, "Made the yearly review call: " + (answered ? "answered" : "no answer"),
                "Customer " + has.customerId());
    }
}
