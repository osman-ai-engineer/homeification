import type { DayAwayRow, PeopleChange, PersonPage, PersonPay, PrivateData } from '../../shared/api';
import { Avatar } from '../../shared/Avatar';
import type { Loaded } from '../../shared/useLoaded';
import { day, dollars, weekday, when } from '../../shared/words';

/** One private part of a person's record: loading, refused, or there. */
function Part<T>({ loaded, children }: { loaded: Loaded<T>; children: (data: T) => React.ReactNode }) {
  if (loaded.state === 'loading') {
    return (
      <p className="quiet" role="status">
        Loading…
      </p>
    );
  }
  if (loaded.state === 'ready') return <>{children(loaded.data)}</>;
  return (
    <p className="form-error" role="alert">
      {loaded.state === 'refused' ? 'This belongs to another role.' : loaded.message}
    </p>
  );
}

/** "$28 an hour, 40 hours a week" */
export function payInWords(cents: number, hours: number): string {
  return `${dollars(cents)} an hour, ${hours} ${hours === 1 ? 'hour' : 'hours'} a week`;
}

/** A change that waits, or was decided, in one line. */
export function ChangeLine({ change, withPerson }: { change: PeopleChange; withPerson: boolean }) {
  return (
    <>
      <strong>
        {withPerson ? `${change.person}: ` : ''}
        {change.what}
      </strong>
      {change.pay && <>, {change.pay}</>}. <span className="long-words">Why: {change.why}</span>{' '}
      <span className="by">
        Proposed by {change.proposedBy}, {when(change.proposedAt)}.{' '}
        {change.state === 'Waiting'
          ? `${change.whoDecides} decides.`
          : `${change.state} by ${change.decidedBy ?? 'someone'}${change.decidedAt ? ', ' + when(change.decidedAt) : ''}.`}
      </span>
    </>
  );
}

/**
 * A person's record as one reader may see it. Name, roles and work email are for everyone in the
 * company. The private parts are drawn only when the backend sent them: `privateData`, `pay` and
 * `daysAway` stay empty for a reader who may not see them.
 */
export function PersonView({
  page,
  privateData,
  pay,
  daysAway,
}: {
  page: PersonPage;
  privateData?: Loaded<PrivateData>;
  pay?: Loaded<PersonPay>;
  daysAway?: Loaded<DayAwayRow[]>;
}) {
  return (
    <>
      <div className="person-top">
        <Avatar name={page.name} avatar={page.avatar} />
        <div>
          <h2 id="person-name">
            {page.name}
            {page.you && <span className="tag">You</span>}
          </h2>
          <p className="long-words">
            <a href={`mailto:${page.workEmail}`}>{page.workEmail}</a>
          </p>
        </div>
      </div>

      <h3 className="work-title">Roles</h3>
      {page.roles.length === 0 ? (
        <p className="empty">No role yet.</p>
      ) : (
        <div className="table-wrap">
          <table className="stack" aria-label={`Roles of ${page.name}`}>
            <thead>
              <tr>
                <th scope="col">Role</th>
                <th scope="col">Department</th>
                <th scope="col">From</th>
                <th scope="col">To</th>
                <th scope="col">Approved by</th>
              </tr>
            </thead>
            <tbody>
              {page.roles.map((step) => (
                <tr key={step.assignmentId}>
                  <th scope="row">
                    {step.title}
                    {step.now && <span className="tag">Today</span>}
                  </th>
                  <td data-label="Department">{step.department}</td>
                  <td data-label="From">{day(step.from)}</td>
                  <td data-label="To">{step.to ? day(step.to) : 'Still in it'}</td>
                  <td data-label="Approved by">{step.approvedBy ?? 'When the company started'}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      <p className="quiet">A promotion is a new line, so every step stays on the page.</p>

      <h3 className="work-title">Training</h3>
      {page.training.length === 0 ? (
        <p className="empty">No training is written down.</p>
      ) : (
        <ul className="plain-list" aria-label={`Training of ${page.name}`}>
          {page.training.map((t) => (
            <li key={t.skill}>
              {t.skill} <span className="by">Learned on {day(t.learnedOn)}</span>
            </li>
          ))}
        </ul>
      )}

      {privateData && (
        <>
          <h3 className="work-title">Private details</h3>
          <p className="quiet">Only People and {page.you ? 'you' : page.name} see these.</p>
          <Part loaded={privateData}>
            {(p) => (
              <dl className="facts">
                <div>
                  <dt>Address</dt>
                  <dd className="long-words">{p.address ?? 'Not written down'}</dd>
                </div>
                <div>
                  <dt>Phone</dt>
                  <dd>{p.phone ?? 'Not written down'}</dd>
                </div>
                <div>
                  <dt>Emergency contact</dt>
                  <dd className="long-words">{p.emergencyContact ?? 'Not written down'}</dd>
                </div>
              </dl>
            )}
          </Part>
        </>
      )}

      {pay && (
        <>
          <h3 className="work-title">Employment and pay</h3>
          <p className="quiet">Only People, Finance and {page.you ? 'you' : page.name} see these.</p>
          <Part loaded={pay}>
            {(p) =>
              p.employment.length === 0 ? (
                <p className="empty">No employment is written down.</p>
              ) : (
                <>
                  <div className="table-wrap">
                    <table className="stack" aria-label={`Employment of ${page.name}`}>
                      <thead>
                        <tr>
                          <th scope="col">Pay</th>
                          <th scope="col">Type</th>
                          <th scope="col">From</th>
                          <th scope="col">To</th>
                          <th scope="col">Approved by</th>
                        </tr>
                      </thead>
                      <tbody>
                        {p.employment.map((e) => (
                          <tr key={e.id}>
                            <th scope="row">
                              {payInWords(e.hourlyPayCents, e.hoursAWeek)}
                              {e.now && <span className="tag">Today</span>}
                            </th>
                            <td data-label="Type">{e.type}</td>
                            <td data-label="From">{day(e.from)}</td>
                            <td data-label="To">{e.to ? day(e.to) : e.now ? 'Still running' : 'No end date'}</td>
                            <td data-label="Approved by">{e.approvedBy ?? 'When the company started'}</td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                  <p className="quiet">
                    A raise is a new line, so the old pay is never lost.
                    {p.roleFromCents !== null && p.roleToCents !== null && (
                      <>
                        {' '}
                        The roles {page.you ? 'you fill' : 'they fill'} pay {dollars(p.roleFromCents)} to {dollars(p.roleToCents)} an hour.
                      </>
                    )}{' '}
                    Nobody is paid less than {dollars(p.lowestCents)} an hour.
                  </p>
                </>
              )
            }
          </Part>
        </>
      )}

      {daysAway && (
        <>
          <h3 className="work-title">Days away</h3>
          <Part loaded={daysAway}>
            {(days) =>
              days.length === 0 ? (
                <p className="empty">No day away from today on.</p>
              ) : (
                <ul className="plain-list" aria-label={`Days away of ${page.name}`}>
                  {days.map((d) => (
                    <li key={d.id} className="long-words">
                      {weekday(d.day)}: {d.reason}
                    </li>
                  ))}
                </ul>
              )
            }
          </Part>
        </>
      )}

      {page.waiting.length > 0 && (
        <>
          <h3 className="work-title">Waiting for a decision</h3>
          <ul className="plain-list" aria-label="Changes that wait for a decision">
            {page.waiting.map((change) => (
              <li key={change.id}>
                <ChangeLine change={change} withPerson={false} />
              </li>
            ))}
          </ul>
        </>
      )}
    </>
  );
}
