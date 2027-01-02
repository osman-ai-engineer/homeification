package com.homeification.service.people;

import com.homeification.config.ApiErrors.NotFound;
import com.homeification.config.ApiErrors.Refused;
import com.homeification.model.people.Change;
import com.homeification.model.people.Person;
import com.homeification.model.security.SignedInUser;
import com.homeification.repository.people.EmploymentRepository;
import com.homeification.repository.people.PeopleChangeRepository;
import com.homeification.repository.people.PeopleRepository;
import com.homeification.repository.people.PeopleRepository.Ladder;
import com.homeification.repository.people.PeopleRepository.RoleFacts;
import com.homeification.service.product.PriceGuideService;
import com.homeification.service.shared.Words;
import com.homeification.service.technology.CompanyClock;
import com.homeification.service.technology.HistoryService;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Optional;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Giving someone a role, ending a role, a promotion and a raise. "Nobody approves their own work":
 * one person proposes the change, and another decides it. Only then does a row go into
 * `role_assignments` or `employment`. A promotion is a new row for the next step of the ladder
 * (associate, analyst, specialist, manager, chief), and a raise is a new row, so the old pay is never lost.
 *
 * Who decides: the chief of the department the role is in. For a chief's role, and whenever a chief
 * can't, the chief executive officer or the founder. A raise is decided by the chief people officer
 * or the chief financial officer, because People sets the pay with Finance. Never the person who
 * proposed it, and never the person it is about.
 */
@Service
public class PeopleChangeService {

    public static final String CHANGE_ROLES = "people.roles.change";
    public static final String CHANGE_PAY = "people.pay.change";
    public static final String READ = "people.changes.read";
    public static final String APPROVE = "people.changes.approve";

    private static final List<String> TYPES = List.of("Full-time", "Part-time", "Contract");
    private static final int CHIEF = 3;
    private static final int MANAGER = 4;
    private static final int SPECIALIST = 5;

    private final PeopleChangeRepository changes;
    private final PeopleRepository people;
    private final EmploymentRepository employment;
    private final HistoryService history;
    private final CompanyClock clock;

    public PeopleChangeService(PeopleChangeRepository changes, PeopleRepository people, EmploymentRepository employment,
            HistoryService history, CompanyClock clock) {
        this.changes = changes;
        this.people = people;
        this.employment = employment;
        this.history = history;
        this.clock = clock;
    }

    /**
     * The next step of the ladder after a role: the next generic role in the same team, and the
     * department's chief after a manager. A team without a manager (Project Management's) goes from
     * specialist to chief. After a chief there is no step.
     */
    public Optional<Integer> nextStep(int roleId) {
        Ladder ladder = people.ladder(roleId).orElse(null);
        if (ladder == null || ladder.level() <= CHIEF) {
            return Optional.empty();
        }
        if (ladder.level() == MANAGER) {
            return Optional.ofNullable(ladder.chiefOfDepartment());
        }
        if (ladder.nextInTeam() != null) {
            return Optional.of(ladder.nextInTeam());
        }
        return ladder.level() == SPECIALIST ? Optional.ofNullable(ladder.chiefOfDepartment()) : Optional.empty();
    }

    // ------------------------------------------------------------------ proposing

    /** Whether this person may propose this kind of change. A refusal is written in the history. */
    public void mayPropose(SignedInUser by, Person.Propose typed) {
        String kind = typed.kind() == null ? "" : typed.kind().strip();
        String permission = Change.RAISE.equals(kind) ? CHANGE_PAY : CHANGE_ROLES;
        String name = typed.personId() == null ? null
                : people.card(typed.personId()).map(Person.Card::name).orElse(null);
        if (!by.may(permission)) {
            history.record(by, "Tried to propose a change to a person's " + (Change.RAISE.equals(kind) ? "pay" : "roles")
                    + ", and was refused", name);
            throw new AccessDeniedException("This belongs to another role.");
        }
        if (by.personId() != null && by.personId().equals(typed.personId())) {
            history.record(by, "Refused: tried to propose a change to their own " + (Change.RAISE.equals(kind) ? "pay" : "roles"),
                    name);
            throw new Refused("This is your own record. Someone else has to propose a change to it.");
        }
    }

