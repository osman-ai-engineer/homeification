package com.homeification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.homeification.model.security.SignedInUser;
import com.homeification.service.operations.InstallingService;
import com.homeification.service.operations.TeamService;
import com.homeification.service.people.DaysAwayService;
import com.homeification.service.security.SessionService;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

/** Step 6, the team: the crews, who can be chosen, days away, the email the day before, and nobody being free. */
class TeamTest extends StepSixTestBase {

    @Autowired
    private TransactionTemplate transaction;
    @Autowired
    private SessionService sessions;
    @Autowired
    private DaysAwayService daysAway;
    @Autowired
    private InstallingService installing;
    @Autowired
    private TeamService teams;

    private Browser elena;
    private Browser luis;
    private Browser maya;

    /** Thursday, January 21, 3:00 pm: everything arrived, and the team is Dana and one more. */
    @BeforeEach
    void readyToInstall() throws Exception {
        startAt("ready-to-install");
        elena = as("project-specialist");
        luis = as("installation-manager");
        maya = as("maya");
    }

    private List<String> team() {
        return jdbc.sql("""
                select p.first_name || ' ' || p.last_name || ', ' || t.role from project_team t
                join people p on p.id = t.person_id where t.removed_at is null and t.day is not null order by t.id
                """).query(String.class).list();
    }

    private Answer away(Browser by, String workEmail, String day, String reason) throws Exception {
        return by.post("/api/people/days-away", "{\"personId\": " + personId(workEmail) + ", \"day\": \"" + day
                + "\", \"reason\": " + json(reason) + "}");
    }

