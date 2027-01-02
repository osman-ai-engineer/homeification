import { useState, type FormEvent, type Ref } from 'react';
import type { Candidate, ProjectPerson } from './api';
import { weekday } from './words';

/**
 * Choosing who installs: an installation specialist, who runs the installation, and one more
 * installer. Someone who is away that day, or in another home, is shown and can't be chosen.
 */
export function TeamChooser({
  customer,
  day,
  team,
  candidates,
  busy,
  onChoose,
  ref,
}: {
  customer: string;
  day: string;
  team: ProjectPerson[];
  candidates: Candidate[];
  busy: boolean;
  onChoose: (installationSpecialistId: number, installerId: number) => void;
  ref?: Ref<HTMLFormElement>;
}) {
  const now = (role: string) => {
    const person = team.find((p) => p.role === role);
    return person && candidates.some((c) => c.id === person.id && c.free) ? String(person.id) : '';
  };
  const [specialist, setSpecialist] = useState(now('Installation specialist'));
  const [installer, setInstaller] = useState(now('Installer'));
  const [error, setError] = useState<string | null>(null);

  function send(event: FormEvent) {
    event.preventDefault();
    if (specialist === '' || installer === '') {
      setError('Choose an installation specialist, and one more installer.');
      return;
    }
    if (specialist === installer) {
      setError('Choose two different people.');
      return;
    }
    setError(null);
    onChoose(Number(specialist), Number(installer));
  }

  const free = candidates.filter((c) => c.free).length;
  return (
    <form ref={ref} className="plain-form work-form" onSubmit={send} noValidate aria-label={`The team for ${customer}`}>
      <h4>Choose the team for {weekday(day)}</h4>
      <p className="quiet">
        An installation specialist runs the installation, and one more installer goes along. {free} of {candidates.length}{' '}
        people are free that day. Someone who is away, or in another home that day, can't be chosen. Each name says
        how full that person's week is.
      </p>
      <div className="form-row">
        <label>
          Installation specialist
          <select value={specialist} onChange={(e) => setSpecialist(e.target.value)}>
            <option value="">Choose…</option>
            {candidates
              .filter((c) => c.role === 'Installation specialist')
              .map((c) => (
                <Choice key={c.id} candidate={c} />
              ))}
          </select>
        </label>
        <label>
          One more installer
          <select value={installer} onChange={(e) => setInstaller(e.target.value)}>
            <option value="">Choose…</option>
            {candidates
              .filter((c) => String(c.id) !== specialist)
              .map((c) => (
                <Choice key={c.id} candidate={c} />
              ))}
          </select>
        </label>
      </div>
      {error && (
        <p className="form-error" role="alert">
          {error}
        </p>
      )}
      <div className="actions">
        <button type="submit" className="button" disabled={busy}>
          {busy ? 'Saving…' : team.length >= 2 ? 'Change the team' : 'Choose this team'}
        </button>
      </div>
    </form>
  );
}

function week(homes: number) {
  if (homes === 0) return 'no other home that week';
  return homes === 1 ? '1 other home that week' : `${homes} other homes that week`;
}

function Choice({ candidate: c }: { candidate: Candidate }) {
  return (
    <option value={c.id} disabled={!c.free}>
      {c.name}, {c.crew}
      {c.leads ? ' (leads it)' : ''}
      {c.free ? ` · ${week(c.thatWeek)}` : `. ${c.whyNot ?? 'Not free'}`}
    </option>
  );
}
