import { useState } from 'react';
import { Link } from 'react-router-dom';
import { api, type SupplierBill } from '../../shared/api';
import { Paged } from '../../shared/Pager';
import { Answer, useLoaded } from '../../shared/useLoaded';
import { useWork } from '../../shared/useWork';
import { dollars, when } from '../../shared/words';
import { isSecondClick } from '../secondClick';

/**
 * Finance's supplier bills: what we owe the supplier for an order, and what we paid. An accounting
 * role marks a bill as paid, once. Like every payment here it is pretend: no money moves.
 */
export function SupplierBills({ portalKey }: { portalKey: string }) {
  const [bills, again, show] = useLoaded(() => api.supplierBills());
  const [done, setDone] = useState<string | null>(null);
  const { busy, error, run } = useWork();

  function pay(bill: SupplierBill) {
    setDone(null);
    void run(async () => {
      show(await api.paySupplierBill(bill.id));
      setDone(`You paid the supplier ${dollars(bill.amountCents)} for ${bill.customer}'s order.`);
    });
  }

  return (
    <section className="card" aria-labelledby="supplier-bills">
      <div className="card-top">
        <h2 id="supplier-bills">Supplier bills</h2>
        <button type="button" className="button button-light button-small" onClick={again}>
          Look again
        </button>
      </div>
      <p className="quiet">
        When Supply Chain places an order, the supplier's bill comes here. Finance pays it. A paid bill is never changed
        or deleted.
      </p>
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
      <Answer loaded={bills} again={again} loading="Loading the supplier bills…">
        {(rows) => {
          const toPay = rows.filter((row) => row.paidAt === null);
          const paid = rows.filter((row) => row.paidAt !== null);
          return (
            <>
              <h3 className="work-title">Bills to pay</h3>
              {toPay.length === 0 ? (
                <p className="empty">No supplier bill waits to be paid.</p>
              ) : (
                <Paged rows={toPay} label="Pages of the supplier bills to pay">
                  {(shown) => (
                    <div className="table-wrap">
                      <table className="stack" aria-label="Supplier bills to pay">
                        <thead>
                          <tr>
                            <th scope="col">Order for</th>
                            <th scope="col">Amount</th>
                            <th scope="col">Ordered</th>
                            <th scope="col">Pay</th>
                          </tr>
                        </thead>
                        <tbody>
                          {shown.map((bill) => (
                            <tr key={bill.id}>
                              <th scope="row">
                                <Link to={`/portal/${portalKey}/customers/${bill.customerId}`}>{bill.customer}</Link>
                              </th>
                              <td data-label="Amount">{dollars(bill.amountCents)}</td>
                              <td data-label="Ordered" className="no-wrap">
                                {when(bill.createdAt)}
                              </td>
                              <td data-label="Pay">
                                {bill.youMayPay ? (
                                  <button
                                    type="button"
                                    className="button button-small"
                                    disabled={busy}
                                    aria-label={`Pay the supplier ${dollars(bill.amountCents)} for ${bill.customer}'s order`}
                                    onClick={(event) => !isSecondClick(event) && pay(bill)}
                                  >
                                    Mark as paid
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
              {toPay.some((bill) => bill.youMayPay) && (
                <p className="demo-warning" role="note">
                  <strong>This is a pretend payment.</strong> No money moves, and the supplier is made up.
                </p>
              )}

              <h3 className="work-title">Bills paid</h3>
              {paid.length === 0 ? (
                <p className="empty">No supplier bill has been paid yet.</p>
              ) : (
                <Paged rows={paid} label="Pages of the supplier bills paid">
                  {(shown) => (
                    <div className="table-wrap">
                      <table className="stack" aria-label="Supplier bills paid">
                        <thead>
                          <tr>
                            <th scope="col">Paid</th>
                            <th scope="col">Order for</th>
                            <th scope="col">Amount</th>
                            <th scope="col">Who paid it</th>
                          </tr>
                        </thead>
                        <tbody>
                          {shown.map((bill) => (
                            <tr key={bill.id}>
                              <th scope="row" className="no-wrap">
                                {when(bill.paidAt!)}
                              </th>
                              <td data-label="Order for">
                                <Link to={`/portal/${portalKey}/customers/${bill.customerId}`}>{bill.customer}</Link>
                              </td>
                              <td data-label="Amount">{dollars(bill.amountCents)}</td>
                              <td data-label="Who paid it">{bill.paidBy}</td>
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
