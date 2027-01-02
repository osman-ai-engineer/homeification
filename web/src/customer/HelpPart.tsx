import { useRef, useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { api, type HelpHome, type MyHelp, type PackageOffer, type TicketKind } from '../shared/api';
import { Fold } from '../shared/Fold';
import { isOpen } from '../shared/openTicket';
import { DemoWarning } from '../shared/Logo';
import { useFocusSwap, useFocusWhenLost } from '../shared/useFocusSwap';
import { useRest, useWork } from '../shared/useWork';
import { day, dollars, when } from '../shared/words';

type Changed = (help: MyHelp) => void;

const MAYAS_TICKET = "The living room light goes off while I'm reading.";
const MAYAS_ANSWER = "Yes. I don't walk around at night anymore.";

// Steps 8 and 9 on the customer's own page, once a home is finished: "Are you happy with your home?"
// when we asked, Help with their tickets, and their support package. The page puts each under its
// own part, and `onChanged` gives it what the backend answered, so its list of emails is read again.

/** "Are you happy with your home?": yes or no, in the customer's own words. They answer once. */
export function HappyCard({ home, several, isMaya, onChanged }: { home: HelpHome; several: boolean; isMaya: boolean; onChanged: Changed }) {
  const [happy, setHappy] = useState<boolean | null>(null);
  const [words, setWords] = useState('');
  const [wrong, setWrong] = useState<string | null>(null);
  const { busy, error, run } = useWork();
  const title = `happy-${home.requestId}`;

  if (home.happy.answeredAt !== null) {
    return (
      <section className="card" aria-labelledby={title}>
        <h2 id={title}>Are you happy with your home?</h2>
        <p role="status" className="done-note long-words">
          You answered {home.happy.happy ? 'Yes' : 'No'} on {when(home.happy.answeredAt)}
          {home.happy.words ? `: "${home.happy.words}"` : '.'}
        </p>
        <p className="quiet">
          {home.happy.happy
            ? 'Thank you. The people who built your home read it.'
            : 'Thank you for telling us. Your answer opened a ticket under "Help", and a team member will answer you on the next working day.'}
        </p>
      </section>
    );
  }

  function send(event: FormEvent) {
    event.preventDefault();
    if (happy === null) return setWrong('Choose yes or no.');
    setWrong(null);
    void run(async () => onChanged(await api.answerHappy(home.requestId, happy, words.trim())));
  }

  return (
    <section className="card" aria-labelledby={title}>
      <p className="eyebrow">One question</p>
      <h2 id={title}>Are you happy with your home?</h2>
      <p>
        Your 30 days of free help ended on {day(home.freeHelpUntil)}
        {several && home.address ? `, for ${home.address}` : ''}. We'd like to know how it is to live with what we
        installed. A "No" goes straight to a team member, who answers you on the next working day.
      </p>
      <form className="plain-form work-form" noValidate onSubmit={send} aria-label="Are you happy with your home?">
        <fieldset>
          <legend>Your answer</legend>
          <label className="choice">
            <input type="radio" name={title} checked={happy === true} disabled={busy} onChange={() => setHappy(true)} />
            Yes
          </label>
          <label className="choice">
            <input type="radio" name={title} checked={happy === false} disabled={busy} onChange={() => setHappy(false)} />
            No
          </label>
        </fieldset>
        <label>
          In your own words
          <span className="hint">You don't have to write anything.</span>
          <textarea rows={3} maxLength={4000} value={words} disabled={busy} onChange={(e) => setWords(e.target.value)} />
        </label>
        <DemoWarning />
        {(wrong ?? error) && (
          <p className="form-error" role="alert">
            {wrong ?? error}
          </p>
        )}
        <div className="actions">
          <button type="submit" className="button" disabled={busy}>
            {busy ? 'Sending…' : 'Send my answer'}
          </button>
          {isMaya && (
            <button
              type="button"
              className="button button-light"
              disabled={busy}
              onClick={() => {
                setHappy(true);
                setWords(MAYAS_ANSWER);
              }}
            >
              Load sample data
            </button>
          )}
        </div>
      </form>
    </section>
  );
}

/** Help: a new ticket in the customer's own words, and the tickets they have. */
export function HelpCard({ mine, isMaya, onChanged }: { mine: MyHelp; isMaya: boolean; onChanged: Changed }) {
  const [requestId, setRequestId] = useState(mine.homes[0].requestId);
  const [kind, setKind] = useState<TicketKind>('Question');
  const [text, setText] = useState('');
  const [wrong, setWrong] = useState<string | null>(null);
  const { busy, error, run } = useWork();
  const home = mine.homes.find((each) => each.requestId === requestId) ?? mine.homes[0];
  const aPerson = kind === 'Question' ? home.personalHelp : home.warrantyNow;

  function send(event: FormEvent) {
    event.preventDefault();
    if (text.trim() === '') return setWrong('Please write what you need help with.');
    setWrong(null);
    void run(async () => {
      onChanged(await api.openTicket(home.requestId, kind, text.trim(), mine.tickets.length));
      setText('');
    });
  }

  return (
    <section className="card" aria-labelledby="help">
      <p className="eyebrow">After your home is finished</p>
      <h2 id="help">Help</h2>
      <p className="safety-note">{mine.safety}</p>
      {mine.homes.length > 1 && (
        <label className="plain-form">
          Which home is it about?
          <select value={home.requestId} disabled={busy} onChange={(e) => setRequestId(Number(e.target.value))}>
            {mine.homes.map((each) => (
              <option key={each.requestId} value={each.requestId}>
                {each.address ?? `Request ${each.requestId}`}
              </option>
            ))}
          </select>
        </label>
      )}
      <dl className="facts">
        <div>
          <dt>Free help until</dt>
          <dd>
            {day(home.freeHelpUntil)}{' '}
            {home.freeHelpNow ? <span className="tag">Free now</span> : <span className="tag tag-quiet">Over</span>}
          </dd>
        </div>
        <div>
          <dt>Warranty until</dt>
          <dd>
            {day(home.warrantyUntil)}{' '}
            {home.warrantyNow ? <span className="tag">Under warranty</span> : <span className="tag tag-quiet">Over</span>}
          </dd>
        </div>
        <div>
          <dt>Your package</dt>
          <dd>{mine.yourPackage?.paidNow ? mine.yourPackage.name : 'No package'}</dd>
        </div>
      </dl>

      {mine.says && (
        <p role="status" className="done-note">
          {mine.says}
        </p>
      )}

      <form className="plain-form work-form" noValidate onSubmit={send} aria-label="Ask for help">
        <fieldset>
          <legend>What is it about?</legend>
          <label className="choice">
            <input type="radio" name="ticket-kind" checked={kind === 'Question'} disabled={busy} onChange={() => setKind('Question')} />
            I have a question
          </label>
          <label className="choice">
            <input
              type="radio"
              name="ticket-kind"
              checked={kind === 'Something we installed'}
              disabled={busy}
              onChange={() => setKind('Something we installed')}
            />
            Something you installed doesn't work
          </label>
        </fieldset>

        {aPerson ? (
          <>
            <label>
              What do you need help with?
              <span className="hint">In your own words. A team member answers on the next working day.</span>
              <textarea rows={4} maxLength={4000} value={text} disabled={busy} onChange={(e) => setText(e.target.value)} />
            </label>
            <DemoWarning />
            {(wrong ?? error) && (
              <p className="form-error" role="alert">
                {wrong ?? error}
              </p>
            )}
            <div className="actions">
              <button type="submit" className="button" disabled={busy}>
                {busy ? 'Sending…' : 'Send'}
              </button>
              {isMaya && (
                <button type="button" className="button button-light" disabled={busy} onClick={() => setText(MAYAS_TICKET)}>
                  Load sample data
                </button>
              )}
            </div>
          </>
        ) : kind === 'Question' ? (
          <div className="aside-card" role="note">
            <h3>Your 30 days of free help ended on {day(home.freeHelpUntil)}</h3>
            <p>
              Our help articles are always free, and they answer most questions. For personal help from a team
              member, you can take a package under "Support package". You don't have to.
            </p>
            {home.warrantyNow && (
              <p>
                If something we installed doesn't work, choose that above instead: your warranty covers it until{' '}
                {day(home.warrantyUntil)}.
              </p>
            )}
            <div className="actions">
              <Link className="button button-light" to="/help">
                Read the help articles
              </Link>
            </div>
          </div>
        ) : (
          <div className="aside-card" role="note">
            <h3>Your warranty ended on {day(home.warrantyUntil)}</h3>
            <p>
              A repair is now a new quote. Choose "I want something new" in your request under "Your home", and tell us what
              doesn't work. A sales specialist calls you.
            </p>
          </div>
        )}
      </form>

      <h3 className="work-title">Your questions, and our answers</h3>
      {mine.tickets.length === 0 ? (
        <p className="empty">You haven't asked us anything yet.</p>
      ) : (
        <div className="table-wrap">
          <table className="stack" aria-label="Your questions, and our answers">
            <thead>
              <tr>
                <th scope="col">What you wrote</th>
                <th scope="col">Sent</th>
                <th scope="col">Status</th>
                <th scope="col">Waiting for</th>
              </tr>
            </thead>
            <tbody>
              {mine.tickets.map((ticket) => (
                <tr key={ticket.id}>
                  <th scope="row" className="long-text">
                    <Link to={`/portal/customer/tickets/${ticket.id}`}>{ticket.firstWords}</Link>
                  </th>
                  <td data-label="Sent" className="no-wrap">
                    {when(ticket.opened)}
                  </td>
                  <td data-label="Status">
                    <span className={isOpen(ticket) ? 'tag' : 'tag tag-quiet'}>{ticket.status}</span>
                  </td>
                  <td data-label="Waiting for">{ticket.waitingFor ?? 'Nobody'}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
}

/** The support package: what we offer, the one the customer has, and the pretend payment for each month. */
export function PackageCard({ mine, onChanged }: { mine: MyHelp; onChanged: Changed }) {
  const { busy, error, run } = useWork();
  const [stopping, setStopping] = useState(false);
  const { opened, opener } = useFocusSwap<HTMLDivElement>(stopping);
  const [justPaid, rest] = useRest();
  const has = mine.yourPackage;
  // What we answered to what she did in this part. Help shows it too, but that is another part of her page.
  const [said, setSaid] = useState<string | null>(null);
  const note = useRef<HTMLParagraphElement>(null);
  useFocusWhenLost(said, note);
  function changed(next: MyHelp) {
    setSaid(next.says);
    onChanged(next);
  }

  /** What we said before is about something else: it goes away before each try. */
  function work(what: () => Promise<void>) {
    setSaid(null);
    void run(what);
  }

  function pay(paidUntil: string) {
    work(async () => {
      changed(await api.payPackageMonth(paidUntil, true));
      rest();
    });
  }
  const requestId = mine.homes[0].requestId;

  return (
    <section className="card" aria-labelledby="your-package">
      <h2 id="your-package">Your support package</h2>
      {said && (
        <p role="status" className="done-note" ref={note}>
          {said}
        </p>
      )}
      {has ? (
        <>
          <dl className="facts">
            <div>
              <dt>You have</dt>
              <dd>
                <strong>{has.name}</strong>, {dollars(has.priceCents)} a month
              </dd>
            </div>
            <div>
              <dt>Paid until</dt>
              <dd>
                {day(has.paidUntil)} {has.paidNow ? <span className="tag">Paid</span> : <span className="tag tag-late">Not paid</span>}
              </dd>
            </div>
            {has.nextReviewOn && (
              <div>
                <dt>Your yearly review call</dt>
                <dd>On or after {day(has.nextReviewOn)}</dd>
              </div>
            )}
          </dl>
          {!has.paidNow && (
            <p className="form-error" role="note">
              The month you paid for is over, so your package is resting. Pay the next month, and it works again.
            </p>
          )}
          <p className="demo-warning" role="note">
            <strong>This is a pretend payment.</strong> No card is needed, and no money moves.
          </p>
          {error && (
            <p className="form-error" role="alert">
              {error}
            </p>
          )}
          <div className="actions">
            <button
              type="button"
              className="button"
              disabled={busy || justPaid}
              onClick={() => pay(has.paidUntil)}
            >
              {busy ? 'One moment…' : justPaid ? 'Paid' : `Pay the next month: ${dollars(has.priceCents)}`}
            </button>
            <button
              type="button"
              className="button button-light"
              disabled={busy}
              onClick={() => work(async () => changed(await api.payPackageMonth(has.paidUntil, false)))}
            >
              Try a payment that fails
            </button>
            {!stopping && (
              <button type="button" className="button button-light" disabled={busy} ref={opener()} onClick={() => setStopping(true)}>
                Stop my package
              </button>
            )}
          </div>
          {stopping && (
            <div ref={opened} className="confirm" role="group" aria-label="Stop my package">
              <p>
                Stop your {has.name} package? You pay nothing more. What you paid for this month isn't paid back, and
                you can take a package again whenever you like.
              </p>
              <div className="actions">
                <button
                  type="button"
                  className="button button-danger"
                  disabled={busy}
                  onClick={() =>
                    work(async () => {
                      changed(await api.stopPackage());
                      setStopping(false);
                    })
                  }
                >
                  Yes, stop it
                </button>
                <button type="button" className="button button-light" disabled={busy} onClick={() => setStopping(false)}>
                  Keep my package
                </button>
              </div>
            </div>
          )}
          {has.months.length > 0 && (
            <Fold level={3} title="The months you paid" fact={`${has.months.length} ${has.months.length === 1 ? 'month' : 'months'}`}>
              <div className="table-wrap">
                <table className="stack" aria-label="The months you paid">
                  <thead>
                    <tr>
                      <th scope="col">Month</th>
                      <th scope="col">Amount</th>
                      <th scope="col">Paid on</th>
                    </tr>
                  </thead>
                  <tbody>
                    {has.months.map((month) => (
                      <tr key={month.from}>
                        <th scope="row">
                          {day(month.from)} to {day(month.until)}
                        </th>
                        <td data-label="Amount">{dollars(month.amountCents)}</td>
                        <td data-label="Paid on">{when(month.paidAt)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </Fold>
          )}
        </>
      ) : (
        <>
          <p>
            The help articles and your 12-month warranty are yours without a package. With a package, a team member
            answers your questions after the first 30 days too. You don't have to take one.
          </p>
          <div className="offers">
            <div className="offer">
              <h4>No package</h4>
              <p className="offer-price">$0</p>
              <p>The help articles, and your warranty.</p>
              <div className="actions">
                <span className="tag tag-quiet">What you have now</span>
              </div>
            </div>
            {mine.offers.map((offer) => (
              <Offer key={offer.key} offer={offer} busy={busy} take={(works) => work(async () => changed(await api.takePackage(requestId, offer.key, works)))} />
            ))}
          </div>
          <p className="demo-warning" role="note">
            <strong>This is a pretend payment.</strong> No card is needed, and no money moves. You pay month by month
            with a button, and you can stop whenever you like.
          </p>
          {error && (
            <p className="form-error" role="alert">
              {error}
            </p>
          )}
          {mine.offers.length > 0 && (
            <div className="actions">
              <button
                type="button"
                className="button button-light"
                disabled={busy}
                onClick={() => work(async () => changed(await api.takePackage(requestId, mine.offers[0].key, false)))}
              >
                Try a payment that fails
              </button>
            </div>
          )}
        </>
      )}
    </section>
  );
}

function Offer({ offer, busy, take }: { offer: PackageOffer; busy: boolean; take: (paymentWorks: boolean) => void }) {
  return (
    <div className="offer">
      <h4>{offer.name}</h4>
      <p className="offer-price">{dollars(offer.priceCents)} a month</p>
      <p className="long-words">{offer.whatIsInIt}</p>
      <div className="actions">
        <button type="button" className="button button-small" disabled={busy} onClick={() => take(true)}>
          Take {offer.name} and pay {dollars(offer.priceCents)}
        </button>
      </div>
    </div>
  );
}
