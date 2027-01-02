import { Link } from 'react-router-dom';
import { api, type CustomerRecord as Record, type RequestRecord } from '../shared/api';
import { Fold } from '../shared/Fold';
import { Pager, usePages } from '../shared/Pager';
import { countsInWords } from '../shared/RoomList';
import { Tabs, type Tab } from '../shared/Tabs';
import { Answer, useLoaded } from '../shared/useLoaded';
import { RequirementsView } from '../shared/RequirementsView';
import { day, dollars, howLong, when, weekday } from '../shared/words';
import { Photos, QuestionsToProduct, TheList, TheVisit } from './sales/ListAndPhotos';
import { Quotes, stateOf } from './sales/Quotes';
import { CallFacts, SalesPart } from './sales/SalesPart';
import { HelpOnRecord, PackagesOnRecord, hasHelp } from './HelpOnRecord';
import { ProjectPart } from './ProjectPart';
import { PaymentsPart, SignedPart, hasSigning, moneyInWords } from './SignedPart';
import { TestingPart } from './TestingPart';
import { isOpen } from '../shared/openTicket';
import { EmailRow } from './technology/EmailsSent';
import { WaitsBreakdown } from './executive/WaitsBreakdown';

const NOT_ASKED = 'Not asked yet';

type Changed = (record: Record) => void;

/**
 * The customer's record: everything about one customer. Every department that works for customers
 * reads the same page, so nobody asks the same thing twice. It opens on the overview: who the
 * customer is, where each request stands, and what to do now. The rest is in parts, one at a time:
 * the request, the installation, the money, the help, the emails and the history.
 */
export function CustomerRecord({ customerId, back, portalKey = '' }: { customerId: string; back: string; portalKey?: string }) {
  const [record, again, show] = useLoaded(() => api.customerRecord(customerId), [customerId]);

  return (
    <section aria-label="The customer's record">
      <p className="back-link">
        <Link to={back}>Back to the list</Link>
      </p>
      <Answer loaded={record} again={again} loading="Loading the customer's record…">
        {(r) => <TheRecord r={r} portalKey={portalKey} show={show} again={again} />}
      </Answer>
    </section>
  );
}

function TheRecord({ r, portalKey, show, again }: { r: Record; portalKey: string; show: Changed; again: () => void }) {
  const name = r.customer.firstName;
  const several = r.requests.length > 1;
  const packages = r.help?.packages ?? [];

  const tabs: Tab[] = [
    { key: 'overview', label: 'Overview', content: () => <Overview r={r} show={show} again={again} /> },
  ];
  if (r.requests.some(hasRequestPart)) {
    tabs.push({
      key: 'request',
      label: 'Request',
      content: () => r.requests.filter(hasRequestPart).map((request) => <RequestPart key={request.id} request={request} name={name} show={show} />),
    });
  }
  if (r.requests.some(hasInstallation)) {
    tabs.push({
      key: 'installation',
      label: 'Installation',
      content: () =>
        r.requests.filter(hasInstallation).map((request) => <InstallationPart key={request.id} request={request} name={name} portalKey={portalKey} />),
    });
  }
  // A customer with a finished home has a Money part also without a payment on the record: it says which package they have, or none.
  if (r.requests.some(hasMoney) || packages.length > 0 || hasHelp(r)) {
    tabs.push({
      key: 'money',
      label: 'Money',
      content: () => (
        <>
          {r.requests.filter(hasMoney).map((request) => (
            <div className="card" key={request.id}>
              <h3>{several ? `Request ${request.id}: payments and refunds` : 'Payments and refunds'}</h3>
              <MoneyFacts request={request} />
              <PaymentsPart request={request} />
            </div>
          ))}
          {(packages.length > 0 || hasHelp(r)) && <PackagesOnRecord record={r} />}
        </>
      ),
    });
  }
  if (hasHelp(r)) tabs.push({ key: 'help', label: 'Help', content: () => <HelpOnRecord record={r} portalKey={portalKey} /> });
  if (r.emails.length > 0) tabs.push({ key: 'emails', label: 'Emails', content: () => <Emails r={r} /> });
  tabs.push({ key: 'history', label: 'History', content: () => <History r={r} /> });

  return (
    <>
      <div className="page-top record-top">
        <h2>
          {r.customer.firstName} {r.customer.lastName}
        </h2>
        <p className="quiet">The customer's record</p>
      </div>
      <Tabs label="The parts of the record" tabs={tabs} />
    </>
  );
}

/** The request's own part exists once something was written down: the call, the list, a visit or a quote. */
function hasRequestPart(request: RequestRecord): boolean {
  return Boolean(request.requirements || request.homeCheck || request.visit || (request.quotes ?? []).length > 0 || (request.priceQuestions ?? []).length > 0);
}

