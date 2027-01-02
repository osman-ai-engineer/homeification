import { useState } from 'react';
import { Link } from 'react-router-dom';
import { api, type Refund } from '../../shared/api';
import { Paged } from '../../shared/Pager';
import { Answer, useLoaded } from '../../shared/useLoaded';
import { useWork } from '../../shared/useWork';
import { dollars, when } from '../../shared/words';
import { isSecondClick } from '../secondClick';

/**
 * Finance's refunds: the approved ones that still have to be paid, and the ones we paid. An
 * accounting role presses "Pay the refund". Like every payment here it is pretend: no money moves.
 */
export function Refunds({ portalKey }: { portalKey: string }) {
  const [refunds, again, show] = useLoaded(() => api.refundsForFinance());
  const [done, setDone] = useState<string | null>(null);
  const { busy, error, run } = useWork();

  function pay(refund: Refund) {
    setDone(null);
    void run(async () => {
      show(await api.payRefund(refund.id));
      setDone(`You paid ${dollars(refund.approvedCents ?? 0)} back to ${refund.customer}. The customer got an email.`);
    });
  }

  return (
    <section className="card" aria-labelledby="refunds">
      <div className="card-top">
        <h2 id="refunds">Refunds</h2>
        <button type="button" className="button button-light button-small" onClick={again}>
          Look again
        </button>
      </div>
      <p className="quiet">
        A refund comes here only after it was approved: by our refund policy, or by the customer support manager.
        Finance pays exactly the approved amount, once. A paid refund is never changed or deleted.
      </p>
      {done && (
        <p role="status" className="done-note">
          {done}
        </p>
      )}
      {error && (
        <p className="form-error" role="alert">
          {error}
        </p>
      )}
      <Answer loaded={refunds} again={again} loading="Loading the refunds…">
        {(rows) => {
          const toPay = rows.filter((row) => row.paidAt === null);
          const paid = rows.filter((row) => row.paidAt !== null);
          const mayPay = rows.some((row) => row.youMayPay);
          return (
            <>
              <h3 className="work-title">Refunds to pay</h3>
              {toPay.length === 0 ? (
                <p className="empty">No refund waits to be paid.</p>
              ) : (
                <Paged rows={toPay} label="Pages of the refunds to pay">
                  {(shown) => (
                    <div className="table-wrap">
                      <table className="stack" aria-label="Refunds to pay">
                        <thead>
                          <tr>
                            <th scope="col">Customer</th>
                            <th scope="col">Amount</th>
                            <th scope="col">Approved</th>
                            <th scope="col">Why</th>
                            <th scope="col">Pay</th>
                          </tr>
                        </thead>
                        <tbody>
                          {shown.map((refund) => (
                            <tr key={refund.id}>
                              <th scope="row">
                                <Link to={`/portal/${portalKey}/customers/${refund.customerId}`}>{refund.customer}</Link>
                              </th>
                              <td data-label="Amount">{dollars(refund.approvedCents ?? 0)}</td>
                              <td data-label="Approved">
                                {refund.byPolicy ? 'By our refund policy' : `By ${refund.decidedBy}`}
                                {refund.decidedAt && `, ${when(refund.decidedAt)}`}
                              </td>
                              <td data-label="Why" className="long-text">
                                {refund.why}
                              </td>
                              <td data-label="Pay">
                                {refund.youMayPay ? (
                                  <button
                                    type="button"
                                    className="button button-small"
                                    disabled={busy}
                                    aria-label={`Pay the refund of ${dollars(refund.approvedCents ?? 0)} to ${refund.customer}`}
                                    onClick={(event) => !isSecondClick(event) && pay(refund)}
                                  >
                                    Pay the refund
                                  </button>
                                ) : (
                                  'An accounting role pays it'
                                )}
                              </td>
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    </div>
                  )}
                </Paged>
              )}
              {toPay.length > 0 && mayPay && (
                <p className="demo-warning" role="note">
                  <strong>This is a pretend payment.</strong> No money moves.
                </p>
              )}

              <h3 className="work-title">Refunds paid</h3>
              {paid.length === 0 ? (
                <p className="empty">No refund has been paid yet.</p>
              ) : (
                <Paged rows={paid} label="Pages of the refunds paid">
                  {(shown) => (
                    <div className="table-wrap">
                      <table className="stack" aria-label="Refunds paid">
                        <thead>
                          <tr>
                            <th scope="col">Paid</th>
                            <th scope="col">Customer</th>
                            <th scope="col">Amount</th>
                            <th scope="col">Who paid it</th>
                            <th scope="col">Approved</th>
                          </tr>
                        </thead>
                        <tbody>
                          {shown.map((refund) => (
                            <tr key={refund.id}>
                              <th scope="row" className="no-wrap">
                                {when(refund.paidAt!)}
                              </th>
                              <td data-label="Customer">
                                <Link to={`/portal/${portalKey}/customers/${refund.customerId}`}>{refund.customer}</Link>
                              </td>
                              <td data-label="Amount">{dollars(refund.approvedCents ?? 0)}</td>
                              <td data-label="Who paid it">{refund.paidBy}</td>
                              <td data-label="Approved">{refund.byPolicy ? 'By our refund policy' : `By ${refund.decidedBy}`}</td>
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
