import { useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { api, type Refund } from '../../shared/api';
import { Paged } from '../../shared/Pager';
import { Answer, useLoaded } from '../../shared/useLoaded';
import { useWork } from '../../shared/useWork';
import { centsOf, dollars, when } from '../../shared/words';

/** One line that says what happened to a refund: who decided it, and whether Finance has paid it. */
export function RefundOutcome({ refund }: { refund: Refund }) {
  if (refund.state === 'Waiting') return <>Waits for the customer support manager</>;
  if (refund.state === 'Refused') {
    return (
      <>
        Refused by {refund.decidedBy}: <span className="long-words">{refund.decidedWhy}</span>
      </>
    );
  }
  return (
    <>
      {dollars(refund.approvedCents ?? 0)} approved{' '}
      {refund.byPolicy
        ? 'by our refund policy'
        : refund.withinLimit
          ? `by ${refund.askedBy} alone, within the $100 for one customer`
          : `by ${refund.decidedBy}`}
      {refund.decidedWhy && (
        <>
          : <span className="long-words">{refund.decidedWhy}</span>
        </>
      )}
      . {refund.paidAt ? `${refund.paidBy} paid it on ${when(refund.paidAt)}.` : 'Finance has not paid it yet.'}
    </>
  );
}

/**
 * Customer Service's refund requests. Our refund policy approves some by itself. The ones it leaves
 * open wait here for the customer support manager, who approves an amount or refuses, with a reason.
 */
export function RefundsToDecide({ portalKey, you = null }: { portalKey: string; you?: string | null }) {
  const [refunds, again, show] = useLoaded(() => api.refundsToDecide());
  const [done, setDone] = useState<string | null>(null);

  return (
    <section className="card" aria-labelledby="refunds-to-decide">
      <div className="card-top">
        <h2 id="refunds-to-decide">Refunds to decide</h2>
        <button type="button" className="button button-light button-small" onClick={again}>
          Look again
        </button>
      </div>
      <p className="quiet">
        A customer who cancels two working days or more before the installation gets the whole first payment back:
        our refund policy approves that by itself. A later cancellation waits here. From a ticket, a customer support
        specialist approves up to $100 for one customer in all, and anything above that waits here too. The customer
        support manager decides what waits, and never decides a refund they asked for themselves. Finance pays what is
        approved.
      </p>
      {done && (
        <p role="status" className="done-note">
          {done}
        </p>
      )}
      <Answer loaded={refunds} again={again} loading="Loading the refunds…">
        {(rows) => {
          const waiting = rows.filter((row) => row.state === 'Waiting');
          const decided = rows.filter((row) => row.state !== 'Waiting');
          return (
            <>
              {waiting.length === 0 ? (
                <p className="empty">No refund waits for a decision.</p>
              ) : (
                waiting.map((refund) => (
                  <article className="quote" key={refund.id} aria-label={`Refund for ${refund.customer}`}>
                    <h3>
                      <Link to={`/portal/${portalKey}/customers/${refund.customerId}`}>{refund.customer}</Link>
                    </h3>
                    <p className="long-words">{refund.why}</p>
                    <dl className="facts">
                      <div>
                        <dt>Asked</dt>
                        <dd>
                          {when(refund.askedAt)}, by {refund.askedBy ?? 'the customer'}
                        </dd>
                      </div>
                      {refund.ticketId !== null && refund.ticketId !== undefined && (
                        <div>
                          <dt>Asked in</dt>
                          <dd>
                            <Link to={`/portal/${portalKey}/tickets/${refund.ticketId}`}>Ticket {refund.ticketId}</Link>
                          </dd>
                        </div>
                      )}
                      <div>
                        <dt>At most</dt>
                        <dd>{dollars(refund.mostCents)}</dd>
                      </div>
                      {refund.amountCents !== null && (
                        <div>
                          <dt>Asked for</dt>
                          <dd>{dollars(refund.amountCents)}</dd>
                        </div>
                      )}
                    </dl>
                    {refund.youMayDecide ? (
                      <Decide
                        refund={refund}
                        onTry={() => setDone(null)}
                        onDecided={(rows, said) => {
                          show(rows);
                          setDone(said);
                        }}
                      />
                    ) : (
                      <p className="quiet">
                        {you !== null && refund.askedBy !== null && refund.askedBy.startsWith(you)
                          ? 'You asked for this refund, so someone else decides it.'
                          : 'The customer support manager decides this refund.'}
                      </p>
                    )}
                  </article>
                ))
              )}

              {decided.length > 0 && (
                <>
                  <h3 className="work-title">Decided</h3>
                  <Paged rows={decided} label="Pages of the refunds that are decided">
                    {(shown) => (
                      <div className="table-wrap">
                        <table className="stack" aria-label="Refunds that are decided">
                          <thead>
                            <tr>
                              <th scope="col">Customer</th>
                              <th scope="col">Why it was asked</th>
                              <th scope="col">What happened</th>
                            </tr>
                          </thead>
                          <tbody>
                            {shown.map((refund) => (
                              <tr key={refund.id}>
                                <th scope="row">
                                  <Link to={`/portal/${portalKey}/customers/${refund.customerId}`}>{refund.customer}</Link>
                                </th>
                                <td data-label="Why it was asked" className="long-text">
                                  {refund.why}
                                </td>
                                <td data-label="What happened" className="long-text">
                                  {/* One piece: on a phone the cell is a grid, and each piece in it takes a place of its own. */}
                                  <span>
                                    <RefundOutcome refund={refund} />
                                  </span>
                                </td>
                              </tr>
                            ))}
                          </tbody>
                        </table>
                      </div>
                    )}
                  </Paged>
                </>
              )}
            </>
          );
        }}
      </Answer>
    </section>
  );
}

function Decide({
  refund,
  onTry,
  onDecided,
}: {
  refund: Refund;
  onTry: () => void;
  onDecided: (rows: Refund[], said: string) => void;
}) {
  const [approve, setApprove] = useState<boolean | null>(null);
  const [amount, setAmount] = useState('');
  const [why, setWhy] = useState('');
  const { busy, error, setError, run } = useWork();
  const most = dollars(refund.mostCents);

  function save(event: FormEvent) {
    event.preventDefault();
    onTry();
    if (approve === null) return setError('Choose: approve an amount, or refuse.');
    const cents = approve ? centsOf(amount) : null;
    if (approve && (cents === null || cents < 1 || cents > refund.mostCents)) {
      return setError(`Type an amount from $0.01 to ${most}. A refund is never more than what the customer paid.`);
    }
    if (why.trim() === '') return setError(approve ? 'Write why you approve this amount.' : 'Write why you refuse. The customer reads it.');
    void run(async () =>
      onDecided(
        await api.decideRefund(refund.id, approve, cents, why),
        approve
          ? `You approved ${dollars(cents ?? 0)} for ${refund.customer}. Finance pays it, and the customer got an email.`
          : `You refused the refund for ${refund.customer}. The customer got an email with your reason.`,
      ),
    );
  }

  return (
    <form className="plain-form work-form" aria-label={`Decide the refund for ${refund.customer}`} noValidate onSubmit={save}>
      <fieldset>
        <legend>Your decision</legend>
        <label className="choice">
          <input type="radio" name={`decide-${refund.id}`} checked={approve === true} disabled={busy} onChange={() => setApprove(true)} />
          Approve an amount
        </label>
        <label className="choice">
          <input type="radio" name={`decide-${refund.id}`} checked={approve === false} disabled={busy} onChange={() => setApprove(false)} />
          Refuse
        </label>
      </fieldset>
      {approve === true && (
        <label>
          Amount in dollars
          <span className="hint">At most {most}: what the customer paid.</span>
          <input type="text" inputMode="decimal" value={amount} maxLength={12} disabled={busy} onChange={(e) => setAmount(e.target.value)} />
        </label>
      )}
      <label>
        Your reason
        <span className="hint">The customer reads it in our email.</span>
        <textarea rows={3} value={why} maxLength={500} disabled={busy} onChange={(e) => setWhy(e.target.value)} />
      </label>
      {error && (
        <p className="form-error" role="alert">
          {error}
        </p>
      )}
      <div className="actions">
        <button type="submit" className="button" disabled={busy}>
          {busy ? 'Saving…' : 'Save my decision'}
        </button>
      </div>
    </form>
  );
}
