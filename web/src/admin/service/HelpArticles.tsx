import { useRef, useState, type FormEvent, type Ref } from 'react';
import { Link } from 'react-router-dom';
import { api, type ArticleText, type ArticleToEdit } from '../../shared/api';
import { Paged } from '../../shared/Pager';
import { Answer, useLoaded } from '../../shared/useLoaded';
import { useFocusSwap, useFocusWhenLost } from '../../shared/useFocusSwap';
import { useWork } from '../../shared/useWork';
import { day } from '../../shared/words';

const EMPTY: ArticleText = { title: '', category: '', summary: '', body: '', keywords: '' };

/**
 * The help articles, for the Customer experience team that keeps them up to date. What is saved here
 * shows in the public help center at once.
 */
export function HelpArticles() {
  const [articles, again, show] = useLoaded(() => api.articlesToEdit());
  const [editing, setEditing] = useState<number | 'new' | null>(null);
  const [done, setDone] = useState<string | null>(null);
  const [search, setSearch] = useState('');
  const words = search.trim().toLowerCase();
  const { opened, opener } = useFocusSwap(editing);
  const note = useRef<HTMLParagraphElement>(null);
  useFocusWhenLost(done, note);

  function saved(rows: ArticleToEdit[], said: string) {
    show(rows);
    setEditing(null);
    setDone(said);
  }

  return (
    <section className="card" aria-labelledby="help-articles">
      <div className="card-top">
        <h2 id="help-articles">Help articles</h2>
        <button type="button" className="button button-light button-small" onClick={again}>
          Look again
        </button>
      </div>
      <p className="quiet">
        Anyone can read these in the <Link to="/help">help center</Link>, without signing in. What you save here shows
        there at once. Write for a customer: plain words, one step at a time, and nothing about any customer's home.
      </p>
      {done && (
        <p role="status" className="done-note" ref={note}>
          {done}
        </p>
      )}
      <label className="search-row find">
        Search
        <input type="search" value={search} maxLength={100} onChange={(e) => setSearch(e.target.value)} />
      </label>
      <Answer loaded={articles} again={again} loading="Loading the articles…">
        {(all) => {
          const rows = words === '' ? all : all.filter((a) => `${a.title} ${a.category} ${a.summary} ${a.keywords}`.toLowerCase().includes(words));
          return (
          <>
            {editing === 'new' ? (
              <ArticleForm
                ref={opened}
                title="A new article"
                onTry={() => setDone(null)}
                start={EMPTY}
                save={(text) => api.addArticle(text)}
                onSaved={(after) => saved(after, 'The article is in the help center now.')}
                onStop={() => setEditing(null)}
              />
            ) : (
              <div className="actions">
                <button
                  type="button"
                  className="button"
                  ref={opener('new')}
                  onClick={() => {
                    setDone(null);
                    setEditing('new');
                  }}
                >
                  Add an article
                </button>
              </div>
            )}
            <p role="status" className="search-status">
              {rows.length === all.length ? `${all.length} articles` : `${rows.length} of ${all.length} articles`}
            </p>
            {all.length === 0 ? (
              <p className="empty">The help center has no articles.</p>
            ) : rows.length === 0 ? (
              <p className="empty">No article fits "{search.trim()}".</p>
            ) : (
              <Paged rows={rows} label="Pages of the help articles" startOver={[words]}>
                {(shown) =>
              shown.map((article) =>
                editing === article.id ? (
                  <ArticleForm
                    key={article.id}
                    ref={opened}
                    onTry={() => setDone(null)}
                    title={`Change "${article.title}"`}
                    start={article}
                    save={(text) => api.changeArticle(article.id, text)}
                    onSaved={(after) => saved(after, `"${article.title}" is changed in the help center.`)}
                    onStop={() => setEditing(null)}
                  />
                ) : (
                  <ArticleLine
                    key={article.id}
                    article={article}
                    changeButton={opener(article.id)}
                    onTry={() => setDone(null)}
                    onChange={() => {
                      setDone(null);
                      setEditing(article.id);
                    }}
                    onRemoved={(after) => saved(after, `"${article.title}" is out of the help center.`)}
                  />
                ),
              )
                }
              </Paged>
            )}
          </>
          );
        }}
      </Answer>
    </section>
  );
}

