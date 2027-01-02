import { Link } from 'react-router-dom';
import { api } from '../../shared/api';
import { Paged } from '../../shared/Pager';
import { Answer, useLoaded } from '../../shared/useLoaded';
import { dollars, when } from '../../shared/words';
import { RequestList } from './CustomersWaiting';

/**
 * The sales manager's first page: the quotes above $5,000 that wait for a check, and the quotes
 * that are late. Nobody checks their own quote.
 */
export function QuotesToCheck({ portalKey }: { portalKey: string }) {
  const [quotes, again] = useLoaded(() => api.quotesToCheck());
  const [late, againLate] = useLoaded(() => api.quotesLate());

  return (
    <>
      <section className="card" aria-labelledby="quotes-to-check">
        <div className="card-top">
          <h2 id="quotes-to-check">Quotes above $5,000</h2>
          <button
            type="button"
            className="button button-light button-small"
            onClick={() => {
              again();
              againLate();
            }}
          >
            Look again
          </button>
        </div>
        <p className="quiet">
          A sales specialist sends a quote of up to $5,000 alone. Above that, the sales manager checks it before it is
          sent. Open the customer's record to check a quote, or to send it back.
        </p>
        <Answer loaded={quotes} again={again} loading="Loading the quotes to check…">
          {(rows) =>
            rows.length === 0 ? (
              <p className="empty">No quote is waiting for a check.</p>
            ) : (
              <Paged rows={rows} label="Pages of the quotes to check">
                {(shown) => (
                  <div className="table-wrap">
                    <table className="stack" aria-label="Quotes above $5,000 to check">
                      <thead>
                        <tr>
                          <th scope="col">Customer</th>
                          <th scope="col">Total</th>
                          <th scope="col">Who wrote it</th>
                          <th scope="col">When</th>
                          <th scope="col">What to do</th>
                        </tr>
                      </thead>
                      <tbody>
                        {shown.map((row) => (
                          <tr key={row.quoteId}>
                            <th scope="row">
                              <Link to={`/portal/${portalKey}/customers/${row.customerId}`}>{row.customer}</Link>
                            </th>
                            <td data-label="Total">{dollars(row.totalCents)}</td>
                            <td data-label="Who wrote it">{row.writtenBy}</td>
                            <td data-label="When">{when(row.writtenAt)}</td>
                            <td data-label="What to do">
                              {row.yours ? 'You wrote it, so someone else has to check it' : 'Check it on the record'}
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

      <section className="card" aria-labelledby="quotes-late">
        <h2 id="quotes-late">Quotes that are late</h2>
        <p className="quiet">
          A quote is sent within two working days after the list and photos arrive. After that the request shows up
          here, and the customer gets an email that says their price is taking longer.
        </p>
        <RequestList
          loaded={late}
          again={againLate}
          portalKey={portalKey}
          label="Quotes that are late"
          loading="Loading the quotes that are late…"
          empty="No quote is late."
        />
      </section>
    </>
  );
}
