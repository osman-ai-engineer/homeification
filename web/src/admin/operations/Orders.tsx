import { useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { api, type OrderRow } from '../../shared/api';
import { Paged } from '../../shared/Pager';
import { Answer, useLoaded } from '../../shared/useLoaded';
import { useWork } from '../../shared/useWork';
import { MAYA, MAYAS_SUPPLIER_BILL } from '../../public/maya';
import { centsOf, dollars, when, weekday } from '../../shared/words';

/**
 * Supply Chain's orders. A project specialist asks for an order; a supply chain role places it with
 * the supplier, and ticks off what arrives. Only when everything has arrived is the request
 * "Smart devices arrived".
 */
export function OrdersPage({ portalKey }: { portalKey: string }) {
  const [orders, again, show] = useLoaded(() => api.orders());
  const [done, setDone] = useState<string | null>(null);

  function changed(after: OrderRow[], said: string) {
    show(after);
    setDone(said);
  }

  return (
    <section className="card" aria-labelledby="orders">
      <div className="card-top">
        <h2 id="orders">Orders</h2>
        <button type="button" className="button button-light button-small" onClick={again}>
          Look again
        </button>
      </div>
      <p className="quiet">
        An order has the smart devices of the customer's quote, and a switch cover with a button for each sensor. Finance pays
        the supplier's bill. Tick off what arrives: an installation only goes ahead once every smart device is here.
      </p>
      {done && (
        <p role="status" className="done-note">
          {done}
        </p>
      )}
      <Answer loaded={orders} again={again} loading="Loading the orders…">
        {(rows) => {
          const toPlace = rows.filter((row) => row.state === 'To place');
          const waiting = rows.filter((row) => row.state === 'Waiting for the supplier');
          const arrived = rows.filter((row) => row.state === 'Arrived');
          return (
            <>
              <h3 className="work-title">Orders to place</h3>
              {toPlace.length === 0 ? (
                <p className="empty">No order waits to be placed.</p>
              ) : (
                toPlace.map((row) => <ToPlace key={row.requestId} row={row} portalKey={portalKey} onTry={() => setDone(null)} onChanged={changed} again={again} />)
              )}

              <h3 className="work-title">Waiting for the supplier</h3>
              {waiting.length === 0 ? (
                <p className="empty">No order is on its way.</p>
              ) : (
                waiting.map((row) => <ToTickOff key={row.requestId} row={row} portalKey={portalKey} onTry={() => setDone(null)} onChanged={changed} again={again} />)
              )}

              <h3 className="work-title">Arrived</h3>
              {arrived.length === 0 ? (
                <p className="empty">No order has arrived yet.</p>
              ) : (
                <Paged rows={arrived} label="Pages of the orders that arrived">
                  {(shown) => (
                    <div className="table-wrap">
                      <table className="stack" aria-label="Orders that arrived">
                        <thead>
                          <tr>
                            <th scope="col">Customer</th>
                            <th scope="col">Ordered</th>
                            <th scope="col">Everything arrived</th>
                            <th scope="col">Installation day</th>
                            <th scope="col">Smart devices</th>
                          </tr>
                        </thead>
                        <tbody>
                          {shown.map((row) => (
                            <tr key={row.requestId}>
                              <th scope="row">
                                <Link to={`/portal/${portalKey}/customers/${row.customerId}`}>{row.customer}</Link>
                              </th>
                              <td data-label="Ordered">{row.orderedAt && when(row.orderedAt)}</td>
                              <td data-label="Everything arrived">{row.arrivedAt && when(row.arrivedAt)}</td>
                              <td data-label="Installation day">{row.day ? weekday(row.day) : 'No day'}</td>
                              <td data-label="Smart devices">{row.lines.reduce((sum, line) => sum + line.howMany, 0)}</td>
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

function Top({ row, portalKey }: { row: OrderRow; portalKey: string }) {
  return (
    <>
      <h4>
        <Link to={`/portal/${portalKey}/customers/${row.customerId}`}>{row.customer}</Link>
      </h4>
      <p className="quiet">
        Installation day: {row.day ? weekday(row.day) : 'no day'}.{' '}
        {row.orderedAt
          ? `Ordered ${when(row.orderedAt)}.`
          : row.askedAt && `${row.askedBy ?? 'The project specialist'} asked for it ${when(row.askedAt)}.`}{' '}
        {row.billCents !== null &&
          (row.billPaidAt ? `Finance paid the bill of ${dollars(row.billCents)}.` : `The bill of ${dollars(row.billCents)} waits for Finance.`)}
      </p>
    </>
  );
}

/** An order a project specialist asked for. Placing it makes the request "Ordered". */
function ToPlace({
  row,
  portalKey,
  onTry,
  onChanged,
  again,
}: {
  row: OrderRow;
  portalKey: string;
  onTry: () => void;
  onChanged: (after: OrderRow[], said: string) => void;
  again: () => void;
}) {
  const [bill, setBill] = useState('');
  const [wrong, setWrong] = useState<string | null>(null);
  const { busy, error, run } = useWork();

  function place(event: FormEvent) {
    event.preventDefault();
    onTry();
    const cents = centsOf(bill);
    if (cents === null || cents <= 0) {
      setWrong("Type the supplier's bill in dollars, such as 1400.");
      return;
    }
    setWrong(null);
    void run(async () =>
      onChanged(
        await api.placeOrder(row.requestId, row.seen, cents),
        `The order for ${row.customer} is placed. The request is "Ordered", and the bill of ${dollars(cents)} is with Finance.`,
      ),
    );
  }

  return (
    <div className="aside-card">
      <Top row={row} portalKey={portalKey} />
      <div className="table-wrap">
        <table className="stack" aria-label={`The order for ${row.customer}`}>
          <thead>
            <tr>
              <th scope="col">Smart device</th>
              <th scope="col">How many</th>
            </tr>
          </thead>
          <tbody>
            {row.lines.map((line) => (
              <tr key={line.pieceKey}>
                <th scope="row">{line.piece}</th>
                <td data-label="How many">{line.howMany}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      {row.youMayWork ? (
        <form className="plain-form work-form" onSubmit={place} noValidate aria-label={`Place the order for ${row.customer}`}>
          {row.customer === `${MAYA.firstName} ${MAYA.lastName}` && (
            <button
              type="button"
              className="button button-light"
              disabled={busy}
              onClick={() => {
                setBill(MAYAS_SUPPLIER_BILL);
                setWrong(null);
              }}
            >
              Load sample data
            </button>
          )}
          <label>
            The supplier's bill, in dollars
            <span className="hint">What the supplier asks for these smart devices. Finance pays it.</span>
            <input type="text" inputMode="decimal" value={bill} maxLength={12} onChange={(e) => setBill(e.target.value)} />
          </label>
          {(wrong ?? error) && (
            <div className="form-error" role="alert">
              <p>{wrong ?? error}</p>
              {error && !wrong && (
                <button type="button" className="button button-light button-small" onClick={again}>
                  Look again
                </button>
              )}
            </div>
          )}
          <div className="actions">
            <button type="submit" className="button" disabled={busy}>
              {busy ? 'Placing…' : 'Place the order'}
            </button>
          </div>
        </form>
      ) : (
        <p className="quiet">A supply chain role places the order.</p>
      )}
    </div>
  );
}

/** An order on its way: how many of each smart device have arrived. */
function ToTickOff({
  row,
  portalKey,
  onTry,
  onChanged,
  again,
}: {
  row: OrderRow;
  portalKey: string;
  onTry: () => void;
  onChanged: (after: OrderRow[], said: string) => void;
  again: () => void;
}) {
  const [here, setHere] = useState<Record<number, string>>(() =>
    Object.fromEntries(row.lines.map((line) => [line.id ?? 0, String(line.arrived)])),
  );
  const [wrong, setWrong] = useState<string | null>(null);
  const { busy, error, run } = useWork();

  function save(event: FormEvent) {
    event.preventDefault();
    onTry();
    const lines: { lineId: number; arrived: number }[] = [];
    for (const line of row.lines) {
      const typed = (here[line.id ?? 0] ?? '').trim();
      const arrived = /^\d{1,5}$/.test(typed) ? Number(typed) : NaN;
      if (Number.isNaN(arrived) || arrived > line.howMany) {
        setWrong(`"${line.piece}": type how many arrived, from 0 to ${line.howMany}.`);
        return;
      }
      if (arrived < line.arrived) {
        setWrong(`"${line.piece}": ${line.arrived} arrived already. What arrived is not taken back.`);
        return;
      }
      lines.push({ lineId: line.id ?? 0, arrived });
    }
    setWrong(null);
    const all = lines.every((line, index) => line.arrived === row.lines[index].howMany);
    void run(async () =>
      onChanged(
        await api.orderArrived(row.orderId ?? 0, lines),
        all
          ? `Everything for ${row.customer} has arrived. The request is "Smart devices arrived", and the customer got an email. The project specialist schedules the installation next.`
          : `Saved. The order for ${row.customer} still waits for smart devices.`,
      ),
    );
  }

  return (
    <div className="aside-card">
      <Top row={row} portalKey={portalKey} />
      {row.youMayWork ? (
        <form className="plain-form" onSubmit={save} noValidate aria-label={`What arrived for ${row.customer}`}>
          <div className="table-wrap">
            <table className="stack" aria-label={`What arrived for ${row.customer}`}>
              <thead>
                <tr>
                  <th scope="col">Smart device</th>
                  <th scope="col">Ordered</th>
                  <th scope="col">Arrived</th>
                </tr>
              </thead>
              <tbody>
                {row.lines.map((line) => (
                  <tr key={line.pieceKey}>
                    <th scope="row">{line.piece}</th>
                    <td data-label="Ordered">{line.howMany}</td>
                    <td data-label="Arrived">
                      <input
                        className="count"
                        type="text"
                        inputMode="numeric"
                        maxLength={5}
                        aria-label={`How many of "${line.piece}" arrived, of ${line.howMany}`}
                        value={here[line.id ?? 0] ?? ''}
                        onChange={(e) => setHere({ ...here, [line.id ?? 0]: e.target.value })}
                      />
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          {(wrong ?? error) && (
            <div className="form-error" role="alert">
              <p>{wrong ?? error}</p>
              {error && !wrong && (
                <button type="button" className="button button-light button-small" onClick={again}>
                  Look again
                </button>
              )}
            </div>
          )}
          <div className="actions">
            <button type="submit" className="button" disabled={busy}>
              {busy ? 'Saving…' : 'Save what arrived'}
            </button>
            <button
              type="button"
              className="button button-light"
              disabled={busy}
              onClick={() => setHere(Object.fromEntries(row.lines.map((line) => [line.id ?? 0, String(line.howMany)])))}
            >
              Load sample data
            </button>
          </div>
        </form>
      ) : (
        <div className="table-wrap">
          <table className="stack" aria-label={`What arrived for ${row.customer}`}>
            <thead>
              <tr>
                <th scope="col">Smart device</th>
                <th scope="col">Ordered</th>
                <th scope="col">Arrived</th>
              </tr>
            </thead>
            <tbody>
              {row.lines.map((line) => (
                <tr key={line.pieceKey}>
                  <th scope="row">{line.piece}</th>
                  <td data-label="Ordered">{line.howMany}</td>
                  <td data-label="Arrived">{line.arrived}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}
