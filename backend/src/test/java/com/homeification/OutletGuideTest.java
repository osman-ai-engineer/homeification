package com.homeification;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The outlet guide: Product and Services owns it, Sales and Marketing reads it beside the call. */
class OutletGuideTest extends TestBase {

    private static final String GUIDE = "/api/product/outlet-guide";

    @BeforeEach
    void theJourneysGuide() {
        startOver();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> row(Object row) {
        return (Map<String, Object>) row;
    }

    @SuppressWarnings("unchecked")
    private static List<String> machines(Answer guide, int column) {
        List<Object> columns = (List<Object>) guide.json().get("columns");
        return ((List<Object>) row(columns.get(column)).get("machines")).stream()
                .map(m -> (String) row(m).get("name")).toList();
    }

    private int idOf(String machine) {
        return jdbc.sql("select id from outlet_guide where name = :name").param("name", machine).query(Integer.class).single();
    }

    private static String machine(String name, String behaviour) {
        return "{\"name\": " + json(name) + ", \"behaviour\": " + json(behaviour) + "}";
    }

    @Test
    @SuppressWarnings("unchecked")
    void aSalesSpecialistReadsTheGuideAsTheJourneyGivesIt() throws Exception {
        Answer guide = as("sales-specialist").get(GUIDE);
        assertThat(guide.status()).isEqualTo(200);
        List<Object> columns = (List<Object>) guide.json().get("columns");
        assertThat(columns.stream().map(c -> row(c).get("behaviour") + ": " + row(c).get("rule"))).containsExactly(
                "Always on: We never cut the power",
                "Switches itself off: The machine does it, so we leave the power on",
                "Can go off by itself: We set it up with the customer");
        assertThat(machines(guide, 0)).containsExactly("Fridge and freezer", "Wi-Fi router and the hub", "Medical equipment");
        assertThat(machines(guide, 1)).containsExactly("Washer", "Dryer", "Dishwasher");
        assertThat(machines(guide, 2)).containsExactly("TV", "Lamps", "Iron");
    }

    @Test
    void whoReadsItAndWhoChangesIt() {
        assertThat(titlesWith("product.outlet-guide.edit")).containsExactly(
                "Chief product officer", "Tangible products manager", "Tangible products specialist");
        assertThat(titlesWith("product.outlet-guide.read"))
                .contains("Sales specialist", "Sales manager", "Sales analyst", "Chief sales and marketing officer",
                        "Tangible products analyst", "Intangible products specialist", "Chief product officer")
                .doesNotContain("Chief executive officer", "Marketing specialist", "IT support associate");
    }

    private List<String> titlesWith(String permission) {
        return jdbc.sql("""
                select r.title from role_access x join roles r on r.id = x.role_id
                where x.permission = :permission order by r.title
                """).param("permission", permission).query(String.class).list();
    }

    @Test
    void aTangibleProductsSpecialistAddsChangesAndTakesOutAMachine() throws Exception {
        Browser specialist = asPerson("Tess", "Proudfoot", "tangible-products-specialist");
        long history = jdbc.sql("select max(id) from history").query(Long.class).single();

        Answer added = specialist.post(GUIDE, machine("  Space   heater ", "Can go off by itself"));
        assertThat(added.status()).isEqualTo(200);
        assertThat(machines(added, 2)).containsExactly("TV", "Lamps", "Iron", "Space heater");

        Answer changed = specialist.post(GUIDE + "/" + idOf("Space heater"), machine("Space heater", "Always on"));
        assertThat(changed.status()).isEqualTo(200);
        assertThat(machines(changed, 0)).contains("Space heater");
        assertThat(machines(changed, 2)).doesNotContain("Space heater");

        Answer removed = specialist.delete(GUIDE + "/" + idOf("Space heater"));
        assertThat(removed.status()).isEqualTo(200);
        assertThat(machines(removed, 0)).containsExactly("Fridge and freezer", "Wi-Fi router and the hub", "Medical equipment");

        assertThat(jdbc.sql("select what from history where id > :id and who = 'Tess Proudfoot' and what like '%outlet guide%' order by id")
                .param("id", history).query(String.class).list()).containsExactly(
                "Added to the outlet guide: Space heater (Can go off by itself)",
                "Changed the outlet guide: Space heater (Can go off by itself) is now Space heater (Always on)",
                "Took out of the outlet guide: Space heater (Always on)");
        // Sales and Marketing reads what Product and Services changed.
        specialist.post(GUIDE, machine("Aquarium pump", "Always on"));
        assertThat(machines(as("sales-specialist").get(GUIDE), 0)).contains("Aquarium pump");
    }

    @Test
    void aMachineNeedsANameAColumnAndToBeNew() throws Exception {
        Browser specialist = asPerson("Tess", "Proudfoot", "tangible-products-specialist");
        long before = count("outlet_guide");

        assertThat(specialist.post(GUIDE, machine("  ", "Always on")).json())
                .containsEntry("message", "What kind of machine is it? Type its name.");
        assertThat(specialist.post(GUIDE, machine("x".repeat(61), "Always on")).json())
                .containsEntry("message", "Please keep the name under 60 letters.");
        assertThat(specialist.post(GUIDE, machine("Toaster", "Sometimes")).json())
                .containsEntry("message", "Choose what it does: always on, switches itself off, or can go off by itself.");
        Answer twice = specialist.post(GUIDE, machine("iron", "Always on"));
        assertThat(twice.status()).isEqualTo(400);
        assertThat((String) twice.json().get("message")).isEqualTo("\"iron\" is in the guide already.");
        Answer renamed = specialist.post(GUIDE + "/" + idOf("TV"), machine("Lamps", "Can go off by itself"));
        assertThat(renamed.status()).isEqualTo(400);
        assertThat(specialist.post(GUIDE + "/999999", machine("Toaster", "Always on")).status()).isEqualTo(404);
        assertThat(specialist.delete(GUIDE + "/999999").status()).isEqualTo(404);
        assertThat(count("outlet_guide")).isEqualTo(before);
    }

    @Test
    void othersCanNotChangeTheGuideAndTheRefusalIsInTheHistory() throws Exception {
        Browser priya = as("sales-specialist");
        long before = count("outlet_guide");
        assertThat(priya.post(GUIDE, machine("Toaster", "Always on")).status()).isEqualTo(403);
        assertThat(priya.post(GUIDE + "/" + idOf("TV"), machine("Television", "Always on")).status()).isEqualTo(403);
        assertThat(priya.delete(GUIDE + "/" + idOf("TV")).status()).isEqualTo(403);
        assertThat(count("outlet_guide")).isEqualTo(before);
        assertThat(count("history where who = 'Priya Raman' and what = 'Tried to add to the outlet guide, and was refused'"))
                .isPositive();
        assertThat(count("history where who = 'Priya Raman' "
                + "and what = 'Tried to take a machine out of the outlet guide, and was refused'")).isPositive();

        // A Product role without the permission reads, and can't change.
        Browser analyst = asPerson("Anan", "Proudfoot", "tangible-products-analyst");
        assertThat(analyst.get(GUIDE).status()).isEqualTo(200);
        assertThat(analyst.post(GUIDE, machine("Toaster", "Always on")).status()).isEqualTo(403);

        // Customers, other departments and visitors don't read it.
        assertThat(as("maya").get(GUIDE).status()).isEqualTo(403);
        assertThat(as("installation-specialist").get(GUIDE).status()).isEqualTo(403);
        assertThat(browser().get(GUIDE).status()).isEqualTo(401);
        assertThat(browser().post(GUIDE, machine("Toaster", "Always on")).status()).isIn(401, 403);
    }

    @Test
    void startingTheDemoOverPutsTheJourneysGuideBack() throws Exception {
        Browser specialist = asPerson("Tess", "Proudfoot", "tangible-products-specialist");
        specialist.post(GUIDE, machine("Toaster", "Can go off by itself"));
        specialist.delete(GUIDE + "/" + idOf("Fridge and freezer"));
        assertThat(count("outlet_guide")).isEqualTo(9);

        startOver();
        assertThat(jdbc.sql("select name from outlet_guide order by position, id").query(String.class).list())
                .containsExactly("Fridge and freezer", "Wi-Fi router and the hub", "Medical equipment", "Washer", "Dryer",
                        "Dishwasher", "TV", "Lamps", "Iron");
    }
}