function hasInstallation(request: RequestRecord): boolean {
  return Boolean(hasSigning(request) || request.project || request.testing);
}

function hasMoney(request: RequestRecord): boolean {
  return (request.payments ?? []).length > 0 || (request.refunds ?? []).length > 0;
}

function currentQuote(request: RequestRecord) {
  const quotes = request.quotes ?? [];
  return quotes.find((quote) => quote.current) ?? quotes[quotes.length - 1] ?? null;
}

/** Who the customer is, and for each request where it stands, what happens next, and the dates and the money that matter. */
function Overview({ r, show, again }: { r: Record; show: Changed; again: () => void }) {
  const name = r.customer.firstName;
  return (
    <>
      <div className="card">
        <h3 className="visually-hidden">The customer</h3>
        <dl className="facts">
          <div>
            <dt>Phone</dt>
            <dd>{r.customer.phone}</dd>
          </div>
          <div>
            <dt>Email</dt>
            <dd>{r.customer.email}</dd>
          </div>
          {r.homes.map((home) => (
            <div key={home.id}>
              <dt>Home</dt>
              <dd>
                Zip code {home.zipCode}
                <br />
                Street address: {home.address ?? NOT_ASKED}
                <br />
                Owns or rents: {home.ownsOrRents ?? NOT_ASKED}
              </dd>
            </div>
          ))}
        </dl>
      </div>

      {r.requests.length === 0 && (
        <div className="card">
          <p className="empty">This customer hasn't asked for anything yet.</p>
        </div>
      )}

      {r.requests.map((request) => {
        const toCheck = (request.quotes ?? []).filter((quote) => quote.youMayCheck);
        return (
          <div className="card" key={request.id}>
            <h3>
              Request {request.id}: {request.picked}
            </h3>
            <CallFacts request={request} name={name} />
            <KeyFacts request={request} r={r} />

            {toCheck.map((quote) => (
              <div className="now" key={quote.id}>
                <p>
                  <strong>
                    Quote {quote.id}, {dollars(quote.totalCents)}, waits for your check.
                  </strong>{' '}
                  It is above $5,000, so it can't be sent until someone other than its writer has checked it.
                </p>
                <div className="actions">
                  <Link className="button button-small" to="?tab=request">
                    Open the quote
                  </Link>
                </div>
              </div>
            ))}
            {request.fewerRooms && (
              <p className="rule-line">
                {name} says the price is too much, and asks for fewer rooms: <span className="long-words">"{request.fewerRooms}"</span> Write a
                new quote. The quote that was sent stays as it is.
              </p>
            )}
            {request.actions.length > 0 && <SalesPart request={request} customer={r.customer} onChanged={show} again={again} />}
          </div>
        );
      })}
    </>
  );
}

/** The dates and the money of a request, each in a few words. The parts of the record have the rest. */
function KeyFacts({ request, r }: { request: RequestRecord; r: Record }) {
  const quote = currentQuote(request);
  const paid = (request.payments ?? []).filter((payment) => payment.worked).reduce((sum, payment) => sum + payment.amountCents, 0);
  const signed = request.testing?.signed ?? null;
  const money = request.testing?.money ?? null;
  const tickets = (r.help?.tickets ?? []).filter((ticket) => ticket.requestId === request.id && isOpen(ticket));
  return (
    <dl className="facts">
      <div>
        <dt>Asked on</dt>
        <dd>{when(request.arrived)}</dd>
      </div>
      {quote && (
        <div>
          <dt>Price</dt>
          <dd>
            {dollars(quote.totalCents)} <span className="by">{quote.state === 'Sent' ? (quote.sentAt ? `sent ${when(quote.sentAt)}` : 'sent') : stateOf(quote)}</span>
          </dd>
        </div>
      )}
      {request.agreement && (
        <div>
          <dt>Agreement</dt>
          <dd>Signed on {when(request.agreement.signedAt)}</dd>
        </div>
      )}
      {request.installation && (
        <div>
          <dt>Installation day</dt>
          <dd>
            {weekday(request.installation.day)}{' '}
            {request.installation.state !== 'Booked' && <span className="tag tag-late">{request.installation.state}</span>}
          </dd>
        </div>
      )}
      {(request.payments ?? []).length > 0 && (
        <div>
          <dt>Paid</dt>
          <dd>
            {dollars(paid)}
            {money && money.openCents > 0 && (
              <>
                {' '}
                <span className="tag tag-late">{dollars(money.openCents)} open</span>
              </>
            )}
          </dd>
        </div>
      )}
      {signed && (
        <div>
          <dt>Free help and warranty</dt>
          <dd>
            Help until {day(signed.freeHelpUntil)}, warranty until {day(signed.warrantyUntil)}
          </dd>
        </div>
      )}
      {tickets.length > 0 && (
        <div>
          <dt>Tickets</dt>
          <dd>
            <Link to="?tab=help">
              {tickets.length} open {tickets.length === 1 ? 'ticket' : 'tickets'}
            </Link>
          </dd>
        </div>
      )}
    </dl>
  );
}