    /** Proposes a change. Nothing changes for the person until someone else approves it. */
    @Transactional
    public long propose(SignedInUser by, Person.Propose typed) {
        String kind = typed.kind() == null ? "" : typed.kind().strip();
        if (typed.personId() == null) {
            throw new Refused("Choose a person.");
        }
        Person.Card person = people.card(typed.personId()).orElseThrow(PeopleChangeService::noSuchPerson);
        if (by.personId() == null || by.personId() == person.id()) {
            throw new Refused("This is your own record. Someone else has to propose a change to it.");
        }
        String why = Words.tidy(typed.why());
        if (why == null) {
            throw new Refused("Write why, in a sentence. Whoever decides reads it.");
        }
        if (why.length() > 500) {
            throw new Refused("Please keep the reason under 500 letters.");
        }
        LocalDate today = clock.today();
        Integer roleId = null;
        Long assignmentId = null;
        String type = null;
        Integer pay = null;
        Integer hours = null;
        LocalDate toDay = null;
        String said;
        switch (kind) {
            case Change.ROLE -> {
                RoleFacts role = typed.roleId() == null ? null : people.role(typed.roleId()).orElse(null);
                if (role == null) {
                    throw new Refused("Choose a role from the list.");
                }
                if (people.fills(person.id(), role.id(), today)) {
                    throw new Refused(person.name() + " fills this role already.");
                }
                roleId = role.id();
                said = "a role: " + person.name() + ", " + role.title();
            }
            case Change.PROMOTION -> {
                PeopleRepository.Step step = currentStep(typed.assignmentId(), person, today);
                int next = nextStep(step.roleId())
                        .orElseThrow(() -> new Refused("There is no step after this role on the promotion ladder."));
                if (people.fills(person.id(), next, today)) {
                    throw new Refused(person.name() + " fills the next role already.");
                }
                roleId = next;
                assignmentId = step.id();
                said = "a promotion: " + person.name() + ", to " + people.role(next).orElseThrow().title();
            }
            case Change.END -> {
                PeopleRepository.Step step = currentStep(typed.assignmentId(), person, today);
                roleId = step.roleId();
                assignmentId = step.id();
                said = "the end of a role: " + person.name() + ", " + people.role(step.roleId()).orElseThrow().title();
            }
            case Change.RAISE -> {
                type = typed.employmentType() == null ? "" : typed.employmentType().strip();
                if (!TYPES.contains(type)) {
                    throw new Refused("Choose full-time, part-time or contract.");
                }
                pay = typed.hourlyPayCents();
                int lowest = employment.lowestPayCents(today);
                if (pay == null || pay <= 0 || pay > 1_000_00) {
                    throw new Refused("Write the pay for an hour, in dollars.");
                }
                if (pay < lowest) {
                    throw new Refused("Nobody is paid less than " + PriceGuideService.dollars(lowest)
                            + " an hour. That is the lowest pay the law allows.");
                }
                hours = typed.hoursAWeek();
                if (hours == null || hours < 1 || hours > 60) {
                    throw new Refused("Write the hours a week, from 1 to 60.");
                }
                if ("Contract".equals(type)) {
                    try {
                        toDay = LocalDate.parse(typed.toDay() == null ? "" : typed.toDay().strip());
                    } catch (DateTimeParseException e) {
                        throw new Refused("A contract always has an end date. Choose the day it ends.");
                    }
                    if (!toDay.isAfter(today) || toDay.isAfter(today.plusYears(5))) {
                        throw new Refused("Choose an end date after today, and within five years.");
                    }
                }
                said = "a raise: " + person.name();
            }
            default -> throw new Refused("Choose what changes: a role, a promotion, the end of a role or a raise.");
        }
        long id = changes.propose(kind, person.id(), roleId, assignmentId, type, pay, hours, toDay, why, by.personId(),
                clock.now()).orElseThrow(() -> new Refused("This change waits for a decision already."));
        history.record(by, "Proposed " + said, "Change " + id);
        return id;
    }

