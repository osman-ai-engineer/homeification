package com.homeification.service.customerservice;

import com.homeification.config.ApiErrors;
import com.homeification.model.customerservice.Article;
import com.homeification.model.customerservice.ArticleSummary;
import com.homeification.model.customerservice.ArticleToEdit;
import com.homeification.model.customerservice.TicketRequests.ArticleText;
import com.homeification.model.security.SignedInUser;
import com.homeification.service.shared.Words;
import com.homeification.service.technology.CompanyClock;
import com.homeification.service.technology.HistoryService;
import com.homeification.repository.customerservice.HelpRepository;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.json.JsonParserFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The help center, which the Customer experience team writes: they add, change and take out
 * articles, and the public help center shows the result at once. Anyone can read it.
 * Its first articles come from database/seed/help-articles.json: into an empty help center when the
 * backend starts, and again whenever the demo starts over.
 */
@Service
public class HelpService implements ApplicationRunner {

    private static final int MOST_WORDS = 8;

    public static final String EDIT = "service.articles.edit";

    private final HelpRepository articles;
    private final HistoryService history;
    private final CompanyClock clock;
    private final Path file;

    public HelpService(HelpRepository articles, HistoryService history, CompanyClock clock,
            @Value("${homeification.database-dir}") String databaseDir) {
        this.articles = articles;
        this.history = history;
        this.clock = clock;
        this.file = Path.of(databaseDir, "seed", "help-articles.json");
    }

    /** Searches by the words someone typed. An article must have every word. */
    public List<ArticleSummary> search(String typed) {
        String query = typed == null ? "" : typed.strip().toLowerCase(Locale.ROOT);
        if (query.length() > 300) {
            throw new ApiErrors.Refused("Please search with fewer words.");
        }
        List<String> words = Arrays.stream(query.split("[^\\p{L}\\p{N}$'-]+"))
                .filter(word -> !word.isBlank()).distinct().limit(MOST_WORDS).toList();
        return articles.search(words);
    }

    public Article article(String slug) {
        return articles.bySlug(slug).orElseThrow(() -> new ApiErrors.NotFound("We couldn't find that article."));
    }

    // ------------------------------------------------------------------ the editor

    public List<ArticleToEdit> toEdit() {
        return articles.all();
    }

    private record Clean(String title, String category, String summary, String body, String keywords) {
    }

    private static Clean clean(ArticleText typed) {
        String title = Words.tidy(typed.title());
        String category = Words.tidy(typed.category());
        String summary = Words.tidy(typed.summary());
        String body = typed.body() == null ? "" : typed.body().replace("\r\n", "\n").strip()
                .replaceAll("\\n\\s*\\n", "\n\n");
        if (title == null) {
            throw new ApiErrors.Refused("Type the article's title.");
        }
        if (category == null) {
            throw new ApiErrors.Refused("Type the group the article belongs to, such as \"Using your home\".");
        }
        if (summary == null) {
            throw new ApiErrors.Refused("Write one or two sentences that say what the article is about.");
        }
        if (body.isEmpty()) {
            throw new ApiErrors.Refused("Write the article's text.");
        }
        String keywords = typed.keywords() == null ? "" : String.join(" ",
                Arrays.stream(typed.keywords().toLowerCase(Locale.ROOT).split("[\\s,;]+")).filter(word -> !word.isBlank())
                        .distinct().toList());
        return new Clean(title, category, summary, body, keywords);
    }

    /** Adds an article. Its address comes from its title, and never changes afterwards. */
    @Transactional
    public void add(SignedInUser by, ArticleText typed) {
        Clean article = clean(typed);
        String slug = article.title().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
        if (slug.isEmpty()) {
            throw new ApiErrors.Refused("The title needs at least one letter or number.");
        }
        if (slug.length() > 80) {
            slug = slug.substring(0, 80).replaceAll("-+$", "");
        }
        if (!articles.add(slug, article.title(), article.category(), article.summary(), article.body(),
                article.keywords(), clock.today())) {
            throw new ApiErrors.Refused("The help center has an article with this title already.");
        }
        history.record(by, "Added a help article", slug);
    }

    @Transactional
    public void change(SignedInUser by, int id, ArticleText typed) {
        Clean article = clean(typed);
        if (!articles.change(id, article.title(), article.category(), article.summary(), article.body(),
                article.keywords(), clock.today())) {
            throw new ApiErrors.NotFound("We couldn't find that article.");
        }
        history.record(by, "Changed a help article", "Article " + id);
    }

    @Transactional
    public void remove(SignedInUser by, int id) {
        if (!articles.remove(id)) {
            throw new ApiErrors.NotFound("We couldn't find that article.");
        }
        history.record(by, "Took a help article out", "Article " + id);
    }

    // ------------------------------------------------------------------ the starting data

    /** An empty help center gets the starting articles. One that has articles is left as its editor made it. */
    @Override
    @Transactional
    public void run(ApplicationArguments args) throws IOException {
        if (articles.isEmpty()) {
            load();
        }
    }

    /** The demo starts over: the help center is the starting one again. */
    public void startOver() {
        articles.removeAll();
        try {
            load();
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    @SuppressWarnings("unchecked")
    private void load() throws IOException {
        List<Object> entries = JsonParserFactory.getJsonParser().parseList(Files.readString(file));
        int position = 0;
        for (Object entry : entries) {
            Map<String, Object> article = (Map<String, Object>) entry;
            position++;
            articles.addIfNew((String) article.get("slug"), (String) article.get("title"),
                    (String) article.get("category"), (String) article.get("summary"),
                    String.join("\n\n", (List<String>) article.get("body")),
                    String.join(" ", (List<String>) article.get("keywords")),
                    position, LocalDate.parse((String) article.get("updated_on")));
        }
    }
}
