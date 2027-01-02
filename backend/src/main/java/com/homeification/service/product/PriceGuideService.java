package com.homeification.service.product;

import com.homeification.config.ApiErrors.NotFound;
import com.homeification.config.ApiErrors.Refused;
import com.homeification.model.product.PriceGuide;
import com.homeification.model.product.PriceGuide.Piece;
import com.homeification.model.product.PriceQuestion;
import com.homeification.model.security.SignedInUser;
import com.homeification.repository.product.PriceGuideRepository;
import com.homeification.repository.product.PriceQuestionRepository;
import com.homeification.service.shared.Words;
import com.homeification.service.technology.CompanyClock;
import com.homeification.service.technology.HistoryService;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.json.JsonParserFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The price guide, which Product and Services keeps up to date, and the questions Sales and
 * Marketing asks about it. A quote may contain only smart devices from this guide, at the guide's price,
 * so a sales specialist who misses something asks here and never guesses.
 */
@Service
public class PriceGuideService implements ApplicationRunner {

    /** The smart devices the journey's quote is made of. A suggestion for a quote finds them by these keys. */
    public static final String PLUG_INSIDE = "plug-inside";
    public static final String PLUG_OUTSIDE = "plug-outside";
    public static final String BULB = "bulb";
    public static final String SENSOR = "sensor";
    public static final String HUB = "hub";
    public static final String INSTALLATION = "installation";

    private static final String RECORD = "Price guide";
    private static final long HIGHEST_PRICE_CENTS = 10_000_00;

    private final PriceGuideRepository guide;
    private final PriceQuestionRepository questions;
    private final HistoryService history;
    private final CompanyClock clock;
    private final Path file;

    public PriceGuideService(PriceGuideRepository guide, PriceQuestionRepository questions, HistoryService history,
            CompanyClock clock, @Value("${homeification.database-dir}") String databaseDir) {
        this.guide = guide;
        this.questions = questions;
        this.history = history;
        this.clock = clock;
        this.file = Path.of(databaseDir, "seed", "price-guide.json");
    }

