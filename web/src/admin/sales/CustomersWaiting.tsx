import { Link } from 'react-router-dom';
import { api, type WaitingRequest } from '../../shared/api';
import { Paged } from '../../shared/Pager';
import { Answer, useLoaded, type Loaded } from '../../shared/useLoaded';
import { when } from '../../shared/words';

/** One of Sales and Marketing's lists, with the journey's columns, who has each row, and what to do. */
function RequestTable({ rows, portalKey, label }: { rows: WaitingRequest[]; portalKey: string; label: string }) {
  return (
    <Paged rows={rows} label={`Pages of ${label.toLowerCase()}`}>
      {(shown) => (
        <div className="table-wrap">
          <table className="stack wide" aria-label={label}>
            <thead>
              <tr>
                <th scope="col">Customer</th>
                <th scope="col">Status</th>
                <th scope="col">Picked</th>
                <th scope="col">Zip code</th>
                <th scope="col">Phone</th>
                <th scope="col">Email</th>
                <th scope="col">Arrived</th>
                <th scope="col">Waiting for</th>
                <th scope="col">Who has it</th>
                <th scope="col">What to do</th>
              </tr>
            </thead>
            <tbody>
              {shown.map((row) => (
                <tr key={row.requestId}>
                  <th scope="row">
                    <Link to={`/portal/${portalKey}/customers/${row.customerId}`}>{row.customer}</Link>
                  </th>
                  <td data-label="Status">
                    <span className="tag">{row.status}</span>
                  </td>
                  <td data-label="Picked">{row.picked}</td>
                  <td data-label="Zip code">{row.zipCode}</td>
                  <td data-label="Phone" className="no-wrap">{row.phone}</td>
                  <td data-label="Email">{row.email}</td>
                  <td data-label="Arrived">{when(row.arrived)}</td>
                  <td data-label="Waiting for">{row.waitingFor}</td>
                  <td data-label="Who has it">{row.whoHasIt}</td>
                  <td data-label="What to do">
                    <span>
                      {row.toDo} {row.late && <span className="tag tag-late">Late</span>}
                    </span>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </Paged>
  );
}

export function RequestList({
  loaded,
  again,
  portalKey,
  label,
  loading,
  empty,
}: {
  loaded: Loaded<WaitingRequest[]>;
  again: () => void;
  portalKey: string;
  label: string;
  loading: string;
  empty: string;
}) {
  return (
    <Answer loaded={loaded} again={again} loading={loading}>
      {(rows) =>
        rows.length === 0 ? <p className="empty">{empty}</p> : <RequestTable rows={rows} portalKey={portalKey} label={label} />
      }
    </Answer>
  );
}

/**
 * Sales and Marketing's lists: who to call and what is due today, with the longest wait first, and
 * below it the requests that wait for the customer. Each row opens the customer's record.
 */
export function CustomersWaiting({ portalKey }: { portalKey: string }) {
  const [waiting, again] = useLoaded(() => api.customersWaiting());
  const [theirs, againTheirs] = useLoaded(() => api.withTheCustomer());

  return (
    <>
      <section className="card" aria-labelledby="customers-waiting">
        <div className="card-top">
          <h2 id="customers-waiting">Customers waiting</h2>
          <button
            type="button"
            className="button button-light button-small"
            onClick={() => {
              again();
              againTheirs();
            }}
          >
            Look again
          </button>
        </div>
        <p className="quiet">
          <strong>Status</strong> says where the request is. <strong>Waiting for</strong> says who has to act next.{' '}
          <strong>What to do</strong> says what is due today. The longest wait is first.
        </p>
        <RequestList
          loaded={waiting}
          again={again}
          portalKey={portalKey}
          label="Customers waiting for Sales and Marketing"
          loading="Loading the customers waiting…"
          empty="Nobody is waiting for Sales and Marketing right now."
        />
      </section>

      <section className="card" aria-labelledby="with-the-customer">
        <h2 id="with-the-customer">Waiting for the customer</h2>
        <p className="quiet">
          Nothing to do today on these. They come back to the list above when the customer answers, or when a day to
          call again arrives.
        </p>
        <RequestList
          loaded={theirs}
          again={againTheirs}
          portalKey={portalKey}
          label="Requests waiting for the customer"
          loading="Loading the requests that wait for the customer…"
          empty="No request is waiting for a customer right now."
        />
      </section>
    </>
  );
}

/** The sales manager's page: the requests that have waited too long. This is where the manager is told. */
export function WaitingTooLong({ portalKey }: { portalKey: string }) {
  const [late, again] = useLoaded(() => api.waitingTooLong());

  return (
    <section className="card" aria-labelledby="waiting-too-long">
      <div className="card-top">
        <h2 id="waiting-too-long">Waiting too long</h2>
        <button type="button" className="button button-light button-small" onClick={again}>
          Look again
        </button>
      </div>
      <p className="quiet">
        A new request is called within two working days. After that it shows up here, and the customer gets an email
        that says we haven't forgotten them. A call that is due on day 7, or an hour after its agreed time, shows up
        here too.
      </p>
      <RequestList
        loaded={late}
        again={again}
        portalKey={portalKey}
        label="Requests that have waited too long"
        loading="Loading the requests that have waited too long…"
        empty="Nothing has waited too long."
      />
    </section>
  );
}
