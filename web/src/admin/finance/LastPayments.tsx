import { useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { api, type LastPaymentRow } from '../../shared/api';
import { Paged } from '../../shared/Pager';
import { Answer, useLoaded } from '../../shared/useLoaded';
import { useWork } from '../../shared/useWork';
import { day, dollars, when } from '../../shared/words';

type Changed = (rows: LastPaymentRow[]) => void;

/**
 * Finance's last payments: the ones we are waiting for first, each with what is due (a reminder on
 * day 3, a call on day 7, a way to pay in parts on day 30), then the ones that are paid.
 */
export function LastPayments({ portalKey }: { portalKey: string }) {
  const [payments, again, show] = useLoaded(() => api.lastPayments());

  return (
    <section className="card" aria-labelledby="last-payments">
      <div className="card-top">
        <h2 id="last-payments">Last payments</h2>
        <button type="button" className="button button-light button-small" onClick={again}>
          Look again
        </button>
      </div>
      <p className="quiet">
        A customer pays the last payment when they sign their test list. If that payment fails, the list is still
        signed, and their help and their warranty go on. We send a reminder on day 3, call on day 7, and on day 30 we
        agree on a way to pay in parts.
      </p>
      <Answer loaded={payments} again={again} loading="Loading the last payments…">
        {(rows) => {
          const open = rows.filter((row) => row.money.openCents > 0);
          const paid = rows.filter((row) => row.money.openCents <= 0);
          return (
            <>
              <h3 className="work-title">Payments we're waiting for</h3>
              {open.length === 0 ? (
                <p className="empty">No last payment is open.</p>
              ) : (
                <ul className="job-list" aria-label="Payments we're waiting for">
                  {open.map((row) => (
                    <OpenRow key={row.requestId} row={row} portalKey={portalKey} onChanged={show} />
                  ))}
                </ul>
              )}
              <h3 className="work-title">Paid</h3>
              {paid.length === 0 ? (
                <p className="empty">No last payment is paid yet.</p>
              ) : (
                <Paged rows={paid} label="Pages of the last payments that are paid">
                  {(shown) => (
                    <div className="table-wrap">
                      <table className="stack" aria-label="Last payments that are paid">
                        <thead>
                          <tr>
                            <th scope="col">Customer</th>
                            <th scope="col">Signed the list on</th>
                            <th scope="col">Last payment</th>
                            <th scope="col">Paid</th>
                          </tr>
                        </thead>
                        <tbody>
                          {shown.map((row) => (
                            <tr key={row.requestId}>
                              <th scope="row">
                                <Link to={`/portal/${portalKey}/customers/${row.customerId}`}>{row.customer}</Link>
                              </th>
                              <td data-label="Signed the list on">{when(row.signedAt)}</td>
                              <td data-label="Last payment">{dollars(row.money.lastPaymentCents)}</td>
                              <td data-label="Paid">
                                {dollars(row.money.paidCents)}
                                {row.money.plan && `, in ${row.money.plan.parts.length} parts`}
                              </td>
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    </div>
                  )}
                </Paged>
              )}
            </>
          );
        }}
      </Answer>
    </section>
  );
}

function OpenRow({ row, portalKey, onChanged }: { row: LastPaymentRow; portalKey: string; onChanged: Changed }) {
  const first = row.customer.split(' ')[0];
  const plan = row.money.plan;
  return (
    <li className="aside-card">
      <h4>
        <Link to={`/portal/${portalKey}/customers/${row.customerId}`}>{row.customer}</Link>{' '}
        <span className="tag tag-late">{dollars(row.money.openCents)} open</span>
      </h4>
      {row.toDo && (
        <p>
          <strong>{row.toDo}</strong> {row.late && <span className="tag tag-late">Late</span>}
        </p>
      )}
      <dl className="facts">
        <div>
          <dt>Last payment</dt>
          <dd>
            {dollars(row.money.lastPaymentCents)}: {dollars(row.money.paidCents)} paid, {dollars(row.money.openCents)} open
          </dd>
        </div>
        <div>
          <dt>Open since</dt>
          <dd>
            {when(row.signedAt)}, day {row.daysOpen}
          </dd>
        </div>
        <div>
          <dt>Phone</dt>
          <dd>
            <a href={`tel:${row.phone}`}>{row.phone}</a>
          </dd>
        </div>
        <div>
          <dt>Our calls</dt>
          <dd>{row.calls === 0 ? 'None yet' : `${row.calls}${row.lastCallAt ? `, the last on ${when(row.lastCallAt)}` : ''}`}</dd>
        </div>
      </dl>
      {plan && (
        <div className="table-wrap">
          <table className="stack" aria-label={`${first}'s parts`}>
            <thead>
              <tr>
                <th scope="col">Part</th>
                <th scope="col">Pay by</th>
                <th scope="col">Amount</th>
                <th scope="col">Paid?</th>
              </tr>
            </thead>
            <tbody>
              {plan.parts.map((part) => (
                <tr key={part.position}>
                  <th scope="row">Part {part.position}</th>
                  <td data-label="Pay by">{day(part.dueDay)}</td>
                  <td data-label="Amount">{dollars(part.amountCents)}</td>
                  <td data-label="Paid?">{part.paidAt ? `Paid on ${when(part.paidAt)}` : 'Not yet'}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      {/* Only the call starts again once it is saved: a way to pay that is half typed stays. */}
      {row.mayCall && <CallForm key={row.calls} row={row} first={first} onChanged={onChanged} />}
      {row.mayAgreeParts && <PartsForm row={row} first={first} onChanged={onChanged} />}
      {!row.mayCall && <p className="quiet">The Accounting team calls the customer, and agrees on a way to pay in parts.</p>}
    </li>
  );
}

function CallForm({ row, first, onChanged }: { row: LastPaymentRow; first: string; onChanged: Changed }) {
  const [answered, setAnswered] = useState<boolean | null>(null);
  const [about, setAbout] = useState('');
  const [wrong, setWrong] = useState<string | null>(null);
  const { busy, error, run } = useWork();

  function send(event: FormEvent) {
    event.preventDefault();
    if (answered === null) return setWrong(`Choose: ${first} answered, or didn't.`);
    if (answered && about.trim() === '') return setWrong(`Write what ${first} said.`);
    setWrong(null);
    void run(async () => onChanged(await api.callAboutLastPayment(row.requestId, row.calls, answered, about)));
  }
  return (
    <details className="job-more">
      <summary>Save a call to {first}</summary>
      <form className="plain-form" onSubmit={send} noValidate aria-label={`Save a call to ${first}`}>
        <fieldset>
          <legend>Did {first} answer?</legend>
          <label className="choice">
            <input type="radio" name={`answered-${row.requestId}`} checked={answered === true} onChange={() => setAnswered(true)} />
            Yes
          </label>
          <label className="choice">
            <input type="radio" name={`answered-${row.requestId}`} checked={answered === false} onChange={() => setAnswered(false)} />
            No answer
          </label>
        </fieldset>
        <label>
          What {first} said
          <textarea rows={2} maxLength={1000} value={about} onChange={(e) => setAbout(e.target.value)} />
        </label>
        {(wrong ?? error) && (
          <p className="form-error" role="alert">
            {wrong ?? error}
          </p>
        )}
        <div className="actions">
          <button type="submit" className="button button-light" disabled={busy}>
            Save the call
          </button>
        </div>
      </form>
    </details>
  );
}

function PartsForm({ row, first, onChanged }: { row: LastPaymentRow; first: string; onChanged: Changed }) {
  const [parts, setParts] = useState('3');
  const [firstDay, setFirstDay] = useState('');
  const [wrong, setWrong] = useState<string | null>(null);
  const { busy, error, run } = useWork();
  const howMany = Number(parts);
  const each = Number.isInteger(howMany) && howMany >= 2 && howMany <= 12 ? Math.ceil(row.money.openCents / howMany) : null;

  function send(event: FormEvent) {
    event.preventDefault();
    if (each === null) return setWrong('Choose 2 to 12 parts.');
    if (firstDay === '') return setWrong('Choose the day of the first part.');
    setWrong(null);
    void run(async () => onChanged(await api.agreeParts(row.requestId, howMany, firstDay)));
  }
  return (
    <details className="job-more">
      <summary>Agree on a way to pay in parts</summary>
      <form className="plain-form" onSubmit={send} noValidate aria-label={`A way to pay in parts for ${first}`}>
        <p className="quiet">
          Agree it with {first} on the phone first. The parts are equal, one a month, and {first} pays each one on their
          own page. It is saved once, and not changed.
        </p>
        <div className="form-row">
          <label>
            How many parts
            <input type="number" min={2} max={12} value={parts} onChange={(e) => setParts(e.target.value)} />
          </label>
          <label>
            The first part is due on
            <input type="date" value={firstDay} onChange={(e) => setFirstDay(e.target.value)} />
          </label>
        </div>
        {each !== null && (
          <p>
            {dollars(row.money.openCents)} in {howMany} parts: about {dollars(each)} each.
          </p>
        )}
        {(wrong ?? error) && (
          <p className="form-error" role="alert">
            {wrong ?? error}
          </p>
        )}
        <div className="actions">
          <button type="submit" className="button button-light" disabled={busy}>
            Save the way to pay
          </button>
        </div>
      </form>
    </details>
  );
}
