import { useState, type MouseEvent } from 'react';
import { api, type AccountSummary } from '../../shared/api';
import { useSession } from '../../shared/session';
import { Paged } from '../../shared/Pager';
import { Answer, useLoaded } from '../../shared/useLoaded';
import { useWork } from '../../shared/useWork';
import { when } from '../../shared/words';
import { isSecondClick } from '../secondClick';

/**
 * Security's list of who can sign in. An account can be closed, which signs its owner out at once,
 * and reopened. A customer can be sent a new link to choose a password. An account of the sign-in
 * page stays open, because the demo needs it.
 */
export function Accounts() {
  const [accounts, again, show] = useLoaded(() => api.accounts());
  const [said, setSaid] = useState<string | null>(null);
  const { session } = useSession();
  const { busy, error, run } = useWork();

  // "Close" turns into "Reopen" in the same place. The second click of a double click must not undo the first.
  function work(event: MouseEvent, what: () => Promise<AccountSummary[]>, done: string) {
    if (isSecondClick(event)) return;
    setSaid(null);
    return run(async () => {
      show(await what());
      setSaid(done);
    });
  }

  return (
    <section className="card" aria-labelledby="accounts">
      <div className="card-top">
        <h2 id="accounts">Accounts</h2>
        <button type="button" className="button button-light button-small" onClick={again}>
          Look again
        </button>
      </div>
      <p className="quiet">
        Closing an account signs its owner out at once, and nobody can sign in with it until it is reopened. Five wrong passwords in a row
        pause sign-in for that account for 15 minutes. An account that is shown on the sign-in page stays open, because the demo needs it.
      </p>
      {said && (
        <p role="status" className="done-note">
          {said}
        </p>
      )}
      {error && (
        <p className="form-error" role="alert">
          {error}
        </p>
      )}
      <Answer loaded={accounts} again={again} loading="Loading the accounts…">
        {(list) => (
          <Paged rows={list} label="Pages of the accounts">
            {(shown) => (
              <div className="table-wrap">
                <table className="stack" aria-label="Accounts">
                  <thead>
                    <tr>
                      <th scope="col">Name</th>
                      <th scope="col">Email</th>
                      <th scope="col">Roles</th>
                      <th scope="col">Account</th>
                      <th scope="col">On the sign-in page</th>
                      <th scope="col">What you can do</th>
                    </tr>
                  </thead>
                  <tbody>
                    {shown.map((a) => (
                      <tr key={a.id}>
                        <th scope="row">{a.name}</th>
                        <td data-label="Email" className="whole-email">
                          {a.email}
                        </td>
                        <td data-label="Roles">{a.kind === 'customer' ? 'Customer' : a.roles}</td>
                        <td data-label="Account">
                          <span>
                            {a.open ? 'Open' : <span className="tag tag-late">Closed</span>}{' '}
                            {a.open && a.signedIn > 0 && <span className="tag">Signed in</span>}{' '}
                            {a.pausedUntil && <span className="tag tag-late">Sign-in paused until {when(a.pausedUntil)}</span>}
                          </span>
                        </td>
                        <td data-label="On the sign-in page">{a.shownOnSignIn ? 'Shown' : 'Private'}</td>
                        <td data-label="What you can do">
                          {a.shownOnSignIn ? (
                            <span className="small-note">Stays open</span>
                          ) : a.email === session?.email ? (
                            <span className="small-note">This is your account. Someone else closes it.</span>
                          ) : (
                            <div className="row-buttons">
                              {a.open ? (
                                <button
                                  type="button"
                                  className="button button-light button-small"
                                  disabled={busy}
                                  aria-label={`Close the account of ${a.name}`}
                                  onClick={(event) => work(event, () => api.closeAccount(a.id), `The account of ${a.name} is closed.`)}
                                >
                                  Close
                                </button>
                              ) : (
                                <button
                                  type="button"
                                  className="button button-light button-small"
                                  disabled={busy}
                                  aria-label={`Reopen the account of ${a.name}`}
                                  onClick={(event) => work(event, () => api.reopenAccount(a.id), `The account of ${a.name} is open again.`)}
                                >
                                  Reopen
                                </button>
                              )}
                              {a.kind === 'customer' && a.open && (
                                <button
                                  type="button"
                                  className="button button-light button-small"
                                  disabled={busy}
                                  aria-label={`Send a new link to choose a password to ${a.name}`}
                                  onClick={(event) => work(event, () => api.sendNewLink(a.id), `We emailed ${a.name} a new link to choose a password.`)}
                                >
                                  Send a new link
                                </button>
                              )}
                            </div>
                          )}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </Paged>
        )}
      </Answer>
    </section>
  );
}
