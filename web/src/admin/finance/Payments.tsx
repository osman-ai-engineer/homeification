import { Link } from 'react-router-dom';
import { api } from '../../shared/api';
import { Paged } from '../../shared/Pager';
import { Answer, useLoaded } from '../../shared/useLoaded';
import { dollars, when } from '../../shared/words';

/** Finance's list of every pretend payment: what it was for, the amount, and whether it worked. Nothing is changed here. */
export function PaymentsPage({ portalKey }: { portalKey: string }) {
  const [payments, again] = useLoaded(() => api.payments());

  return (
    <section className="card" aria-labelledby="payments">
      <div className="card-top">
        <h2 id="payments">Payments</h2>
        <button type="button" className="button button-light button-small" onClick={again}>
          Look again
        </button>
      </div>
      <p className="quiet">
        Every payment a customer tried, newest first. Payments here are pretend: a button, an amount, and whether it
        worked. No card number is ever saved. A payment is never changed or deleted.
      </p>
      <Answer loaded={payments} again={again} loading="Loading the payments…">
        {(rows) =>
          rows.length === 0 ? (
            <p className="empty">No customer has paid anything yet.</p>
          ) : (
            <Paged rows={rows} label="Pages of the payments">
              {(shown) => (
                <div className="table-wrap">
                  <table className="stack" aria-label="Payments">
                    <thead>
                      <tr>
                        <th scope="col">When</th>
                        <th scope="col">Customer</th>
                        <th scope="col">What it was for</th>
                        <th scope="col">Amount</th>
                        <th scope="col">Did it work?</th>
                      </tr>
                    </thead>
                    <tbody>
                      {shown.map((payment) => (
                        <tr key={payment.id}>
                          <th scope="row" className="no-wrap">
                            {when(payment.paidAt)}
                          </th>
                          <td data-label="Customer">
                            <Link to={`/portal/${portalKey}/customers/${payment.customerId}`}>{payment.customer}</Link>
                          </td>
                          <td data-label="What it was for">{payment.whatFor}</td>
                          <td data-label="Amount">{dollars(payment.amountCents)}</td>
                          <td data-label="Did it work?">
                            {payment.worked ? <span className="tag">Paid</span> : <span className="tag tag-late">Failed</span>}
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </Paged>
          )
        }
      </Answer>
    </section>
  );
}
