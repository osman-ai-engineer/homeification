import { useState, type FormEvent, type ReactNode } from 'react';
import { Link } from 'react-router-dom';
import { api, type Lesson, type Session, type TicketPage as Ticket, type TicketStatus } from '../../shared/api';
import { Messages } from '../../shared/Conversation';
import { PiecesByRoom } from '../../shared/InstallationViews';
import { Answer, useLoaded } from '../../shared/useLoaded';
import { useWork } from '../../shared/useWork';
import { centsOf, day, dollars, howLong, when } from '../../shared/words';
import { FixList } from '../operations/TestingJob';
import { READ_RECORD } from '../permissions';
import { isOpen } from '../../shared/openTicket';
import { RefundOutcome } from './RefundsToDecide';

type Act = (action: string, said: string | ((after: Ticket) => string), more?: Record<string, unknown>) => Promise<boolean>;

/** The ticket's statuses, as step 8's table prints them: who has it, who it waits for, and how long. */
export function TicketStatuses({ statuses, label }: { statuses: TicketStatus[]; label: string }) {
  return (
    <div className="table-wrap">
      <table className="stack" aria-label={label}>
        <thead>
          <tr>
            <th scope="col">Status</th>
            <th scope="col">Since</th>
            <th scope="col">Who has it</th>
            <th scope="col">Waiting for</th>
            <th scope="col">How long</th>
          </tr>
        </thead>
        <tbody>
          {statuses.map((status, index) => (
            <tr key={status.id}>
              <th scope="row">
                {status.status}
                {status.reason && `: ${status.reason}`}
              </th>
              <td data-label="Since" className="no-wrap">
                {when(status.since)}
              </td>
              <td data-label="Who has it">{status.whoHasIt}</td>
              <td data-label="Waiting for">{status.waitingFor ?? 'Nobody'}</td>
              <td data-label="How long">
                {status.lastedSeconds === null ? '' : howLong(status.lastedSeconds) + (index === statuses.length - 1 ? ', so far' : '')}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

/** What a ticket taught us, as every department reads it. */
export function LessonText({ lesson }: { lesson: Lesson }) {
  return (
    <>
      <p className="long-words">
        <strong>What happened:</strong> {lesson.whatHappened}
      </p>
      <p className="long-words">
        <strong>What we do from now on:</strong> {lesson.whatWeDo}
      </p>
      <p className="quiet">
        Told by {lesson.toldBy}, {when(lesson.toldAt)}.{' '}
        {lesson.takenUp.length === 0
          ? 'No department has taken it up yet.'
          : lesson.takenUp.map((each) => `${each.department} took it up: ${each.by}, ${when(each.at)}.`).join(' ')}
      </p>
    </>
  );
}

/** The calls, the visits, the refunds and the lesson of a ticket. The customer's record shows the same. */
export function TicketPapers({ ticket }: { ticket: Ticket }) {
  return (
    <>
      {ticket.calls.length > 0 && (
        <>
          <h4 className="work-title">Calls</h4>
          <ul className="plain-list" aria-label="Calls about this ticket">
            {ticket.calls.map((call) => (
              <li key={call.id} className="long-words">
                <strong>{when(call.at)}:</strong> {call.answered ? call.about : `No answer. ${call.about ?? ''}`}{' '}
                <span className="by">{call.by}</span>
              </li>
            ))}
          </ul>
        </>
      )}
      {ticket.visits.length > 0 && (
        <>
          <h4 className="work-title">Handed to Operations</h4>
          <FixList fixes={ticket.visits} label="What Operations fixes for this ticket" />
        </>
      )}
      {ticket.refunds.length > 0 && (
        <>
          <h4 className="work-title">Refunds</h4>
          <ul className="plain-list" aria-label="Refunds from this ticket">
            {ticket.refunds.map((refund) => (
              <li key={refund.id} className="long-words">
                <strong>{refund.amountCents === null ? 'A refund' : dollars(refund.amountCents)}</strong> asked by {refund.askedBy},{' '}
                {when(refund.askedAt)}: {refund.why} <RefundOutcome refund={refund} />
              </li>
            ))}
          </ul>
        </>
      )}
      {ticket.lesson && (
        <>
          <h4 className="work-title">What we learned</h4>
          <LessonText lesson={ticket.lesson} />
        </>
      )}
    </>
  );
}

/**
 * One ticket, for Customer Service: its messages and statuses, what the reader may do with it, and
 * beside it the rest of the customer's record. A question from the contact form has no customer, so
 * nothing is beside it, and the page reminds the reader of the rule.
 */
export function TicketPage({ ticketId, portalKey, session }: { ticketId: string; portalKey: string; session: Session }) {
  const [ticket, again, show] = useLoaded(() => api.ticket(ticketId), [ticketId]);
  const [done, setDone] = useState<string | null>(null);
  const { busy, error, run } = useWork();
  const mayReadRecords = session.permissions.includes(READ_RECORD);

  return (
    <section aria-label="The ticket">
      <p className="back-link">
        <Link to={`/portal/${portalKey}/tickets`}>Back to the tickets</Link>
      </p>
      <Answer loaded={ticket} again={again} loading="Loading the ticket…">
        {(t) => {
          const first = t.name.split(' ')[0];
          const can = (action: string) => t.actions.includes(action as never);
          const act: Act = (action, said, more = {}) => {
            setDone(null);
            return run(async () => {
              const after = await api.ticketAction(t.ticketId, action, t.seen, more);
              show(after);
              setDone(typeof said === 'string' ? said : said(after));
            });
          };
          return (
            <>
              <div className="card">
                <p className="eyebrow">Ticket {t.ticketId}</p>
                <h2>{t.name}</h2>
                <dl className="facts">
                  <div>
                    <dt>Status</dt>
                    <dd>
                      <span className={isOpen(t) ? 'tag' : 'tag tag-quiet'}>{t.status}</span>
                    </dd>
                  </div>
                  <div>
                    <dt>Who has it</dt>
                    <dd>
                      {t.whoHasIt} {t.yours && <span className="tag">Yours</span>}
                    </dd>
                  </div>
                  <div>
                    <dt>Waiting for</dt>
                    <dd>{t.waitingFor ?? 'Nobody'}</dd>
                  </div>
                  <div>
                    <dt>About</dt>
                    <dd>{t.kind}</dd>
                  </div>
                  <div>
                    <dt>Arrived</dt>
                    <dd>{when(t.opened)}</dd>
                  </div>
                  <div>
                    <dt>Email</dt>
                    <dd>{t.email}</dd>
                  </div>
                </dl>
                {t.rule && <p className="rule-line">{t.rule}</p>}
                {done && (
                  <p role="status" className="done-note">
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
                {(can('take') || can('take-over')) && (
                  <div className="actions">
                    {can('take') && (
                      <button type="button" className="button" disabled={busy} onClick={() => void act('take', 'You have this ticket now.')}>
                        Take this ticket
                      </button>
                    )}
                    {can('take-over') && (
                      <button
                        type="button"
                        className="button button-light"
                        disabled={busy}
                        onClick={() => void act('take-over', 'You have this ticket now.')}
                      >
                        Take it over from {t.whoHasIt}
                      </button>
                    )}
                  </div>
                )}
              </div>

              {/* Each form starts again once its own work is on the ticket. Saving one never empties what is typed in another. */}
              <div className="split">
                <div>
                  <div className="card">
                    <h3>Messages</h3>
                    <Messages messages={t.messages} you={t.name} />
                    {can('answer') && <AnswerForm ticket={t} first={first} busy={busy} act={act} />}
                    {!can('answer') && isOpen(t) && (
                      <p className="quiet">
                        {t.whoHasIt === 'Nobody yet' ? 'Take this ticket to answer it.' : `${t.yours ? 'You have' : t.whoHasIt + ' has'} this ticket.`}
                      </p>
                    )}
                    {t.status === 'Answered' && (
                      <p className="quiet">
                        Only {first} says it is solved. If {first} never writes back, we ask once more on day 3, and on day 7
                        the ticket is closed: no answer. {first} can open it again.
                      </p>
                    )}
                  </div>

                  {can('call') && (
                    <div className="card">
                      <CallForm key={`call:${t.calls.length}`} ticket={t} first={first} busy={busy} act={act} />
                    </div>
                  )}
                  {can('to-operations') && (
                    <div className="card">
                      <ToOperations key={`ops:${t.visits.length}`} first={first} busy={busy} act={act} />
                    </div>
                  )}
                  {can('refund') && t.refundRoom && (
                    <div className="card">
                      <RefundForm key={`refund:${t.refunds.length}`} ticket={t} first={first} busy={busy} act={act} />
                    </div>
                  )}
                  {can('lesson') && (
                    <div className="card">
                      <LessonForm busy={busy} act={act} />
                    </div>
                  )}

                  <div className="card">
                    <h3>Every status</h3>
                    <p className="quiet">Every status is kept, with its time, so nothing is overwritten.</p>
                    <TicketStatuses statuses={t.statuses} label="Every status of this ticket" />
                    <TicketPapers ticket={t} />
                  </div>
                </div>

                {t.beside ? (
                  <aside className="beside" aria-label={`The rest of ${first}'s record`}>
                    <h3 className="beside-title">The rest of {first}'s record</h3>
                    <dl className="facts">
                      <div>
                        <dt>Phone</dt>
                        <dd>
                          <a href={`tel:${t.beside.phone}`}>{t.beside.phone}</a>
                        </dd>
                      </div>
                      <div>
                        <dt>Home</dt>
                        <dd>{t.beside.address ?? 'No address'}</dd>
                      </div>
                      <div>
                        <dt>Free help until</dt>
                        <dd>
                          {t.beside.freeHelpUntil ? day(t.beside.freeHelpUntil) : 'Not finished'}{' '}
                          {t.beside.freeHelpUntil && (t.beside.freeHelpNow ? <span className="tag">Free now</span> : <span className="tag tag-quiet">Over</span>)}
                        </dd>
                      </div>
                      <div>
                        <dt>Warranty until</dt>
                        <dd>
                          {t.beside.warrantyUntil ? day(t.beside.warrantyUntil) : 'Not finished'}{' '}
                          {t.beside.warrantyUntil &&
                            (t.beside.warrantyNow ? <span className="tag">Under warranty</span> : <span className="tag tag-quiet">Over</span>)}
                        </dd>
                      </div>
                      <div>
                        <dt>Package</dt>
                        <dd>{t.beside.packageName ?? 'No package'}</dd>
                      </div>
                    </dl>
                    {mayReadRecords && t.customerId !== null && (
                      <p>
                        <Link to={`/portal/${portalKey}/customers/${t.customerId}`}>Open {first}'s whole record</Link>
                      </p>
                    )}

                    {/* A whole home is a long table: it stays folded, so the messages stay in reach on a phone. */}
                    {t.beside.pieces.length === 0 ? (
                      <p className="empty">Nothing is installed.</p>
                    ) : (
                      <details>
                        <summary>What is in the home, and where</summary>
                        <PiecesByRoom pieces={t.beside.pieces} label="What is in the home, room by room" />
                      </details>
                    )}

                    <h4 className="work-title">How it was set up</h4>
                    {t.beside.setUp.length === 0 ? (
                      <p className="empty">Nothing was written down.</p>
                    ) : (
                      <ul className="plain-list" aria-label="How it was set up">
                        {t.beside.setUp.map((line, index) => (
                          <li key={index} className="long-words">
                            {line}
                          </li>
                        ))}
                      </ul>
                    )}

                    <h4 className="work-title">What was fixed</h4>
                    {t.beside.fixed.length === 0 ? <p className="empty">Nothing had to be fixed.</p> : <FixList fixes={t.beside.fixed} />}

                    {t.beside.otherTickets.length > 0 && (
                      <>
                        <h4 className="work-title">{first}'s other tickets</h4>
                        <ul className="plain-list" aria-label="Other tickets of this customer">
                          {t.beside.otherTickets.map((other) => (
                            <li key={other.ticketId} className="long-words">
                              <Link to={`/portal/${portalKey}/tickets/${other.ticketId}`}>{other.firstWords}</Link>{' '}
                              <span className="tag tag-quiet">{other.status}</span> <span className="by">{when(other.opened)}</span>
                            </li>
                          ))}
                        </ul>
                      </>
                    )}
                  </aside>
                ) : (
                  <aside className="beside" aria-label="Who is asking">
                    <h3 className="beside-title">We don't know who is asking</h3>
                    <p className="quiet">
                      This question came from the contact form. No customer's record is beside it, and none is opened from
                      here. We answer by email, to the address they typed: {t.email}
                    </p>
                  </aside>
                )}
              </div>
            </>
          );
        }}
      </Answer>
    </section>
  );
}

function Wrong({ children }: { children: ReactNode }) {
  if (!children) return null;
  return (
    <p className="form-error" role="alert">
      {children}
    </p>
  );
}

/** Our answer. The ready answers are the safety wording of the customer's journey, to insert and send as they are. */
function AnswerForm({ ticket, first, busy, act }: { ticket: Ticket; first: string; busy: boolean; act: Act }) {
  const [text, setText] = useState('');
  const [wrong, setWrong] = useState<string | null>(null);

  async function send(event: FormEvent) {
    event.preventDefault();
    if (text.trim() === '') return setWrong('Write your answer.');
    setWrong(null);
    if (await act('answer', `${first} got an email that we answered. The ticket waits for ${first} now.`, { text: text.trim() })) setText('');
  }
  return (
    <form className="plain-form work-form" onSubmit={send} noValidate aria-label="Answer this ticket">
      <label>
        Your answer
        <span className="hint">
          {ticket.fromContactForm
            ? 'It goes by email to the address they typed. Say nothing about any customer or any home.'
            : `${first} reads it on their own page, and gets an email that it is there.`}
        </span>
        <textarea rows={5} maxLength={4000} value={text} disabled={busy} onChange={(e) => setText(e.target.value)} />
      </label>
      {ticket.readyAnswers.length > 0 && (
        <div>
          <span className="hint">Ready answers, in our words for safety. They replace what you typed.</span>
          <div className="ready-answers">
            {ticket.readyAnswers.map((ready) => (
              <button key={ready.title} type="button" className="button button-light button-small" disabled={busy} onClick={() => setText(ready.text)}>
                Insert: {ready.title}
              </button>
            ))}
          </div>
        </div>
      )}
      <Wrong>{wrong}</Wrong>
      <div className="actions">
        <button type="submit" className="button" disabled={busy}>
          {busy ? 'Sending…' : 'Send my answer'}
        </button>
      </div>
    </form>
  );
}

/** "I'll call you": the call is saved on the ticket. */
function CallForm({ ticket, first, busy, act }: { ticket: Ticket; first: string; busy: boolean; act: Act }) {
  const [answered, setAnswered] = useState<boolean | null>(null);
  const [about, setAbout] = useState('');
  const [wrong, setWrong] = useState<string | null>(null);

  async function send(event: FormEvent) {
    event.preventDefault();
    if (answered === null) return setWrong(`Choose: ${first} answered, or didn't.`);
    if (answered && about.trim() === '') return setWrong('Write what you talked about.');
    setWrong(null);
    await act('call', 'The call is saved on the ticket.', { answered, about: about.trim() });
  }
  return (
    <form className="plain-form work-form" onSubmit={send} noValidate aria-label="Save a call">
      <h3>I'll call you</h3>
      <p>
        Sometimes a call is quicker than writing. {first}'s number: <a href={`tel:${ticket.beside?.phone}`}>{ticket.beside?.phone}</a>
      </p>
      <fieldset>
        <legend>Did {first} answer?</legend>
        <label className="choice">
          <input type="radio" name="ticket-call" checked={answered === true} disabled={busy} onChange={() => setAnswered(true)} />
          Yes
        </label>
        <label className="choice">
          <input type="radio" name="ticket-call" checked={answered === false} disabled={busy} onChange={() => setAnswered(false)} />
          No answer
        </label>
      </fieldset>
      <label>
        What you talked about
        <textarea rows={2} maxLength={1000} value={about} disabled={busy} onChange={(e) => setAbout(e.target.value)} />
      </label>
      <Wrong>{wrong}</Wrong>
      <div className="actions">
        <button type="submit" className="button button-light" disabled={busy}>
          Save the call
        </button>
      </div>
    </form>
  );
}

/** A problem with something we installed goes to Operations, who plan a visit on their Jobs page. */
function ToOperations({ first, busy, act }: { first: string; busy: boolean; act: Act }) {
  const [why, setWhy] = useState('');
  const [wrong, setWrong] = useState<string | null>(null);

  async function send(event: FormEvent) {
    event.preventDefault();
    if (why.trim() === '') return setWrong("Write what doesn't work. The installation specialist reads it.");
    setWrong(null);
    await act('to-operations', `Operations has it now. An installation specialist calls ${first} and plans the visit.`, { why: why.trim() });
  }
  return (
    <form className="plain-form work-form" onSubmit={send} noValidate aria-label="Hand it to Operations">
      <h3>Hand it to Operations</h3>
      <p>
        Something we installed doesn't work, and it can't be solved from here? Under the 12-month warranty, Operations
        goes back and fixes it, or replaces the smart device, for free. After the warranty it is a new quote.
      </p>
      <label>
        What doesn't work?
        <span className="hint">The installation specialist reads this on their Jobs page.</span>
        <textarea rows={3} maxLength={1000} value={why} disabled={busy} onChange={(e) => setWhy(e.target.value)} />
      </label>
      <Wrong>{wrong}</Wrong>
      <div className="actions">
        <button type="submit" className="button button-light" disabled={busy}>
          Hand it to Operations
        </button>
      </div>
    </form>
  );
}

/** A refund from this ticket. Within $100 for one customer in all it is approved at once; above that it waits. */
function RefundForm({ ticket, first, busy, act }: { ticket: Ticket; first: string; busy: boolean; act: Act }) {
  const [amount, setAmount] = useState('');
  const [why, setWhy] = useState('');
  const [wrong, setWrong] = useState<string | null>(null);
  const room = ticket.refundRoom!;

  async function send(event: FormEvent) {
    event.preventDefault();
    const cents = centsOf(amount);
    if (cents === null || cents < 1) return setWrong('Type the amount to give back, such as 50 or 49.50.');
    if (cents > room.mostCents) {
      return setWrong(`${first} paid ${dollars(room.mostCents)} that isn't paid back yet. A refund is never more than that.`);
    }
    if (why.trim() === '') return setWrong(`Write why. ${first} reads it.`);
    setWrong(null);
    await act(
      'refund',
      (after) => {
        const newest = after.refunds[after.refunds.length - 1];
        return newest?.state === 'Approved'
          ? `You approved ${dollars(cents)}. Finance pays it, and ${first} got an email.`
          : `${dollars(cents)} is more than you may approve alone for ${first}, so it waits on "Refunds to decide" for someone else. ${first} gets an email when it is decided.`;
      },
      { amountCents: cents, why: why.trim() },
    );
  }
  return (
    <form className="plain-form work-form" onSubmit={send} noValidate aria-label="Give money back">
      <h3>Give money back</h3>
      <p>
        A customer support specialist approves up to {dollars(room.limitCents)} for one customer in all. {first} has had{' '}
        {dollars(room.hadCents)} so far
        {room.aloneCents > 0
          ? `, so up to ${dollars(room.aloneCents)} is approved at once.`
          : ', so nothing more is approved at once.'}{' '}
        Above that, the customer support manager decides, and never the person who asked. Finance pays.
      </p>
      <label>
        Amount in dollars
        <span className="hint">At most {dollars(room.mostCents)}: what {first} paid and didn't get back.</span>
        <input type="text" inputMode="decimal" value={amount} maxLength={12} disabled={busy} onChange={(e) => setAmount(e.target.value)} />
      </label>
      <label>
        Why
        <span className="hint">{first} reads it in our email.</span>
        <textarea rows={2} maxLength={500} value={why} disabled={busy} onChange={(e) => setWhy(e.target.value)} />
      </label>
      <Wrong>{wrong}</Wrong>
      <div className="actions">
        <button type="submit" className="button button-light" disabled={busy}>
          Ask for this refund
        </button>
      </div>
    </form>
  );
}

/** A short lesson for Operations and for Product and Services. It names no customer. */
function LessonForm({ busy, act }: { busy: boolean; act: Act }) {
  const [whatHappened, setWhatHappened] = useState('');
  const [whatWeDo, setWhatWeDo] = useState('');
  const [wrong, setWrong] = useState<string | null>(null);

  async function send(event: FormEvent) {
    event.preventDefault();
    if (whatHappened.trim() === '') return setWrong('Write what happened, in a sentence or two.');
    if (whatWeDo.trim() === '') return setWrong('Write what we do from now on.');
    setWrong(null);
    await act('lesson', 'Operations and Product and Services can read it now, on "What we learned".', {
      whatHappened: whatHappened.trim(),
      whatWeDo: whatWeDo.trim(),
    });
  }
  return (
    <form className="plain-form work-form" onSubmit={send} noValidate aria-label="Tell Operations and Product and Services what happened">
      <h3>What did this ticket teach us?</h3>
      <p>
        Both departments read it on their own portals, so the next customer doesn't have the same problem. Write it
        without the customer's name or address.
      </p>
      <label>
        What happened
        <textarea rows={3} maxLength={1000} value={whatHappened} disabled={busy} onChange={(e) => setWhatHappened(e.target.value)} />
      </label>
      <label>
        What we do from now on
        <span className="hint">Such as a question the installation specialist asks every customer.</span>
        <textarea rows={2} maxLength={1000} value={whatWeDo} disabled={busy} onChange={(e) => setWhatWeDo(e.target.value)} />
      </label>
      <Wrong>{wrong}</Wrong>
      <div className="actions">
        <button type="submit" className="button button-light" disabled={busy}>
          Tell Operations and Product and Services what happened
        </button>
      </div>
    </form>
  );
}
