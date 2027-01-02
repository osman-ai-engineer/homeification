package com.homeification.model.projects;

import com.homeification.model.operations.Job;
import com.homeification.model.operations.Order;
import com.homeification.model.sales.Seen;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/** A project, as each reader needs it: a request from "Signed and paid" to the last test. */
public final class Project {

    public static final String PROJECT_SPECIALIST = "Project specialist";
    public static final String INSTALLATION_SPECIALIST = "Installation specialist";
    public static final String INSTALLER = "Installer";

    public static final String RISK = "Risk";
    public static final String PROBLEM = "Problem";
    public static final String OPEN = "Open";
    public static final String SOLVED = "Solved";

    private Project() {
    }

    /** As the rules need it. */
    public record Saved(long id, long requestId, long runBy, String runByName, OffsetDateTime startedAt,
            OffsetDateTime closedAt, OffsetDateTime orderAskedAt, String orderAskedBy, OffsetDateTime teamAskedAt,
            String teamAskedBy) {
    }

    /** Someone on a project, with their role on it. `avatar` is their drawn picture, never a real photo. */
    public record Person(long id, String name, String role, String avatar) {
    }

    /** A risk or a problem: what it is, what we do, and whether it is open or solved. */
    public record Issue(long id, String kind, String what, String whatWeDo, String state, String addedBy,
            OffsetDateTime addedAt, String solvedBy, OffsetDateTime solvedAt) {
    }

    /** One line of the plan: the order, the arrival, the team, the day, the email to the customer. */
    public record Step(String what, String state, boolean done) {
    }

    /** A row of "My projects": where it is, and what is due. */
    public record Listed(long requestId, long customerId, String customer, String address, String status,
            String waitingFor, LocalDate day, String runBy, boolean yours, String due, boolean late) {
    }

    /**
     * Someone who can be chosen for an installation. `leads` is true for the installation specialist
     * who leads a crew. `free` is false when they are away that day or in another home, and `whyNot` says which.
     * `thatWeek` is in how many other homes they install in the week of that day.
     */
    public record Candidate(long id, String name, String role, String crew, boolean leads, boolean free, String whyNot,
            int thatWeek) {
    }

    /** The email that says who is coming: its words, the day it goes out, and when it went. */
    public record Coming(String text, LocalDate sendsOn, OffsetDateTime sentAt) {
    }

    /**
     * The project page, and the project's part of the customer's record. `actions` are what the person
     * reading may do now, and `seen` goes back with them. `teamAskedAt` is when the project specialist
     * scheduled the installation: from then on the installation manager chooses the team.
     */
    public record View(long requestId, long customerId, String customer, String address, String phone, String status,
            String waitingFor, LocalDate day, boolean mayMove, String moveWhy, String runBy, boolean yours,
            OffsetDateTime startedAt, OffsetDateTime closedAt, String due, boolean late, List<Step> plan,
            List<Person> people, List<Issue> issues, OffsetDateTime orderAskedAt, Order.OnRecord order,
            List<Job.Piece> pieces, List<Job.Extra> extras, long lastPaymentCents, Coming coming,
            List<String> actions, Seen seen, OffsetDateTime teamAskedAt) {
    }
}
