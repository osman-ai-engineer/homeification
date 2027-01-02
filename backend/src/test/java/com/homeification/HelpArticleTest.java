package com.homeification;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** The help articles: the customer experience specialist keeps them up to date, and the help center shows it at once. */
class HelpArticleTest extends TestBase {

    private static final String NEW_ARTICLE = """
            {"title": "The light goes off while I read", "category": "Using your home",
             "summary": "A sensor looks for movement. When you sit still, give the room more time.",
             "body": "Your sensor looks for movement.\\n\\n\\nIn the app, open the room, then Sensor, and change 10 minutes to 30.",
             "keywords": "Sensor, reading  light"}""";

    @AfterEach
    void theStartingArticlesAgain() {
        startOver();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> row(Object row) {
        return (Map<String, Object>) row;
    }

    private long idOf(String slug) {
        return jdbc.sql("select id from help_articles where slug = :slug").param("slug", slug).query(Long.class).single();
    }

    @Test
    void anArticleThatIsAddedIsInTheHelpCenterAtOnce() throws Exception {
        Browser kenji = as("customer-experience-specialist");
        long before = count("help_articles");
        assertThat(kenji.get("/api/service/articles").list()).hasSize((int) before);

        Answer added = kenji.post("/api/service/articles", NEW_ARTICLE);

        assertThat(added.status()).isEqualTo(200);
        assertThat(added.list()).hasSize((int) before + 1);
        Map<String, Object> last = row(added.list().get(added.list().size() - 1));
        assertThat(last).containsEntry("slug", "the-light-goes-off-while-i-read").containsEntry("keywords", "sensor reading light")
                .containsEntry("updatedOn", "2027-01-12");
        // Anyone reads it, without signing in, and the search finds it.
        Answer open = browser().get("/api/help/articles/the-light-goes-off-while-i-read");
        assertThat(open.status()).isEqualTo(200);
        assertThat((List<Object>) open.json().get("body")).containsExactly("Your sensor looks for movement.",
                "In the app, open the room, then Sensor, and change 10 minutes to 30.");
        assertThat(browser().get("/api/help/articles?q=reading").body()).contains("The light goes off while I read");
        assertThat(count("history where what = 'Added a help article'")).isPositive();
        // The same title twice would have the same address.
        assertThat(kenji.post("/api/service/articles", NEW_ARTICLE).json()).containsEntry("message",
                "The help center has an article with this title already.");
    }

    @Test
    void anArticleIsChangedAndTakenOutAndItsAddressStays() throws Exception {
        Browser kenji = as("customer-experience-specialist");
        assertThat(kenji.post("/api/service/articles", NEW_ARTICLE).status()).isEqualTo(200);
        long id = idOf("the-light-goes-off-while-i-read");

        Answer changed = kenji.post("/api/service/articles/" + id, NEW_ARTICLE.replace("The light goes off while I read",
                "Why a light goes off while you sit still").replace("10 minutes to 30", "10 minutes to 45"));

        assertThat(changed.status()).isEqualTo(200);
        Map<String, Object> open = browser().get("/api/help/articles/the-light-goes-off-while-i-read").json();
        assertThat(open).containsEntry("title", "Why a light goes off while you sit still");
        assertThat(String.valueOf(open.get("body"))).contains("10 minutes to 45");

        assertThat(kenji.delete("/api/service/articles/" + id).status()).isEqualTo(200);
        assertThat(browser().get("/api/help/articles/the-light-goes-off-while-i-read").status()).isEqualTo(404);
        assertThat(browser().get("/api/help/articles?q=sit+still").list()).isEmpty();
        assertThat(kenji.delete("/api/service/articles/" + id).status()).isEqualTo(404);
        assertThat(kenji.post("/api/service/articles/" + id, NEW_ARTICLE).status()).isEqualTo(404);
    }

    @Test
    void whatIsTypedIsChecked() throws Exception {
        Browser kenji = as("customer-experience-specialist");
        long before = count("help_articles");
        assertThat(kenji.post("/api/service/articles", "{}").json()).containsEntry("message", "Type the article's title.");
        assertThat(kenji.post("/api/service/articles", "{\"title\": \"A\"}").json())
                .containsEntry("message", "Type the group the article belongs to, such as \"Using your home\".");
        assertThat(kenji.post("/api/service/articles", "{\"title\": \"A\", \"category\": \"B\"}").json())
                .containsEntry("message", "Write one or two sentences that say what the article is about.");
        assertThat(kenji.post("/api/service/articles", "{\"title\": \"A\", \"category\": \"B\", \"summary\": \"C\", \"body\": \" \"}")
                .json()).containsEntry("message", "Write the article's text.");
        assertThat(kenji.post("/api/service/articles", "{\"title\": \"?!\", \"category\": \"B\", \"summary\": \"C\", \"body\": \"D\"}")
                .json()).containsEntry("message", "The title needs at least one letter or number.");
        assertThat(kenji.post("/api/service/articles", "{\"title\": \"" + "a".repeat(301) + "\"}").status()).isEqualTo(400);
        assertThat(count("help_articles")).isEqualTo(before);
    }

    @Test
    void onlyTheCustomerExperienceTeamEditsAndStartingOverBringsTheFirstArticlesBack() throws Exception {
        Browser kenji = as("customer-experience-specialist");
        long before = count("help_articles");
        long first = jdbc.sql("select min(id) from help_articles").query(Long.class).single();
        for (Browser other : List.of(as("customer-support-specialist"), as("customer-support-manager"), as("sales-specialist"),
                as("maya"))) {
            assertThat(other.get("/api/service/articles").status()).isEqualTo(403);
            assertThat(other.post("/api/service/articles", NEW_ARTICLE).status()).isEqualTo(403);
            assertThat(other.post("/api/service/articles/" + first, NEW_ARTICLE).status()).isEqualTo(403);
            assertThat(other.delete("/api/service/articles/" + first).status()).isEqualTo(403);
        }
        assertThat(browser().post("/api/service/articles", NEW_ARTICLE).status()).isIn(401, 403);
        assertThat(count("help_articles")).isEqualTo(before);
        assertThat(count("history where what = 'Tried to take out a help article, and was refused'")).isGreaterThanOrEqualTo(4);

        assertThat(kenji.delete("/api/service/articles/" + first).status()).isEqualTo(200);
        assertThat(kenji.post("/api/service/articles", NEW_ARTICLE).status()).isEqualTo(200);
        startOver();

        assertThat(count("help_articles")).isEqualTo(before);
        assertThat(count("help_articles where slug = 'the-light-goes-off-while-i-read'")).isZero();
    }
}
