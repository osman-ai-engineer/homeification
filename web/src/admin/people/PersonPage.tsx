import { useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { api, type PersonPage as Page, type ProposeChange } from '../../shared/api';
import { Answer, useLoaded } from '../../shared/useLoaded';
import { useWork } from '../../shared/useWork';
import { centsOf } from '../../shared/words';
import { PersonView } from './PersonView';

/**
 * One person. Everyone in the company sees the name, the roles and the work email. People also sees
 * the private details, People and Finance the pay, and whoever keeps the roles or the pay proposes a
 * change here. The backend decides each part again: a part this reader may not see is never asked for.
 */
export function PersonPage({ personId, portalKey }: { personId: string; portalKey: string }) {
  const [page, again, show] = useLoaded(() => api.person(personId), [personId]);
  const [said, setSaid] = useState<string | null>(null);

  return (
    <section className="card" aria-labelledby="person-name">
      <p>
        <Link className="back-link" to={`/portal/${portalKey}/who-is-who`}>
          Back to Who is who
        </Link>
      </p>
      {said && (
        <p role="status" className="done-note">
          {said}
        </p>
      )}
      <Answer loaded={page} again={again} loading="Loading this person…">
        {(p) => (
          <>
            <Parts page={p} />
            {(p.may.changeRoles || p.may.changePay) && (
              <Propose
                page={p}
                onTry={() => setSaid(null)}
                onProposed={(after) => {
                  show(after);
                  setSaid('Proposed. Nothing changes until someone else approves it.');
                }}
              />
            )}
          </>
        )}
      </Answer>
    </section>
  );
}

function notAsked(): Promise<never> {
  return Promise.reject(new Error("Not asked for"));
}

/** Asks for each private part only when the page says this reader may see it. */
function Parts({ page }: { page: Page }) {
  const [privateData] = useLoaded(() => (page.may.privateData ? api.personPrivate(page.id) : notAsked()), [page.id]);
  const [pay] = useLoaded(() => (page.may.pay ? api.personPay(page.id) : notAsked()), [page.id, page.roles.length]);
  const [daysAway] = useLoaded(() => (page.may.daysAway ? api.personDaysAway(page.id) : notAsked()), [page.id]);
  return (
    <PersonView
      page={page}
      privateData={page.may.privateData ? privateData : undefined}
      pay={page.may.pay ? pay : undefined}
      daysAway={page.may.daysAway ? daysAway : undefined}
    />
  );
}

/** Proposing a role, a promotion, the end of a role or a raise. A second person decides it. */
function Propose({ page, onTry, onProposed }: { page: Page; onTry: () => void; onProposed: (after: Page) => void }) {
  const current = page.roles.filter((step) => step.now);
  const [what, setWhat] = useState('');
  const [role, setRole] = useState('');
  const [type, setType] = useState('Full-time');
  const [pay, setPay] = useState('');
  const [hours, setHours] = useState('40');
  const [toDay, setToDay] = useState('');
  const [why, setWhy] = useState('');
  const [wrong, setWrong] = useState<string | null>(null);
  const { busy, error, run } = useWork();

  async function send(event: FormEvent) {
    event.preventDefault();
    onTry();
    const [kind, number] = what.split(':');
    let change: ProposeChange;
    if (kind === 'role') {
      if (role === '') return setWrong('Choose the role.');
      change = { kind: 'Role', personId: page.id, roleId: Number(role), why };
    } else if (kind === 'promotion') {
      change = { kind: 'Promotion', personId: page.id, assignmentId: Number(number), why };
    } else if (kind === 'end') {
      change = { kind: 'End of a role', personId: page.id, assignmentId: Number(number), why };
    } else if (kind === 'raise') {
      const cents = centsOf(pay);
      if (cents === null || cents === 0) return setWrong('Write the pay for an hour, in dollars, such as 28 or 28.50.');
      if (!/^\d{1,2}$/.test(hours.trim())) return setWrong('Write the hours a week, from 1 to 60.');
      if (type === 'Contract' && toDay === '') return setWrong('A contract always has an end date. Choose the day it ends.');
      change = {
        kind: 'Raise',
        personId: page.id,
        employmentType: type,
        hourlyPayCents: cents,
        hoursAWeek: Number(hours),
        toDay: type === 'Contract' ? toDay : undefined,
        why,
      };
    } else {
      return setWrong('Choose what changes.');
    }
    if (why.trim() === '') return setWrong('Write why, in a sentence. Whoever decides reads it.');
    setWrong(null);
    const done = await run(async () => onProposed(await api.proposeChange(change)));
    if (done) {
      setWhat('');
      setRole('');
      setPay('');
      setWhy('');
    }
  }

  const kind = what.split(':')[0];
  return (
    <form className="plain-form work-form" onSubmit={send} noValidate aria-label="Propose a change">
      <h3 className="work-title">Propose a change</h3>
      <p className="quiet">Nobody approves their own work: you propose the change, and someone else decides it.</p>
      <label>
        What changes?
        <select value={what} onChange={(e) => setWhat(e.target.value)}>
          <option value="">Choose…</option>
          {page.may.changeRoles && <option value="role">A new role</option>}
          {page.may.changeRoles &&
            current
              .filter((step) => step.promotedTo)
              .map((step) => (
                <option key={'p' + step.assignmentId} value={`promotion:${step.assignmentId}`}>
                  A promotion: from {step.title} to {step.promotedTo}
                </option>
              ))}
          {page.may.changeRoles &&
            current.map((step) => (
              <option key={'e' + step.assignmentId} value={`end:${step.assignmentId}`}>
                The end of the role {step.title}
              </option>
            ))}
          {page.may.changePay && <option value="raise">A raise, or other hours</option>}
        </select>
      </label>
      {kind === 'role' && (
        <label>
          Which role?
          <select value={role} onChange={(e) => setRole(e.target.value)}>
            <option value="">Choose…</option>
            {page.rolesToGive.map((r) => (
              <option key={r.id} value={r.id}>
                {r.title}, {r.department}
              </option>
            ))}
          </select>
        </label>
      )}
      {kind === 'raise' && (
        <div className="form-row">
          <label>
            Type
            <select value={type} onChange={(e) => setType(e.target.value)}>
              <option>Full-time</option>
              <option>Part-time</option>
              <option>Contract</option>
            </select>
          </label>
          <label>
            Pay for an hour, in dollars
            <input type="text" inputMode="decimal" value={pay} maxLength={10} onChange={(e) => setPay(e.target.value)} />
          </label>
          <label>
            Hours a week
            <input type="text" inputMode="numeric" value={hours} maxLength={2} onChange={(e) => setHours(e.target.value)} />
          </label>
          {type === 'Contract' && (
            <label>
              The contract ends on
              <input type="date" value={toDay} onChange={(e) => setToDay(e.target.value)} />
            </label>
          )}
        </div>
      )}
      <label>
        Why?
        <textarea rows={2} value={why} maxLength={500} onChange={(e) => setWhy(e.target.value)} />
      </label>
      {(wrong ?? error) && (
        <p className="form-error" role="alert">
          {wrong ?? error}
        </p>
      )}
      <div className="actions">
        <button type="submit" className="button" disabled={busy}>
          {busy ? 'Sending…' : 'Propose the change'}
        </button>
      </div>
    </form>
  );
}
