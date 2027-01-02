import { useState, type FormEvent } from 'react';
import { api, type Incident } from '../../shared/api';
import { Paged } from '../../shared/Pager';
import { Answer, useLoaded } from '../../shared/useLoaded';
import { useWork } from '../../shared/useWork';
import { when } from '../../shared/words';

/** Security incidents: what happened, when, and what we did. An incident is closed with what we did. */
export function Incidents() {
  const [incidents, again, show] = useLoaded(() => api.incidents());
  const [said, setSaid] = useState<string | null>(null);

  function changed(after: Incident[], words: string) {
    show(after);
    setSaid(words);
  }

  return (
    <section className="card" aria-labelledby="incidents">
      <div className="card-top">
        <h2 id="incidents">Incidents</h2>
        <button type="button" className="button button-light button-small" onClick={again}>
          Look again
        </button>
      </div>
      <p className="quiet">Something that went wrong with security, such as a lost laptop or an email that asked for a password.</p>
      {said && (
        <p role="status" className="done-note">
          {said}
        </p>
      )}
      <Answer loaded={incidents} again={again} loading="Loading the incidents…">
        {(list) => (
          <>
            {list.length === 0 ? (
              <p className="empty">No incident is written down.</p>
            ) : (
              <Paged rows={list} label="Pages of the incidents">
                {(shown) => (
                  <ul className="plain-list" aria-label="Incidents">
                    {shown.map((incident) => (
                      <li key={incident.id}>
                        <One incident={incident} onTry={() => setSaid(null)} onClosed={(after) => changed(after, 'The incident is closed.')} />
                      </li>
                    ))}
                  </ul>
                )}
              </Paged>
            )}
            <Enter shown={list.length} onTry={() => setSaid(null)} onEntered={(after) => changed(after, 'The incident is entered.')} />
          </>
        )}
      </Answer>
    </section>
  );
}

function One({ incident, onTry, onClosed }: { incident: Incident; onTry: () => void; onClosed: (after: Incident[]) => void }) {
  // What was written when it was entered is the start of what we did.
  const [did, setDid] = useState(incident.whatWeDid ?? '');
  const [wrong, setWrong] = useState<string | null>(null);
  const { busy, error, run } = useWork();
  const open = incident.closedAt === null;

  async function close(event: FormEvent) {
    event.preventDefault();
    onTry();
    if (did.trim() === '') return setWrong('Write what we did, then close the incident.');
    setWrong(null);
    await run(async () => onClosed(await api.closeIncident(incident.id, did)));
  }

  return (
    <>
      <span className={open ? 'tag tag-late' : 'tag'}>{open ? 'Open' : 'Closed'}</span>{' '}
      <strong className="long-words">{incident.whatHappened}</strong>{' '}
      <span className="by">
        Happened {when(incident.happenedAt)}. Entered by {incident.enteredBy}, {when(incident.enteredAt)}.
        {!open && incident.closedAt && ` Closed by ${incident.closedBy ?? 'someone'}, ${when(incident.closedAt)}.`}
      </span>
      {!open && incident.whatWeDid && <p className="long-words">What we did: {incident.whatWeDid}</p>}
      {open && (
        <form className="plain-form" onSubmit={close} noValidate aria-label={`Close the incident: ${incident.whatHappened}`}>
          <label>
            What we did
            <textarea rows={2} value={did} maxLength={2000} onChange={(e) => setDid(e.target.value)} />
          </label>
          {(wrong ?? error) && (
            <p className="form-error" role="alert">
              {wrong ?? error}
            </p>
          )}
          <div className="actions">
            <button type="submit" className="button button-small" disabled={busy}>
              {busy ? 'Closing…' : 'Close the incident'}
            </button>
          </div>
        </form>
      )}
    </>
  );
}

function Enter({ shown, onTry, onEntered }: { shown: number; onTry: () => void; onEntered: (after: Incident[]) => void }) {
  const [what, setWhat] = useState('');
  const [at, setAt] = useState('');
  const [did, setDid] = useState('');
  const [wrong, setWrong] = useState<string | null>(null);
  const { busy, error, run } = useWork();

  async function send(event: FormEvent) {
    event.preventDefault();
    // The form is empty once an incident is entered, so a double click ends here. The note stays.
    if (what.trim() === '') return setWrong('Write what happened.');
    onTry();
    setWrong(null);
    const done = await run(async () => onEntered(await api.enterIncident(what, at, did, shown)));
    if (done) {
      setWhat('');
      setAt('');
      setDid('');
    }
  }

  return (
    <form className="plain-form work-form" onSubmit={send} noValidate aria-label="Enter an incident">
      <h3 className="work-title">Enter an incident</h3>
      <label>
        What happened?
        <textarea rows={2} value={what} maxLength={2000} onChange={(e) => setWhat(e.target.value)} />
      </label>
      <div className="form-row">
        <label>
          When? Leave empty for now.
          <input type="datetime-local" value={at} onChange={(e) => setAt(e.target.value)} />
        </label>
        <label>
          What we did so far, if anything
          <input type="text" value={did} maxLength={2000} onChange={(e) => setDid(e.target.value)} />
        </label>
      </div>
      {(wrong ?? error) && (
        <p className="form-error" role="alert">
          {wrong ?? error}
        </p>
      )}
      <div className="actions">
        <button type="submit" className="button" disabled={busy}>
          {busy ? 'Saving…' : 'Enter the incident'}
        </button>
      </div>
    </form>
  );
}