    private PeopleRepository.Step currentStep(Long assignmentId, Person.Card person, LocalDate today) {
        PeopleRepository.Step step = assignmentId == null ? null : people.step(assignmentId, today).orElse(null);
        if (step == null || step.personId() != person.id()) {
            throw new Refused("Choose one of the roles " + person.name() + " fills.");
        }
        if (!step.now()) {
            throw new Refused(person.name() + " doesn't fill this role any more.");
        }
        return step;
    }

    // ------------------------------------------------------------------ deciding

    /**
     * Nobody approves their own work, and each change has its own deciders. This is asked before the
     * decision itself, so the refusal is written in the history and stays there.
     */
    public void mayDecide(SignedInUser by, long changeId) {
        Change.Saved change = changes.byId(changeId).orElseThrow(PeopleChangeService::noSuchChange);
        if (!by.may(APPROVE)) {
            history.record(by, "Tried to decide a change to a person's roles or pay, and was refused", "Change " + changeId);
            throw new AccessDeniedException("This belongs to another role.");
        }
        if (by.personId() == null || by.personId() == change.proposedById()) {
            history.record(by, "Refused: tried to decide a change they proposed themselves", "Change " + changeId);
            throw new Refused("You proposed this, so someone else has to decide it.");
        }
        if (by.personId() == change.personId()) {
            history.record(by, "Refused: tried to decide a change about themselves", "Change " + changeId);
            throw new Refused("This is about you, so someone else has to decide it.");
        }
        if (!decides(by, change)) {
            history.record(by, "Refused: tried to decide a change that another role decides", "Change " + changeId);
            throw new Refused("Someone else decides this: " + whoDecides(change) + ".");
        }
    }

    /** The decision. Approved, the change happens today, in the same step: all of it, or none. */
    @Transactional
    public void decide(SignedInUser by, long changeId, Boolean approve) {
        if (approve == null) {
            throw new Refused("Choose Approve or Refuse.");
        }
        Change.Saved change = changes.hold(changeId).orElseThrow(PeopleChangeService::noSuchChange);
        if (!Change.WAITING.equals(change.state())) {
            throw new Refused("This was decided already.");
        }
        if (by.personId() == null || by.personId() == change.proposedById() || by.personId() == change.personId()
                || !decides(by, change)) {
            throw new Refused("Someone else has to decide this.");
        }
        LocalDate today = clock.today();
        if (approve) {
            people.hold(change.personId());
            switch (change.kind()) {
                case Change.ROLE -> {
                    if (people.fills(change.personId(), change.roleId(), today)) {
                        throw new Refused(change.person() + " fills this role already.");
                    }
                    people.give(change.personId(), change.roleId(), today, by.personId());
                }
                case Change.PROMOTION -> {
                    // The same role may have been given in another way while this waited.
                    if (people.fills(change.personId(), change.roleId(), today)) {
                        throw new Refused(change.person() + " fills the next role already.");
                    }
                    // The step before ends the day the next one starts: one row for each step.
                    if (!people.end(change.assignmentId(), today)) {
                        throw new Refused(change.person() + " doesn't fill the role before this step any more.");
                    }
                    people.give(change.personId(), change.roleId(), today, by.personId());
                }
                case Change.END -> {
                    if (!people.end(change.assignmentId(), today)) {
                        throw new Refused(change.person() + " doesn't fill this role any more.");
                    }
                }
                default -> {
                    if (change.toDay() != null && !change.toDay().isAfter(today)) {
                        throw new Refused("The contract's end date has passed. Refuse this, and propose it again.");
                    }
                    employment.endCurrent(change.personId(), today);
                    employment.start(change.personId(), change.employmentType(), change.hourlyPayCents(),
                            change.hoursAWeek(), today, change.toDay(), by.personId());
                }
            }
        }
        changes.decide(changeId, approve, by.personId(), clock.now());
        history.record(by, (approve ? "Approved " : "Refused ") + inWords(change, false), "Change " + changeId);
    }