    /** A database that has no price guide yet gets the journey's. */
    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (guide.all().isEmpty()) {
            load();
        }
    }

    /** Puts the price guide back as the journey gives it. The demo does this after it emptied the quotes. */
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
            throw new IllegalStateException("The price guide's seed file can't be read: " + file, e);
        }
        for (Map<String, Object> piece : (List<Map<String, Object>>) json.get("pieces")) {
            guide.add((String) piece.get("key"), (String) piece.get("name"), (String) piece.get("unit"),
                    ((Number) piece.get("price")).longValue() * 100);
        }
    }

    public PriceGuide guide() {
        return new PriceGuide(guide.all());
    }

    /** The smart devices a new quote may contain: the ones we sell today. */
    public List<Piece> sold() {
        return guide.all().stream().filter(Piece::sold).toList();
    }

    @Transactional
    public void add(SignedInUser by, String name, String unit, Long priceCents) {
        String piece = name(name);
        String itsUnit = unit(unit);
        long price = price(priceCents);
        if (guide.byName(piece).isPresent() || !guide.add(newKey(piece), piece, itsUnit, price)) {
            throw new Refused(inTheGuideAlready(piece));
        }
        history.record(by, "Added to the price guide: " + piece + ", " + dollars(price) + " " + itsUnit, RECORD);
    }

    /**
     * Changes a smart device. A new price is only for new quotes: a quote that was sent keeps the price it
     * was sent with. A smart device is never deleted, because old quotes point to it: we stop selling it.
     */
    @Transactional
    public void change(SignedInUser by, int id, String name, String unit, Long priceCents, Boolean sold) {
        Piece before = guide.byId(id).orElseThrow(PriceGuideService::noSuchPiece);
        String piece = name(name);
        String itsUnit = unit(unit);
        long price = price(priceCents);
        boolean stillSold = sold == null ? before.sold() : sold;
        if (guide.byName(piece).filter(other -> other.id() != id).isPresent()) {
            throw new Refused(inTheGuideAlready(piece));
        }
        try {
            guide.change(id, piece, itsUnit, price, stillSold);
        } catch (DuplicateKeyException e) {
            throw new Refused(inTheGuideAlready(piece));
        }
        String what;
        if (before.sold() != stillSold) {
            what = (stillSold ? "Sells again: " : "Stopped selling: ") + piece;
        } else {
            what = "Changed the price guide: " + before.name() + ", " + dollars(before.priceCents()) + " " + before.unit()
                    + " is now " + piece + ", " + dollars(price) + " " + itsUnit;
        }
        history.record(by, what, RECORD);
    }

    // ------------------------------------------------------------------ questions from Sales and Marketing

    /** "Something isn't in the price guide: the specialist asks Product and Services, and never guesses." */
    @Transactional
    public void ask(SignedInUser by, long requestId, String typed) {
        String question = Words.tidy(typed);
        if (question == null) {
            throw new Refused("What do you need to know? Write your question.");
        }
        if (question.length() > 1000) {
            throw new Refused("Please keep your question under 1,000 letters.");
        }
        if (questions.isOpen(requestId, question)) {
            throw new Refused("Product and Services has this question already.");
        }
        questions.ask(requestId, question, by.personId(), clock.now());
        history.record(by, "Asked Product and Services about the price guide", "Request " + requestId);
    }

    public List<PriceQuestion> questions() {
        return questions.all();
    }

    public List<PriceQuestion> questionsOf(long requestId) {
        return questions.ofRequest(requestId);
    }

    @Transactional
    public void answer(SignedInUser by, long questionId, String typed) {
        PriceQuestion question = questions.byId(questionId)
                .orElseThrow(() -> new NotFound("There is no question with this number."));
        String answer = Words.tidy(typed);
        if (answer == null) {
            throw new Refused("Write your answer.");
        }
        if (answer.length() > 1000) {
            throw new Refused("Please keep your answer under 1,000 letters.");
        }
        if (!questions.answer(questionId, answer, by.personId(), clock.now())) {
            throw new Refused("This question was answered already.");
        }
        history.record(by, "Answered a question from Sales and Marketing about the price guide",
                "Request " + question.requestId());
    }

    // ------------------------------------------------------------------ the checks

    private static String name(String typed) {
        String name = typed == null ? "" : String.join(" ", typed.strip().split("\\s+"));
        if (name.isEmpty()) {
            throw new Refused("What is the smart device called? Type its name.");
        }
        if (name.length() > 80) {
            throw new Refused("Please keep the name under 80 letters.");
        }
        return name;
    }

    private static String unit(String typed) {
        String unit = typed == null ? "" : String.join(" ", typed.strip().split("\\s+"));
        if (unit.isEmpty()) {
            throw new Refused("What is the price for: each, a room, or a home? Type the unit.");
        }
        if (unit.length() > 30) {
            throw new Refused("Please keep the unit under 30 letters.");
        }
        return unit;
    }

    private static long price(Long cents) {
        if (cents == null || cents < 1 || cents > HIGHEST_PRICE_CENTS) {
            throw new Refused("Type a price from $0.01 to " + dollars(HIGHEST_PRICE_CENTS) + ".");
        }
        return cents;
    }

    /** A short name for the smart device that never changes, made from its first name, such as "door-sensor". */
    private String newKey(String name) {
        String base = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        if (base.isEmpty()) {
            base = "piece";
        }
        String key = base;
        for (int n = 2; guide.keyIsTaken(key); n++) {
            key = base + "-" + n;
        }
        return key;
    }

    /** "$3,000", or "$25.50" when it isn't a whole number of dollars. */
    public static String dollars(long cents) {
        String whole = String.format(Locale.US, "%,d", Math.abs(cents) / 100);
        String rest = Math.abs(cents) % 100 == 0 ? "" : String.format(Locale.US, ".%02d", Math.abs(cents) % 100);
        return (cents < 0 ? "-$" : "$") + whole + rest;
    }

    private static String inTheGuideAlready(String piece) {
        return "\"" + piece + "\" is in the price guide already.";
    }

    private static NotFound noSuchPiece() {
        return new NotFound("This smart device is not in the price guide.");
    }
}
