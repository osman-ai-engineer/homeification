import { Link, useParams } from 'react-router-dom';
import { api } from '../shared/api';
import { PublicPage } from '../shared/PublicPage';
import { Answer, useLoaded } from '../shared/useLoaded';
import { day } from '../shared/words';
import { ChatLauncher } from './ChatLauncher';

/** One help article, on its own page. */
export function HelpArticlePage() {
  const { slug = '' } = useParams();
  const [article, again] = useLoaded(() => api.helpArticle(slug), [slug]);
  const found = article.state === 'ready' ? article.data : null;

  return (
    <PublicPage
      eyebrow={found ? `Help center · ${found.category}` : 'Help center'}
      title={found ? found.title : article.state === 'missing' ? "We couldn't find that article" : 'Help'}
      lede={found?.summary}
      after={<ChatLauncher />}
    >
      <section className="band">
        <div className="wrap wrap-narrow">
          <p>
            <Link to="/help">All help articles</Link>
          </p>
          <Answer loaded={article} again={again} loading="Loading the article…">
            {(a) => (
              <article className="card article-body">
                {a.body.map((paragraph) => (
                  <p key={paragraph}>{paragraph}</p>
                ))}
                <p className="quiet">Updated {day(a.updatedOn)}.</p>
              </article>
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
