package com.homeification.service.product;

import com.homeification.config.ApiErrors.NotFound;
import com.homeification.config.ApiErrors.Refused;
import com.homeification.model.product.OutletGuide;
import com.homeification.model.product.OutletGuide.Column;
import com.homeification.model.product.OutletGuide.Machine;
import com.homeification.model.security.SignedInUser;
import com.homeification.repository.product.OutletGuideRepository;
import com.homeification.repository.product.OutletGuideRepository.Row;
import com.homeification.service.technology.HistoryService;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.json.JsonParserFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The outlet guide, which Product and Services keeps up to date. Every sales specialist reads the
 * same guide on the first call, so every customer gets the same advice.
 */
@Service
public class OutletGuideService implements ApplicationRunner {

    public static final String ALWAYS_ON = "Always on";
    public static final String SWITCHES_ITSELF_OFF = "Switches itself off";
    public static final String CAN_GO_OFF = "Can go off by itself";

    /** The three columns of the guide, in the journey's order, each with the one rule we follow. */
    private static final Map<String, String> RULES = new LinkedHashMap<>();

    static {
        RULES.put(ALWAYS_ON, "We never cut the power");
        RULES.put(SWITCHES_ITSELF_OFF, "The machine does it, so we leave the power on");
        RULES.put(CAN_GO_OFF, "We set it up with the customer");
    }

    private final OutletGuideRepository guide;
    private final HistoryService history;
    private final Path file;

    public OutletGuideService(OutletGuideRepository guide, HistoryService history,
            @Value("${homeification.database-dir}") String databaseDir) {
        this.guide = guide;
        this.history = history;
        this.file = Path.of(databaseDir, "seed", "outlet-guide.json");
    }

    /** A database that has no guide yet gets the journey's. */
    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (guide.all().isEmpty()) {
            load();
        }
    }

    /** Puts the guide back as the journey gives it. The demo does this when it starts over. */
    @Transactional
    public void startOver() {
        guide.empty();
        load();
    }

    @SuppressWarnings("unchecked")
    private void load() {
        Map<String, Object> json;
        try {
            json = JsonParserFactory.getJsonParser().parseMap(Files.readString(file));
        } catch (IOException e) {
            throw new IllegalStateException("The outlet guide's seed file can't be read: " + file, e);
        }
        for (Map<String, Object> machine : (List<Map<String, Object>>) json.get("machines")) {
            guide.add((String) machine.get("name"), (String) machine.get("behaviour"));
        }
    }

    public OutletGuide guide() {
        List<Row> rows = guide.all();
        return new OutletGuide(RULES.entrySet().stream()
                .map(rule -> new Column(rule.getKey(), rule.getValue(), rows.stream()
                        .filter(row -> row.behaviour().equals(rule.getKey()))
                        .map(row -> new Machine(row.id(), row.name())).toList()))
                .toList());
    }

    @Transactional
    public void add(SignedInUser by, String name, String behaviour) {
        String machine = name(name);
        String column = column(behaviour);
        if (!guide.add(machine, column)) {
            throw new Refused(inTheGuideAlready(machine));
        }
        history.record(by, "Added to the outlet guide: " + machine + " (" + column + ")", "Outlet guide");
    }

    @Transactional
    public void change(SignedInUser by, int id, String name, String behaviour) {
        Row before = guide.byId(id).orElseThrow(OutletGuideService::noSuchMachine);
        String machine = name(name);
        String column = column(behaviour);
        if (guide.byName(machine).filter(other -> other.id() != id).isPresent()) {
            throw new Refused(inTheGuideAlready(machine));
        }
        try {
            guide.change(id, machine, column);
        } catch (DuplicateKeyException e) {
            throw new Refused(inTheGuideAlready(machine));
        }
        history.record(by, "Changed the outlet guide: " + before.name() + " (" + before.behaviour() + ") is now "
                + machine + " (" + column + ")", "Outlet guide");
    }

    @Transactional
    public void remove(SignedInUser by, int id) {
        Row before = guide.byId(id).orElseThrow(OutletGuideService::noSuchMachine);
        guide.remove(id);
        history.record(by, "Took out of the outlet guide: " + before.name() + " (" + before.behaviour() + ")",
                "Outlet guide");
    }

    private static String name(String typed) {
        String name = typed == null ? "" : String.join(" ", typed.strip().split("\\s+"));
        if (name.isEmpty()) {
            throw new Refused("What kind of machine is it? Type its name.");
        }
        if (name.length() > 60) {
            throw new Refused("Please keep the name under 60 letters.");
        }
        return name;
    }

    private static String column(String behaviour) {
        if (behaviour == null || !RULES.containsKey(behaviour)) {
            throw new Refused("Choose what it does: always on, switches itself off, or can go off by itself.");
        }
        return behaviour;
    }

    private static String inTheGuideAlready(String machine) {
        return "\"" + machine + "\" is in the guide already.";
    }

    private static NotFound noSuchMachine() {
        return new NotFound("This machine is no longer in the guide.");
    }
}
