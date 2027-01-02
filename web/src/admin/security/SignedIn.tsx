import { useState } from 'react';
import { api } from '../../shared/api';
import { Paged } from '../../shared/Pager';
import { Answer, useLoaded } from '../../shared/useLoaded';
import { useWork } from '../../shared/useWork';
import { when } from '../../shared/words';
import { isSecondClick } from '../secondClick';

/** The backend sends the newest sessions, at most this many. */
const MOST = 200;

/** "Who is signed in": every session that is running, and a way to sign someone out. */
export function SignedIn() {
  const [sessions, again, show] = useLoaded(() => api.signedIn());
  const [said, setSaid] = useState<string | null>(null);
  const { busy, error, run } = useWork();

  return (
    <section className="card" aria-labelledby="signed-in">
      <div className="card-top">
        <h2 id="signed-in">Who is signed in</h2>
        <button type="button" className="button button-light button-small" onClick={again}>
          Look again
        </button>
      </div>
      <p className="quiet">
        Signing someone out ends that one session. They can sign in again: to stop that, close their account under "Accounts".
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
      <Answer loaded={sessions} again={again} loading="Loading who is signed in…">
        {(list) =>
          list.length === 0 ? (
            <p className="empty">Nobody is signed in.</p>
          ) : (
            <>
              {list.length >= MOST && (
                <p className="quiet">These are the newest {MOST} sessions. Older ones are still running, and end by themselves.</p>
              )}
              <Paged rows={list} label="Pages of who is signed in">
                {(shown) => (
                  <div className="table-wrap">
                    <table className="stack" aria-label="Who is signed in">
                      <thead>
                        <tr>
                          <th scope="col">Name</th>
                          <th scope="col">Roles</th>
                          <th scope="col">Signed in since</th>
                          <th scope="col">Ends by itself</th>
                          <th scope="col">Sign out</th>
                        </tr>
                      </thead>
                      <tbody>
                        {shown.map((s) => (
                          <tr key={s.id}>
                            <th scope="row">
                              {s.name}
                              {s.you && <span className="tag">You</span>}
                            </th>
                            <td data-label="Roles">{s.roles ?? 'Customer'}</td>
                            <td data-label="Signed in since">{when(s.since)}</td>
                            <td data-label="Ends by itself">{when(s.until)}</td>
                            <td data-label="Sign out">
                              {s.you ? (
                                <span className="small-note">This is you</span>
                              ) : (
                                <button
                                  type="button"
                                  className="button button-light button-small"
                                  disabled={busy}
                                  aria-label={`Sign out ${s.name}, signed in since ${when(s.since)}`}
                                  onClick={(event) => {
                                    // Someone signed out leaves the list, and the next line moves up. A double click signs out one person.
                                    if (isSecondClick(event)) return;
                                    setSaid(null);
                                    run(async () => {
                                      show(await api.signSomeoneOut(s.id));
                                      setSaid(`${s.name} is signed out.`);
                                    });
                                  }}
                                >
                                  Sign out
                                </button>
                              )}
                            </td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                )}
              </Paged>
            </>
          )
        }
      </Answer>
    </section>
  );
}
