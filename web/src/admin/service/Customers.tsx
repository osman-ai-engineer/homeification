import { Link } from 'react-router-dom';
import { api } from '../../shared/api';
import { Paged } from '../../shared/Pager';
import { Answer, useLoaded } from '../../shared/useLoaded';
import { day, dollars, when } from '../../shared/words';

/**
 * The customers Operations handed over to Customer Service: their home is finished. Each record has
 * the full list of what is in the home and where.
 */
export function Customers({ portalKey }: { portalKey: string }) {
  const [customers, again] = useLoaded(() => api.handedCustomers());

  return (
    <section className="card" aria-labelledby="customers">
      <div className="card-top">
        <h2 id="customers">Customers</h2>
        <button type="button" className="button button-light button-small" onClick={again}>
          Look again
        </button>
      </div>
      <p className="quiet">
        Customers whose home is finished. Operations handed them over to us when they signed their test list. Their
        first 30 days of help are free, and everything we installed has a 12-month warranty. Open a record for the
        full list of what is in the home, room by room.
      </p>
      <Answer loaded={customers} again={again} loading="Loading the customers…">
        {(rows) =>
          rows.length === 0 ? (
            <p className="empty">No home is finished yet.</p>
          ) : (
            <Paged rows={rows} label="Pages of the customers">
              {(shown) => (
                <div className="table-wrap">
                  <table className="stack" aria-label="Customers">
                    <thead>
                      <tr>
                        <th scope="col">Customer</th>
                        <th scope="col">Finished on</th>
                        <th scope="col">In the home</th>
                        <th scope="col">Free help until</th>
                        <th scope="col">Warranty until</th>
                        <th scope="col">Last payment</th>
                      </tr>
                    </thead>
                    <tbody>
                      {shown.map((row) => (
                        <tr key={row.requestId}>
                          <th scope="row">
                            <Link to={`/portal/${portalKey}/customers/${row.customerId}`}>{row.customer}</Link>
                            <br />
                            <span className="quiet long-words">{row.address ?? 'No address'}</span>
                          </th>
                          <td data-label="Finished on">{when(row.finishedAt)}</td>
                          <td data-label="In the home">
                            {row.pieces} smart devices in {row.rooms} {row.rooms === 1 ? 'room' : 'rooms'}
                          </td>
                          <td data-label="Free help until">
                            <span>
                              {day(row.freeHelpUntil)} {row.freeHelpNow ? <span className="tag">Free now</span> : <span className="tag tag-quiet">Over</span>}
                            </span>
                          </td>
                          <td data-label="Warranty until">
                            <span>
                              {day(row.warrantyUntil)} {row.warrantyNow ? <span className="tag">Under warranty</span> : <span className="tag tag-quiet">Over</span>}
                            </span>
                          </td>
                          <td data-label="Last payment">
                            {row.openCents > 0 ? <span className="tag tag-late">{dollars(row.openCents)} open</span> : 'Paid'}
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
