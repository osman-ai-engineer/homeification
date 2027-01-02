import { useEffect, useRef, useState, type FormEvent } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { api } from '../shared/api';
import { DemoWarning, FictionNote, Logo } from '../shared/Logo';
import { useSession } from '../shared/session';
import { messageOf } from '../shared/useLoaded';
import { usePageTitle } from '../shared/usePageTitle';

const LINK_DOES_NOT_WORK = "This link doesn't work anymore. A link works once, and only for 7 days. Ask for a new one below.";

/**
 * Where the private link in an email leads: the customer chooses a password, and is then signed in
 * on their own page. The link is the part of the address after the #, which a browser never sends
 * to a server by itself.
 */
export function ChoosePasswordPage() {
  usePageTitle('Choose your password');
  const token = useLocation().hash.replace(/^#/, '');
  const navigate = useNavigate();
  const { signedInAs } = useSession();
  const [works, setWorks] = useState<boolean | null>(null);
  const [password, setPassword] = useState('');
  const [again, setAgain] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const working = useRef(false);

  useEffect(() => {
    let cancelled = false;
    setWorks(null);
    setError(null);
    if (token === '') {
      setWorks(false);
      return;
    }
    api
      .linkWorks(token)
      .then((answer) => !cancelled && setWorks(answer.valid))
      .catch((e) => {
        if (cancelled) return;
        setWorks(false);
        setError(messageOf(e));
      });
    return () => {
      cancelled = true;
    };
  }, [token]);

  async function choose(event: FormEvent) {
    event.preventDefault();
    if (working.current) return;
    if (password !== again) {
      setError('The two passwords are not the same. Please type them again.');
      return;
    }
    working.current = true;
    setBusy(true);
    setError(null);
    try {
      const session = await api.choosePassword(token, password);
      signedInAs(session);
      // Replacing this page takes the link out of the browser's history.
      navigate('/portal/customer', { replace: true });
    } catch (e) {
      const message = messageOf(e);
      setError(message);
      if (message === LINK_DOES_NOT_WORK) setWorks(false);
    } finally {
      working.current = false;
      setBusy(false);
    }
  }

  return (
    <div className="sign-in">
      <header className="sign-in-top">
        <Logo />
        <Link to="/">Back to the home page</Link>
      </header>

      <main className="sign-in-main">
        <h1>Choose your password</h1>
        <p className="lede">Your own page at Homeification shows your request, and what happens next. Only you can open it.</p>

        {works === null && (
          <p className="waiting" role="status">
            Checking your link…
          </p>
        )}

        {works === true && (
          <section className="password-form" aria-labelledby="choose">
            <h2 id="choose">A password for your own page</h2>
            <DemoWarning />
            <p className="quiet">
              At least 12 characters, with at least one letter and one number. Please don't use a password you use
              anywhere else.
            </p>
            {error && (
              <p className="form-error" role="alert">
                {error}
              </p>
            )}
            <form onSubmit={choose} noValidate>
              <label>
                Password
                <input
                  type="password"
                  name="new-password"
                  autoComplete="new-password"
                  value={password}
                  maxLength={200}
                  onChange={(e) => setPassword(e.target.value)}
                />
              </label>
              <label>
                The same password again
                <input
                  type="password"
                  name="new-password-again"
                  autoComplete="new-password"
                  value={again}
                  maxLength={200}
                  onChange={(e) => setAgain(e.target.value)}
                />
              </label>
              <button className="button" type="submit" disabled={busy}>
                {busy ? 'Saving…' : 'Save my password'}
              </button>
            </form>
          </section>
        )}

        {works === false && <NewLink problem={error ?? LINK_DOES_NOT_WORK} />}
      </main>

      <footer className="page-foot">
        <FictionNote />
      </footer>
    </div>
  );
}

/** A link that is used, too old or mistyped: the customer asks for a new one. */
function NewLink({ problem }: { problem: string }) {
  const [email, setEmail] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [said, setSaid] = useState<string | null>(null);

  async function send(event: FormEvent) {
    event.preventDefault();
    if (busy) return;
    setBusy(true);
    setError(null);
    setSaid(null);
    try {
      setSaid((await api.newLink(email)).says);
    } catch (e) {
      setError(messageOf(e));
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="password-form" aria-labelledby="new-link">
      <p className="form-error" role="alert">
        {problem}
      </p>
      <h2 id="new-link">Send me a new link</h2>
      <DemoWarning />
      {error && (
        <p className="form-error" role="alert">
          {error}
        </p>
      )}
      <p role="status" className={said ? 'done-note' : undefined}>
        {said}
      </p>
      <form onSubmit={send} noValidate>
        <label>
          Email address
          <input type="email" name="email" autoComplete="email" value={email} maxLength={254} onChange={(e) => setEmail(e.target.value)} />
        </label>
        <button className="button" type="submit" disabled={busy}>
          {busy ? 'Sending…' : 'Send me a new link'}
        </button>
      </form>
      <p className="quiet">
        Do you have a password already? <Link to="/sign-in">Sign in</Link>.
      </p>
    </section>
  );
}
