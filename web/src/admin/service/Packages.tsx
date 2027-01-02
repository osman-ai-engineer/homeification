import { useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { api, type PackageSold } from '../../shared/api';
import { Paged } from '../../shared/Pager';
import { Answer, useLoaded } from '../../shared/useLoaded';
import { useWork } from '../../shared/useWork';
import { day, dollars, when } from '../../shared/words';

/** The support packages we offer, from Product and Services' guide. Product and Services reads the same table. */
export function PackageGuide() {
  const [offers, again] = useLoaded(() => api.packageGuide());
  return (
    <section className="card" aria-labelledby="package-guide">
      <h2 id="package-guide">Support packages</h2>
      <p className="quiet">
        What a customer can take once their home is finished. The first 30 days of help are free for everyone, and the
        12-month warranty doesn't need a package. A customer takes or stops a package on their own page, and pays month
        by month.
      </p>
      <Answer loaded={offers} again={again} loading="Loading the packages…">
        {(rows) => (
          <div className="table-wrap">
            <table className="stack" aria-label="The support packages we offer">
              <thead>
                <tr>
                  <th scope="col">Package</th>
                  <th scope="col">Price</th>
                  <th scope="col">What is in it</th>
                </tr>
              </thead>
              <tbody>
                <tr>
                  <th scope="row">No package</th>
                  <td data-label="Price">$0</td>
                  <td data-label="What is in it">The help articles, and the warranty.</td>
                </tr>
                {rows.map((offer) => (
                  <tr key={offer.key}>
                    <th scope="row">{offer.name}</th>
                    <td data-label="Price" className="no-wrap">
                      {dollars(offer.priceCents)} a month
                    </td>
                    <td data-label="What is in it" className="long-text">
                      {offer.whatIsInIt}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Answer>
    </section>
  );
}

/** The packages customers have, with Care's yearly review call when it is due. */
export function Packages({ portalKey }: { portalKey: string }) {
  const [packages, again, show] = useLoaded(() => api.packagesSold());
  const [done, setDone] = useState<string | null>(null);

  return (
    <>
      <section className="card" aria-labelledby="packages-sold">
        <div className="card-top">
          <h2 id="packages-sold">Packages customers have</h2>
          <button type="button" className="button button-light button-small" onClick={again}>
            Look again
          </button>
        </div>
        <p className="quiet">
          A package works while its month is paid. Care customers are answered first, and get a review call once a
          year: when it is due, it shows here.
        </p>
        {done && (
          <p role="status" className="done-note">
            {done}
          </p>
        )}
        <Answer loaded={packages} again={again} loading="Loading the packages…">
          {(rows) =>
            rows.length === 0 ? (
              <p className="empty">No customer has taken a package yet.</p>
            ) : (
              <>
                <Paged rows={rows} label="Pages of the packages customers have">
                  {(shown) => (
                    <div className="table-wrap">
                      <table className="stack" aria-label="Packages customers have">
                        <thead>
                          <tr>
                            <th scope="col">Customer</th>
                            <th scope="col">Package</th>
                            <th scope="col">Since</th>
                            <th scope="col">Paid until</th>
                            <th scope="col">Months paid</th>
                            <th scope="col">Yearly review call</th>
                          </tr>
                        </thead>
                        <tbody>
                          {shown.map((row) => (
                            <tr key={row.id}>
                              <th scope="row">
                                <Link to={`/portal/${portalKey}/customers/${row.customerId}`}>{row.customer}</Link>
                              </th>
                              <td data-label="Package">
                                {row.name}, {dollars(row.priceCents)} a month
                              </td>
                              <td data-label="Since">{when(row.startedAt)}</td>
                              <td data-label="Paid until">
                                <span>
                                  {day(row.paidUntil)}{' '}
                                  {row.endedAt ? (
                                    <span className="tag tag-quiet">Stopped</span>
                                  ) : row.paidNow ? (
                                    <span className="tag">Paid</span>
                                  ) : (
                                    <span className="tag tag-late">Not paid</span>
                                  )}
                                </span>
                              </td>
                              <td data-label="Months paid">{row.monthsPaid}</td>
                              <td data-label="Yearly review call">
                                {row.endedAt || row.nextReviewOn === null ? (
                                  'None'
                                ) : (
                                  <span>
                                    {day(row.nextReviewOn)} {row.reviewDue && <span className="tag tag-late">Due</span>}
                                  </span>
                                )}
                              </td>
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    </div>
                  )}
                </Paged>
                {rows
                  .filter((row) => row.youMayCall && row.reviewDue)
                  .map((row) => (
                    <ReviewCall
                      key={`${row.id}:${row.nextReviewOn}`}
                      row={row}
                      onTry={() => setDone(null)}
                      onSaved={(after, answered) => {
                        show(after);
                        setDone(
                          answered
                            ? `The review call with ${row.customer} is saved on the record. The next one is in a year.`
                            : `The call is saved on ${row.customer}'s record. The review is still due.`,
                        );
                      }}
                    />
                  ))}
              </>
            )
          }
        </Answer>
      </section>
      <PackageGuide />
    </>
  );
}

function ReviewCall({
  row,
  onTry,
  onSaved,
}: {
  row: PackageSold;
  onTry: () => void;
  onSaved: (rows: PackageSold[], answered: boolean) => void;
}) {
  const [answered, setAnswered] = useState<boolean | null>(null);
  const [about, setAbout] = useState('');
  const [wrong, setWrong] = useState<string | null>(null);
  const { busy, error, run } = useWork();
  const first = row.customer.split(' ')[0];

  function send(event: FormEvent) {
    event.preventDefault();
    onTry();
    if (answered === null) return setWrong(`Choose: ${first} answered, or didn't.`);
    if (answered && about.trim() === '') return setWrong('Write what you talked about.');
    setWrong(null);
    void run(async () => onSaved(await api.reviewCall(row.id, row.nextReviewOn!, answered, about.trim()), answered));
  }

  return (
    <form className="plain-form work-form" onSubmit={send} noValidate aria-label={`The yearly review call with ${row.customer}`}>
      <h3>The yearly review call with {row.customer}</h3>
      <p>
        Care includes a call once a year: is everything still working, and has anything changed at home? {first}'s
        number: <a href={`tel:${row.phone}`}>{row.phone}</a>
      </p>
      <fieldset>
        <legend>Did {first} answer?</legend>
        <label className="choice">
          <input type="radio" name={`review-${row.id}`} checked={answered === true} disabled={busy} onChange={() => setAnswered(true)} />
          Yes
        </label>
        <label className="choice">
          <input type="radio" name={`review-${row.id}`} checked={answered === false} disabled={busy} onChange={() => setAnswered(false)} />
          No answer
        </label>
      </fieldset>
      <label>
        What you talked about
        <textarea rows={3} maxLength={1000} value={about} disabled={busy} onChange={(e) => setAbout(e.target.value)} />
      </label>
      {(wrong ?? error) && (
        <p className="form-error" role="alert">
          {wrong ?? error}
        </p>
      )}
      <div className="actions">
        <button type="submit" className="button" disabled={busy}>
          Save the call
        </button>
      </div>
    </form>
  );
}