function ArticleLine({
  article,
  changeButton,
  onChange,
  onTry,
  onRemoved,
}: {
  article: ArticleToEdit;
  changeButton: Ref<HTMLButtonElement>;
  onChange: () => void;
  onTry: () => void;
  onRemoved: (rows: ArticleToEdit[]) => void;
}) {
  const [asking, setAsking] = useState(false);
  const { busy, error, run } = useWork();
  const { opened, opener } = useFocusSwap<HTMLDivElement>(asking);
  return (
    <article className="row-line article-line" aria-label={article.title}>
      <div>
        <h3>
          <Link to={`/help/${article.slug}`}>{article.title}</Link>
        </h3>
        <p className="small-note long-words">
          {article.category} · Updated on {day(article.updatedOn)} · {article.summary}
        </p>
      </div>
      {error && (
        <p className="form-error" role="alert">
          {error}
        </p>
      )}
      {asking ? (
        <div ref={opened} className="confirm" role="group" aria-label={`Take out "${article.title}"`}>
          <p>Take this article out of the help center? Customers can't read it anymore.</p>
          <div className="actions">
            <button
              type="button"
              className="button button-danger"
              disabled={busy}
              onClick={() => {
                onTry();
                void run(async () => onRemoved(await api.removeArticle(article.id)));
              }}
            >
              Yes, take it out
            </button>
            <button type="button" className="button button-light" disabled={busy} onClick={() => setAsking(false)}>
              Keep it
            </button>
          </div>
        </div>
      ) : (
        <div className="actions">
          <button type="button" className="button button-light button-small" ref={changeButton} onClick={onChange} aria-label={`Change "${article.title}"`}>
            Change
          </button>
          <button type="button" className="button button-light button-small" ref={opener()} onClick={() => setAsking(true)} aria-label={`Take out "${article.title}"`}>
            Take out
          </button>
        </div>
      )}
    </article>
  );
}

function ArticleForm({
  title,
  start,
  save,
  onTry,
  onSaved,
  onStop,
  ref,
}: {
  title: string;
  start: ArticleText;
  save: (text: ArticleText) => Promise<ArticleToEdit[]>;
  onTry: () => void;
  onSaved: (rows: ArticleToEdit[]) => void;
  onStop: () => void;
  ref: Ref<HTMLFormElement>;
}) {
  const [text, setText] = useState<ArticleText>({
    title: start.title,
    category: start.category,
    summary: start.summary,
    body: start.body,
    keywords: start.keywords,
  });
  const [wrong, setWrong] = useState<string | null>(null);
  const { busy, error, run } = useWork();
  const set = (field: keyof ArticleText) => (event: { target: { value: string } }) => setText((old) => ({ ...old, [field]: event.target.value }));

  function send(event: FormEvent) {
    event.preventDefault();
    onTry();
    if (text.title.trim() === '') return setWrong('Give the article a title.');
    if (text.category.trim() === '') return setWrong('Give the article a category, such as "Your sensors".');
    if (text.summary.trim() === '') return setWrong('Write a summary: one sentence that says what the article answers.');
    if (text.body.trim() === '') return setWrong('Write the article.');
    setWrong(null);
    void run(async () => onSaved(await save(text)));
  }

  return (
    <form ref={ref} className="plain-form work-form" onSubmit={send} noValidate aria-label={title}>
      <h3>{title}</h3>
      <label>
        Title
        <input type="text" value={text.title} maxLength={200} disabled={busy} onChange={set('title')} />
      </label>
      <label>
        Category
        <input type="text" value={text.category} maxLength={80} disabled={busy} onChange={set('category')} />
      </label>
      <label>
        Summary
        <span className="hint">One sentence. It shows in the list of articles.</span>
        <textarea rows={2} maxLength={500} value={text.summary} disabled={busy} onChange={set('summary')} />
      </label>
      <label>
        The article
        <span className="hint">Leave an empty line between two paragraphs.</span>
        <textarea rows={10} maxLength={20000} value={text.body} disabled={busy} onChange={set('body')} />
      </label>
      <label>
        Words it is found by
        <span className="hint">Words a customer might type in the search, with a space between them.</span>
        <input type="text" value={text.keywords} maxLength={300} disabled={busy} onChange={set('keywords')} />
      </label>
      {(wrong ?? error) && (
        <p className="form-error" role="alert">
          {wrong ?? error}
        </p>
      )}
      <div className="actions">
        <button type="submit" className="button" disabled={busy}>
          {busy ? 'Saving…' : 'Save the article'}
        </button>
        <button type="button" className="button button-light" disabled={busy} onClick={onStop}>
          Don't save
        </button>
      </div>
    </form>
  );
}
