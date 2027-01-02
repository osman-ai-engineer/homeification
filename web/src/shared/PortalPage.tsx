import { useEffect, useState } from 'react';
import { Link, Navigate, NavLink, useNavigate, useParams } from 'react-router-dom';
import { CustomerPortal } from '../customer/CustomerPortal';
import { DepartmentPortal } from '../admin/DepartmentPortal';
import { api, ApiError, type Portal } from './api';
import { FictionNote, Logo } from './Logo';
import { homeOf, useSession } from './session';
import { usePageTitle } from './usePageTitle';

type Loaded =
  | { state: 'loading' }
  | { state: 'ready'; portal: Portal }
  | { state: 'refused' }
  | { state: 'missing' }
  | { state: 'error'; message: string };

/**
 * One portal: the customer's, or a department's part of the admin portal.
 * The backend decides whether this role may open it. This page only shows the answer.
 */
export function PortalPage() {
  const { key = '', '*': rest = '' } = useParams();
  const { session, signOut, sessionEnded } = useSession();
  const navigate = useNavigate();
  const [loaded, setLoaded] = useState<Loaded>({ state: 'loading' });
  const [leaving, setLeaving] = useState(false);
  const [stillHere, setStillHere] = useState(false);
  usePageTitle(loaded.state === 'ready' ? loaded.portal.name : 'Your pages');

  useEffect(() => {
    if (session === null || !session.signedIn) return;
    let cancelled = false;
    setLoaded({ state: 'loading' });
    api
      .portal(key)
      .then((portal) => !cancelled && setLoaded({ state: 'ready', portal }))
      .catch((e) => {
        if (cancelled) return;
        // The sign-in ended somewhere else. The website has to know it, or the sign-in page would send
        // the person straight back here, again and again. Then this page leads to the sign-in page.
        if (e instanceof ApiError && e.status === 401) sessionEnded();
        else if (e instanceof ApiError && e.status === 403) setLoaded({ state: 'refused' });
        else if (e instanceof ApiError && e.status === 404) setLoaded({ state: 'missing' });
        else setLoaded({ state: 'error', message: e instanceof ApiError ? e.message : 'Something went wrong.' });
      });
    return () => {
      cancelled = true;
    };
  }, [key, session, sessionEnded]);

  if (session === null) {
    return <p className="waiting" role="status">One moment…</p>;
  }
  if (!session.signedIn) return <Navigate to="/sign-in" replace />;

  const roles = session.roles.map((r) => r.title).join(', ');
  // "My page" opens inside the portal the reader is in, or their first one from somewhere else.
  const myPortal = session.portals.find((p) => p.key === key) ?? session.portals[0];
  const hasMyPage = session.kind === 'staff' && session.permissions.includes('people.directory.read') && myPortal !== undefined;

  return (
    <div className="portal">
      <header className="portal-top">
        <Logo onDark />
        <nav aria-label="Your portals">
          {session.portals.map((p) => (
            <NavLink key={p.key} to={`/portal/${p.key}`}>
              {p.name}
            </NavLink>
          ))}
        </nav>
        <div className="who">
          <span className="who-name">{session.name}</span>
          <span className="who-role">{session.kind === 'customer' ? 'Customer' : roles}</span>
        </div>
        {hasMyPage && (
          <Link className="button button-quiet" to={`/portal/${myPortal.key}/me`}>
            My page
          </Link>
        )}
        <button
          type="button"
          className="button button-quiet"
          disabled={leaving}
          onClick={async () => {
            setLeaving(true);
            setStillHere(false);
            try {
              await signOut();
              navigate('/sign-in');
            } catch {
              setStillHere(true);
              setLeaving(false);
            }
          }}
        >
          Sign out
        </button>
      </header>
      {stillHere && (
        <p className="form-error sign-out-error" role="alert">
          We couldn't sign you out. You are still signed in. Please try again.
        </p>
      )}

      <main className="portal-main">
        {loaded.state === 'loading' && <p className="waiting" role="status">Loading…</p>}

        {loaded.state === 'refused' && (
          <section className="notice" role="alert">
            <h1>This page belongs to another role</h1>
            <p>
              You're signed in as {session.name}
              {roles && `, ${roles}`}. Each role opens only its own pages.
            </p>
            <Link className="button" to={homeOf(session)}>
              Go to your own pages
            </Link>
          </section>
        )}

        {loaded.state === 'missing' && (
          <section className="notice" role="alert">
            <h1>There is no such portal</h1>
            <Link className="button" to={homeOf(session)}>
              Go to your own pages
            </Link>
          </section>
        )}

        {loaded.state === 'error' && (
          <section className="notice" role="alert">
            <h1>We couldn't load this page</h1>
            <p>{loaded.message}</p>
          </section>
        )}

        {loaded.state === 'ready' &&
          (loaded.portal.key === 'customer' ? (
            <CustomerPortal key={rest} session={session} rest={rest} />
          ) : (
            <DepartmentPortal session={session} portal={loaded.portal} rest={rest} />
          ))}
      </main>

      <footer className="page-foot">
        <FictionNote />
      </footer>
    </div>
  );
}
