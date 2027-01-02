import { Link } from 'react-router-dom';
import { api } from '../shared/api';
import { PublicPage } from '../shared/PublicPage';
import { Answer, useLoaded } from '../shared/useLoaded';
import { ChatLauncher } from './ChatLauncher';

/** "Check your home yourself": the guide anyone can read. Product and Services keeps it up to date. */
export function CheckYourHomePage() {
  const [guide, again] = useLoaded(() => api.homeCheckGuide());

  return (
    <PublicPage
      eyebrow="The first check, for free"
      title="Check your home yourself"
      lede="Count your outlets and lights, take a few photos, and send them to us. Then we send you one fixed price."
      after={<ChatLauncher />}
    >
      <section className="band">
        <div className="wrap wrap-narrow">
          <Answer loaded={guide} again={again} loading="Loading the guide…">
            {(g) =>
              g.steps.length === 0 ? (
                <p className="empty">The guide is being written. Please ask a member of our team.</p>
              ) : (
                <ol className="card check-steps" aria-label="The steps of the check">
                  {g.steps.map((step) => (
                    <li key={step.id}>{step.whatToDo}</li>
                  ))}
                </ol>
              )
            }
          </Answer>

          <div className="card">
            <h2>What your photos can show, and what they can't</h2>
            <p>
              Photos show what kind of outlets you have. They can't show the wiring behind them. We don't work on
              wiring, so if an outlet looks unsafe, you need a licensed electrician.
            </p>
            <p className="safety-note">
              If a plug won't fit an outlet, or an outlet isn't safe, a licensed electrician has to fix that first.
              We'll tell you which ones.
            </p>
          </div>

          <div className="card">
            <h2>Where your list and photos go</h2>
            <p>
              Anyone can read this guide. The link in our email is private, so your list and photos go straight to your
              own record. If you have the link, open your own page and fill in your rooms there.
            </p>
            <p>
              Too much work? We can do the check for you. The visit costs $199, and we take it off the price if you go
              ahead.
            </p>
            <div className="actions">
              <Link className="button" to="/portal">
                Open your own page
              </Link>
              <Link className="button button-light" to="/pricing">
                See what it costs
              </Link>
            </div>
          </div>

          <p className="next-links">
            Do you have a question? <Link to="/contact">Ask a member of our team</Link> · <Link to="/how-it-works">How it works</Link>
          </p>
        </div>
      </section>
    </PublicPage>
  );
}