    private Answer luisChooses(String specialist, String installer) throws Exception {
        return luis.post("/api/operations/installations/" + request + "/team", "{\"installationSpecialistId\": "
                + personId(specialist) + ", \"installerId\": " + personId(installer) + "}");
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> onTheCalendar(Browser reader, String day) throws Exception {
        Map<String, Object> calendar = reader.get("/api/operations/calendar").json();
        return list(calendar.get("days")).stream().map(each -> (Map<String, Object>) each)
                .filter(each -> day.equals(each.get("day"))).findFirst().orElseThrow();
    }

    /** Who the installation manager can choose from for this customer's installation on Tuesday. */
    private List<Object> candidates(String customer) throws Exception {
        return list(list(onTheCalendar(luis, TUESDAY).get("installations")).stream().map(each -> row(each))
                .filter(each -> customer.equals(each.get("customer"))).findFirst().orElseThrow().get("candidates"));
    }

    // ------------------------------------------------------------------ the crews

    @Test
    void fortyInstallersWorkInFourCrewsOfTenEachLedByAnInstallationSpecialist() {
        assertThat(count("crews")).isEqualTo(4);
        assertThat(jdbc.sql("select count(*) from crew_members where to_day is null group by crew_id")
                .query(Long.class).list()).containsExactly(10L, 10L, 10L, 10L);
        assertThat(jdbc.sql("""
                select count(*) from crews c
                join role_assignments ra on ra.person_id = c.led_by
                join roles r on r.id = ra.role_id where r.key = 'installation-specialist'
                """).query(Long.class).single()).isEqualTo(4);
        assertThat(jdbc.sql("select p.first_name from crews c join people p on p.id = c.led_by order by c.id")
                .query(String.class).list()).first().isEqualTo("Dana");
        // The 14 named people of the demo are still there among the hundred, and still only 13 accounts.
        assertThat(count("people")).isEqualTo(100);
        assertThat(count("accounts")).isEqualTo(13);
        assertThat(jdbc.sql("select count(*) from people where avatar is null").query(Long.class).single()).isZero();
        // Running the seed again changes nothing: every statement can be repeated.
        assertThat(jdbc.sql("select count(*) from role_assignments ra join roles r on r.id = ra.role_id "
                + "where r.key in ('installation-specialist', 'installation-associate')").query(Long.class).single())
                .isEqualTo(40);
    }

    // ------------------------------------------------------------------ choosing

    @Test
    void theTeamIsAnInstallationSpecialistAndOneMore() throws Exception {
        assertThat(team()).containsExactly("Dana Brooks, Installation specialist", "Birch Dunmore, Installer");
        // The same two again change nothing.
        assertThat(chooseTeam(luis, request, DANA, BIRCH).status()).isEqualTo(200);
        assertThat(count("project_team")).isEqualTo(3);
        // An installation associate can't run the installation.
        assertThat(chooseTeam(luis, request, BIRCH, DANA).json().get("message")).asString()
                .startsWith("An installation specialist runs the installation.");
        assertThat(chooseTeam(luis, request, DANA, DANA).json().get("message")).isEqualTo("Choose two different people.");
        assertThat(chooseTeam(luis, request, DANA, "luis.ortega@homeification.example").json().get("message"))
                .isEqualTo("Choose people from the installation crews.");
        assertThat(luis.post("/api/operations/installations/" + request + "/team",
                "{\"installationSpecialistId\": " + personId(DANA) + "}").json().get("message"))
                .isEqualTo("Choose an installation specialist, and one more installer.");
        assertThat(team()).containsExactly("Dana Brooks, Installation specialist", "Birch Dunmore, Installer");

        assertThat(chooseTeam(luis, request, ALDER, DANA).status()).isEqualTo(200);

        assertThat(team()).containsExactly("Alder Ashdown, Installation specialist", "Dana Brooks, Installer");
        // Changing a team that was chosen keeps the status.
        assertThat(statusOf(request)).isEqualTo("Ready to install");
        List<Object> people = list(project(elena, request).get("people"));
        assertThat(people.stream().map(p -> row(p).get("name") + ", " + row(p).get("role"))).containsExactly(
                "Elena Petrova, Project specialist", "Alder Ashdown, Installation specialist", "Dana Brooks, Installer");
    }

    @Test
    void onlyTheInstallationManagerAndTheChiefOfOperationsChoose() throws Exception {
        assertThat(chooseTeam(as("sales-specialist"), request, DANA, BIRCH).status()).isEqualTo(403);
        assertThat(chooseTeam(as("installation-specialist"), request, DANA, BIRCH).status()).isEqualTo(403);
        // Project Management sees the team, and doesn't choose it: not the project's own specialist, not the chief.
        assertThat(chooseTeam(elena, request, ALDER, BIRCH).status()).isEqualTo(403);
        assertThat(chooseTeam(asPerson("Hana", "Sato", "project-specialist"), request, ALDER, BIRCH).status()).isEqualTo(403);
        assertThat(chooseTeam(asPerson("Mira", "Costa", "chief-projects"), request, ALDER, BIRCH).status()).isEqualTo(403);
        assertThat(act(elena, request, "team", "{}").status()).isEqualTo(404);
        assertThat(list(project(elena, request).get("actions"))).containsExactly("issues");
        assertThat(team()).containsExactly("Dana Brooks, Installation specialist", "Birch Dunmore, Installer");
        assertThat(historyOf("Tried to choose who goes to an installation, and was refused")).isEqualTo(5);
        assertThat(count("role_access where permission = 'projects.team.choose'")).isZero();

        assertThat(luisChooses(ALDER, BIRCH).status()).isEqualTo(200);
        assertThat(team()).containsExactly("Alder Ashdown, Installation specialist", "Birch Dunmore, Installer");
        Browser chief = asPerson("Theo", "Brandt", "chief-operations");
        assertThat(chooseTeam(chief, request, DANA, BIRCH).status()).isEqualTo(200);
        assertThat(team()).containsExactly("Dana Brooks, Installation specialist", "Birch Dunmore, Installer");
    }

    // ------------------------------------------------------------------ scheduling

    @Test
    void theTeamIsChosenOnlyAfterTheSmartDevicesArrivedAndTheInstallationIsScheduled() throws Exception {
        startAt("ordered");
        elena = as("project-specialist");
        luis = as("installation-manager");
        Browser omar = as("supply-chain-specialist");
        assertThat(luisChooses(DANA, BIRCH).json().get("message"))
                .isEqualTo("The smart devices have not arrived yet. The team is chosen after that.");
        assertThat(act(elena, request, "schedule-installation", null).json().get("message"))
                .isEqualTo("The smart devices have not arrived yet. Schedule the installation after that.");
        assertThat(toSchedule(luis)).isEmpty();
        clock.setTo(january(21, 14, 0));

        assertThat(arrive(omar, request, 0).status()).isEqualTo(200);

        // The project specialist has it, and Operations waits for her.
        assertThat(nowOf(elena, mayasCustomerId()))
                .isEqualTo("Smart devices arrived | Elena Petrova, Project specialist | Project Management");
        Map<String, Object> page = project(elena, request);
        assertThat(page).containsEntry("due", "Schedule the installation").containsEntry("late", false);
        assertThat(list(page.get("actions"))).containsExactly("schedule-installation", "issues");
        assertThat(page.get("teamAskedAt")).isNull();
        assertThat(luisChooses(DANA, BIRCH).json().get("message")).isEqualTo("Elena Petrova has not scheduled this installation yet.");
        assertThat(toSchedule(luis)).isEmpty();
        assertThat(row(list(onTheCalendar(luis, TUESDAY).get("installations")).get(0)))
                .containsEntry("youMayChoose", false).containsEntry("needsSomeone", false);
        // Only the project's own specialist schedules it.
        assertThat(act(asPerson("Hana", "Sato", "project-specialist"), request, "schedule-installation", null).json().get("message"))
                .isEqualTo("Elena Petrova runs this project. Take over first.");
        assertThat(act(luis, request, "schedule-installation", null).status()).isEqualTo(403);

        assertThat(act(elena, request, "schedule-installation", null).status()).isEqualTo(200);

        assertThat(nowOf(elena, mayasCustomerId()))
                .isEqualTo("Smart devices arrived | Elena Petrova, Project specialist | Operations");
        page = project(elena, request);
        assertThat(page).containsEntry("due", "Wait for the installation manager to choose the team")
                .containsEntry("late", false);
        assertThat(list(page.get("actions"))).containsExactly("issues");
        assertThat(page.get("teamAskedAt")).isNotNull();
        assertThat(act(elena, request, "schedule-installation", null).json().get("message"))
                .isEqualTo("This installation is scheduled already. The installation manager has it.");
        assertThat(historyOf("Scheduled an installation: the installation manager chooses the team")).isEqualTo(1);
        List<Object> waiting = toSchedule(luis);
        assertThat(waiting).hasSize(1);
        assertThat(row(waiting.get(0))).containsEntry("day", TUESDAY).containsEntry("askedBy", "Elena Petrova")
                .containsEntry("late", false);
        Map<String, Object> installation = row(row(waiting.get(0)).get("installation"));
        assertThat(installation).containsEntry("customer", "Maya Okafor").containsEntry("needsSomeone", true)
                .containsEntry("youMayChoose", true).containsEntry("status", "Smart devices arrived");
        assertThat(list(installation.get("candidates"))).hasSize(40);
        // The chief of operations sees the list too. Nobody else does.
        assertThat(toSchedule(asPerson("Theo", "Brandt", "chief-operations"))).hasSize(1);
        assertThat(elena.get("/api/operations/installations/to-schedule").status()).isEqualTo(403);
        assertThat(as("installation-specialist").get("/api/operations/installations/to-schedule").status()).isEqualTo(403);
        // No email about who is coming before the team is chosen.
        assertThat(emails("who-is-coming")).isZero();

        clock.setTo(january(21, 15, 0));
        assertThat(luisChooses(DANA, BIRCH).status()).isEqualTo(200);

        assertThat(nowOf(elena, mayasCustomerId()))
                .isEqualTo("Ready to install | Elena Petrova, Project specialist | The day Maya picked");
        assertThat(toSchedule(luis)).isEmpty();
        assertThat(project(elena, request)).containsEntry("due", "Wait for the installation on Tuesday, January 26");
    }

    @Test
    void theListShowsHowFullEachPersonsWeekIs() throws Exception {
        // Jordan signs for the Wednesday of the same week, and his installation waits for its team.
        clock.setTo(january(15, 12, 0));
        Browser jordan = jordanWithAPrice("9 Sample Road, 17011");
        long jordans = jordansRequestId();
        assertThat(sign(jordan, jordans, "2027-01-27", true).status()).isEqualTo(200);
        clock.setTo(january(21, 15, 0));
        assertThat(act(elena, jordans, "take", null).status()).isEqualTo(200);
        scheduled(elena, jordans);

        List<Object> candidates = list(row(row(toSchedule(luis).get(0)).get("installation")).get("candidates"));

        // Dana and Birch install in Maya's home that week. Everyone else has no home yet.
        assertThat(candidates.stream().map(c -> row(c)).filter(c -> !Integer.valueOf(0).equals(c.get("thatWeek")))
                .map(c -> c.get("name") + ": " + c.get("thatWeek"))).containsExactlyInAnyOrder("Dana Brooks: 1", "Birch Dunmore: 1");
        assertThat(candidates.stream().map(c -> row(c)).filter(c -> "Dana Brooks".equals(c.get("name"))).findFirst()
                .orElseThrow()).containsEntry("free", true);
    }

    @Test
    void twoWorkingDaysBeforeWithoutATeamItIsLateAndTheProjectGetsAProblem() throws Exception {
        startAt("ordered");
        elena = as("project-specialist");
        luis = as("installation-manager");
        clock.setTo(january(21, 14, 0));
        assertThat(arrive(as("supply-chain-specialist"), request, 0).status()).isEqualTo(200);
        assertThat(act(elena, request, "schedule-installation", null).status()).isEqualTo(200);
        followUps.run();
        assertThat(list(project(elena, request).get("issues"))).isEmpty();

        // Friday is two working days before Tuesday, January 26.
        clock.setTo(january(22, 9, 0));
        followUps.run();
        followUps.run();

        assertThat(row(toSchedule(luis).get(0))).containsEntry("late", true);
        Map<String, Object> page = project(elena, request);
        assertThat(page).containsEntry("due", "Wait for the installation manager to choose the team")
                .containsEntry("late", true);
        assertThat(list(page.get("issues"))).hasSize(1);
        assertThat(row(list(page.get("issues")).get(0))).containsEntry("kind", "Problem").containsEntry("state", "Open")
                .containsEntry("what", "No team is chosen for the installation on Tuesday, January 26, 2 working days before it.")
                .containsEntry("whatWeDo", "The project specialist schedules the installation if it isn't scheduled "
                        + "yet. The chief of operations chooses the team with the installation manager, or tells the "
                        + "customer that nobody is free.")
                .containsEntry("addedBy", "Homeification");
        assertThat(row(elena.get("/api/projects").list().get(0))).containsEntry("late", true);

        // Marked as solved, the same problem is not written down again.
        long issue = ((Number) row(list(page.get("issues")).get(0)).get("id")).longValue();
        assertThat(act(elena, request, "issues/" + issue + "/solve", null).status()).isEqualTo(200);
        followUps.run();
        assertThat(list(project(elena, request).get("issues"))).hasSize(1);

        assertThat(luisChooses(DANA, BIRCH).status()).isEqualTo(200);
        assertThat(statusOf(request)).isEqualTo("Ready to install");
    }

    @Test
    void whenNobodyScheduledItTwoWorkingDaysBeforeOperationsSeesItAndCannotChooseYet() throws Exception {
        startAt("ordered");
        elena = as("project-specialist");
        luis = as("installation-manager");
        clock.setTo(january(21, 14, 0));
        assertThat(arrive(as("supply-chain-specialist"), request, 0).status()).isEqualTo(200);
        assertThat(toSchedule(luis)).isEmpty();

        clock.setTo(january(22, 9, 0));
        followUps.run();

        Map<String, Object> waiting = row(toSchedule(asPerson("Theo", "Brandt", "chief-operations")).get(0));
        assertThat(waiting).containsEntry("late", true).containsEntry("askedAt", null).containsEntry("askedBy", null);
        assertThat(row(waiting.get("installation"))).containsEntry("youMayChoose", false);
        Map<String, Object> page = project(elena, request);
        assertThat(page).containsEntry("due", "Schedule the installation").containsEntry("late", true);
        assertThat(list(page.get("issues"))).hasSize(1);
        assertThat(luisChooses(DANA, BIRCH).status()).isEqualTo(400);

        assertThat(act(elena, request, "schedule-installation", null).status()).isEqualTo(200);
        assertThat(luisChooses(DANA, BIRCH).status()).isEqualTo(200);
    }

    @Test
    void nobodyWhoIsAwayThatDayIsChosen() throws Exception {
        assertThat(away(luis, ALDER, TUESDAY, "Sick").status()).isEqualTo(200);

        Answer answer = chooseTeam(luis, request, ALDER, BIRCH);

        assertThat(answer.status()).isEqualTo(400);
        assertThat(answer.json().get("message"))
                .isEqualTo("Alder Ashdown can't come on Tuesday, January 26. Away: Sick. Choose someone else.");
        Map<String, Object> alder = candidates("Maya Okafor").stream().map(c -> row(c))
                .filter(c -> "Alder Ashdown".equals(c.get("name"))).findFirst().orElseThrow();
        assertThat(alder).containsEntry("free", false).containsEntry("whyNot", "Away: Sick")
                .containsEntry("crew", "North crew").containsEntry("role", "Installation specialist");
        // The database refuses too, whatever the code does.
        long project = jdbc.sql("select id from projects").query(Long.class).single();
        assertThatThrownBy(() -> jdbc.sql("""
                insert into project_team (project_id, person_id, role, day, added_at)
                values (:project, :person, 'Installer', date '2027-01-26', now())
                """).param("project", project).param("person", personId(ALDER)).update())
                .hasMessageContaining("This person is away on that day.");
        // On another day Alder can come.
        assertThat(team()).containsExactly("Dana Brooks, Installation specialist", "Birch Dunmore, Installer");
    }

    @Test
    void nobodyInstallsInTwoHomesOnOneDay() throws Exception {
        // Jordan signs for the same Tuesday, and Elena runs that project too.
        clock.setTo(january(15, 12, 0));
        Browser jordan = jordanWithAPrice("9 Sample Road, 17011");
        long jordans = jordansRequestId();
        assertThat(sign(jordan, jordans, TUESDAY, true).status()).isEqualTo(200);
        clock.setTo(january(21, 15, 0));
        assertThat(act(elena, jordans, "take", null).status()).isEqualTo(200);
        scheduled(elena, jordans);

        Answer answer = chooseTeam(luis, jordans, DANA, "cedar.fairweather@homeification.example");

        assertThat(answer.status()).isEqualTo(400);
        assertThat(answer.json().get("message")).isEqualTo(
                "Dana Brooks can't come on Tuesday, January 26. In another home that day. Choose someone else.");
        assertThat(chooseTeam(luis, jordans, ALDER, BIRCH).json().get("message")).asString()
                .startsWith("Birch Dunmore can't come on Tuesday, January 26.");
        Map<String, Object> dana = candidates("Jordan Lee").stream().map(c -> row(c))
                .filter(c -> "Dana Brooks".equals(c.get("name"))).findFirst().orElseThrow();
        assertThat(dana).containsEntry("free", false).containsEntry("whyNot", "In another home that day")
                .containsEntry("leads", true);
        // For Maya's own project, Dana is free: it is her installation.
        assertThat(candidates("Maya Okafor").stream().map(c -> row(c))
                .filter(c -> "Dana Brooks".equals(c.get("name"))).findFirst().orElseThrow()).containsEntry("free", true);
        long project = jdbc.sql("select id from projects where request_id = :id").param("id", jordans)
                .query(Long.class).single();
        assertThatThrownBy(() -> jdbc.sql("""
                insert into project_team (project_id, person_id, role, day, added_at)
                values (:project, :person, 'Installation specialist', date '2027-01-26', now())
                """).param("project", project).param("person", personId(DANA)).update())
                .hasMessageContaining("project_team_one_home_a_day");

        assertThat(chooseTeam(luis, jordans, ALDER, "cedar.fairweather@homeification.example").status()).isEqualTo(200);
        assertThat(list(onTheCalendar(luis, TUESDAY).get("installations"))).hasSize(2);
    }

    // ------------------------------------------------------------------ days away

    @Test
    void aDayAwayIsEnteredSimplyAndOnlyByTheRightRoles() throws Exception {
        Map<String, Object> page = luis.get("/api/people/days-away").json();
        assertThat(page).containsEntry("youMayEnter", true);
        // The installation manager enters days for the crews: forty people.
        assertThat(list(page.get("people"))).hasSize(40);
        assertThat(away(luis, "priya.raman@homeification.example", TUESDAY, "Sick").json().get("message"))
                .isEqualTo("Choose a person from the list.");
        assertThat(away(luis, ALDER, "2027-01-20", "Sick").json().get("message"))
                .isEqualTo("Choose a day from today, and within a year.");
        assertThat(away(luis, ALDER, "tomorrow", "Sick").status()).isEqualTo(400);
        assertThat(away(luis, ALDER, TUESDAY, " ").json().get("message")).isEqualTo("Write a reason, such as \"Sick\".");
        assertThat(away(elena, ALDER, TUESDAY, "Sick").status()).isEqualTo(403);
        assertThat(elena.get("/api/people/days-away").status()).isEqualTo(403);
        assertThat(as("installation-specialist").get("/api/people/days-away").status()).isEqualTo(403);

        Answer entered = away(luis, ALDER, TUESDAY, "Sick");

        assertThat(entered.status()).isEqualTo(200);
        Map<String, Object> row = row(list(entered.json().get("away")).get(0));
        assertThat(row).containsEntry("name", "Alder Ashdown").containsEntry("day", TUESDAY).containsEntry("reason", "Sick");
        assertThat(away(luis, ALDER, TUESDAY, "Sick").json().get("message"))
                .isEqualTo("Alder Ashdown is away on Tuesday, January 26 already.");
        assertThat(list(onTheCalendar(luis, TUESDAY).get("away"))).hasSize(1);
        // People's own roles enter a day for anyone.
        Browser people = asPerson("Pia", "Lund", "chief-people");
        assertThat(list(people.get("/api/people/days-away").json().get("people")).size()).isGreaterThan(40);
        assertThat(away(people, "priya.raman@homeification.example", "2027-01-27", "Holiday").status()).isEqualTo(200);
        long priyas = jdbc.sql("select id from days_away where reason = 'Holiday'").query(Long.class).single();
        assertThat(luis.delete("/api/people/days-away/" + priyas).json().get("message"))
                .isEqualTo("Only People takes back this day away.");

        assertThat(luis.delete("/api/people/days-away/" + row.get("id")).status()).isEqualTo(200);
        assertThat(luis.delete("/api/people/days-away/" + row.get("id")).status()).isEqualTo(404);
        assertThat(count("days_away")).isEqualTo(1);
    }

    @Test
    void whenTheInstallerIsSickTheInstallationManagerSendsSomeoneElse() throws Exception {
        clock.setTo(january(25, 8, 0));
        followUps.run();
        assertThat(email("who-is-coming").get("body")).asString().startsWith("Hi Maya. Dana and one more team member");

        assertThat(away(luis, DANA, TUESDAY, "Sick").status()).isEqualTo(200);

        assertThat(team()).containsExactly("Birch Dunmore, Installer");
        Map<String, Object> page = project(elena, request);
        assertThat(page).containsEntry("due", "Wait for the installation manager to choose the team")
                .containsEntry("late", true);
        assertThat(row(toSchedule(luis).get(0))).containsEntry("late", true);
        assertThat(row(toSchedule(luis).get(0)).get("askedAt")).isNotNull();
        assertThat(row(list(page.get("issues")).get(0))).containsEntry("kind", "Problem").containsEntry("state", "Open")
                .containsEntry("what", "Dana Brooks is away on Tuesday, January 26: Sick.").containsEntry("addedBy", "Homeification");
        Map<String, Object> installation = row(list(onTheCalendar(luis, TUESDAY).get("installations")).get(0));
        assertThat(installation).containsEntry("needsSomeone", true).containsEntry("youMayChoose", true)
                .containsEntry("youMayTellTheCustomer", true).containsEntry("customer", "Maya Okafor");
        assertThat(list(installation.get("candidates"))).hasSize(40);
        // Dana can't be sent after all.
        assertThat(luisChooses(DANA, BIRCH).status()).isEqualTo(400);

        assertThat(luisChooses(ALDER, BIRCH).status()).isEqualTo(200);

        assertThat(team()).containsExactly("Alder Ashdown, Installation specialist", "Birch Dunmore, Installer");
        assertThat(row(list(onTheCalendar(luis, TUESDAY).get("installations")).get(0))).containsEntry("needsSomeone", false);
        // Maya is told the new name at once, with Alder's picture, and only once.
        followUps.run();
        followUps.run();
        assertThat(emails("who-is-coming")).isEqualTo(2);
        assertThat(email("who-is-coming").get("body")).isEqualTo("Hi Maya. Alder and one more team member will be with you "
                + "tomorrow, between 9 and 9:30 am. This is Alder's picture, so you know who is at your door.");
        assertThat(jdbc.sql("select photo_of from emails where kind = 'who-is-coming' order by id desc limit 1")
                .query(Long.class).single()).isEqualTo(personId(ALDER));
        assertThat(list(installing(maya, request).get("whoComes")).stream().map(p -> row(p).get("name")))
                .containsExactly("Alder Ashdown", "Birch Dunmore");
    }

    // ------------------------------------------------------------------ the day before

    @Test
    void theDayBeforeMayaIsToldWhoIsComingExactlyOnce() throws Exception {
        // Friday is two working days before: too early.
        clock.setTo(january(22, 9, 0));
        followUps.run();
        assertThat(emails("who-is-coming")).isZero();
        Map<String, Object> coming = row(project(elena, request).get("coming"));
        assertThat(coming).containsEntry("sendsOn", "2027-01-25").containsEntry("text",
                "Dana and one more team member will be with you tomorrow, between 9 and 9:30 am.");
        assertThat(coming.get("sentAt")).isNull();

        // Monday is the working day before Tuesday, January 26.
        clock.setTo(january(25, 9, 0));
        followUps.run();
        followUps.run();
        Browser admin = browser();
        assertThat(admin.signIn("ines.moreau@homeification.example", ADMIN_PASSWORD).status()).isEqualTo(200);
        assertThat(admin.post("/api/technology/clock/next-working-day", "").status()).isEqualTo(200);

        assertThat(emails("who-is-coming")).isEqualTo(1);
        assertThat(email("who-is-coming").get("body")).isEqualTo("Hi Maya. Dana and one more team member will be with you "
                + "tomorrow, between 9 and 9:30 am. This is Dana's picture, so you know who is at your door.");
        assertThat(email("who-is-coming").get("subject")).isEqualTo("We'll be with you tomorrow");
        // Her page shows the email with Dana's drawn picture, never a real photo.
        Map<String, Object> shown = maya.get("/api/my/emails").list().stream().map(e -> row(e))
                .filter(e -> "who-is-coming".equals(e.get("kind"))).findFirst().orElseThrow();
        assertThat(row(shown.get("picture"))).containsEntry("name", "Dana Brooks");
        assertThat(row(shown.get("picture")).get("avatar")).asString().matches("[0-9]+:[0-9]+:[0-9]+");
        assertThat(row(project(elena, request).get("coming")).get("sentAt")).isNotNull();
    }

    @Test
    void noEmailGoesOutWithoutATeamOrBeforeEverythingArrived() throws Exception {
        startAt("ordered");
        elena = as("project-specialist");
        clock.setTo(january(25, 9, 0));

        followUps.run();

        // The smart devices are not here, so nobody comes tomorrow.
        assertThat(emails("who-is-coming")).isZero();
        assertThat(project(elena, request)).containsEntry("due", "The order is late: tell the customer")
                .containsEntry("late", true);
    }

    // ------------------------------------------------------------------ nobody is free

    @Test
    void whenNobodyIsFreeMayaGetsHerMoneyBackIfShePrefers() throws Exception {
        clock.setTo(january(25, 8, 0));
        // While the team is complete, the installation manager has nothing to tell.
        assertThat(luis.post("/api/operations/installations/" + request + "/cannot-come", "{}").json().get("message"))
                .isEqualTo("This installation has its team. Take someone off only when they are away.");
        assertThat(elena.post("/api/operations/installations/" + request + "/cannot-come", "{}").status()).isEqualTo(403);
        away(luis, DANA, TUESDAY, "Sick");

        Answer told = luis.post("/api/operations/installations/" + request + "/cannot-come", "{}");

        assertThat(told.status()).isEqualTo(200);
        assertThat(email("cannot-come").get("body")).asString().contains("nobody else is free on Tuesday, January 26")
                .contains("Please pick a new day on your page. It costs nothing.")
                .contains("you get back everything you paid");
        assertThat(luis.post("/api/operations/installations/" + request + "/cannot-come", "{}").status()).isEqualTo(400);
        assertThat(emails("cannot-come")).isEqualTo(1);
        assertThat(team()).isEmpty();
        Map<String, Object> hers = installing(maya, request);
        assertThat(hers).containsEntry("mayMove", true).containsEntry("moneyBack", true);
        assertThat(list(hers.get("whoComes"))).isEmpty();
        // It is Monday: one working day before. By the policy alone, the manager would decide.
        Map<String, Object> signed = row(myRequest(maya, request).get("signed"));
        assertThat(signed).containsEntry("canCancel", true).containsEntry("fullRefund", true);

        assertThat(cancel(maya, request, true).status()).isEqualTo(200);

        assertThat(nowOf(elena, mayasCustomerId())).startsWith("Closed: cancelled");
        Map<String, Object> refund = jdbc.sql("select state, by_policy, approved_cents from refund_requests").query().singleRow();
        assertThat(refund).containsEntry("state", "Approved").containsEntry("by_policy", true)
                .containsEntry("approved_cents", 150000L);
        Browser amara = as("accounting-associate");
        long id = jdbc.sql("select id from refund_requests").query(Long.class).single();
        assertThat(amara.post("/api/finance/refunds/" + id + "/pay", "{}").status()).isEqualTo(200);
        assertThat(count("refunds_paid")).isEqualTo(1);
        assertThat(project(elena, request).get("closedAt")).isNotNull();
    }

    @Test
    void whenNobodyIsFreeMayaPicksANewDayForFree() throws Exception {
        clock.setTo(january(25, 8, 0));
        away(luis, DANA, TUESDAY, "Sick");
        luis.post("/api/operations/installations/" + request + "/cannot-come", "{}");
        long payments = count("payments");
        // The team can't be chosen for a day that will move.
        assertThat(luisChooses(ALDER, BIRCH).json().get("message"))
                .isEqualTo("The customer picks a new day first. Then choose the team for that day.");
        // The smart devices are here, so the next working day we can come is possible. Tuesday itself is not.
        assertThat(list(installing(maya, request).get("days")).get(0)).isEqualTo("2027-01-27");
        assertThat(maya.post("/api/my/requests/" + request + "/new-day", "{\"day\": \"2027-01-26\"}").status())
                .isEqualTo(400);

        Answer moved = maya.post("/api/my/requests/" + request + "/new-day", "{\"day\": \"2027-01-28\"}");

        assertThat(moved.status()).isEqualTo(200);
        assertThat(installationDay(request)).isEqualTo("2027-01-28");
        assertThat(count("payments")).isEqualTo(payments);
        assertThat(statusOf(request)).isEqualTo("Ready to install");
        assertThat(project(elena, request)).containsEntry("due", "Wait for the installation manager to choose the team");
        assertThat(toSchedule(luis)).hasSize(1);
        // Dana is back on Thursday.
        assertThat(chooseTeam(luis, request, DANA, BIRCH).status()).isEqualTo(200);
        assertThat(installing(maya, request)).containsEntry("mayMove", false).containsEntry("moneyBack", false);
    }

    @Test
    void theCalendarShowsEachDaysInstallationsAndVisitsWhoGoesAndWhoIsAway() throws Exception {
        Map<String, Object> calendar = luis.get("/api/operations/calendar").json();
        assertThat(calendar).containsEntry("today", "2027-01-21");
        assertThat(list(calendar.get("days"))).hasSize(10);
        Map<String, Object> tuesday = onTheCalendar(luis, TUESDAY);
        Map<String, Object> installation = row(list(tuesday.get("installations")).get(0));
        assertThat(installation).containsEntry("customer", "Maya Okafor").containsEntry("status", "Ready to install")
                .containsEntry("needsSomeone", false).containsEntry("address", "123 Example Street, 17011");
        assertThat(list(installation.get("team")).stream().map(p -> row(p).get("name")))
                .containsExactly("Dana Brooks", "Birch Dunmore");
        // The installation team reads the calendar. Only the manager plans on it.
        Map<String, Object> danas = row(list(onTheCalendar(as("installation-specialist"), TUESDAY).get("installations")).get(0));
        assertThat(danas).containsEntry("youMayChoose", false);
        assertThat(list(danas.get("candidates"))).isEmpty();
        assertThat(elena.get("/api/operations/calendar").status()).isEqualTo(403);
        assertThat(as("supply-chain-specialist").get("/api/operations/calendar").status()).isEqualTo(403);
    }

    // ------------------------------------------------------------------ two people at the same moment

    /** Waits until this piece of work is finished, or stands in line for a row that someone else holds. */
    private void untilItWaits(Future<?> work) throws Exception {
        while (!work.isDone() && jdbc.sql("select count(*) from pg_locks where not granted").query(Long.class).single() == 0) {
            Thread.sleep(20);
        }
    }

    @Test
    void twoFollowUpsAtOnceWriteTheSameProblemOnce() throws Exception {
        startAt("ordered");
        clock.setTo(january(21, 14, 0));
        assertThat(arrive(as("supply-chain-specialist"), request, 0).status()).isEqualTo(200);
        assertThat(act(as("project-specialist"), request, "schedule-installation", null).status()).isEqualTo(200);
        clock.setTo(january(22, 9, 0));
        ExecutorService other = Executors.newSingleThreadExecutor();
        try {
            Future<?> second = transaction.execute(open -> {
                teams.sayWhichTeamsAreLate();
                Future<?> started = other.submit(teams::sayWhichTeamsAreLate);
                assertThatCode(() -> untilItWaits(started)).doesNotThrowAnyException();
                return started;
            });
            second.get();
        } finally {
            other.shutdownNow();
        }
        assertThat(count("project_issues where what like 'No team is chosen%'")).isEqualTo(1);
    }

    @Test
    void someoneWhoCallsInSickWhileTheTeamIsChosenIsNotOnTheTeam() throws Exception {
        SignedInUser manager = sessions.demoUser("installation-manager").orElseThrow();
        long alder = personId(ALDER);
        ExecutorService other = Executors.newSingleThreadExecutor();
        try {
            Future<Answer> choosing = transaction.execute(open -> {
                daysAway.enter(manager, alder, TUESDAY, "Sick");
                Future<Answer> chosen = other.submit(() -> luisChooses(ALDER, BIRCH));
                assertThatCode(() -> untilItWaits(chosen)).doesNotThrowAnyException();
                return chosen;
            });

            assertThat(choosing.get().status()).isEqualTo(400);
            assertThat(choosing.get().json().get("message")).asString().contains("Away: Sick");
        } finally {
            other.shutdownNow();
        }
        assertThat(team()).containsExactly("Dana Brooks, Installation specialist", "Birch Dunmore, Installer");
    }

    @Test
    void anInstallationThatStartsWhileADayAwayIsEnteredKeepsItsTeam() throws Exception {
        clock.setTo(january(26, 9, 0));
        SignedInUser dana = sessions.demoUser("installation-specialist").orElseThrow();
        ExecutorService other = Executors.newSingleThreadExecutor();
        try {
            Future<Answer> entering = transaction.execute(open -> {
                installing.start(dana, request, installing.job(dana, request).seen());
                Future<Answer> entered = other.submit(() -> away(luis, DANA, TUESDAY, "Sick"));
                assertThatCode(() -> untilItWaits(entered)).doesNotThrowAnyException();
                return entered;
            });

            assertThat(entering.get().status()).isEqualTo(200);
        } finally {
            other.shutdownNow();
        }
        assertThat(statusOf(request)).isEqualTo("Installing");
        assertThat(team()).containsExactly("Dana Brooks, Installation specialist", "Birch Dunmore, Installer");
    }
}
