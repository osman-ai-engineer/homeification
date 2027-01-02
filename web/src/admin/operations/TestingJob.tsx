import { useState, type FormEvent, type ReactNode } from 'react';
import type { Fix, FixOutcome, JobView, TestAnswer, TestingOnRecord } from '../../shared/api';
import { Rounds } from '../../customer/TestingPart';
import { ExtrasList, PiecesByRoom } from '../../shared/InstallationViews';
import { clock, day, dollars, when, weekday } from '../../shared/words';

export type Act = (action: string, said: string, more?: Record<string, unknown>) => Promise<boolean>;

/** A fix in one line: why, when we go back and who goes, or what we did. */
export function FixList({ fixes, label = 'Fixes' }: { fixes: Fix[]; label?: string }) {
  return (
    <ul className="plain-list" aria-label={label}>
      {fixes.map((fix) => (
        <li key={fix.id} className="long-words">
          <strong>To fix:</strong> {fix.why}{' '}
          {fix.doneAt ? (
            <>
              <strong>{fix.outcome === 'Took it out' ? 'Taken out' : fix.outcome},</strong> on {when(fix.doneAt)}: {fix.whatWeDid}{' '}
              It cost the customer nothing. <span className="by">{fix.doneBy}</span>
            </>
          ) : fix.day ? (
            <>
              <strong>
                {fix.whoGoes} goes back on {weekday(fix.day)}
                {fix.time && `, at ${clock(fix.time)}`}.
              </strong>
            </>
          ) : (
            <span className="tag tag-late">No time planned yet</span>
          )}
        </li>
      ))}
    </ul>
  );
}

/** The signed list and the last payment, as our people read them. */
export function SignedAndPaid({ testing, name }: { testing: TestingOnRecord; name: string }) {
  const { signed, money } = testing;
  if (!signed) return null;
  return (
    <dl className="facts">
      <div>
        <dt>Signed</dt>
        <dd>
          {name} signed the list on {when(signed.signedAt)}
          {signed.signedName && !signed.signatureImage && `, by typing their name: ${signed.signedName}`}.
          {signed.signatureImage && <img className="signature-image" src={signed.signatureImage} alt={`The signature ${name} drew under the list`} />}
        </dd>
      </div>
      <div>
        <dt>Free help until</dt>
        <dd>{day(signed.freeHelpUntil)}</dd>
      </div>
      <div>
        <dt>Warranty until</dt>
        <dd>{day(signed.warrantyUntil)}</dd>
      </div>
      {money && (
        <div>
          <dt>Last payment</dt>
          <dd>
            {dollars(money.lastPaymentCents)}: {dollars(money.paidCents)} paid, {dollars(money.openCents)} open
            {money.openCents > 0 && (
                  <>
                    {' '}
                    <span className="tag tag-late">Open</span>
                  </>
                )}
            {money.plan && (
              <>
                <br />
                Paid in {money.plan.parts.length} parts, agreed by {money.plan.agreedBy} on {when(money.plan.agreedAt)}.
              </>
            )}
          </dd>
        </div>
      )}
    </dl>
  );
}

/**
 * The job from "Testing" on: the customer's list with every round, the call, the answers typed with
 * the customer on the phone, and the fix: planned, then done.
 */
