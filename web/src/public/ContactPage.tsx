import { useEffect, useRef, useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../shared/api';
import { DemoWarning } from '../shared/Logo';
import { PublicPage } from '../shared/PublicPage';
import { messageOf } from '../shared/useLoaded';
import { ChatLauncher } from './ChatLauncher';

/** The contact form. A question becomes a ticket for Customer Service. */
export function ContactPage() {
  const [name, setName] = useState('');
  const [email, setEmail] = useState('');
  const [text, setText] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [thanks, setThanks] = useState<string | null>(null);
  const answer = useRef<HTMLDivElement>(null);

  // When the form is replaced by the answer, the keyboard and the screen reader go to the answer.
  useEffect(() => {
    if (thanks) answer.current?.focus();
  }, [thanks]);

  async function send(event: FormEvent) {
    event.preventDefault();
    setBusy(true);
    setError(null);
    try {
      const said = await api.contact(name, email, text);
      setThanks(said.says);
      setText('');
    } catch (e) {
      setError(messageOf(e));
    } finally {
      setBusy(false);
    }
  }

  return (
    <PublicPage
      eyebrow="Contact"
      title="Ask our team"
      lede="Write your question in your own words. A member of our team answers on working days."
      after={<ChatLauncher />}
    >
      <section className="band">
        <div className="wrap wrap-narrow">
          <p className="safety-note">
            If you see smoke or fire, or smell gas, leave your home and call 911. If an outlet is hot or smells of
            burning, leave it alone and call a licensed electrician.
          </p>

          {thanks ? (
            <div className="card sent" role="status" tabIndex={-1} ref={answer}>
              <h2>Your question is with us</h2>
              <p>{thanks}</p>
              <button type="button" className="button button-light" onClick={() => setThanks(null)}>
                Ask another question
              </button>
            </div>
          ) : (
            <form className="card plain-form" onSubmit={send} noValidate>
              <p>
                Do you have a project with us? Please write from <Link to="/portal">your own page</Link>. Here, we
                don't know who is asking, so we can't talk about anyone's home.
              </p>
              <DemoWarning />
              {error && (
                <p className="form-error" role="alert">
                  {error}
                </p>
              )}
              <label>
                Your name
                <input name="name" autoComplete="name" maxLength={120} value={name} onChange={(e) => setName(e.target.value)} required />
              </label>
              <label>
                Email address
                <input
                  type="email"
                  name="email"
                  autoComplete="email"
                  maxLength={254}
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  required
                />
              </label>
              <label>
                Your question
                <textarea name="text" rows={5} maxLength={4000} value={text} onChange={(e) => setText(e.target.value)} required />
              </label>
              <button className="button" type="submit" disabled={busy}>
                {busy ? 'Sending…' : 'Send'}
              </button>
            </form>
          )}
        </div>
      </section>
    </PublicPage>
  );
}