/**
 * What was written down for a request before the customer signed: the quotes, the visit, the list,
 * the photos and the requirements. The step the request is at is open; the others are one line each.
 */
function RequestPart({ request, name, show }: { request: RequestRecord; name: string; show: Changed }) {
  const quotes = request.quotes ?? [];
  const questions = request.priceQuestions ?? [];
  const quote = currentQuote(request);
  const over = Boolean(request.agreement) || request.status === 'Closed';
  const at = over ? null : quotes.length > 0 ? 'quote' : request.homeCheck || request.visit ? 'check' : 'call';
  const check = request.homeCheck;
  const counted = check ? check.rooms.some((room) => room.outlets !== null || room.lights !== null) : false;

  return (
    <div className="card">
      <h3>
        Request {request.id}: {request.picked}
      </h3>
      {quotes.length > 0 && quote && (
        <Fold
          title="Quotes"
          fact={`Quote ${quote.id}: ${dollars(quote.totalCents)} · ${stateOf(quote)}`}
          open={at === 'quote' || quotes.some((each) => each.youMayCheck)}
        >
          <Quotes quotes={quotes} name={name} onChanged={show} heading={false} />
        </Fold>
      )}
      {questions.length > 0 && (
        <Fold title="Questions to Product and Services" fact={`${questions.length} ${questions.length === 1 ? 'question' : 'questions'}`} open={at !== null}>
          <QuestionsToProduct questions={questions} heading={false} />
        </Fold>
      )}
      {request.visit && (
        <Fold title="The visit" fact={`${weekday(request.visit.day)}, ${request.visit.part.toLowerCase()} · ${request.visit.state}`} open={at === 'check'}>
          <TheVisit visit={request.visit} heading={false} />
        </Fold>
      )}
      {check && (
        <>
          <Fold
            title={`${name}'s list`}
            fact={!counted ? 'Not counted yet' : `${countsInWords(check)}${check.listCheckedBy ? ' Complete.' : ''}`}
            open={at === 'check'}
          >
            <TheList homeCheck={check} name={name} heading={false} />
          </Fold>
          <Fold
            title={`${name}'s photos`}
            fact={check.photos.length === 0 ? 'None yet' : `${check.photos.length} ${check.photos.length === 1 ? 'file' : 'files'}`}
            open={at === 'check'}
          >
            <Photos homeCheck={check} name={name} heading={false} />
          </Fold>
        </>
      )}
      {request.requirements && (
        <Fold title={`${name}'s requirements`} fact={`${name} said yes on ${when(request.requirements.confirmedAt)}`} open={at === 'call'}>
          <RequirementsView requirements={request.requirements} name={name} />
        </Fold>
      )}
    </div>
  );
}

/** From signing to the last test: the day and the agreement, the project, the order, the smart devices, the test list and the fixes. */
function InstallationPart({ request, name, portalKey }: { request: RequestRecord; name: string; portalKey: string }) {
  const { agreement, installation } = request;
  return (
    <div className="card">
      <h3>
        Request {request.id}: {request.picked}
      </h3>
      {hasSigning(request) && (
        <Fold
          title="Signing and the day"
          fact={[agreement ? `Signed on ${when(agreement.signedAt)}` : 'Not signed', installation && `installation on ${weekday(installation.day)}`]
            .filter(Boolean)
            .join(' · ')}
          open={!request.project && !request.testing}
        >
          <SignedPart request={request} name={name} />
        </Fold>
      )}
      <ProjectPart request={request} name={name} portalKey={portalKey} open={!request.testing} />
      <TestingPart request={request} name={name} />
    </div>
  );
}

function MoneyFacts({ request }: { request: RequestRecord }) {
  const quote = currentQuote(request);
  const money = request.testing?.money ?? null;
  return (
    <dl className="facts">
      {quote && (
        <div>
          <dt>Price</dt>
          <dd>{dollars(quote.totalCents)}</dd>
        </div>
      )}
      <div>
        <dt>In all</dt>
        <dd>{moneyInWords(request)}</dd>
      </div>
      {money && (
        <div>
          <dt>Last payment</dt>
          <dd>
            {dollars(money.lastPaymentCents)}: {dollars(money.paidCents)} paid, {dollars(money.openCents)} open
          </dd>
        </div>
      )}
    </dl>
  );
}