export function TestingJob({ job, busy, act, said }: { job: JobView; busy: boolean; act: Act; said: ReactNode }) {
  const testing = job.testing!;
  const first = job.customer.split(' ')[0];
  const can = (action: string) => job.actions.includes(action as never);
  const open = testing.fixes.filter((fix) => fix.doneAt === null);
  const pieces = job.rooms.flatMap((room) => room.installed).filter((piece) => piece.removedAt === null);
  // After the home is finished, Customer Service hands a problem over from a ticket: the warranty covers it.
  const fromTicket = job.status === 'Finished' && open.length > 0;

  return (
    <>
      <div className="card">
        <h3>{fromTicket ? 'Something to fix, under warranty' : job.status === 'Finished' ? `${first} signed the list` : job.status === 'Something to fix' ? 'Something to fix' : `${first} is testing`}</h3>
        {job.toDo && (
          <p>
            <strong>What is due:</strong> {job.toDo}
          </p>
        )}
        {said}
        {fromTicket && (
          <p className="rule-line">
            Customer Service handed this over from a ticket. Call {first}, plan a time, and go back. A smart device that stopped
            working within 12 months is replaced for free.
          </p>
        )}
        {testing.rounds.length === 0 ? (
          <>
            <p>{first} has this list of things to try, and hasn't sent it yet:</p>
            <ol>
              {testing.lines.map((line) => (
                <li key={line.wantId} className="long-words">
                  {line.what}. To try it: {line.howToTry}
                </li>
              ))}
            </ol>
          </>
        ) : (
          <Rounds lines={testing.lines} rounds={testing.rounds} label="The test list, round by round" />
        )}
        {testing.fixes.length > 0 && <FixList fixes={testing.fixes} />}
        <SignedAndPaid testing={testing} name={first} />
        {job.status !== 'Finished' && (
          <p className="quiet">
            {first} signs and pays on their own page, and only when every answer is Yes. A fix costs {first} nothing.
          </p>
        )}
      </div>

      {can('call') && (
        <div className="card">
          <h3>Call {first}</h3>
          <p>
            <a href={`tel:${job.phone}`}>{job.phone}</a>
          </p>
          <CallForm first={first} fixing={job.status === 'Something to fix' || fromTicket} busy={busy} act={act} />
          {can('answers') && <AnswersTogether key={testing.rounds.length} job={job} first={first} busy={busy} act={act} />}
        </div>
      )}

      {/* A form starts again when its own work is saved. Saving a call never empties a plan that is half typed. */}
      {can('plan-fix') &&
        open.map((fix) => <PlanFix key={`${fix.id}:${fix.day}:${fix.time}:${fix.whoGoesId}`} job={job} fix={fix} first={first} busy={busy} act={act} />)}
      {can('do-fix') &&
        open
          .filter((fix) => fix.day !== null)
          .map((fix) => <DoFix key={`${fix.id}:${pieces.map((piece) => piece.id).join()}`} job={job} fix={fix} first={first} busy={busy} act={act} />)}

      <div className="card">
        <details>
          <summary>
            <strong>What is in the home, room by room</strong>
          </summary>
          {job.extras.length > 0 && <ExtrasList extras={job.extras} name={first} />}
          <PiecesByRoom pieces={pieces} label="Installed smart devices, room by room" />
        </details>
      </div>
    </>
  );
}

function CallForm({ first, fixing, busy, act }: { first: string; fixing: boolean; busy: boolean; act: Act }) {
  const [answered, setAnswered] = useState<boolean | null>(null);
  const [about, setAbout] = useState('');
  const [wrong, setWrong] = useState<string | null>(null);

  async function send(event: FormEvent) {
    event.preventDefault();
    if (answered === null) return setWrong(`Choose: ${first} answered, or didn't.`);
    if (answered && about.trim() === '') return setWrong(`Write what ${first} said.`);
    setWrong(null);
    if (await act('call', 'The call is saved on the record.', { answered, about })) {
      setAnswered(null);
      setAbout('');
    }
  }
  return (
    <form className="plain-form work-form" onSubmit={send} noValidate aria-label="Save a call">
      <h4>Save a call</h4>
      <p className="quiet">
        {fixing
          ? `Ask ${first} what happens, and agree on a time to come back. Then plan the fix below.`
          : `Ask ${first} how the list is going. If they like, go through it together on the phone.`}
      </p>
      <fieldset>
        <legend>Did {first} answer?</legend>
        <label className="choice">
          <input type="radio" name="call-answered" checked={answered === true} onChange={() => setAnswered(true)} />
          Yes
        </label>
        <label className="choice">
          <input type="radio" name="call-answered" checked={answered === false} onChange={() => setAnswered(false)} />
          No answer
        </label>
      </fieldset>
      <label>
        What {first} said
        <textarea rows={2} maxLength={1000} value={about} onChange={(e) => setAbout(e.target.value)} />
      </label>
      {wrong && (
        <p className="form-error" role="alert">
          {wrong}
        </p>
      )}
      <div className="actions">
        <button type="submit" className="button" disabled={busy}>
          Save the call
        </button>
      </div>
    </form>
  );
}

