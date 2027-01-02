package com.homeification.service.sales;

import com.homeification.config.ApiErrors.Refused;
import com.homeification.model.sales.Customer;
import com.homeification.model.sales.Home;
import com.homeification.repository.customerservice.ServiceAreaRepository;
import com.homeification.repository.sales.CustomerRepository;
import com.homeification.repository.sales.HomeRepository;
import com.homeification.repository.sales.NoteRepository;
import com.homeification.repository.sales.RequestRepository;
import com.homeification.service.shared.Details;
import com.homeification.service.shared.StatusService;
import com.homeification.service.technology.CompanyClock;
import com.homeification.service.technology.HistoryService;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Step 2 of the journey: someone asks for help, and one row arrives on Sales and Marketing's list. */
@Service
public class AskingService {

    /** The chatbot has no box to type in. These are the only three choices. */
    public static final List<String> CHOICES = List.of(
            "I want to automate my home",
            "I want to lower my energy bills",
            "I want to explore my options");

    public static final String OUTSIDE_OUR_AREA = "Sorry, we don't work in your area yet.";

    private static final DateTimeFormatter DAY_AND_TIME = DateTimeFormatter.ofPattern("EEE, h:mm", Locale.US);

    private final CustomerRepository customers;
    private final HomeRepository homes;
    private final RequestRepository requests;
    private final NoteRepository notes;
    private final ServiceAreaRepository area;
    private final StatusService statuses;
    private final HistoryService history;
    private final CompanyClock clock;

    public AskingService(CustomerRepository customers, HomeRepository homes, RequestRepository requests,
            NoteRepository notes, ServiceAreaRepository area, StatusService statuses, HistoryService history,
            CompanyClock clock) {
        this.customers = customers;
        this.homes = homes;
        this.requests = requests;
        this.notes = notes;
        this.area = area;
        this.statuses = statuses;
        this.history = history;
        this.clock = clock;
    }

    /**
     * Saves one request. Someone we know already keeps their one record: we only note that they sent
     * their details again. `enteredBy` says where it came from, such as "The chatbot".
     *
     * It returns only the first name, tidied, for the thank-you. Nothing about the record goes back,
     * so this can't be used to find out who our customers are.
     */
    @Transactional
    public String ask(String picked, String zipCode, String firstName, String lastName, String phone, String email,
            String enteredBy) {
        if (picked == null || !CHOICES.contains(picked)) {
            throw new Refused("Please pick one of the choices.");
        }
        String zip = Details.zipCode(zipCode);
        if (!area.serves(zip)) {
            throw new Refused(OUTSIDE_OUR_AREA);
        }
        String first = Details.name(firstName, "first name", 60);
        String last = Details.name(lastName, "last name", 60);
        String cleanPhone = Details.phone(phone);
        String cleanEmail = Details.email(email);

        Optional<Customer> known = find(cleanEmail, cleanPhone);
        if (known.isEmpty()) {
            Optional<Long> added = customers.addIfNew(first, last, cleanPhone, cleanEmail);
            if (added.isPresent()) {
                newRequest(added.get(), homes.add(added.get(), zip), picked, enteredBy);
                return first;
            }
            // The same details arrived twice at the same moment, and the database kept only the first.
            known = find(cleanEmail, cleanPhone);
        }
        Customer customer = known.orElseThrow();
        customers.hold(customer.id());

        Optional<String> status = requests.statusOfNewest(customer.id());
        List<Home> theirHomes = homes.ofCustomer(customer.id());
        if (status.isPresent()) {
            String knownZip = theirHomes.isEmpty() ? zip : theirHomes.get(theirHomes.size() - 1).zipCode();
            notes.add(customer.id(), sentAgain(customer, first + " " + last, cleanPhone, cleanEmail, knownZip, zip),
                    null, clock.now());
            history.recordUnknown(enteredBy, "Noted that a customer sent their details again", "Customer " + customer.id());
        }
        if (status.isEmpty() || StatusService.isOver(status.get())) {
            long homeId = theirHomes.stream().filter(home -> home.zipCode().equals(zip)).map(Home::id)
                    .reduce((older, newer) -> newer).orElseGet(() -> homes.add(customer.id(), zip));
            newRequest(customer.id(), homeId, picked, enteredBy);
        }
        return first;
    }

    private Optional<Customer> find(String email, String phone) {
        return customers.byEmail(email).or(() -> customers.byPhone(phone));
    }

    private void newRequest(long customerId, long homeId, String picked, String enteredBy) {
        long requestId = requests.add(customerId, homeId, picked, clock.now());
        statuses.set(requestId, StatusService.NEW, StatusService.SALES);
        history.recordUnknown(enteredBy, "Saved a new request", "Request " + requestId);
    }

    /** The line for the record, such as "Sent their details again, Tue, 7:44 pm." with anything that differs. */
    private String sentAgain(Customer known, String name, String phone, String email, String knownZip, String zip) {
        List<String> changed = new ArrayList<>();
        if (!known.name().equalsIgnoreCase(name)) {
            changed.add("name: " + name);
        }
        if (!known.phone().equals(phone)) {
            changed.add("phone: " + phone);
        }
        if (!known.email().equalsIgnoreCase(email)) {
            changed.add("email: " + email);
        }
        if (!knownZip.equals(zip)) {
            changed.add("zip code: " + zip);
        }
        OffsetDateTime now = clock.now();
        String when = DAY_AND_TIME.format(now.atZoneSameInstant(CompanyClock.ZONE))
                + (now.atZoneSameInstant(CompanyClock.ZONE).getHour() < 12 ? " am" : " pm");
        String different = changed.isEmpty() ? "" : " This time with another " + String.join(", ", changed) + ".";
        return "Sent their details again, " + when + "." + different;
    }
}
