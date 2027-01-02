import { useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { api, type CalendarInstallation, type InstallationCalendar, type Session } from '../../shared/api';
import { TeamChooser } from '../../shared/TeamChooser';
import { Answer, useLoaded } from '../../shared/useLoaded';
import { useFocusSwap, useFocusWhenLost } from '../../shared/useFocusSwap';
import { useWork } from '../../shared/useWork';
import { weekday } from '../../shared/words';
import { DaysAway } from '../people/DaysAway';

const SEE_DAYS_AWAY = 'people.days-away.see';

/**
 * The installation manager's calendar: each working day's installations and visits, who goes, and
 * who is away. When an installer is sick, the manager sends someone else from here. If nobody is
 * free, the customer picks a new day for free, or gets their money back.
 */
export function CalendarPage({ portalKey, session }: { portalKey: string; session: Session }) {
  const [calendar, again, show] = useLoaded(() => api.calendar());
  const [done, setDone] = useState<string | null>(null);
  const note = useRef<HTMLParagraphElement>(null);
  useFocusWhenLost(done, note);

  function changed(after: InstallationCalendar, said: string) {
    show(after);
    setDone(said);
  }

  return (
    <>
      <section className="card" aria-labelledby="calendar">
        <div className="card-top">
          <h2 id="calendar">Calendar</h2>
          <button type="button" className="button button-light button-small" onClick={again}>
            Look again
          </button>
        </div>
        <p className="quiet">
          The next ten working days. An installation needs an installation specialist and one more installer, both free
          that day.
        </p>
        {done && (
          <p role="status" className="done-note" ref={note}>
            {done}
          </p>
        )}
        <Answer loaded={calendar} again={again} loading="Loading the calendar…">
          {(c) =>
            c.days.map((day) => {
              const empty = day.installations.length === 0 && day.visits.length === 0 && day.away.length === 0;
              return (
                <section key={day.day} className="calendar-day" aria-label={weekday(day.day)}>
                  <h3 className="work-title">
                    {weekday(day.day)}
                    {day.day === c.today && <span className="tag">Today</span>}
                  </h3>
                  {empty && <p className="empty">Nothing is planned.</p>}
                  {day.installations.map((installation) => (
                    <Installation
                      key={installation.requestId}
                      installation={installation}
                      day={day.day}
                      portalKey={portalKey}
                      onTry={() => setDone(null)}
                      onChanged={changed}
                      again={again}
                    />
                  ))}
                  {day.visits.length > 0 && (
                    <ul className="plain-list" aria-label={`Visits on ${weekday(day.day)}`}>
                      {day.visits.map((visit) => (
                        <li key={visit.id}>
                          <strong>Visit, {visit.part.toLowerCase()}:</strong>{' '}
                          <Link to={`/portal/${portalKey}/customers/${visit.customerId}`}>{visit.customer}</Link>.{' '}
                          {visit.whoGoes ? `${visit.whoGoes} goes.` : 'Nobody is chosen yet.'}
                        </li>
                      ))}
                    </ul>
                  )}
                  {day.away.length > 0 && (
                    <p className="away-line">
                      <strong>Away:</strong> {day.away.map((away) => `${away.name} (${away.reason})`).join(', ')}
                    </p>
                  )}
                </section>
              );
            })
          }
        </Answer>
      </section>
      {session.permissions.includes(SEE_DAYS_AWAY) && (
        <DaysAway today={calendar.state === 'ready' ? calendar.data.today : undefined} onChanged={again} />
      )}
    </>
  );
}

function Installation({
  installation: i,
  day,
  portalKey,
  onTry,
  onChanged,
  again,
}: {
  installation: CalendarInstallation;
  day: string;
  portalKey: string;
  onTry: () => void;
  onChanged: (after: InstallationCalendar, said: string) => void;
  again: () => void;
}) {
  const [choosing, setChoosing] = useState(false);
  const [sure, setSure] = useState(false);
  const { busy, error, run } = useWork();
  const team = useFocusSwap(choosing);
  const question = useFocusSwap<HTMLDivElement>(sure);
  const first = i.customer.split(' ')[0];

  return (
    <div className="aside-card">
      <h4>
        Installation: <Link to={`/portal/${portalKey}/customers/${i.customerId}`}>{i.customer}</Link>
        <span className="tag tag-quiet">{i.status}</span>
        {i.needsSomeone && !i.mayMove && <span className="tag tag-late">Needs someone</span>}
      </h4>
      <p className="long-words">{i.address ?? 'No address yet'}</p>
      <p>
        <strong>Who goes:</strong>{' '}
        {i.team.length === 0 ? 'Nobody is chosen yet.' : i.team.map((person) => `${person.name} (${person.role.toLowerCase()})`).join(', ')}
      </p>
      {i.mayMove && (
        <p className="rule-line">
          {first} picks a new day on their own page. {i.moveWhy}.
        </p>
      )}
      {error && (
        <div className="form-error" role="alert">
          <p>{error}</p>
          <button type="button" className="button button-light button-small" onClick={again}>
            Look again
          </button>
        </div>
      )}
      {i.youMayChoose && !choosing && !sure && (
        <div className="actions">
          <button type="button" className="button button-light button-small" ref={team.opener()} onClick={() => setChoosing(true)}>
            {i.team.length >= 2 ? `Change who goes to ${first}` : `Send someone to ${first}`}
          </button>
          {i.youMayTellTheCustomer && (
            <button type="button" className="button button-light button-small" ref={question.opener()} onClick={() => setSure(true)}>
              Nobody is free
            </button>
          )}
        </div>
      )}
      {i.youMayChoose && choosing && (
        <>
          <TeamChooser
            ref={team.opened}
            customer={i.customer}
            day={day}
            team={i.team}
            candidates={i.candidates}
            busy={busy}
            onChoose={(installationSpecialistId, installerId) => {
              onTry();
              void run(async () => {
                onChanged(
                  await api.sendToInstallation(i.requestId, installationSpecialistId, installerId),
                  `The team for ${i.customer} on ${weekday(day)} is chosen.`,
                );
                setChoosing(false);
              });
            }}
          />
          <div className="actions">
            <button type="button" className="button button-light button-small" disabled={busy} onClick={() => setChoosing(false)}>
              Not now
            </button>
          </div>
        </>
      )}
      {sure && (
        <div ref={question.opened} className="confirm" role="group" aria-label={`Nobody is free for ${i.customer}`}>
          <p>
            <strong>
              Is nobody free for {first} on {weekday(day)}?
            </strong>
          </p>
          <p>
            We email {first}. They pick a new day for free on their own page. If no day suits them, they can cancel and
            get back everything they paid.
          </p>
          <div className="actions">
            <button
              type="button"
              className="button button-danger"
              disabled={busy}
              onClick={() => {
                onTry();
                void run(async () => {
                  onChanged(await api.nobodyIsFree(i.requestId), `We emailed ${first}: a new day for free, or their money back.`);
                  setSure(false);
                });
              }}
            >
              {busy ? 'Sending…' : `Yes, tell ${first}`}
            </button>
            <button type="button" className="button button-light" disabled={busy} onClick={() => setSure(false)}>
              Not yet
            </button>
          </div>
        </div>
      )}
    </div>
  );
}
