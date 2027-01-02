package com.homeification;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Part 8, People: the hundred people of the company, who fills each role, a person's page with what
 * is private, "My page", and the changes that need a second person: a role, the end of a role, a
 * promotion along the ladder, and a raise.
 */
class PeopleTest extends TestBase {

    private static final String DANA = "dana.brooks@homeification.example";

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Object value) {
        return (Map<String, Object>) value;
    }

    @SuppressWarnings("unchecked")
    private static List<Object> list(Object value) {
        return (List<Object>) value;
    }

    private long roleId(String key) {
        return jdbc.sql("select id from roles where key = :key").param("key", key).query(Long.class).single();
    }

    private long currentStep(long personId) {
        return jdbc.sql("select id from role_assignments where person_id = :id and ends_on is null order by id desc limit 1")
                .param("id", personId).query(Long.class).single();
    }

    private long newestChange() {
        return jdbc.sql("select max(id) from people_changes").query(Long.class).single();
    }

    private Answer propose(Browser by, String body) throws Exception {
        return by.post("/api/people/changes", body);
    }

    private Answer decide(Browser by, long change, boolean approve) throws Exception {
        return by.post("/api/people/changes/" + change + "/decide", "{\"approve\": " + approve + "}");
    }

    // ------------------------------------------------------------------ the hundred people

    @Test
    void theHeadcountOfEachDepartmentIsTheCompanyDocuments() {
        Map<String, Integer> counted = new LinkedHashMap<>();
        jdbc.sql("""
                select d.name, count(distinct a.person_id) as people
                from departments d
                left join roles r on r.department_id = d.id
                left join role_assignments a on a.role_id = r.id and a.ends_on is null
                group by d.name, d.position order by d.position
                """).query(rs -> {
                    counted.put(rs.getString("name"), rs.getInt("people"));
                });
        Map<String, Integer> document = new LinkedHashMap<>();
        document.put("Executive Leadership", 2);
        document.put("Legal and Compliance", 3);
        document.put("People", 5);
        document.put("Finance", 6);
        document.put("Product and Services", 5);
        document.put("Sales and Marketing", 12);
        document.put("Operations", 47);
        document.put("Customer Service", 7);
        document.put("Technology", 6);
        document.put("Project Management", 5);
        document.put("Security", 2);
        assertThat(counted).isEqualTo(document);
        assertThat(jdbc.sql("select count(distinct person_id) from role_assignments where ends_on is null")
                .query(Long.class).single()).isEqualTo(100);
        // Everyone is made up, with an address at homeification.example, and one period of employment.
        assertThat(jdbc.sql("select count(*) from people where work_email not like '%@homeification.example'")
                .query(Long.class).single()).isZero();
        assertThat(jdbc.sql("select count(*) from employment where to_day is null or to_day > date '2027-01-12'")
                .query(Long.class).single()).isEqualTo(100);
    }

    @Test
    void onlyTheThirteenDemoAccountsCanSignIn() {
        // Maya, eleven roles and the admin have a button. Nobody else has an account.
        assertThat(count("demo_accounts")).isEqualTo(13);
        assertThat(jdbc.sql("select count(*) from accounts where person_id is not null").query(Long.class).single())
                .isEqualTo(12);
        assertThat(count("accounts")).isEqualTo(13);
    }

    @Test
    void theCompanyShowsWhoFillsEachRoleAndWhichRolesAreOpen() throws Exception {
        Browser people = asPerson("Pia", "Lund", "employee-services-associate");
        Answer answer = people.get("/api/people/company");
        assertThat(answer.status()).isEqualTo(200);
        // Pia is one more person, made for this test.
        assertThat(answer.json().get("people")).isEqualTo(101);
        List<Object> departments = list(answer.json().get("departments"));
        assertThat(departments).hasSize(11);
        Map<String, Object> sales = map(departments.get(5));
        assertThat(sales.get("name")).isEqualTo("Sales and Marketing");
        assertThat(sales.get("people")).isEqualTo(12);
        assertThat(map(list(sales.get("leaders")).get(0)).get("title")).isEqualTo("Chief sales and marketing officer");
        Map<String, Object> salesTeam = list(sales.get("teams")).stream().map(PeopleTest::map)
                .filter(team -> "Sales".equals(team.get("name"))).findFirst().orElseThrow();
        Map<String, Object> specialists = list(salesTeam.get("roles")).stream().map(PeopleTest::map)
                .filter(role -> "Sales specialist".equals(role.get("title"))).findFirst().orElseThrow();
        assertThat(list(specialists.get("people")).toString()).contains("Priya Raman").contains("Marcus Bell");
        // A role nobody fills has no people: the page shows it as open.
        Map<String, Object> legal = map(departments.get(1));
        Map<String, Object> legalTeam = map(list(legal.get("teams")).get(0));
        Map<String, Object> legalManager = map(list(legalTeam.get("roles")).get(0));
        assertThat(legalManager.get("title")).isEqualTo("Legal manager");
        assertThat(list(legalManager.get("people"))).isEmpty();
        // Nothing private is in it.
        assertThat(answer.body()).doesNotContain("Example Street").doesNotContain("223-555")
                .doesNotContain("hourlyPayCents");
    }

    @Test
    void onlyPeopleOpensTheCompanyAndEveryoneOpensWhoIsWho() throws Exception {
        long mark = historyMark();
        Browser priya = as("sales-specialist");
        assertThat(priya.get("/api/people/company").status()).isEqualTo(403);
        assertThat(historySince(mark, "Tried to see who fills each role, and was refused")).isEqualTo(1);

        Answer directory = priya.get("/api/people/directory");
        assertThat(directory.status()).isEqualTo(200);
        assertThat(directory.list()).hasSize(100);
        Map<String, Object> dana = directory.list().stream().map(PeopleTest::map)
                .filter(card -> "Dana Brooks".equals(card.get("name"))).findFirst().orElseThrow();
        assertThat(dana).containsEntry("workEmail", DANA).containsEntry("roles", "Installation specialist")
                .containsEntry("departments", "Operations");
        // A name, roles, a department and a work email. Never an address, a phone or pay.
        assertThat(dana.keySet()).containsExactlyInAnyOrder("id", "name", "workEmail", "roles", "departments", "avatar");
        assertThat(directory.body()).doesNotContain("Example Street").doesNotContain("223-555");

        // A customer is not in the company.
        Browser maya = as("maya");
        assertThat(maya.get("/api/people/directory").status()).isEqualTo(403);
        assertThat(maya.get("/api/people/me").status()).isEqualTo(403);
        assertThat(maya.get("/api/people/" + idOfPerson(DANA)).status()).isEqualTo(403);
        assertThat(browser().get("/api/people/directory").status()).isEqualTo(401);
    }

    // ------------------------------------------------------------------ private data

    @Test
    void aSalesSpecialistIsRefusedSomeonesPayAndAddressAndItIsInTheHistory() throws Exception {
        long dana = idOfPerson(DANA);
        Browser priya = as("sales-specialist");
        long mark = historyMark();

        // What everyone in the company may see: name, roles, work email.
        Answer page = priya.get("/api/people/" + dana);
        assertThat(page.status()).isEqualTo(200);
        assertThat(page.json()).containsEntry("name", "Dana Brooks").containsEntry("workEmail", DANA)
                .containsEntry("you", false);
        assertThat(map(page.json().get("may"))).containsEntry("privateData", false).containsEntry("pay", false)
                .containsEntry("daysAway", false).containsEntry("changeRoles", false).containsEntry("changePay", false);
        assertThat(page.body()).doesNotContain("Example").doesNotContain("223-555").doesNotContain("hourlyPayCents");

        assertThat(priya.get("/api/people/" + dana + "/pay").status()).isEqualTo(403);
        assertThat(priya.get("/api/people/" + dana + "/private").status()).isEqualTo(403);
        assertThat(priya.get("/api/people/" + dana + "/days-away").status()).isEqualTo(403);
        assertThat(historySince(mark, "Tried to see a person's pay, and was refused")).isEqualTo(1);
        assertThat(historySince(mark, "Tried to see a person's address, phone and emergency contact, and was refused"))
                .isEqualTo(1);
        assertThat(historySince(mark, "Tried to see a person's days away, and was refused")).isEqualTo(1);
        assertThat(jdbc.sql("select role_title || ': ' || record from history where id > :mark and what like '%pay%'")
                .param("mark", mark).query(String.class).single()).isEqualTo("Sales specialist: Dana Brooks");
    }

    @Test
    void aPersonSeesTheirOwnPayAndAddress() throws Exception {
        Browser priya = as("sales-specialist");
        long her = idOfPerson("priya.raman@homeification.example");
        assertThat(priya.get("/api/people/" + her + "/private").json().get("address").toString()).contains("Example");
        Answer pay = priya.get("/api/people/" + her + "/pay");
        assertThat(pay.status()).isEqualTo(200);
        Map<String, Object> period = map(list(pay.json().get("employment")).get(0));
        assertThat(period).containsEntry("type", "Full-time").containsEntry("hoursAWeek", 40).containsEntry("now", true);
        assertThat((Integer) period.get("hourlyPayCents")).isBetween(2600, 3800);

        // "My page" is the same record, whole, with one question.
        Answer mine = priya.get("/api/people/me");
        assertThat(mine.status()).isEqualTo(200);
        Map<String, Object> page = map(mine.json().get("page"));
        assertThat(page).containsEntry("name", "Priya Raman").containsEntry("you", true);
        assertThat(map(list(page.get("roles")).get(0))).containsEntry("title", "Sales specialist")
                .containsEntry("promotedTo", "Sales manager").containsEntry("now", true);
        assertThat(map(mine.json().get("privateData")).get("phone").toString()).startsWith("223-555-01");
        assertThat(list(map(mine.json().get("pay")).get("employment"))).hasSize(1);
        assertThat(list(page.get("training"))).isNotEmpty();
        // She leads nobody, and decides nothing.
        assertThat(mine.json().get("team")).isNull();
        assertThat(list(mine.json().get("toDecide"))).isEmpty();
    }

    @Test
    void financeSeesPayButNotTheAddressAndPeopleSeesBoth() throws Exception {
        long dana = idOfPerson(DANA);
        Browser amara = as("accounting-associate");
        long mark = historyMark();
        assertThat(amara.get("/api/people/" + dana + "/pay").status()).isEqualTo(200);
        assertThat(amara.get("/api/people/" + dana + "/private").status()).isEqualTo(403);
        assertThat(historySince(mark, "address, phone and emergency contact, and was refused")).isEqualTo(1);
        assertThat(map(amara.get("/api/people/" + dana).json().get("may"))).containsEntry("pay", true)
                .containsEntry("privateData", false);

        Browser people = asPerson("Pia", "Lund", "talent-acquisition-associate");
        assertThat(people.get("/api/people/" + dana + "/pay").status()).isEqualTo(200);
        Answer details = people.get("/api/people/" + dana + "/private");
        assertThat(details.status()).isEqualTo(200);
        assertThat(details.json().get("emergencyContact").toString()).startsWith("A made-up relative");
        assertThat(people.get("/api/people/" + dana + "/days-away").status()).isEqualTo(200);
        assertThat(people.get("/api/people/999999").status()).isEqualTo(404);
        assertThat(people.get("/api/people/999999/pay").status()).isEqualTo(404);
    }

    @Test
    void theHistoryOfRolesShowsOneRowForEachStep() throws Exception {
        // The sales manager of the demo went from associate to manager: four rows.
        Answer page = as("sales-specialist").get("/api/people/" + idOfPerson("grace.liu@homeification.example"));
        List<Object> steps = list(page.json().get("roles"));
        assertThat(steps).hasSize(4);
        assertThat(steps.stream().map(step -> map(step).get("title")).toList())
                .containsExactly("Sales manager", "Sales specialist", "Sales analyst", "Sales associate");
        assertThat(map(steps.get(0))).containsEntry("now", true).containsEntry("promotedTo", "Chief sales and marketing officer");
        assertThat(map(steps.get(1))).containsEntry("now", false).containsEntry("approvedBy", "Nora Lindqvist")
                .containsEntry("to", "2026-01-05");
    }

    // ------------------------------------------------------------------ a promotion needs a second person

    @Test
    void aPromotionIsANewRowAndTheChiefOfTheDepartmentApprovesIt() throws Exception {
        asPerson("Noor", "Aziz", "sales-analyst");
        long noor = idOfPerson("noor.aziz@homeification.example");
        Browser pia = asPerson("Pia", "Lund", "employee-services-specialist");
        long mark = historyMark();

        long step = currentStep(noor);
        Answer proposed = propose(pia, "{\"kind\": \"Promotion\", \"personId\": " + noor + ", \"assignmentId\": " + step
                + ", \"why\": \"The sales manager proposes it: she decides the hard cases well.\"}");
        assertThat(proposed.status()).isEqualTo(200);
        long change = newestChange();
        assertThat(map(list(proposed.json().get("waiting")).get(0))).containsEntry("what", "A promotion to Sales specialist")
                .containsEntry("state", "Waiting")
                .containsEntry("whoDecides", "The chief of Sales and Marketing, the chief executive officer or the founder");
        // Nothing changes for her until someone else approves it.
        assertThat(jdbc.sql("select count(*) from role_assignments where person_id = :id").param("id", noor)
                .query(Long.class).single()).isEqualTo(1);
        // A double click proposes one.
        assertThat(propose(pia, "{\"kind\": \"Promotion\", \"personId\": " + noor + ", \"assignmentId\": " + step
                + ", \"why\": \"Again.\"}").json().get("message")).isEqualTo("This change waits for a decision already.");

        // Whoever proposed it doesn't decide it: People's specialist has no such permission.
        assertThat(decide(pia, change, true).status()).isEqualTo(403);
        assertThat(historySince(mark, "Tried to decide a change to a person's roles or pay, and was refused")).isEqualTo(1);
        // The chief of another department doesn't decide it either.
        Browser theo = asPerson("Theo", "Brandt", "chief-operations");
        Answer notTheirs = decide(theo, change, true);
        assertThat(notTheirs.status()).isEqualTo(400);
        assertThat(notTheirs.json().get("message").toString()).startsWith("Someone else decides this");
        assertThat(historySince(mark, "Refused: tried to decide a change that another role decides")).isEqualTo(1);
        assertThat(list(theo.get("/api/people/me").json().get("toDecide"))).isEmpty();

        // The chief of Sales and Marketing finds it on "My page", and approves it.
        Browser helen = asPerson("Helen", "Marsh", "chief-sales");
        List<Object> toDecide = list(helen.get("/api/people/me").json().get("toDecide"));
        assertThat(toDecide).hasSize(1);
        assertThat(map(toDecide.get(0))).containsEntry("person", "Noor Aziz").containsEntry("youMayDecide", true);
        assertThat(decide(helen, change, true).status()).isEqualTo(200);

        // One row for each step: the analyst's step ended the day the specialist's began.
        List<Map<String, Object>> rows = jdbc.sql("""
                select r.key, a.starts_on::text as starts_on, a.ends_on::text as ends_on, a.approved_by
                from role_assignments a join roles r on r.id = a.role_id where a.person_id = :id order by a.id
                """).param("id", noor).query().listOfRows();
        assertThat(rows).hasSize(2);
        String today = demo.clock().today().toString();
        assertThat(rows.get(0)).containsEntry("key", "sales-analyst").containsEntry("ends_on", today);
        assertThat(rows.get(1)).containsEntry("key", "sales-specialist").containsEntry("starts_on", today)
                .containsEntry("approved_by", idOfPerson("helen.marsh@homeification.example"));
        assertThat(rows.get(1).get("ends_on")).isNull();
        assertThat(historySince(mark, "Proposed a promotion: Noor Aziz, to Sales specialist")).isEqualTo(1);
        assertThat(historySince(mark, "Approved a promotion to Sales specialist, for Noor Aziz")).isEqualTo(1);

        // It is decided once.
        assertThat(decide(helen, change, false).json().get("message")).isEqualTo("This was decided already.");
        assertThat(pia.get("/api/people/changes").body()).contains("\"state\":\"Approved\"").contains("Helen Marsh");
    }

    @Test
    void aPromotionToARoleThePersonWasGivenMeanwhileIsRefused() throws Exception {
        asPerson("Noor", "Aziz", "sales-analyst");
        long noor = idOfPerson("noor.aziz@homeification.example");
        Browser pia = asPerson("Pia", "Lund", "employee-services-specialist");
        Browser helen = asPerson("Helen", "Marsh", "chief-sales");
        assertThat(propose(pia, "{\"kind\": \"Promotion\", \"personId\": " + noor + ", \"assignmentId\": " + currentStep(noor)
                + ", \"why\": \"She is ready.\"}").status()).isEqualTo(200);
        long promotion = newestChange();
        assertThat(propose(pia, "{\"kind\": \"Role\", \"personId\": " + noor + ", \"roleId\": " + roleId("sales-specialist")
                + ", \"why\": \"She helps out.\"}").status()).isEqualTo(200);
        assertThat(decide(helen, newestChange(), true).status()).isEqualTo(200);

        Answer late = decide(helen, promotion, true);

        assertThat(late.status()).isEqualTo(400);
        assertThat(late.json().get("message")).isEqualTo("Noor Aziz fills the next role already.");
        // The role is filled once, and the step before it goes on. The promotion can still be refused.
        assertThat(jdbc.sql("""
                select r.key from role_assignments a join roles r on r.id = a.role_id
                where a.person_id = :id and a.ends_on is null order by a.id
                """).param("id", noor).query(String.class).list()).containsExactly("sales-analyst", "sales-specialist");
        assertThat(decide(helen, promotion, false).status()).isEqualTo(200);
    }

    @Test
    void projectManagementGoesFromSpecialistToChiefAndTheCeoApproves() throws Exception {
        asPerson("Nora", "Quist", "project-specialist");
        long nora = idOfPerson("nora.quist@homeification.example");
        Browser pia = asPerson("Pia", "Lund", "chief-people");
        assertThat(propose(pia, "{\"kind\": \"Promotion\", \"personId\": " + nora + ", \"assignmentId\": " + currentStep(nora)
                + ", \"why\": \"She leads the team already.\"}").status()).isEqualTo(200);
        long change = newestChange();
        assertThat(jdbc.sql("select r.key from people_changes c join roles r on r.id = c.role_id where c.id = :id")
                .param("id", change).query(String.class).single()).isEqualTo("chief-projects");
        // A chief's role is decided by the chief executive officer or the founder: not by a chief.
        Browser mira = asPerson("Mira", "Costa", "chief-projects");
        assertThat(decide(mira, change, true).json().get("message").toString())
                .isEqualTo("Someone else decides this: the chief executive officer or the founder.");
        Browser ceo = as("ceo");
        assertThat(list(ceo.get("/api/people/me").json().get("toDecide"))).hasSize(1);
        assertThat(decide(ceo, change, true).status()).isEqualTo(200);
        assertThat(jdbc.sql("""
                select r.key from role_assignments a join roles r on r.id = a.role_id
                where a.person_id = :id and a.ends_on is null
                """).param("id", nora).query(String.class).single()).isEqualTo("chief-projects");
        // After a chief there is no step.
        assertThat(propose(pia, "{\"kind\": \"Promotion\", \"personId\": " + nora + ", \"assignmentId\": " + currentStep(nora)
                + ", \"why\": \"One more.\"}").json().get("message"))
                .isEqualTo("There is no step after this role on the promotion ladder.");
    }

    @Test
    void givingAndEndingARoleNeedASecondPersonToo() throws Exception {
        asPerson("Noor", "Aziz", "sales-analyst");
        long noor = idOfPerson("noor.aziz@homeification.example");
        Browser pia = asPerson("Pia", "Lund", "employee-services-specialist");
        Browser helen = asPerson("Helen", "Marsh", "chief-sales");

        // A sales specialist has no say in anyone's roles.
        long mark = historyMark();
        assertThat(propose(as("sales-specialist"), "{\"kind\": \"Role\", \"personId\": " + noor + ", \"roleId\": "
                + roleId("marketing-analyst") + ", \"why\": \"I think so.\"}").status()).isEqualTo(403);
        assertThat(historySince(mark, "Tried to propose a change to a person's roles, and was refused")).isEqualTo(1);

        assertThat(propose(pia, "{\"kind\": \"Role\", \"personId\": " + noor + ", \"roleId\": " + roleId("sales-analyst")
                + ", \"why\": \"Again.\"}").json().get("message")).isEqualTo("Noor Aziz fills this role already.");
        assertThat(propose(pia, "{\"kind\": \"Role\", \"personId\": " + noor + ", \"roleId\": " + roleId("marketing-analyst")
                + ", \"why\": \"\"}").json().get("message").toString()).startsWith("Write why");
        assertThat(propose(pia, "{\"kind\": \"Role\", \"personId\": " + noor + ", \"roleId\": " + roleId("marketing-analyst")
                + ", \"why\": \"She also studies the billboard's numbers.\"}").status()).isEqualTo(200);
        long given = newestChange();
        assertThat(as("sales-specialist").get("/api/session").body()).doesNotContain("marketing");
        assertThat(decide(helen, given, true).status()).isEqualTo(200);
        assertThat(jdbc.sql("select count(*) from role_assignments where person_id = :id and ends_on is null")
                .param("id", noor).query(Long.class).single()).isEqualTo(2);

        // Ending it: proposed, refused once, then proposed again and approved.
        long marketing = jdbc.sql("select a.id from role_assignments a where a.person_id = :id and a.role_id = :role")
                .param("id", noor).param("role", roleId("marketing-analyst")).query(Long.class).single();
        String end = "{\"kind\": \"End of a role\", \"personId\": " + noor + ", \"assignmentId\": " + marketing
                + ", \"why\": \"The study is done.\"}";
        assertThat(propose(pia, end).status()).isEqualTo(200);
        assertThat(decide(helen, newestChange(), false).status()).isEqualTo(200);
        assertThat(jdbc.sql("select ends_on from role_assignments where id = :id").param("id", marketing)
                .query((rs, n) -> rs.getObject(1)).optional()).isEmpty();
        assertThat(propose(pia, end).status()).isEqualTo(200);
        assertThat(decide(helen, newestChange(), true).status()).isEqualTo(200);
        assertThat(jdbc.sql("select ends_on::text from role_assignments where id = :id").param("id", marketing)
                .query(String.class).single()).isEqualTo(demo.clock().today().toString());
        // A step of someone else's can't be used for her.
        long danasStep = currentStep(idOfPerson(DANA));
        assertThat(propose(pia, "{\"kind\": \"End of a role\", \"personId\": " + noor + ", \"assignmentId\": " + danasStep
                + ", \"why\": \"A wrong number.\"}").json().get("message")).isEqualTo("Choose one of the roles Noor Aziz fills.");
    }

    @Test
    void nobodyProposesOrDecidesAChangeAboutThemselves() throws Exception {
        Browser pia = asPerson("Pia", "Lund", "chief-people");
        long her = idOfPerson("pia.lund@homeification.example");
        long mark = historyMark();
        Answer own = propose(pia, "{\"kind\": \"Raise\", \"personId\": " + her + ", \"employmentType\": \"Full-time\", "
                + "\"hourlyPayCents\": 9000, \"hoursAWeek\": 40, \"why\": \"I work hard.\"}");
        assertThat(own.status()).isEqualTo(400);
        assertThat(own.json().get("message")).isEqualTo("This is your own record. Someone else has to propose a change to it.");
        assertThat(historySince(mark, "Refused: tried to propose a change to their own pay")).isEqualTo(1);
        assertThat(count("people_changes")).isZero();

        // A raise she proposes for someone else is not hers to approve, although a chief people officer approves raises.
        asPerson("Noor", "Aziz", "sales-analyst");
        long noor = idOfPerson("noor.aziz@homeification.example");
        assertThat(propose(pia, "{\"kind\": \"Raise\", \"personId\": " + noor + ", \"employmentType\": \"Full-time\", "
                + "\"hourlyPayCents\": 2500, \"hoursAWeek\": 40, \"why\": \"Her first pay.\"}").status()).isEqualTo(200);
        Answer hers = decide(pia, newestChange(), true);
        assertThat(hers.json().get("message")).isEqualTo("You proposed this, so someone else has to decide it.");
        assertThat(historySince(mark, "Refused: tried to decide a change they proposed themselves")).isEqualTo(1);
        assertThat(count("employment")).isEqualTo(100);
    }

    // ------------------------------------------------------------------ a raise is a new row

    @Test
    void aRaiseIsANewRowAndTheOldPayIsNeverLost() throws Exception {
        asPerson("Noor", "Aziz", "sales-analyst");
        long noor = idOfPerson("noor.aziz@homeification.example");
        Browser finch = asPerson("Ada", "Finch", "compensation-and-benefits-specialist");
        Browser cfo = asPerson("Hugo", "Brandt", "chief-finance");
        String today = demo.clock().today().toString();

        // An employee services specialist keeps the roles, not the pay.
        Browser pia = asPerson("Pia", "Lund", "employee-services-specialist");
        assertThat(propose(pia, raise(noor, "Full-time", 2400, 40, null)).status()).isEqualTo(403);

        assertThat(propose(finch, raise(noor, "Full-time", 1400, 40, null)).json().get("message").toString())
                .startsWith("Nobody is paid less than $15 an hour");
        assertThat(propose(finch, raise(noor, "Contract", 2400, 40, null)).json().get("message").toString())
                .startsWith("A contract always has an end date");
        assertThat(propose(finch, raise(noor, "Full-time", 2400, 0, null)).json().get("message").toString())
                .startsWith("Write the hours a week");
        assertThat(propose(finch, raise(noor, "Sometimes", 2400, 40, null)).json().get("message").toString())
                .startsWith("Choose full-time, part-time or contract");

        assertThat(propose(finch, raise(noor, "Full-time", 2400, 40, null)).status()).isEqualTo(200);
        // The sales chief decides roles, not pay.
        Browser helen = asPerson("Helen", "Marsh", "chief-sales");
        assertThat(decide(helen, newestChange(), true).json().get("message").toString()).startsWith("Someone else decides this");
        assertThat(decide(cfo, newestChange(), true).status()).isEqualTo(200);

        assertThat(propose(finch, raise(noor, "Full-time", 2650, 40, null)).status()).isEqualTo(200);
        // Whoever decides it sees the pay it is about.
        assertThat(map(list(cfo.get("/api/people/me").json().get("toDecide")).get(0)))
                .containsEntry("pay", "$26.50 an hour, 40 hours a week, full-time");
        assertThat(decide(cfo, newestChange(), true).status()).isEqualTo(200);

        List<Map<String, Object>> rows = jdbc.sql("""
                select hourly_pay_cents, from_day::text as from_day, to_day::text as to_day, approved_by
                from employment where person_id = :id order by id
                """).param("id", noor).query().listOfRows();
        assertThat(rows).hasSize(2);
        assertThat(rows.get(0)).containsEntry("hourly_pay_cents", 2400).containsEntry("to_day", today);
        assertThat(rows.get(1)).containsEntry("hourly_pay_cents", 2650).containsEntry("from_day", today)
                .containsEntry("approved_by", idOfPerson("hugo.brandt@homeification.example"));
        assertThat(rows.get(1).get("to_day")).isNull();

        // People sees both periods, the newest first. A sales chief sees that a raise was proposed, never how much.
        Answer pay = pia.get("/api/people/" + noor + "/pay");
        assertThat(list(pay.json().get("employment")).stream().map(row -> map(row).get("hourlyPayCents")).toList())
                .containsExactly(2650, 2400);
        assertThat(pay.json()).containsEntry("lowestCents", 1500).containsEntry("roleFromCents", 2200);
        assertThat(helen.get("/api/people/changes").status()).isEqualTo(403);
        assertThat(helen.get("/api/people/" + noor).body()).doesNotContain("26.50").doesNotContain("2650");
    }

    private static String raise(long person, String type, int cents, int hours, String toDay) {
        return "{\"kind\": \"Raise\", \"personId\": " + person + ", \"employmentType\": \"" + type + "\", \"hourlyPayCents\": "
                + cents + ", \"hoursAWeek\": " + hours + ", \"toDay\": " + (toDay == null ? "null" : "\"" + toDay + "\"")
                + ", \"why\": \"As agreed in the yearly review.\"}";
    }

    // ------------------------------------------------------------------ days away

    @Test
    void aDayAwayIsEnteredForWhoeverFillsARoleOnThatDayOfTheCompany() throws Exception {
        startOver();
        Browser luis = as("installation-manager");
        long birch = idOfPerson("birch.dunmore@homeification.example");
        String tomorrow = demo.clock().today().plusDays(1).toString();
        String dayAway = "{\"personId\": " + birch + ", \"day\": \"" + tomorrow + "\", \"reason\": \"Sick\"}";
        String end = "update role_assignments set ends_on = :day::date where person_id = :person";
        try {
            // Birch's role ends today: he is no longer on the list.
            jdbc.sql(end).param("day", demo.clock().today().toString()).param("person", birch).update();
            assertThat(luis.post("/api/people/days-away", dayAway).json()).containsEntry("message", "Choose a person from the list.");
            // It ends tomorrow: today he still is.
            jdbc.sql(end).param("day", tomorrow).param("person", birch).update();
            assertThat(luis.post("/api/people/days-away", dayAway).status()).isEqualTo(200);
        } finally {
            jdbc.sql("update role_assignments set ends_on = null where person_id = :person").param("person", birch).update();
            startOver();
        }
    }

    @Test
    void aManagerSeesTheDaysAwayOfTheirOwnTeam() throws Exception {
        startOver();
        Browser luis = as("installation-manager");
        String day = demo.clock().today().plusDays(1).toString();
        assertThat(luis.post("/api/people/days-away", "{\"personId\": " + idOfPerson("birch.dunmore@homeification.example")
                + ", \"day\": \"" + day + "\", \"reason\": \"Sick\"}").status()).isEqualTo(200);

        Map<String, Object> team = map(luis.get("/api/people/me").json().get("team"));
        assertThat(team.get("name")).isEqualTo("the Installation team");
        assertThat(list(team.get("away"))).hasSize(1);
        assertThat(map(list(team.get("away")).get(0))).containsEntry("name", "Birch Dunmore").containsEntry("reason", "Sick");

        // The sales manager leads another team: nothing of the installers' days.
        Map<String, Object> hers = map(as("sales-manager").get("/api/people/me").json().get("team"));
        assertThat(hers.get("name")).isEqualTo("the Sales team");
        assertThat(list(hers.get("away"))).isEmpty();
        // A specialist leads nobody, and the person who is away sees their own day.
        assertThat(as("installation-specialist").get("/api/people/me").json().get("team")).isNull();
        // The founder and the chief executive officer lead the company.
        assertThat(map(as("ceo").get("/api/people/me").json().get("team")).get("name")).isEqualTo("the company");
        startOver();
    }
}