    private boolean decides(SignedInUser by, Change.Saved change) {
        List<RoleFacts> roles = people.rolesOf(by.personId(), clock.today());
        if (roles.stream().anyMatch(role -> role.level() < CHIEF)) {
            return true;
        }
        if (Change.RAISE.equals(change.kind())) {
            return roles.stream().anyMatch(role -> "chief-people".equals(role.key()) || "chief-finance".equals(role.key()));
        }
        return change.roleLevel() > CHIEF && roles.stream()
                .anyMatch(role -> role.level() == CHIEF && role.departmentKey().equals(change.roleDepartmentKey()));
    }

    private static String whoDecides(Change.Saved change) {
        if (Change.RAISE.equals(change.kind())) {
            return "the chief people officer, the chief financial officer, the chief executive officer or the founder";
        }
        if (change.roleLevel() <= CHIEF) {
            return "the chief executive officer or the founder";
        }
        return "the chief of " + change.roleDepartment() + ", the chief executive officer or the founder";
    }

    // ------------------------------------------------------------------ reading

    /** People's page "Changes": what waits, and the newest decisions. */
    public Change.Page page(SignedInUser reader) {
        return new Change.Page(changes.waiting().stream().map(change -> row(change, reader)).toList(),
                changes.decided(50).stream().map(change -> row(change, reader)).toList());
    }

    public List<Change.Row> waitingFor(long personId, SignedInUser reader) {
        return changes.waitingFor(personId).stream().map(change -> row(change, reader)).toList();
    }

    /** What waits for this person to decide. Empty for someone who decides nothing. */
    public List<Change.Row> toDecide(SignedInUser reader) {
        if (!reader.may(APPROVE) || reader.personId() == null) {
            return List.of();
        }
        return changes.waiting().stream().filter(change -> mayDecideIt(reader, change))
                .map(change -> row(change, reader)).toList();
    }

    private boolean mayDecideIt(SignedInUser reader, Change.Saved change) {
        return reader.may(APPROVE) && reader.personId() != null && reader.personId() != change.proposedById()
                && reader.personId() != change.personId() && decides(reader, change);
    }

    /** A change as this reader sees it. The pay of a raise is only for who may see pay, the person, and who decides it. */
    private Change.Row row(Change.Saved change, SignedInUser reader) {
        boolean decides = Change.WAITING.equals(change.state()) && mayDecideIt(reader, change);
        boolean seesPay = reader.may(PeopleService.PAY) || decides
                || (reader.personId() != null && reader.personId() == change.personId());
        String pay = Change.RAISE.equals(change.kind()) && seesPay
                ? PriceGuideService.dollars(change.hourlyPayCents()) + " an hour, " + change.hoursAWeek()
                        + " hours a week, " + change.employmentType().toLowerCase(java.util.Locale.ROOT)
                        + (change.toDay() == null ? "" : ", until " + Words.date(change.toDay()))
                : null;
        return new Change.Row(change.id(), change.kind(), change.personId(), change.person(), inWords(change, true), pay,
                change.why(), change.proposedBy(), change.proposedAt(), change.state(), change.decidedBy(),
                change.decidedAt(), sentence(whoDecides(change)), decides);
    }

    private static String sentence(String words) {
        return Character.toUpperCase(words.charAt(0)) + words.substring(1);
    }

    /** "A promotion to Sales analyst", or with the person: "a promotion: Rain Vinehall, to Sales specialist". */
    private static String inWords(Change.Saved change, boolean forRow) {
        String what = switch (change.kind()) {
            case Change.ROLE -> "a new role: " + change.roleTitle();
            case Change.PROMOTION -> "a promotion to " + change.roleTitle();
            case Change.END -> "the end of the role " + change.roleTitle();
            default -> "a raise";
        };
        return forRow ? sentence(what) : what + ", for " + change.person();
    }

    private static NotFound noSuchPerson() {
        return new NotFound("There is no person with this number.");
    }

    private static NotFound noSuchChange() {
        return new NotFound("There is no change with this number.");
    }
}
