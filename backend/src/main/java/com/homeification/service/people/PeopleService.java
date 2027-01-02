package com.homeification.service.people;

import com.homeification.config.ApiErrors.NotFound;
import com.homeification.model.people.Change;
import com.homeification.model.people.Company;
import com.homeification.model.people.DayAway;
import com.homeification.model.people.Person;
import com.homeification.model.security.SignedInUser;
import com.homeification.repository.people.EmploymentRepository;
import com.homeification.repository.people.PeopleRepository;
import com.homeification.service.technology.CompanyClock;
import com.homeification.service.technology.HistoryService;
import java.time.LocalDate;
import java.util.List;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

/**
 * People's records of the people who work here, and who may read which part of them.
 * "Who can see private data": a person's name, roles, department and work email are for everyone
 * in the company. Their address, phone and emergency contact are for People and for that person.
 * Their pay is for People, Finance and that person. Each part is asked for on its own, and a refusal
 * is written in the history.
 */
@Service
public class PeopleService {

    public static final String DIRECTORY = "people.directory.read";
    public static final String COMPANY = "people.company.read";
    public static final String PRIVATE = "people.private.read";
    public static final String PAY = "people.pay.read";

    private final PeopleRepository people;
    private final EmploymentRepository employment;
    private final PeopleChangeService changes;
    private final HistoryService history;
    private final CompanyClock clock;

    public PeopleService(PeopleRepository people, EmploymentRepository employment, PeopleChangeService changes,
            HistoryService history, CompanyClock clock) {
        this.people = people;
        this.employment = employment;
        this.changes = changes;
        this.history = history;
        this.clock = clock;
    }

    /** "The company": every department, its teams and roles, and who fills each role today. */
    public Company company() {
        return people.company(clock.today());
    }

    /** "Who is who": everyone who fills a role today. Only what everyone in the company may see. */
    public List<Person.Card> directory() {
        return people.directory(clock.today());
    }

    /** A person's page: what everyone sees, and what this reader may open besides it. */
    public Person.Page page(long personId, SignedInUser reader) {
        Person.Card card = people.card(personId).orElseThrow(PeopleService::noSuchPerson);
        boolean you = isThem(reader, personId);
        LocalDate today = clock.today();
        List<Person.RoleStep> steps = people.steps(personId, today).stream()
                .map(step -> step.now() ? withNextStep(step) : step).toList();
        boolean changeRoles = reader.may(PeopleChangeService.CHANGE_ROLES) && !you;
        boolean changePay = reader.may(PeopleChangeService.CHANGE_PAY) && !you;
        Person.May may = new Person.May(you || reader.may(PRIVATE), you || reader.may(PAY),
                you || reader.may(DaysAwayService.SEE), changeRoles, changePay);
        // What waits for a decision about this person: for People, who proposed it, and for the person.
        List<Change.Row> waiting = you || reader.may(PeopleChangeService.READ) ? changes.waitingFor(personId, reader)
                : List.of();
        return new Person.Page(card.id(), card.name(), card.workEmail(), card.avatar(), you, steps,
                people.training(personId), may, changeRoles ? people.roles() : List.of(), waiting);
    }

    private Person.RoleStep withNextStep(Person.RoleStep step) {
        String next = changes.nextStep(step.roleId()).flatMap(people::role).map(PeopleRepository.RoleFacts::title)
                .orElse(null);
        return new Person.RoleStep(step.assignmentId(), step.roleId(), step.title(), step.department(), step.from(),
                step.to(), step.approvedBy(), step.now(), next);
    }

    /** Address, phone and emergency contact: People, and that person. */
    public Person.PrivateData privateData(long personId, SignedInUser reader) {
        Person.Card card = people.card(personId).orElseThrow(PeopleService::noSuchPerson);
        if (!isThem(reader, personId) && !reader.may(PRIVATE)) {
            history.record(reader, "Tried to see a person's address, phone and emergency contact, and was refused",
                    card.name());
            throw new AccessDeniedException("This belongs to another role.");
        }
        return people.privateData(personId).orElseThrow(PeopleService::noSuchPerson);
    }

    /** Pay: People, Finance and that person. */
    public Person.Pay pay(long personId, SignedInUser reader) {
        Person.Card card = people.card(personId).orElseThrow(PeopleService::noSuchPerson);
        if (!isThem(reader, personId) && !reader.may(PAY)) {
            history.record(reader, "Tried to see a person's pay, and was refused", card.name());
            throw new AccessDeniedException("This belongs to another role.");
        }
        return payOf(personId);
    }

    private Person.Pay payOf(long personId) {
        LocalDate today = clock.today();
        int[] range = employment.rangeOfRoles(personId, today).orElse(null);
        return new Person.Pay(employment.of(personId, today), range == null ? null : range[0],
                range == null ? null : range[1], employment.lowestPayCents(today));
    }

    /** A person's days away from today on: People, and that person. */
    public List<DayAway> daysAway(long personId, SignedInUser reader) {
        Person.Card card = people.card(personId).orElseThrow(PeopleService::noSuchPerson);
        if (!isThem(reader, personId) && !reader.may(DaysAwayService.SEE)) {
            history.record(reader, "Tried to see a person's days away, and was refused", card.name());
            throw new AccessDeniedException("This belongs to another role.");
        }
        return people.daysAwayOf(personId, clock.today());
    }

    /**
     * "My page": the reader's own record, whole. A manager also gets the days away of their team, a
     * chief of their department, and whoever approves changes gets the ones that wait for them.
     */
    public Person.Mine mine(SignedInUser reader) {
        if (reader.personId() == null) {
            // Only the account of a person who works here has a page.
            throw new NotFound("This account is not a person in the company, so it has no page of its own.");
        }
        long me = reader.personId();
        LocalDate today = clock.today();
        Person.Team team = people.leads(me, today)
                .map(name -> new Person.Team(name, people.daysAwayOfThoseLedBy(me, today))).orElse(null);
        return new Person.Mine(page(me, reader), people.privateData(me).orElseThrow(PeopleService::noSuchPerson),
                payOf(me), people.daysAwayOf(me, today), team, changes.toDecide(reader));
    }

    private static boolean isThem(SignedInUser reader, long personId) {
        return reader.personId() != null && reader.personId() == personId;
    }

    private static NotFound noSuchPerson() {
        return new NotFound("There is no person with this number.");
    }
}
