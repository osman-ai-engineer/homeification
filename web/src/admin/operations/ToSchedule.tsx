import { useState } from 'react';
import { Link } from 'react-router-dom';
import { api, type InstallationToSchedule } from '../../shared/api';
import { TeamChooser } from '../../shared/TeamChooser';
import { Answer, useLoaded } from '../../shared/useLoaded';
import { useWork } from '../../shared/useWork';
import { when, weekday } from '../../shared/words';

/**
 * The installation manager's "Installations to schedule": every installation that waits for its
 * team, the nearest day first. The project specialist scheduled it once the smart devices arrived. A
 * late one that nobody scheduled yet is shown too, and its team can't be chosen before that.
 * The manager sees who is free that day and how full each person's week is, and chooses an
 * installation specialist and one more installer.
 */
export function ToSchedulePage({ portalKey }: { portalKey: string }) {
  const [waiting, again, show] = useLoaded(() => api.installationsToSchedule());
  const [done, setDone] = useState<string | null>(null);

  return (
    <section className="card" aria-labelledby="to-schedule">
      <div className="card-top">
        <h2 id="to-schedule">Installations to schedule</h2>
        <button type="button" className="button button-light button-small" onClick={again}>
          Look again
        </button>
      </div>
      <p className="quiet">
        Each installation here waits for its team: an installation specialist and one more installer, both free that
        day. Choose the team at least two working days before the installation.
      </p>
      {done && (
        <p role="status" className="done-note">
          {done}
        </p>
      )}
      <Answer loaded={waiting} again={again} loading="Loading the installations…">
        {(rows) =>
          rows.length === 0 ? (
            <p className="empty">No installation waits for its team.</p>
          ) : (
            rows.map((row) => (
              <Waiting
                key={row.installation.requestId}
                row={row}
                portalKey={portalKey}
                again={again}
                onTry={() => setDone(null)}
                onChosen={(after, said) => {
                  setDone(said);
                  // The team is saved. When only the new list didn't come, the list itself asks for it again.
                  if (after) show(after);
                  else again();
                }}
              />
            ))
          )
        }
      </Answer>
    </section>
  );
}

function Waiting({
  row,
  portalKey,
  again,
  onTry,
  onChosen,
}: {
  row: InstallationToSchedule;
  portalKey: string;
  again: () => void;
  onTry: () => void;
  onChosen: (after: InstallationToSchedule[] | null, said: string) => void;
}) {
  const { busy, error, run } = useWork();
  const i = row.installation;
  const first = i.customer.split(' ')[0];

  return (
    <div className="aside-card">
      <h3>
        <Link to={`/portal/${portalKey}/customers/${i.customerId}`}>{i.customer}</Link>, {weekday(row.day)}
        {row.late && <span className="tag tag-late">Late</span>}
      </h3>
      <p className="long-words">{i.address ?? 'No address yet'}</p>
      <p>
        {row.askedAt && row.askedBy
          ? `${row.askedBy}, the project specialist, scheduled it on ${when(row.askedAt)}.`
          : 'The project specialist has not scheduled it yet. Its team is chosen after that.'}{' '}
        {i.team.length > 0 && `Still on it: ${i.team.map((person) => `${person.name} (${person.role.toLowerCase()})`).join(', ')}.`}
      </p>
      {row.late && (
        <p className="rule-line">
          The installation is two working days away or less.
          {i.youMayChoose && ` If nobody is free, tell ${first} from the calendar.`}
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
      {i.youMayChoose && (
        <TeamChooser
          customer={i.customer}
          day={row.day}
          team={i.team}
          candidates={i.candidates}
          busy={busy}
          onChoose={(installationSpecialistId, installerId) => {
            onTry();
            void run(async () => {
              await api.sendToInstallation(i.requestId, installationSpecialistId, installerId);
              const after = await api.installationsToSchedule().catch(() => null);
              onChosen(after, `The team for ${i.customer} on ${weekday(row.day)} is chosen. The request is "Ready to install".`);
            });
          }}
        />
      )}
    </div>
  );
}
