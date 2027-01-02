import { useEffect, useState, type FormEvent, type ReactNode } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { api, type DemoAccount, type JourneyNow } from '../shared/api';
import { DemoWarning, FictionNote, Logo } from '../shared/Logo';
import { homeOf, useSession } from '../shared/session';
import { messageOf } from '../shared/useLoaded';
import { usePageTitle } from '../shared/usePageTitle';
import { JourneyStrip } from './JourneyStrip';

/** One group of buttons: the customer, or one department of the company. */
type Group = { key: string; name: string; accounts: DemoAccount[] };

/**
 * Puts the accounts into groups, in the order they arrive. The department of each account
 * comes with it from the backend; an account without one is the customer.
 */
export function groupsOf(accounts: DemoAccount[]): Group[] {
  const groups: Group[] = [];
  for (const account of accounts) {
    const key = account.departmentKey ?? 'customer';
    let group = groups.find((g) => g.key === key);
    if (!group) {
      group = { key, name: account.department ?? 'The customer', accounts: [] };
      groups.push(group);
    }
    group.accounts.push(account);
  }
  return groups;
}

// One small picture for each group, so the groups can be told apart before a word is read.
const ICONS: Record<string, ReactNode> = {
  // A house.
  customer: (
    <>
      <path d="M3 11.5 12 4l9 7.5" />
      <path d="M5.5 10v9.5h13V10" />
      <path d="M10 19.5v-5h4v5" />
    </>
  ),
  // A speech bubble.
  sales: (
    <>
      <path d="M4 5h16v11H11l-4.5 3.5V16H4z" />
      <path d="M8 9h8M8 12h5" />
    </>
  ),
  // A clipboard with ticks.
  projects: (
    <>
      <rect x="5" y="4.5" width="14" height="16" rx="2" />
      <path d="M9 4.5V3h6v1.5" />
      <path d="m8.5 10 1.5 1.5 3-3M8.5 15.5l1.5 1.5 3-3" />
    </>
  ),
  // A truck.
  operations: (
    <>
      <path d="M2.5 6.5h11v10h-11z" />
      <path d="M13.5 10h4.5l3.5 3.5v3h-8" />
      <circle cx="7" cy="17.5" r="2" />
      <circle cx="17.5" cy="17.5" r="2" />
    </>
  ),
  // A coin.
  finance: (
    <>
      <circle cx="12" cy="12" r="8.5" />
      <path d="M14.5 9.3c-.5-.9-1.4-1.3-2.5-1.3-1.5 0-2.6.8-2.6 2s1 1.7 2.6 2 2.7.8 2.7 2-1.2 2-2.7 2c-1.2 0-2.2-.5-2.7-1.4M12 6.3V8m0 8v1.7" />
    </>
  ),
  // A headset.
  service: (
    <>
      <path d="M4.5 13v-1.5a7.5 7.5 0 0 1 15 0V13" />
      <rect x="3.5" y="12.5" width="4" height="6" rx="1.5" />
      <rect x="16.5" y="12.5" width="4" height="6" rx="1.5" />
      <path d="M18.5 18.5c0 1.5-1.5 2.5-4.5 2.5" />
    </>
  ),
  // A chart going up.
  executive: (
    <>
      <path d="M3.5 3.5v17h17" />
      <path d="m7 15.5 4-4.5 3 2.5 5-6.5" />
    </>
  ),
  // A shield.
  security: (
    <>
      <path d="M12 3 4.5 6v5.5c0 4.5 3 8 7.5 9.5 4.5-1.5 7.5-5 7.5-9.5V6z" />
      <path d="m8.8 12 2.3 2.3 4.2-4.6" />
    </>
  ),
};

// Any other department gets a plain picture of people.
const OTHER_ICON = (
  <>
    <circle cx="9" cy="8.5" r="3" />
    <path d="M3.5 19.5c0-3 2.5-5 5.5-5s5.5 2 5.5 5" />
    <circle cx="17" cy="9.5" r="2.3" />
    <path d="M16.5 14.5c2.5 0 4.5 1.7 4.5 4.5" />
  </>
);

function GroupIcon({ group }: { group: string }) {
  return (
    <svg
      className="try-icon"
      viewBox="0 0 24 24"
      width="24"
      height="24"
      fill="none"
      stroke="currentColor"
      strokeWidth="1.8"
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
      focusable="false"
    >
      {ICONS[group] ?? OTHER_ICON}
    </svg>
  );
}

