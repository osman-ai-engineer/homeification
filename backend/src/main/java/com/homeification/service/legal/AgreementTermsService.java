package com.homeification.service.legal;

import com.homeification.config.ApiErrors.Refused;
import com.homeification.model.legal.AgreementTerms;
import com.homeification.model.legal.AgreementTerms.Version;
import com.homeification.model.security.SignedInUser;
import com.homeification.repository.legal.AgreementTermsRepository;
import com.homeification.service.technology.CompanyClock;
import com.homeification.service.technology.HistoryService;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Legal and Compliance's terms of the customer agreement. They are kept in versions, each with the
 * day from which it is valid. A version is never changed: Legal adds a new one. A customer signs the
 * version that is valid that day, and a signed agreement keeps the words it was signed with.
 */
@Service
public class AgreementTermsService implements ApplicationRunner {

    public static final String READ = "legal.terms.read";
    public static final String WRITE = "legal.terms.write";

    /** The company's first working day: the terms it started with are valid from then. */
    private static final LocalDate FIRST_VALID = LocalDate.of(2026, 1, 5);
    private static final int LONGEST = 20_000;
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.US);

    private final AgreementTermsRepository terms;
    private final HistoryService history;
    private final CompanyClock clock;
    private final Path file;

    public AgreementTermsService(AgreementTermsRepository terms, HistoryService history, CompanyClock clock,
            @Value("${homeification.database-dir}") String databaseDir) {
        this.terms = terms;
        this.history = history;
        this.clock = clock;
        this.file = Path.of(databaseDir, "seed", "agreement-terms.txt");
    }

    /** A database that has no terms yet gets the ones the company started with. */
    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (terms.isEmpty()) {
            load();
        }
    }

    /** Puts the starting terms back. The demo does this after it emptied the agreements and the terms. */
    @Transactional
    public void startOver() {
        if (terms.isEmpty()) {
            load();
        }
    }

    private void load() {
        String text;
        try {
            text = Files.readString(file).replace("\r\n", "\n").strip();
        } catch (IOException e) {
            throw new IllegalStateException("The agreement terms' seed file can't be read: " + file, e);
        }
        terms.add(1, text, FIRST_VALID, null, OffsetDateTime.of(FIRST_VALID.atTime(9, 0), ZoneOffset.UTC));
    }

    public AgreementTerms.Page page(SignedInUser reader) {
        LocalDate today = clock.today();
        return new AgreementTerms.Page(terms.all(today), reader.may(WRITE), today);
    }

    /** The version a customer signs today. */
    public Version current() {
        return terms.validOn(clock.today())
                .orElseThrow(() -> new IllegalStateException("No version of the agreement's terms is valid today."));
    }

    /**
     * Adds a new version. It is valid from today or a later day, and from a later day than every
     * version before it, so it is always clear which one a customer signs.
     */
    @Transactional
    public void add(SignedInUser by, String typedText, String typedFrom) {
        String text = typedText == null ? "" : typedText.replace("\r\n", "\n").strip();
        if (text.isEmpty()) {
            throw new Refused("Write the terms.");
        }
        if (text.length() > LONGEST) {
            throw new Refused("Please keep the terms under " + String.format(Locale.US, "%,d", LONGEST) + " letters.");
        }
        LocalDate from;
        try {
            from = LocalDate.parse(typedFrom == null ? "" : typedFrom.strip());
        } catch (DateTimeParseException e) {
            throw new Refused("From which day are these terms valid? Pick a day.");
        }
        LocalDate today = clock.today();
        if (from.isBefore(today)) {
            throw new Refused("New terms can be valid from today or a later day, never from a day in the past.");
        }
        if (from.isAfter(today.plusYears(2))) {
            throw new Refused("Pick a day in the next two years.");
        }
        terms.holdAll();
        List<Version> all = terms.all(today);
        Version newest = all.get(0);
        if (!from.isAfter(newest.validFrom())) {
            throw new Refused("Version " + newest.version() + " is valid from " + DAY.format(newest.validFrom())
                    + ". A new version has to be valid from a later day.");
        }
        if (text.equals(newest.text())) {
            throw new Refused("These are the same words as version " + newest.version() + ". Nothing was added.");
        }
        terms.add(newest.version() + 1, text, from, by.personId(), clock.now());
        history.record(by, "Added version " + (newest.version() + 1) + " of the agreement's terms, valid from " + from,
                "Agreement terms");
    }
}
