import { Link } from 'react-router-dom';
import { api, type TicketRow } from '../../shared/api';
import { Paged } from '../../shared/Pager';
import { Answer, useLoaded } from '../../shared/useLoaded';
import { when } from '../../shared/words';
import { isOpen } from '../../shared/openTicket';

/**
 * Customer Service's tickets. First the ones that wait for us, then the ones that wait for whoever
 * asked or for Operations, then the ones that are over. The backend puts them in order: in the first
 * two parts a customer with the Care package comes first, and after that the oldest ticket. In the
 * last part the one that ended last comes first.
 */
export function Tickets({ portalKey }: { portalKey: string }) {
  const [tickets, again] = useLoaded(() => api.tickets());

  return (
    <section className="card" aria-labelledby="tickets">
      <div className="card-top">
        <h2 id="tickets">Tickets</h2>
        <button type="button" className="button button-light button-small" onClick={again}>
          Look again
        </button>
      </div>
      <p className="quiet">
        A ticket is a question or a problem, from a customer's own page or from the contact form. We answer on the next
        working day. Customers with the Care package are answered first, then the oldest ticket. A ticket is solved
        only when the customer says so.
      </p>
      <Answer loaded={tickets} again={again} loading="Loading the tickets…">
        {(rows) => {
          const forUs = rows.filter((row) => isOpen(row) && row.waitingFor === 'Customer Service');
          const forOthers = rows.filter((row) => isOpen(row) && row.waitingFor !== 'Customer Service');
          const over = rows.filter((row) => !isOpen(row));
          return (
            <>
              <h3 className="work-title">Waiting for us</h3>
              {forUs.length === 0 ? (
                <p className="empty">No ticket waits for us.</p>
              ) : (
                <TicketTable rows={forUs} portalKey={portalKey} label="Tickets waiting for us" />
              )}
              {forOthers.length > 0 && (
                <>
                  <h3 className="work-title">Answered: waiting for someone else</h3>
                  <TicketTable rows={forOthers} portalKey={portalKey} label="Tickets waiting for someone else" />
                </>
              )}
              {over.length > 0 && (
                <>
                  <h3 className="work-title">Solved or closed</h3>
                  <TicketTable rows={over} portalKey={portalKey} label="Tickets that are solved or closed" />
                </>
              )}
            </>
          );
        }}
      </Answer>
    </section>
  );
}

function TicketTable({ rows, portalKey, label }: { rows: TicketRow[]; portalKey: string; label: string }) {
  return (
    <Paged rows={rows} label={`Pages of ${label.toLowerCase()}`}>
      {(shown) => (
        <div className="table-wrap">
          <table className="stack" aria-label={label}>
            <thead>
              <tr>
                <th scope="col">From</th>
                <th scope="col">What they wrote</th>
                <th scope="col">Arrived</th>
                <th scope="col">Status</th>
                <th scope="col">Who has it</th>
                <th scope="col">Waiting for</th>
              </tr>
            </thead>
            <tbody>
              {shown.map((row) => (
                <tr key={row.ticketId}>
                  <th scope="row">
                    <Link to={`/portal/${portalKey}/tickets/${row.ticketId}`} aria-label={`Open the ticket of ${row.from}, number ${row.ticketId}`}>
                      {row.from}
                    </Link>
                    <br />
                    {row.fromContactForm ? (
                      <span className="tag tag-quiet">Contact form</span>
                    ) : row.packageName ? (
                      <span className={row.care ? 'tag' : 'tag tag-quiet'}>{row.packageName}</span>
                    ) : (
                      <span className="quiet">No package</span>
                    )}
                    {row.yours && (
                      <>
                        {' '}
                        <span className="tag">Yours</span>
                      </>
                    )}
                  </th>
                  <td data-label="What they wrote" className="long-text">
                    {/* One piece: on a phone the cell is a grid, and each piece in it takes a place of its own. */}
                    <span>
                      {!row.fromContactForm && row.kind !== 'Question' && <strong>{row.kind}: </strong>}
                      {row.firstWords}
                    </span>
                  </td>
                  <td data-label="Arrived" className="no-wrap">
                    {when(row.opened)}
                  </td>
                  <td data-label="Status">
                    <span className={isOpen(row) ? 'tag' : 'tag tag-quiet'}>{row.status}</span>
                  </td>
                  <td data-label="Who has it">{row.whoHasIt}</td>
                  <td data-label="Waiting for">{row.waitingFor ?? 'Nobody'}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </Paged>
  );
}
