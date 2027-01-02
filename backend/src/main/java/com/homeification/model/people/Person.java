package com.homeification.model.people;

import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

/**
 * A person who works here. Their name, roles, department and work email are for everyone in the
 * company. Their address, phone and emergency contact are for People and for the person. Their pay
 * is for People, Finance and the person.
 */
public final class Person {

    private Person() {
    }

    /** One line of "Who is who". Nothing private. */
    public record Card(long id, String name, String workEmail, String roles, String departments, String avatar) {
    }

    /** One step of a person's roles: a role they fill, or filled. A promotion is a new step. */
    public record RoleStep(long assignmentId, int roleId, String title, String department, LocalDate from, LocalDate to,
            String approvedBy, boolean now, String promotedTo) {
    }

    public record Trained(String skill, LocalDate learnedOn) {
    }

    /** What the reader may see and do on this person's page. The backend checks each again. */
    public record May(boolean privateData, boolean pay, boolean daysAway, boolean changeRoles, boolean changePay) {
    }

    public record RoleOption(int id, String title, String department) {
    }

    /** The part everyone in the company sees, and what this reader may open besides it. */
    public record Page(long id, String name, String workEmail, String avatar, boolean you, List<RoleStep> roles,
            List<Trained> training, May may, List<RoleOption> rolesToGive, List<Change.Row> waiting) {
    }

    /** Address, phone and emergency contact. */
    public record PrivateData(String address, String phone, String emergencyContact) {
    }

    /** One period of a person's work here, with its pay. `to` is the day it ended. */
    public record Employment(long id, String type, int hourlyPayCents, int hoursAWeek, LocalDate from, LocalDate to,
            String approvedBy, boolean now) {
    }

    /** Pay: every period, newest first, and the range of the roles the person fills today. */
    public record Pay(List<Employment> employment, Integer roleFromCents, Integer roleToCents, int lowestCents) {
    }

    /** The days away of the people one manager or chief leads. */
    public record Team(String name, List<DayAway> away) {
    }

    /** "My page": a person's whole own record. `toDecide` is what waits for them to approve. */
    public record Mine(Page page, PrivateData privateData, Pay pay, List<DayAway> daysAway, Team team,
            List<Change.Row> toDecide) {
    }

    public record Propose(String kind, Long personId, Integer roleId, Long assignmentId, String employmentType,
            Integer hourlyPayCents, Integer hoursAWeek, String toDay,
            @Size(max = 2000, message = "That is too long.") String why) {
    }

    public record Decide(Boolean approve) {
    }

}
