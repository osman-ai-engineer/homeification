import { useEffect, useState, type FormEvent } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { api } from '../shared/api';
import { PublicPage } from '../shared/PublicPage';
import { Answer, useLoaded } from '../shared/useLoaded';
import { ChatLauncher } from './ChatLauncher';

/** The help center: every article, and a search by the words someone types. */
export function HelpPage() {
  const [params, setParams] = useSearchParams();
  const query = params.get('q') ?? '';
  const [typed, setTyped] = useState(query);
  const [articles, again] = useLoaded(() => api.helpArticles(query), [query]);

  // Going back in the browser changes the address, and the box follows it.
  useEffect(() => setTyped(query), [query]);

  function search(event: FormEvent) {
    event.preventDefault();
    const words = typed.trim();
    setParams(words ? { q: words } : {});
  }

  return (
    <PublicPage
      eyebrow="Help center"
      title="Help"
      lede="Answers written by our Customer experience team. Anyone can read them."
      after={<ChatLauncher />}
    >
      <section className="band">
        <div className="wrap">
          <form className="search-row" role="search" onSubmit={search}>
            <label className="visually-hidden" htmlFor="help-search">
              Search the help articles
            </label>
            <input
              id="help-search"
              type="search"
              name="q"
              maxLength={300}
              placeholder="Search the help articles"
              value={typed}
              onChange={(e) => setTyped(e.target.value)}
            />
            <button className="button" type="submit">
              Search
            </button>
          </form>

          <Answer loaded={articles} again={again} loading="Loading the articles…">
            {(list) => (
              <>
                <p className="search-status" role="status">
                  {list.length === 0 ? (
                    <>
                      Not in our articles. Try other words, or <Link to="/contact">ask our team</Link>.
                    </>
                  ) : query ? (
                    `${list.length} ${list.length === 1 ? 'article' : 'articles'} matching “${query}”`
                  ) : (
                    `${list.length} articles`
                  )}
                </p>
                <ul className="article-list">
                  {list.map((article) => (
                    <li key={article.slug}>
                      <Link className="article-card" to={`/help/${article.slug}`}>
                        <span className="tag tag-quiet">{article.category}</span>
                        <span className="article-title">{article.title}</span>
                        <span className="article-summary">{article.summary}</span>
                      </Link>
                    </li>
                  ))}
                </ul>
                {query && (
                  <p>
                    <Link to="/help">Show all the articles</Link>
                  </p>
                )}
              </>
            )}
          </Answer>

          <p className="next-links">
            Is your question not here? <Link to="/contact">Ask a member of our team</Link>
          </p>
        </div>
      </section>
    </PublicPage>
  );
}
