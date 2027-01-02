import { useState, type FormEvent } from 'react';
import { api, type DaysAwayPage } from '../../shared/api';
import { Paged } from '../../shared/Pager';
import { Answer, useLoaded } from '../../shared/useLoaded';
import { useWork } from '../../shared/useWork';
import { weekday } from '../../shared/words';
import { isSecondClick } from '../secondClick';

/**
 * Days away: who is not at work on which day, such as someone who is sick. Someone who is away is
 * never chosen for an installation that day, and leaves the ones they were on.
 */
export function DaysAway({ today, onChanged }: { today?: string; onChanged?: () => void }) {
  const [page, again, show] = useLoaded(() => api.daysAway());
  const [done, setDone] = useState<string | null>(null);
  const { busy, error, run } = useWork();

  function save(work: () => Promise<DaysAwayPage>, said: string): Promise<boolean> {
    setDone(null);
    return run(async () => {
      show(await work());
      setDone(said);
      onChanged?.();
    });
  }

  return (
    <section className="card" aria-labelledby="days-away">
      <div className="card-top">
        <h2 id="days-away">Days away</h2>
        <button type="button" className="button button-light button-small" onClick={again}>
          Look again
        </button>
      </div>
      <p className="quiet">
        Enter a day when someone can't come to work. They are then not chosen for an installation that day. If they
        were on one, they leave it, and the installation manager sends someone else.
      </p>
      {done && (
        <p role="status" className="done-note">
          {done}
        </p>
      )}
      {error && (
        <p className="form-error" role="alert">
          {error}
        </p>
      )}
      <Answer loaded={page} again={again} loading="Loading the days away…">
        {(p) => (
          <>
            {p.away.length === 0 ? (
              <p className="empty">Nobody is away from today on.</p>
            ) : (
              <Paged rows={p.away} label="Pages of the days away">
                {(shown) => (
                  <div className="table-wrap">
                    <table className="stack" aria-label="Days away">
                      <thead>
                        <tr>
                          <th scope="col">Who</th>
                          <th scope="col">Day</th>
                          <th scope="col">Why</th>
                          {p.youMayEnter && <th scope="col">Take back</th>}
                        </tr>
                      </thead>
                      <tbody>
                        {shown.map((away) => (
                          <tr key={away.id}>
                            <th scope="row">{away.name}</th>
                            <td data-label="Day">{weekday(away.day)}</td>
                            <td data-label="Why" className="long-words">
                              {away.reason}
                            </td>
                            {p.youMayEnter && (
                              <td data-label="Take back">
                                <button
                                  type="button"
                                  className="button button-light button-small"
                                  disabled={busy}
                                  aria-label={`Take back the day away of ${away.name} on ${weekday(away.day)}`}
                                  onClick={(event) => {
                                    if (isSecondClick(event)) return;
                                    void save(() => api.removeDayAway(away.id), `${away.name} is not away on ${weekday(away.day)} any more.`);
                                  }}
                                >
                                  Entered by mistake
                                </button>
                              </td>
                            )}
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                )}
              </Paged>
            )}
            {p.youMayEnter ? (
              <Enter
                people={p.people}
                today={today}
                busy={busy}
                onEnter={(personId, day, reason, name) =>
                  save(() => api.enterDayAway(personId, day, reason), `${name} is away on ${weekday(day)}.`)
                }
              />
            ) : (
              <p className="quiet">Employee services, and the installation manager for the crews, enter a day away.</p>
            )}
          </>
        )}
      </Answer>
    </section>
  );
}

function Enter({
  people,
  today,
  busy,
  onEnter,
}: {
  people: DaysAwayPage['people'];
  today?: string;
  busy: boolean;
  onEnter: (personId: number, day: string, reason: string, name: string) => Promise<boolean>;
}) {
  const [person, setPerson] = useState('');
  const [day, setDay] = useState('');
  const [reason, setReason] = useState('');
  const [wrong, setWrong] = useState<string | null>(null);

  async function send(event: FormEvent) {
    event.preventDefault();
    const who = people.find((p) => String(p.id) === person);
    if (!who) return setWrong('Choose who is away.');
    if (!/^\d{4}-\d{2}-\d{2}$/.test(day)) return setWrong('Choose the day.');
    if (reason.trim() === '') return setWrong('Write a reason, such as "Sick".');
    setWrong(null);
    if (await onEnter(who.id, day, reason, who.name)) {
      setPerson('');
      setReason('');
    }
  }

  return (
    <form className="plain-form work-form" onSubmit={send} noValidate aria-label="Enter a day away">
      <h3 className="work-title">Enter a day away</h3>
      <div className="form-row">
        <label>
          Who is away?
          <select value={person} onChange={(e) => setPerson(e.target.value)}>
            <option value="">Choose…</option>
            {people.map((p) => (
              <option key={p.id} value={p.id}>
                {p.name}
                {p.crew ? `, ${p.crew}` : ''}
              </option>
            ))}
          </select>
        </label>
        <label>
          Which day?
          <input type="date" value={day} min={today} onChange={(e) => setDay(e.target.value)} />
        </label>
        <label>
          Why?
          <input type="text" value={reason} maxLength={100} onChange={(e) => setReason(e.target.value)} />
        </label>
      </div>
      {wrong && (
        <p className="form-error" role="alert">
          {wrong}
        </p>
      )}
      <div className="actions">
        <button type="submit" className="button" disabled={busy}>
          {busy ? 'Saving…' : 'Enter the day away'}
        </button>
        <button type="button" className="button button-light" disabled={busy} onClick={() => setReason('Sick')}>
          Fill in "Sick"
        </button>
      </div>
    </form>
  );
}