/** Every email we sent this customer, the newest first. Each is one line that opens; the newest is open. */
function Emails({ r }: { r: Record }) {
  const pages = usePages([...r.emails].reverse());
  return (
    <div className="card">
      <h3>Emails we sent</h3>
      <div className="folds" ref={pages.top}>
        {pages.shown.map((email, index) => (
          <EmailRow key={email.id} email={{ ...email, link: null }} level={4} open={pages.page === 1 && index === 0} />
        ))}
      </div>
      <Pager label="Pages of the emails" {...pages} />
    </div>
  );
}

/** What happened, and when: every status and call of each request, how long it took, the notes, and everything in order. */
function History({ r }: { r: Record }) {
  const several = r.requests.length > 1;
  const events = usePages(r.timeline);
  return (
    <>
      {(r.waits ?? []).map((each) => (
        <div className="card" key={each.requestId}>
          <h3>How long it took, and who we waited for</h3>
          <WaitsBreakdown waits={each.waits} label={`How long request ${each.requestId} took, by who we waited for`} />
        </div>
      ))}

      <div className="card">
        <h3>Statuses, calls and notes</h3>
        {r.requests.map((request) => {
          const over = request.status === 'Finished' || request.status === 'Closed';
          return (
            <Fold
              key={request.id}
              title={several ? `Request ${request.id}: every status` : 'Every status'}
              fact={`${request.statuses.length} · now ${request.status} · arrived ${when(request.arrived)}`}
              open={!over}
            >
              <p className="quiet">Every status is kept, with its time, so nothing is overwritten.</p>
              <div className="table-wrap">
                <table className="stack" aria-label="Every status">
                  <thead>
                    <tr>
                      <th scope="col">Status</th>
                      <th scope="col">Since</th>
                      <th scope="col">Who has it</th>
                      <th scope="col">Waiting for</th>
                      <th scope="col">How long</th>
                    </tr>
                  </thead>
                  <tbody>
                    {request.statuses.map((status, index) => (
                      <tr key={status.id}>
                        <th scope="row">
                          {status.status}
                          {status.reason && `: ${status.reason}`}
                        </th>
                        <td data-label="Since" className="no-wrap">
                          {when(status.since)}
                        </td>
                        <td data-label="Who has it">{status.whoHasIt}</td>
                        <td data-label="Waiting for">{status.waitingFor ?? 'Nobody'}</td>
                        <td data-label="How long">
                          {status.lastedSeconds === null
                            ? ''
                            : howLong(status.lastedSeconds) + (index === request.statuses.length - 1 ? ', so far' : '')}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </Fold>
          );
        })}
        {r.requests
          .filter((request) => request.calls.length > 0)
          .map((request) => (
            <Fold
              key={request.id}
              title={several ? `Request ${request.id}: calls` : 'Calls'}
              fact={`${request.calls.length} · the last on ${when(request.calls[request.calls.length - 1].at)}`}
            >
              <div className="table-wrap">
                <table className="stack" aria-label="Calls">
                  <thead>
                    <tr>
                      <th scope="col">When</th>
                      <th scope="col">Who called</th>
                      <th scope="col">Answered</th>
                      <th scope="col">About</th>
                    </tr>
                  </thead>
                  <tbody>
                    {request.calls.map((call) => (
                      <tr key={call.id}>
                        <th scope="row" className="no-wrap">
                          {when(call.at)}
                        </th>
                        <td data-label="Who called">{call.by}</td>
                        <td data-label="Answered">{call.answered ? 'Yes' : 'No answer'}</td>
                        <td data-label="About">{call.about}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </Fold>
          ))}
        {r.notes.length > 0 && (
          <Fold title="Notes" fact={`${r.notes.length}`}>
            <ul className="plain-list">
              {r.notes.map((note) => (
                <li key={note.id} className="long-words">
                  {note.note} <span className="by">{note.writtenBy}</span>
                </li>
              ))}
            </ul>
          </Fold>
        )}
      </div>

      {r.timeline.length > 0 && (
        <div className="card">
          <h3>In the order it happened</h3>
          <div ref={events.top}>
            <ol className="timeline">
              {events.shown.map((event, index) => (
                <li key={(events.page - 1) * events.size + index}>
                  <span className="timeline-when">{when(event.at)}</span>
                  <span className="long-words">
                    {event.what} <span className="by">{event.who}</span>
                    {event.lastedSeconds !== null && event.lastedSeconds !== undefined && (
                      <>
                        {' '}
                        <span className="by">{howLong(event.lastedSeconds)}</span>
                      </>
                    )}
                  </span>
                </li>
              ))}
            </ol>
          </div>
          <Pager label="Pages of what happened" {...events} />
        </div>
      )}
    </>
  );
}
