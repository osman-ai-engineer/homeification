import { Link } from 'react-router-dom';
import { api } from '../../shared/api';
import { Paged } from '../../shared/Pager';
import { Answer, useLoaded } from '../../shared/useLoaded';
import { when } from '../../shared/words';

/** The questions people sent with the contact form, the oldest first. */
export function Questions({ portalKey }: { portalKey: string }) {
  const [questions, again] = useLoaded(() => api.questions());

  return (
    <section className="card" aria-labelledby="questions">
      <div className="card-top">
        <h2 id="questions">Questions from the contact form</h2>
        <button type="button" className="button button-light button-small" onClick={again}>
          Look again
        </button>
      </div>
      <p className="quiet">
        Anyone can use the contact form, so we don't know who is asking. Each question is a ticket: open it to answer
        by email. If someone asks about a customer's home, we tell them nothing. The oldest is first.
      </p>
      <Answer loaded={questions} again={again} loading="Loading the questions…">
        {(rows) =>
          rows.length === 0 ? (
            <p className="empty">No questions are waiting.</p>
          ) : (
            <Paged rows={rows} label="Pages of the questions">
              {(shown) => (
                <div className="table-wrap">
                  <table className="stack">
                    <thead>
                      <tr>
                        <th scope="col">From</th>
                        <th scope="col">Email</th>
                        <th scope="col">Question</th>
                        <th scope="col">Arrived</th>
                        <th scope="col">Status</th>
                        <th scope="col">Waiting for</th>
                      </tr>
                    </thead>
                    <tbody>
                      {shown.map((row) => (
                        <tr key={row.ticketId}>
                          <th scope="row">
                            <Link to={`/portal/${portalKey}/tickets/${row.ticketId}`} aria-label={`Open the question of ${row.name}, number ${row.ticketId}`}>
                              {row.name}
                            </Link>
                          </th>
                          <td data-label="Email">{row.email}</td>
                          <td data-label="Question" className="long-text">{row.text}</td>
                          <td data-label="Arrived" className="no-wrap">{when(row.arrived)}</td>
                          <td data-label="Status">
                            <span className="tag">{row.status}</span>
                          </td>
                          <td data-label="Waiting for">{row.waitingFor ?? 'Nobody'}</td>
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
