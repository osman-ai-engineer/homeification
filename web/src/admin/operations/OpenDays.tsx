import { useState, type FormEvent, type Ref } from 'react';
import { api, type OpenDay, type Session } from '../../shared/api';
import { Paged } from '../../shared/Pager';
import { Answer, useLoaded } from '../../shared/useLoaded';
import { useFocusSwap } from '../../shared/useFocusSwap';
import { useWork } from '../../shared/useWork';
import { weekday } from '../../shared/words';

export const PLAN_VISITS = 'operations.visits.plan';

/**
 * The open days: how much room Operations has on each working day. A customer can pick only a day
 * and a half of the day that still has room.
 */
export function OpenDaysPage({ session }: { session: Session }) {
  const [days, again, show] = useLoaded(() => api.openDays());
  const mayPlan = session.permissions.includes(PLAN_VISITS);
  const [changing, setChanging] = useState<string | null>(null);
  const [done, setDone] = useState<string | null>(null);
  const { busy, error, setError, run } = useWork();
  const { opened, opener } = useFocusSwap(changing);

  return (
    <section className="card" aria-labelledby="open-days">
      <div className="card-top">
        <h2 id="open-days">Open days</h2>
        <button type="button" className="button button-light button-small" onClick={again}>
          Look again
        </button>
      </div>
      <p className="quiet">
        The working days ahead, and how many installations and visits we have room for. "Room for visits" counts for
        each half of the day: 2 means two in the morning and two in the afternoon.
      </p>
      <p role="status" className={done ? 'done-note' : undefined}>
        {done}
      </p>
      {error && (
        <p className="form-error" role="alert">
          {error}
        </p>
      )}
      <Answer loaded={days} again={again} loading="Loading the open days…">
        {(rows) =>
          rows.length === 0 ? (
            <p className="empty">No day is open yet.</p>
          ) : (
            <Paged rows={rows} label="Pages of the open days">
              {(shown) => (
                <div className="table-wrap">
                  <table className="stack" aria-label="Open days">
                    <thead>
                      <tr>
                        <th scope="col">Day</th>
                        <th scope="col">Room for installations</th>
                        <th scope="col">Installations picked</th>
                        <th scope="col">Room for visits, each half</th>
                        <th scope="col">Booked, morning</th>
                        <th scope="col">Booked, afternoon</th>
                        {mayPlan && <th scope="col">Change</th>}
                      </tr>
                    </thead>
                    <tbody>
                      {shown.map((row) =>
                        changing === row.day ? (
                          <tr key={row.day}>
                            <td colSpan={7}>
                              <DayForm
                                ref={opened}
                                row={row}
                                busy={busy}
                                onProblem={setError}
                                onSave={(installations, visits) => {
                                  setDone(null);
                                  void run(async () => {
                                    show(await api.changeOpenDay(row.day, installations, visits));
                                    setDone(`Saved: ${weekday(row.day)}.`);
                                    setChanging(null);
                                  });
                                }}
                                onCancel={() => {
                                  setChanging(null);
                                  setError(null);
                                }}
                              />
                            </td>
                          </tr>
                        ) : (
                          <tr key={row.day}>
                            <th scope="row">{weekday(row.day)}</th>
                            <td data-label="Installations">{row.installations}</td>
                            <td data-label="Installations picked">{row.installationsTaken ?? 0}</td>
                            <td data-label="Visits, each half">{row.visits}</td>
                            <td data-label="Booked, morning">{row.morningBooked}</td>
                            <td data-label="Booked, afternoon">{row.afternoonBooked}</td>
                            {mayPlan && (
                              <td data-label="Change">
                                <button
                                  type="button"
                                  className="button button-light button-small"
                                  disabled={busy}
                                  ref={opener(row.day)}
                                  aria-label={`Change ${weekday(row.day)}`}
                                  onClick={() => {
                                    setChanging(row.day);
                                    setDone(null);
                                    setError(null);
                                  }}
                                >
                                  Change
                                </button>
                              </td>
                            )}
                          </tr>
                        ),
                      )}
                    </tbody>
                  </table>
                </div>
              )}
            </Paged>
          )
        }
      </Answer>
      {!mayPlan && <p className="quiet">Only the installation manager and the chief operating officer change the open days.</p>}
    </section>
  );
}

function DayForm({
  row,
  busy,
  onSave,
  onProblem,
  onCancel,
  ref,
}: {
  row: OpenDay;
  busy: boolean;
  onSave: (installations: number, visits: number) => void;
  onProblem: (message: string | null) => void;
  onCancel: () => void;
  ref: Ref<HTMLFormElement>;
}) {
  const [installations, setInstallations] = useState(String(row.installations));
  const [visits, setVisits] = useState(String(row.visits));

  function submit(event: FormEvent) {
    event.preventDefault();
    if (!/^\d{1,3}$/.test(installations.trim()) || !/^\d{1,3}$/.test(visits.trim())) {
      onProblem('Type two whole numbers. Type 0 to close the day.');
      return;
    }
    onSave(Number(installations), Number(visits));
  }

  return (
    <form ref={ref} className="plain-form work-form" onSubmit={submit} noValidate aria-label={`Change ${weekday(row.day)}`}>
      <h4>Change {weekday(row.day)}</h4>
      <div className="form-row">
        <label>
          Room for installations
          <input type="text" inputMode="numeric" value={installations} maxLength={3} onChange={(e) => setInstallations(e.target.value)} />
        </label>
        <label>
          Room for visits, in each half of the day
          <input type="text" inputMode="numeric" value={visits} maxLength={3} onChange={(e) => setVisits(e.target.value)} />
        </label>
      </div>
      <div className="actions">
        <button type="submit" className="button button-small" disabled={busy}>
          Save the day
        </button>
        <button type="button" className="button button-light button-small" disabled={busy} onClick={onCancel}>
          Cancel
        </button>
      </div>
    </form>
  );
}