export function SignInPage() {
  usePageTitle("Follow Maya's journey");
  const { session, signIn, signInAsDemo } = useSession();
  const navigate = useNavigate();
  const [demos, setDemos] = useState<DemoAccount[] | null>(null);
  const [demosError, setDemosError] = useState<string | null>(null);
  const [journey, setJourney] = useState<JourneyNow | null>(null);
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [busy, setBusy] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let cancelled = false;
    api
      .demoAccounts()
      .then((list) => !cancelled && setDemos(list))
      .catch((e) => !cancelled && setDemosError(messageOf(e)));
    // Without the strip the page still works, so a journey that can't be loaded is left out.
    api
      .journeyNow()
      .then((now) => !cancelled && setJourney(now))
      .catch(() => undefined);
    return () => {
      cancelled = true;
    };
  }, []);

  // Someone who is already signed in has no use for this page.
  useEffect(() => {
    if (session?.signedIn && busy === null) navigate(homeOf(session), { replace: true });
  }, [session, busy, navigate]);

  async function tryAs(key: string, page = '') {
    setBusy(key);
    setError(null);
    try {
      navigate(homeOf(await signInAsDemo(key)) + page);
    } catch (e) {
      setError(messageOf(e));
      setBusy(null);
    }
  }

  async function submit(event: FormEvent) {
    event.preventDefault();
    setBusy('form');
    setError(null);
    try {
      navigate(homeOf(await signIn(email, password)));
    } catch (e) {
      setError(messageOf(e));
      setBusy(null);
    }
  }

  return (
    <div className="sign-in">
      <header className="sign-in-top">
        <Logo />
        <Link to="/">Back to the home page</Link>
      </header>

      <main className="sign-in-main">
        <h1>Follow Maya's journey</h1>
        <p className="lede">See where she is now, and pick a role to do the next step.</p>
        <DemoWarning />

        {error && (
          <p className="form-error" role="alert">
            {error}
          </p>
        )}

        {demosError && (
          <p className="form-error" role="alert">
            {demosError}
          </p>
        )}
        {!demos && !demosError && <p className="waiting" role="status">Loading the demo accounts…</p>}

        {demos && (
          <>
            {journey && <JourneyStrip now={journey} demos={demos} busy={busy} onTry={tryAs} />}
            <p className="try-lead" id="try-lead">
              Try the site as…
            </p>
            <div className="try-groups">
              {groupsOf(demos).map((group) => (
                <section key={group.key} className={`try-group try-${group.key}`} aria-labelledby={`try-${group.key}`}>
                  <h2 id={`try-${group.key}`}>
                    <GroupIcon group={group.key} />
                    {group.name}
                  </h2>
                  <ul className="try-list">
                    {group.accounts.map((d) => (
                      <TryButton key={d.key} demo={d} isNext={journey?.next === d.key} busy={busy} onTry={tryAs} />
                    ))}
                  </ul>
                </section>
              ))}
            </div>
          </>
        )}

        <section className="password-form sign-in-form" aria-labelledby="with-password">
          <h2 id="with-password">Sign in with a password</h2>
          <form onSubmit={submit} noValidate>
            <label>
              Email address
              <input
                type="email"
                name="email"
                autoComplete="username"
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                required
              />
            </label>
            <label>
              Password
              <input
                type="password"
                name="password"
                autoComplete="current-password"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                required
              />
            </label>
            <button className="button" type="submit" disabled={busy !== null}>
              {busy === 'form' ? 'Signing in…' : 'Sign in'}
            </button>
          </form>
        </section>
      </main>

      <footer className="page-foot">
        <FictionNote />
      </footer>
    </div>
  );
}

/** One account's button: the role first, in bold, and under it what the role opens. */
function TryButton({
  demo,
  isNext,
  busy,
  onTry,
}: {
  demo: DemoAccount;
  /** The journey waits for this role. */
  isNext: boolean;
  busy: string | null;
  onTry: (key: string) => void;
}) {
  return (
    <li>
      <button type="button" className={isNext ? 'try-button try-button-next' : 'try-button'} disabled={busy !== null} onClick={() => onTry(demo.key)}>
        {/* The space keeps the two lines apart for a screen reader, which reads them as one name. */}
        <strong className="try-label">{demo.label}</strong>{' '}
        <span className="try-opens">{busy === demo.key ? 'Signing in…' : demo.opens}</span>
        {isNext && (
          <>
            {' '}
            <span className="try-next">Next</span>
          </>
        )}
      </button>
    </li>
  );
}
