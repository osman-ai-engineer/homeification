package com.homeification.service.product;

import com.homeification.config.ApiErrors.NotFound;
import com.homeification.config.ApiErrors.Refused;
import com.homeification.model.product.HomeCheckGuide;
import com.homeification.model.product.HomeCheckGuide.Step;
import com.homeification.model.security.SignedInUser;
import com.homeification.repository.product.HomeCheckGuideRepository;
import com.homeification.service.shared.Words;
import com.homeification.service.technology.HistoryService;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.json.JsonParserFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * "Check your home yourself": the guide a customer follows to count their outlets and lights and
 * take their photos. Product and Services keeps it up to date, and anyone can read it.
 */
@Service
public class HomeCheckGuideService implements ApplicationRunner {

    private static final String RECORD = "Home-check guide";
    private static final int MOST_STEPS = 12;

    private final HomeCheckGuideRepository guide;
    private final HistoryService history;
    private final Path file;

    public HomeCheckGuideService(HomeCheckGuideRepository guide, HistoryService history,
            @Value("${homeification.database-dir}") String databaseDir) {
        this.guide = guide;
        this.history = history;
        this.file = Path.of(databaseDir, "seed", "home-check-guide.json");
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
            throw new IllegalStateException("The home-check guide's seed file can't be read: " + file, e);
        }
        for (Map<String, Object> step : (List<Map<String, Object>>) json.get("steps")) {
            guide.add((String) step.get("whatToDo"), (String) step.get("whatToPhotograph"));
        }
    }

    public HomeCheckGuide guide() {
        return new HomeCheckGuide(guide.all());
    }

    @Transactional
    public void add(SignedInUser by, String whatToDo, String whatToPhotograph) {
        guide.hold();
        String words = whatToDo(whatToDo);
        String photograph = whatToPhotograph(whatToPhotograph);
        if (guide.all().size() >= MOST_STEPS) {
            throw new Refused("The guide has " + MOST_STEPS + " steps already. Keep it short: take one out first.");
        }
        guide.add(words, photograph);
        history.record(by, "Added a step to the home-check guide: " + words, RECORD);
    }

    /** Changes a step's words, and moves it when `position` names another place in the order. */
    @Transactional
    public void change(SignedInUser by, int id, String whatToDo, String whatToPhotograph, Integer position) {
        guide.hold();
        List<Step> steps = new ArrayList<>(guide.all());
        Step before = steps.stream().filter(step -> step.id() == id).findFirst().orElseThrow(HomeCheckGuideService::noSuchStep);
        String words = whatToDo(whatToDo);
        String photograph = whatToPhotograph(whatToPhotograph);
        int place = position == null ? steps.indexOf(before) + 1 : position;
        if (place < 1 || place > steps.size()) {
            throw new Refused("Choose a place from 1 to " + steps.size() + ".");
        }
        guide.change(id, words, photograph);
        steps.remove(before);
        steps.add(place - 1, before);
        renumber(steps);
        history.record(by, "Changed step " + place + " of the home-check guide: " + words, RECORD);
    }

    @Transactional
    public void remove(SignedInUser by, int id) {
        guide.hold();
        List<Step> steps = new ArrayList<>(guide.all());
        Step before = steps.stream().filter(step -> step.id() == id).findFirst().orElseThrow(HomeCheckGuideService::noSuchStep);
        if (steps.size() == 1) {
            throw new Refused("The guide needs at least one step.");
        }
        guide.remove(id);
        steps.remove(before);
        renumber(steps);
        history.record(by, "Took a step out of the home-check guide: " + before.whatToDo(), RECORD);
    }

    /** The steps are always numbered 1, 2, 3 and so on, in their order. */
    private void renumber(List<Step> inOrder) {
        for (int i = 0; i < inOrder.size(); i++) {
            guide.place(inOrder.get(i).id(), i + 1);
        }
    }

    private static String whatToDo(String typed) {
        String words = Words.tidy(typed);
        if (words == null) {
            throw new Refused("What does the customer do in this step? Write it in one or two short sentences.");
        }
        if (words.length() > 300) {
            throw new Refused("Please keep a step under 300 letters.");
        }
        return words;
    }

    private static String whatToPhotograph(String typed) {
        String words = Words.tidy(typed);
        if (words != null && words.length() > 200) {
            throw new Refused("Please keep what to photograph under 200 letters.");
        }
        return words;
    }

    private static NotFound noSuchStep() {
        return new NotFound("This step is no longer in the guide.");
    }
}
