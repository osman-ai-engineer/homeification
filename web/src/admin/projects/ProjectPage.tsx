import { useRef, useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { Fold } from '../../shared/Fold';
import { api } from '../../shared/api';
import { PersonCard } from '../../shared/Avatar';
import { ExtrasList, OrderLines, PiecesByRoom } from '../../shared/InstallationViews';
import { Answer, useLoaded } from '../../shared/useLoaded';
import { useFocusSwap, useFocusWhenLost } from '../../shared/useFocusSwap';
import { useWork } from '../../shared/useWork';
import { dollars, when, weekday } from '../../shared/words';

/**
 * One project: its plan, its people and their roles, and its risks and problems. The project
 * specialist who runs it works here, from "Signed and paid" to the last test. Each button says what
 * it does: "Order smart devices" goes to Supply Chain, and "Schedule the installation" goes to the
 * installation manager, who chooses the team.
 */
export function ProjectPage({ requestId, portalKey }: { requestId: string; portalKey: string }) {
  const [project, again, show] = useLoaded(() => api.project(requestId), [requestId]);
  const [done, setDone] = useState<string | null>(null);
  const { busy, error, run } = useWork();
  const note = useRef<HTMLParagraphElement>(null);
  useFocusWhenLost(done, note);

  function act(action: string, said: string, more: Record<string, unknown> = {}) {
    setDone(null);
    return run(async () => {
      show(await api.projectAction(Number(requestId), action, more));
      setDone(said);
    });
  }

  return (
    <section aria-label="The project">
      <p className="back-link">
        <Link to={`/portal/${portalKey}/my-projects`}>Back to the projects</Link>
      </p>
      <Answer loaded={project} again={again} loading="Loading the project…">
        {(p) => {
          const first = p.customer.split(' ')[0];
          const can = (action: string) => p.actions.includes(action as never);
          const installers = p.people.filter((person) => person.role !== 'Project specialist');
          return (
            <>
              <div className="card">
                <p className="eyebrow">Project</p>
                <h2>
                  {p.customer}
                  {p.closedAt && <span className="tag tag-quiet">Closed</span>}
                </h2>
                <dl className="facts">
                  <div>
                    <dt>Status</dt>
                    <dd>
                      <span className="tag">{p.status}</span>
                    </dd>
                  </div>
                  <div>
                    <dt>Waiting for</dt>
                    <dd>{p.waitingFor ?? 'Nobody'}</dd>
                  </div>
                  <div>
                    <dt>Installation day</dt>
                    <dd>{p.day ? weekday(p.day) : 'No day'}</dd>
                  </div>
                  <div>
                    <dt>Home</dt>
                    <dd className="long-words">
                      {p.address ?? 'No address yet'}
                      <br />
                      {p.phone}
                    </dd>
                  </div>
                  <div>
                    <dt>Who runs it</dt>
                    <dd>
                      {p.runBy}
                      {p.yours && ' '}{p.yours && <span className="tag">You</span>}
                    </dd>
                  </div>
                  {p.due && (
                    <div>
                      <dt>What is due</dt>
                      <dd>
                        {p.due}
                        {p.late && <span className="tag tag-late">Late</span>}
                      </dd>
                    </div>
                  )}
                </dl>
                <p>
                  <Link to={`/portal/${portalKey}/customers/${p.customerId}`}>Open {first}'s record</Link>: the agreement,
                  the quote, the list and the photos.
                </p>
                {p.mayMove && (
                  <p className="rule-line">
                    {first} picks a new day on their own page, for free. {p.moveWhy}.
                  </p>
                )}
                {done && (
                  <p role="status" className="done-note" ref={note}>
                    {done}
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
                {can('close') && (
                  <p>
                    {first} tested everything, signed the list, and the home is finished. Close the project: Customer
                    Service looks after {first} from here.
                  </p>
                )}
                {p.closedAt && <p className="quiet">This project was closed on {when(p.closedAt)}. Nothing more is due.</p>}
                <div className="actions">
                  {can('ask-for-order') && (
                    <button
                      type="button"
                      className="button"
                      disabled={busy}
                      onClick={() => act('ask-for-order', 'The order went to Supply Chain. It is on their "Orders" page now.')}
                    >
                      Order smart devices
                    </button>
                  )}
                  {can('schedule-installation') && (
                    <button
                      type="button"
                      className="button"
                      disabled={busy}
                      onClick={() =>
                        act(
                          'schedule-installation',
                          'The installation went to the installation manager, who chooses the team. It is on their "Installations to schedule" page now.',
                        )
                      }
                    >
                      Schedule the installation
                    </button>
                  )}
                  {can('close') && (
                    <button
                      type="button"
                      className="button"
                      disabled={busy}
                      onClick={() => act('close', `The project is closed. ${first} is with Customer Service now.`)}
                    >
                      Close the project
                    </button>
                  )}
                  {can('take-over') && (
                    <button
                      type="button"
                      className="button button-light"
                      disabled={busy}
                      onClick={() => act('take-over', `You run this project now. ${p.runBy} doesn't any more.`)}
                    >
                      Take this project over
                    </button>
                  )}
                </div>
                {!can('take-over') && !p.yours && !p.closedAt && (
                  <p className="quiet">Only a project specialist, or the project manager, takes a project over.</p>
                )}
              </div>

              <div className="card">
                <h3>The plan</h3>
                <div className="table-wrap">
                  <table className="stack" aria-label="The plan">
                    <thead>
                      <tr>
                        <th scope="col">Step</th>
                        <th scope="col">Where it is</th>
                        <th scope="col">Done</th>
                      </tr>
                    </thead>
                    <tbody>
                      {p.plan.map((step) => (
                        <tr key={step.what}>
                          <th scope="row">{step.what}</th>
                          <td data-label="Where it is">{step.state}</td>
                          <td data-label="Done">{step.done ? <span className="tag">Done</span> : 'Not yet'}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
                {p.coming && (
                  <Fold
                    title={`The email to ${first}, the day before`}
                    fact={p.coming.sentAt ? `Sent ${when(p.coming.sentAt)}` : `Goes out on ${weekday(p.coming.sendsOn)}, by itself`}
                    open={!p.coming.sentAt}
                  >
                    <p>"{p.coming.text}"</p>
                    <p className="quiet">It comes with the installation specialist's picture: a drawing, never a photo.</p>
                  </Fold>
                )}
                {can('order-late') && <OrderLate first={first} busy={busy} onTell={(what) => act('order-late', `We emailed ${first}. They pick a new day for free on their own page.`, { what })} />}
              </div>

              <div className="card">
                <h3>The people, and their roles</h3>
                <div className="people-row">
                  {p.people.map((person) => (
                    <PersonCard key={person.id + person.role} person={person} />
                  ))}
                </div>
                {installers.length < 2 && !p.closedAt && (
                  <p className="quiet">
                    {installers.length === 0
                      ? 'The team is not chosen yet: an installation specialist, and one more installer.'
                      : 'One more is to choose: an installation specialist, and one more installer.'}{' '}
                    {p.teamAskedAt
                      ? `The installation manager has it since ${when(p.teamAskedAt)}, and chooses the team.`
                      : 'Once the smart devices have arrived, schedule the installation: the installation manager then chooses the team.'}
                  </p>
                )}
              </div>

              <div className="card">
                <h3>Risks and problems</h3>
                {p.issues.length === 0 ? (
                  <p className="empty">No risk and no problem is written down.</p>
                ) : (
                  <div className="table-wrap">
                    <table className="stack" aria-label="Risks and problems">
                      <thead>
                        <tr>
                          <th scope="col">What</th>
                          <th scope="col">Kind</th>
                          <th scope="col">What we do</th>
                          <th scope="col">Open or solved</th>
                        </tr>
                      </thead>
                      <tbody>
                        {p.issues.map((issue) => (
                          <tr key={issue.id}>
                            <th scope="row" className="long-words">
                              {issue.what} <span className="by">{issue.addedBy}</span>
                            </th>
                            <td data-label="Kind">{issue.kind}</td>
                            <td data-label="What we do" className="long-words">
                              {issue.whatWeDo}
                            </td>
                            <td data-label="Open or solved">
                              {issue.state === 'Solved' ? (
                                <span>
                                  <span className="tag">Solved</span> {issue.solvedBy}
                                </span>
                              ) : (
                                <span>
                                  <span className="tag tag-late">Open</span>{' '}
                                  {can('issues') && (
                                    <button
                                      type="button"
                                      className="button button-light button-small"
                                      disabled={busy}
                                      aria-label={`Mark as solved: ${issue.what}`}
                                      onClick={() => act(`issues/${issue.id}/solve`, 'Marked as solved.')}
                                    >
                                      Mark as solved
                                    </button>
                                  )}
                                </span>
                              )}
                            </td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                )}
                {can('issues') && <NewIssue busy={busy} onAdd={(kind, what, whatWeDo) => act('issues', 'Written down.', { kind, what, whatWeDo })} />}
              </div>

              <div className="card card-fold">
                <Fold
                  level={3}
                  title="The order"
                  fact={
                    !p.order
                      ? p.orderAskedAt
                        ? 'Supply Chain was asked, and has not placed it yet'
                        : 'Nothing is ordered yet'
                      : `${p.order.lines.reduce((sum, line) => sum + line.howMany, 0)} smart devices · ${p.order.arrivedAt ? `everything arrived on ${when(p.order.arrivedAt)}` : 'not everything has arrived yet'}`
                  }
                  open={p.order ? !p.order.arrivedAt : true}
                >
                {!p.order ? (
                  <p className="empty">
                    {p.orderAskedAt ? `Supply Chain was asked on ${when(p.orderAskedAt)}, and has not placed the order yet.` : 'Nothing is ordered yet.'}
                  </p>
                ) : (
                  <>
                    <p>
                      Placed on {when(p.order.orderedAt)} by {p.order.placedBy}.{' '}
                      {p.order.arrivedAt ? `Everything arrived on ${when(p.order.arrivedAt)}.` : 'Not everything has arrived yet.'}{' '}
                      {p.order.billCents !== null &&
                        (p.order.billPaidAt
                          ? `Finance paid the supplier's bill of ${dollars(p.order.billCents)} on ${when(p.order.billPaidAt)}.`
                          : `The supplier's bill of ${dollars(p.order.billCents)} waits for Finance.`)}
                    </p>
                    <OrderLines lines={p.order.lines} label="The order, for each smart device" />
                  </>
                )}
                </Fold>
              </div>

              {(p.pieces.length > 0 || p.extras.length > 0) && (
                <div className="card card-fold">
                  <Fold
                    level={3}
                    title="In the home"
                    fact={`${p.pieces.filter((piece) => piece.removedAt === null).reduce((sum, piece) => sum + piece.howMany, 0)} smart devices installed${
                      p.extras.length > 0 ? ` · ${p.extras.length} ${p.extras.length === 1 ? 'extra or smart device taken out' : 'extras or smart devices taken out'}` : ''
                    } · last payment ${dollars(p.lastPaymentCents)}`}
                    open={p.extras.some((extra) => extra.kind === 'Added' && extra.answer === null)}
                  >
                    {p.extras.length > 0 && <ExtrasList extras={p.extras} name={first} />}
                    {p.pieces.length > 0 && <PiecesByRoom pieces={p.pieces} label="Installed smart devices, room by room" />}
                    <p className="quiet">The last payment, after testing: {dollars(p.lastPaymentCents)}.</p>
                  </Fold>
                </div>
              )}
            </>
          );
        }}
      </Answer>
    </section>
  );
}

/** "The order is late, or a smart device is missing": the customer is told, and picks a new day for free. */
function OrderLate({ first, busy, onTell }: { first: string; busy: boolean; onTell: (what: string) => Promise<boolean> }) {
  const [open, setOpen] = useState(false);
  const [what, setWhat] = useState('');
  const [error, setError] = useState<string | null>(null);
  const { opened, opener } = useFocusSwap(open);

  if (!open) {
    return (
      <div className="actions">
        <button type="button" className="button button-light" ref={opener()} onClick={() => setOpen(true)}>
          The order is late, or a smart device is missing
        </button>
      </div>
    );
  }
  function send(event: FormEvent) {
    event.preventDefault();
    if (what.trim() === '') {
      setError(`Write what is late or missing. ${first} reads it.`);
      return;
    }
    setError(null);
    void onTell(what);
  }
  return (
    <form ref={opened} className="plain-form work-form" onSubmit={send} noValidate aria-label="The order is late">
      <h4>Tell {first} that the order is late</h4>
      <p className="quiet">
        {first} gets an email, and picks a new day on their own page. It costs them nothing. The team is chosen again for
        the new day.
      </p>
      <label>
        What is late or missing?
        <span className="hint">In plain words, such as "the 12 sensors". {first} reads this.</span>
        <input type="text" value={what} maxLength={300} onChange={(e) => setWhat(e.target.value)} />
      </label>
      {error && (
        <p className="form-error" role="alert">
          {error}
        </p>
      )}
      <div className="actions">
        <button type="submit" className="button" disabled={busy}>
          {busy ? 'Sending…' : `Tell ${first}`}
        </button>
        <button type="button" className="button button-light" disabled={busy} onClick={() => setOpen(false)}>
          Not now
        </button>
      </div>
    </form>
  );
}

function NewIssue({ busy, onAdd }: { busy: boolean; onAdd: (kind: string, what: string, whatWeDo: string) => Promise<boolean> }) {
  const [kind, setKind] = useState('Risk');
  const [what, setWhat] = useState('');
  const [whatWeDo, setWhatWeDo] = useState('');
  const [error, setError] = useState<string | null>(null);

  async function send(event: FormEvent) {
    event.preventDefault();
    if (what.trim() === '') {
      setError(`Write what the ${kind.toLowerCase()} is.`);
      return;
    }
    if (whatWeDo.trim() === '') {
      setError('Write what we do about it.');
      return;
    }
    setError(null);
    if (await onAdd(kind, what, whatWeDo)) {
      setWhat('');
      setWhatWeDo('');
    }
  }
  return (
    <form className="plain-form work-form" onSubmit={send} noValidate aria-label="A new risk or problem">
      <h4>Write down a risk or a problem</h4>
      <fieldset>
        <legend>Which is it?</legend>
        <label className="choice">
          <input type="radio" name="issue-kind" checked={kind === 'Risk'} onChange={() => setKind('Risk')} />
          A risk: it may go wrong
        </label>
        <label className="choice">
          <input type="radio" name="issue-kind" checked={kind === 'Problem'} onChange={() => setKind('Problem')} />
          A problem: it went wrong
        </label>
      </fieldset>
      <label>
        What is it?
        <input type="text" value={what} maxLength={500} onChange={(e) => setWhat(e.target.value)} />
      </label>
      <label>
        What do we do about it?
        <input type="text" value={whatWeDo} maxLength={500} onChange={(e) => setWhatWeDo(e.target.value)} />
      </label>
      {error && (
        <p className="form-error" role="alert">
          {error}
        </p>
      )}
      <div className="actions">
        <button type="submit" className="button button-light" disabled={busy}>
          Write it down
        </button>
      </div>
    </form>
  );
}