/** "We offer to go through it with her": the answers, typed with the customer on the phone. */
function AnswersTogether({ job, first, busy, act }: { job: JobView; first: string; busy: boolean; act: Act }) {
  const [draft, setDraft] = useState<Record<number, { works: boolean | null; comment: string }>>({});
  const [wrong, setWrong] = useState<string | null>(null);
  const lines = job.testing!.lines.filter((line) => !line.takenOut);

  function send(event: FormEvent) {
    event.preventDefault();
    const answers: TestAnswer[] = [];
    for (const line of lines) {
      const said = draft[line.wantId];
      if (!said || said.works === null) return setWrong(`Choose Yes or No for every line. This one has no answer yet: "${line.what}".`);
      if (!said.works && said.comment.trim() === '') return setWrong(`Write in ${first}'s own words what doesn't work: "${line.what}".`);
      answers.push({ wantId: line.wantId, works: said.works, comment: said.works ? null : said.comment.trim() });
    }
    setWrong(null);
    void act('answers', `The answers are saved, marked as entered with ${first} on the phone. ${first} still signs and pays on their own page.`, { answers });
  }

  return (
    <details className="job-more">
      <summary>Go through the list with {first} on the phone</summary>
      <form className="plain-form test-list" onSubmit={send} noValidate aria-label="The list, with the customer on the phone">
        <p className="quiet">
          Only with {first} on the phone. Type what {first} says, never what you think. The record shows that you
          entered the answers. {first} still signs and pays on their own page.
        </p>
        {lines.map((line, index) => {
          const said = draft[line.wantId] ?? { works: null, comment: '' };
          const set = (works: boolean | null, comment: string) => setDraft((old) => ({ ...old, [line.wantId]: { works, comment } }));
          return (
            <fieldset className="test-line" key={line.wantId}>
              <legend>
                {index + 1}. {line.what}
              </legend>
              <p className="hint long-words">To try it: {line.howToTry}</p>
              <div className="times">
                <label className="choice">
                  <input type="radio" name={`with-${line.wantId}`} checked={said.works === true} onChange={() => set(true, said.comment)} />
                  Yes, it works
                </label>
                <label className="choice">
                  <input type="radio" name={`with-${line.wantId}`} checked={said.works === false} onChange={() => set(false, said.comment)} />
                  No, it doesn't
                </label>
              </div>
              {said.works === false && (
                <label>
                  What doesn't work, in {first}'s own words
                  <textarea rows={2} maxLength={2000} value={said.comment} onChange={(e) => set(false, e.target.value)} />
                </label>
              )}
            </fieldset>
          );
        })}
        {wrong && (
          <p className="form-error" role="alert">
            {wrong}
          </p>
        )}
        <div className="actions">
          <button type="submit" className="button button-light" disabled={busy}>
            Save {first}'s answers
          </button>
        </div>
      </form>
    </details>
  );
}

/** A time to go back: the day, the time and who goes. It is agreed with the customer on the phone first. */
function PlanFix({ job, fix, first, busy, act }: { job: JobView; fix: Fix; first: string; busy: boolean; act: Act }) {
  const [day, setDay] = useState(fix.day ?? '');
  const [time, setTime] = useState(fix.time ?? '');
  const [who, setWho] = useState(fix.whoGoesId ? String(fix.whoGoesId) : '');
  const [wrong, setWrong] = useState<string | null>(null);

  function send(event: FormEvent) {
    event.preventDefault();
    if (day === '') return setWrong('Choose the day you go back.');
    if (time === '') return setWrong('Type the time you go back, such as 5:30 pm.');
    if (who === '') return setWrong("Choose who goes: someone of this job's team.");
    setWrong(null);
    // The plan as it is already: there is nothing to save, and nothing to email.
    if (day === fix.day && time === fix.time && Number(who) === fix.whoGoesId) return;
    void act('plan-fix', `The fix is planned. We emailed ${first} the day and the time.`, { fixId: fix.id, day, time, whoGoesId: Number(who) });
  }
  return (
    <div className="card">
      <form className="plain-form" onSubmit={send} noValidate aria-label="Plan the fix">
        <h3>{fix.day ? 'Plan the fix again' : 'Plan the fix'}</h3>
        <p className="long-words">
          <strong>To fix:</strong> {fix.why}
        </p>
        <p className="quiet">First call {first}, and agree on the time. A fix costs {first} nothing.</p>
        <div className="form-row">
          <label>
            Day
            <input type="date" value={day} onChange={(e) => setDay(e.target.value)} />
          </label>
          <label>
            Time
            <input type="time" value={time} onChange={(e) => setTime(e.target.value)} />
          </label>
          <label>
            Who goes
            <select value={who} onChange={(e) => setWho(e.target.value)}>
              <option value="">Choose…</option>
              {job.team.map((person) => (
                <option key={person.id} value={person.id}>
                  {person.name}
                </option>
              ))}
            </select>
          </label>
        </div>
        {wrong && (
          <p className="form-error" role="alert">
            {wrong}
          </p>
        )}
        <div className="actions">
          <button type="submit" className={fix.day ? 'button button-light' : 'button'} disabled={busy}>
            {fix.day ? 'Change the plan' : 'Plan the fix'}
          </button>
        </div>
      </form>
    </div>
  );
}

