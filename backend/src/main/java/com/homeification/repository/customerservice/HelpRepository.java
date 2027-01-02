package com.homeification.repository.customerservice;

import com.homeification.model.customerservice.Article;
import com.homeification.model.customerservice.ArticleSummary;
import com.homeification.model.customerservice.ArticleToEdit;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Reads and writes Customer Service's help articles. */
@Repository
public class HelpRepository {

    private final JdbcClient jdbc;

    public HelpRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** The articles that have every one of these words somewhere, in the help center's order. No words: all of them. */
    public List<ArticleSummary> search(List<String> words) {
        return jdbc.sql("""
                select slug, title, category, summary
                from help_articles
                where not exists (
                    select 1 from unnest(string_to_array(:words, ' ')) as word
                    where position(word in lower(title || ' ' || summary || ' ' || body || ' ' || keywords || ' ' || category)) = 0)
                order by position
                """)
                .param("words", String.join(" ", words))
                .query((rs, n) -> new ArticleSummary(rs.getString("slug"), rs.getString("title"),
                        rs.getString("category"), rs.getString("summary")))
                .list();
    }

    public Optional<Article> bySlug(String slug) {
        return jdbc.sql("select slug, title, category, summary, body, updated_on from help_articles where slug = :slug")
                .param("slug", slug)
                .query((rs, n) -> new Article(rs.getString("slug"), rs.getString("title"), rs.getString("category"),
                        rs.getString("summary"), List.of(rs.getString("body").split("\n\n")),
                        rs.getObject("updated_on", LocalDate.class)))
                .optional();
    }

    /** Every article as its editor needs it, in the help center's order. */
    public List<ArticleToEdit> all() {
        return jdbc.sql("""
                select id, slug, title, category, summary, body, keywords, updated_on
                from help_articles order by position, id
                """)
                .query((rs, n) -> new ArticleToEdit(rs.getInt("id"), rs.getString("slug"), rs.getString("title"),
                        rs.getString("category"), rs.getString("summary"), rs.getString("body"),
                        rs.getString("keywords"), rs.getObject("updated_on", LocalDate.class)))
                .list();
    }

    public boolean isEmpty() {
        return jdbc.sql("select count(*) from help_articles").query(Integer.class).single() == 0;
    }

    /** Adds a new article at the end of the help center. The answer is false when its address is taken. */
    public boolean add(String slug, String title, String category, String summary, String body, String keywords,
            LocalDate updatedOn) {
        return jdbc.sql("""
                insert into help_articles (slug, title, category, summary, body, keywords, position, updated_on)
                values (:slug, :title, :category, :summary, :body, :keywords,
                        (select coalesce(max(position), 0) + 1 from help_articles), :updated)
                on conflict (slug) do nothing
                """)
                .param("slug", slug).param("title", title).param("category", category).param("summary", summary)
                .param("body", body).param("keywords", keywords).param("updated", updatedOn).update() == 1;
    }

    /** Changes an article. Its address stays, so links to it keep working. */
    public boolean change(int id, String title, String category, String summary, String body, String keywords,
            LocalDate updatedOn) {
        return jdbc.sql("""
                update help_articles
                set title = :title, category = :category, summary = :summary, body = :body, keywords = :keywords,
                    updated_on = :updated
                where id = :id
                """)
                .param("title", title).param("category", category).param("summary", summary).param("body", body)
                .param("keywords", keywords).param("updated", updatedOn).param("id", id).update() == 1;
    }

    public boolean remove(int id) {
        return jdbc.sql("delete from help_articles where id = :id").param("id", id).update() == 1;
    }

    public void removeAll() {
        jdbc.sql("delete from help_articles").update();
    }

    /** Adds an article of the starting data, unless the help center already has one at this address. */
    public void addIfNew(String slug, String title, String category, String summary, String body, String keywords,
            int position, LocalDate updatedOn) {
        jdbc.sql("""
                insert into help_articles (slug, title, category, summary, body, keywords, position, updated_on)
                values (:slug, :title, :category, :summary, :body, :keywords, :position, :updated)
                on conflict (slug) do nothing
                """)
                .param("slug", slug).param("title", title).param("category", category).param("summary", summary)
                .param("body", body).param("keywords", keywords).param("position", position).param("updated", updatedOn)
                .update();
    }
}
