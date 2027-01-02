import { useState, type MouseEvent } from 'react';
import { api, type MyPage as Mine, type PeopleChange } from '../../shared/api';
import { Answer, useLoaded } from '../../shared/useLoaded';
import { useWork } from '../../shared/useWork';
import { weekday } from '../../shared/words';
import { isSecondClick } from '../secondClick';
import { ChangeLine, PersonView } from './PersonView';

/**
 * "My page": what the company keeps about the person who is signed in. A manager also sees their
 * team's days away, and whoever approves changes to roles and pay finds them here.
 */
export function MyPage() {
  const [mine, again, show] = useLoaded(() => api.myPage());
  const [said, setSaid] = useState<string | null>(null);
  const { busy, error, run } = useWork();

  // A decided change leaves the list, and the next one moves into its place. The second click of a
  // double click must not decide that one too.
  function decide(event: MouseEvent, change: PeopleChange, approve: boolean) {
    if (isSecondClick(event)) return;
    setSaid(null);
    return run(async () => {
      show(await api.decideChange(change.id, approve));
      setSaid(`${approve ? 'Approved' : 'Refused'}: ${change.what.toLowerCase()}, for ${change.person}.`);
    });
  }

  return (
    <section className="card" aria-labelledby="person-name">
      <p className="eyebrow">My page</p>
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
      <Answer loaded={mine} again={again} loading="Loading your page…">
        {(m: Mine) => (
          <>
            {m.toDecide.length > 0 && (
              <>
                <h3 className="work-title">Waiting for your decision</h3>
                <ul className="plain-list" aria-label="Changes that wait for your decision">
                  {m.toDecide.map((change) => (
                    <li key={change.id}>
                      <ChangeLine change={change} withPerson />
                      <div className="actions">
                        <button
                          type="button"
                          className="button button-small"
                          disabled={busy}
                          aria-label={`Approve: ${change.what}, for ${change.person}`}
                          onClick={(event) => decide(event, change, true)}
                        >
                          Approve
                        </button>
                        <button
                          type="button"
                          className="button button-light button-small"
                          disabled={busy}
                          aria-label={`Refuse: ${change.what}, for ${change.person}`}
                          onClick={(event) => decide(event, change, false)}
                        >
                          Refuse
                        </button>
                      </div>
                    </li>
                  ))}
                </ul>
              </>
            )}
            <PersonView
              page={m.page}
              privateData={{ state: 'ready', data: m.privateData }}
              pay={{ state: 'ready', data: m.pay }}
              daysAway={{ state: 'ready', data: m.daysAway }}
            />
            {m.team && (
              <>
                <h3 className="work-title">Days away in {m.team.name}</h3>
                {m.team.away.length === 0 ? (
                  <p className="empty">Nobody you lead is away from today on.</p>
                ) : (
                  <ul className="plain-list" aria-label={`Days away in ${m.team.name}`}>
                    {m.team.away.map((away) => (
                      <li key={away.id} className="long-words">
                        <strong>{away.name}</strong>, {weekday(away.day)}: {away.reason}
                      </li>
                    ))}
                  </ul>
                )}
              </>
            )}
          </>
        )}
      </Answer>
    </section>
  );
}