const OUTCOMES: { outcome: FixOutcome; label: string }[] = [
  { outcome: 'Fixed', label: 'We fixed it' },
  { outcome: 'Replaced a smart device', label: 'A smart device was broken: we brought a new one, for free' },
  { outcome: 'Took it out', label: "We can't make it work: we took it out, and its price comes off the last payment" },
];

/** What we did in the home. When every fix is done, the customer tries the list again. */
function DoFix({ job, fix, first, busy, act }: { job: JobView; fix: Fix; first: string; busy: boolean; act: Act }) {
  const [whatWeDid, setWhatWeDid] = useState('');
  const [outcome, setOutcome] = useState<FixOutcome | ''>('');
  const [pieceId, setPieceId] = useState('');
  const [gone, setGone] = useState<number[]>([]);
  const [wrong, setWrong] = useState<string | null>(null);
  const pieces = job.rooms.flatMap((room) => room.installed).filter((piece) => piece.removedAt === null);
  // Once the list is signed and paid, nothing comes off the last payment anymore: we fix it, or replace the smart device.
  const signed = job.status === 'Finished';
  const name = (piece: (typeof pieces)[number]) => `${piece.room}: ${piece.howMany} x ${piece.piece} (${piece.controls})`;

  function send(event: FormEvent) {
    event.preventDefault();
    if (whatWeDid.trim() === '') return setWrong(`Write what you did. ${first} reads it.`);
    if (outcome === '') return setWrong(signed ? 'Choose what you did: fixed it, or replaced a smart device.' : 'Choose what you did: fixed it, replaced a smart device, or took it out.');
    if (outcome === 'Replaced a smart device' && pieceId === '') return setWrong('Choose the smart device you replaced.');
    if (outcome === 'Took it out' && gone.length === 0) return setWrong('Tick the smart devices you took out.');
    setWrong(null);
    void act('do-fix', `Saved. It cost ${first} nothing.`, {
      fixId: fix.id,
      whatWeDid,
      outcome,
      pieceId: outcome === 'Replaced a smart device' ? Number(pieceId) : null,
      pieceIds: outcome === 'Took it out' ? gone : null,
    });
  }
  return (
    <div className="card">
      <form className="plain-form" onSubmit={send} noValidate aria-label="What we did">
        <h3>In the home: what we did</h3>
        <p className="long-words">
          <strong>To fix:</strong> {fix.why}
        </p>
        <label>
          What did you do?
          <span className="hint">{first} reads this, so use plain words.</span>
          <textarea rows={3} maxLength={1000} value={whatWeDid} onChange={(e) => setWhatWeDid(e.target.value)} />
        </label>
        <fieldset>
          <legend>How did it end?</legend>
          {OUTCOMES.filter((each) => !signed || each.outcome !== 'Took it out').map((each) => (
            <label className="choice" key={each.outcome}>
              <input type="radio" name={`outcome-${fix.id}`} checked={outcome === each.outcome} onChange={() => setOutcome(each.outcome)} />
              {each.label}
            </label>
          ))}
        </fieldset>
        {outcome === 'Replaced a smart device' && (
          <label>
            Which smart device was broken?
            <select value={pieceId} onChange={(e) => setPieceId(e.target.value)}>
              <option value="">Choose…</option>
              {pieces.map((piece) => (
                <option key={piece.id} value={piece.id}>
                  {name(piece)}
                </option>
              ))}
            </select>
          </label>
        )}
        {outcome === 'Took it out' && (
          <fieldset>
            <legend>Which smart devices did you take out?</legend>
            <p className="hint">The hub stays. What you tick here comes off {first}'s last payment, and this line of the list no longer needs a Yes.</p>
            {pieces
              .filter((piece) => piece.pieceKey !== 'hub')
              .map((piece) => (
                <label className="choice long-words" key={piece.id}>
                  <input
                    type="checkbox"
                    checked={gone.includes(piece.id)}
                    onChange={(e) => setGone((old) => (e.target.checked ? [...old, piece.id] : old.filter((id) => id !== piece.id)))}
                  />
                  {name(piece)}
                </label>
              ))}
          </fieldset>
        )}
        {wrong && (
          <p className="form-error" role="alert">
            {wrong}
          </p>
        )}
        <div className="actions">
          <button type="submit" className="button" disabled={busy}>
            Save what we did
          </button>
        </div>
      </form>
    </div>
  );
}
