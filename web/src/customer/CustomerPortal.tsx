import { useCallback, useRef, useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { EmailRow } from '../admin/technology/EmailsSent';
import { MAYA } from '../public/maya';
import { api, type Email, type MyHelp, type MyRequest, type Session } from '../shared/api';
import { Fold } from '../shared/Fold';
import { DemoWarning } from '../shared/Logo';
import { RequirementsView } from '../shared/RequirementsView';
import { Tabs, type Tab } from '../shared/Tabs';
import { useFocusWhenLost } from '../shared/useFocusSwap';
import { Answer, messageOf, useLoaded, type Loaded } from '../shared/useLoaded';
import { when } from '../shared/words';
import { AgreementPage, ReceiptPage } from './AgreementPage';
import { HappyCard, HelpCard, PackageCard } from './HelpPart';
import { HomeCheckPart } from './HomeCheckPart';
import { InstallationPart } from './InstallationPart';
import { QuotePart } from './QuotePart';
import { SignedList } from './TestingPart';
import { TicketPage } from './TicketPage';
import { BookedVisit, PickAVisit } from './VisitPart';

/** The customer's own page. It shows only the signed-in customer's own requests and emails. */
export function CustomerPortal({ session, rest = '' }: { session: Session; rest?: string }) {
  const path = rest.replace(/\/+$/, '');
  const paper = /^(agreement|receipt|list)\/(\d+)$/.exec(path);
  if (paper?.[1] === 'agreement') return <AgreementPage requestId={paper[2]} />;
  if (paper?.[1] === 'receipt') return <ReceiptPage requestId={paper[2]} />;
  if (paper) return <SignedList requestId={paper[2]} />;
  const ticket = /^tickets\/(\d+)$/.exec(path);
  if (ticket) return <TicketPage ticketId={ticket[1]} session={session} />;
  if (path !== '') {
    return (
      <section className="notice" role="alert">
        <h1>This page doesn't exist</h1>
        <p>The address may be mistyped.</p>
        <Link className="button" to="/portal/customer">
          Go to your page
        </Link>
      </section>
    );
  }
  return <YourPage session={session} />;
}

function YourPage({ session }: { session: Session }) {
  const firstName = session.name?.split(' ')[0] ?? 'there';
  const [requests, again, showRequests] = useLoaded(() => api.myRequests());
  const [emails, againEmails, showEmails] = useLoaded(() => api.myEmails());
  const [help, againHelp, showHelp] = useLoaded(() => api.myHelp());
  const isMaya = session.email === MAYA.email;

  // What the customer does often sends them an email. The list of emails is read again, quietly, so
  // the new email is there without loading the page again.
  const readEmailsAgain = useCallback(() => {
    api.myEmails().then(showEmails, () => {});
  }, [showEmails]);
  const show = useCallback(
    (list: MyRequest[]) => {
      showRequests(list);
      readEmailsAgain();
      // Help and the support package begin the moment a home is finished.
      if (list.some((request) => request.status === 'Finished')) api.myHelp().then(showHelp, () => {});
    },
    [showRequests, readEmailsAgain, showHelp],
  );
  const helpChanged = useCallback(
    (next: MyHelp) => {
      showHelp(next);
      readEmailsAgain();
    },
    [showHelp, readEmailsAgain],
  );

  // Help and the support package are for a customer whose home is finished.
  const mine = help.state === 'ready' && help.data.homes.length > 0 ? help.data : null;
  const asked = mine ? mine.homes.filter((home) => home.happy.asked) : [];

  const tabs: Tab[] = [
    {
      key: 'home',
      label: 'Your home',
      content: () => (
        <>
          {/* "Are you happy with your home?" comes first while it waits for an answer. */}
          {mine &&
            asked
              .filter((home) => home.happy.answeredAt === null)
              .map((home) => (
                <HappyCard key={home.requestId} home={home} several={mine.homes.length > 1} isMaya={isMaya} onChanged={helpChanged} />
              ))}
          <Answer loaded={requests} again={again} loading="Looking for your request…">
            {(list) =>
              list.length === 0 ? (
                <section className="card" aria-labelledby="no-request">
                  <h2 id="no-request">You haven't asked us for anything yet</h2>
                  <p>
                    Tell our chatbot what you need, and leave your details. A sales specialist calls you, usually within
                    two working days. Your request then shows up here.
                  </p>
                  <Link className="button" to="/#ask">
                    Ask for help
                  </Link>
                </section>
              ) : (
                list.map((request) => <YourRequest key={request.id} request={request} firstName={firstName} isMaya={isMaya} show={show} />)
              )
            }
          </Answer>
          {mine &&
            asked
              .filter((home) => home.happy.answeredAt !== null)
              .map((home) => (
                <HappyCard key={home.requestId} home={home} several={mine.homes.length > 1} isMaya={isMaya} onChanged={helpChanged} />
              ))}
        </>
      ),
    },
    ...(mine
      ? [
          { key: 'help', label: 'Help', content: () => <HelpCard mine={mine} isMaya={isMaya} onChanged={helpChanged} /> },
          { key: 'package', label: 'Support package', content: () => <PackageCard mine={mine} onChanged={helpChanged} /> },
        ]
      : []),
    { key: 'emails', label: 'Emails', content: () => <YourEmails emails={emails} again={againEmails} /> },
  ];

  return (
    <>
      <h1 className="page-title">Welcome, {firstName}</h1>
      {help.state !== 'ready' && help.state !== 'loading' && <Answer loaded={help} again={againHelp}>{() => null}</Answer>}
      <Tabs label="The parts of your page" tabs={tabs} />
    </>
  );
}

/** One request: what it waits for now, the step to do now, and below it the finished steps, each one line that opens. */
function YourRequest({
  request,
  firstName,
  isMaya,
  show,
}: {
  request: MyRequest;
  firstName: string;
  isMaya: boolean;
  show: (requests: MyRequest[]) => void;
}) {
  // A step that is done goes away with the button that was pressed. The request it belongs to stays.
  const title = useRef<HTMLHeadingElement>(null);
  useFocusWhenLost(request.status, title);

  return (
    <section className="card" aria-labelledby={`request-${request.id}`}>
      <p className="eyebrow">Your request</p>
      <h2 id={`request-${request.id}`} ref={title}>{request.picked}</h2>
      <p className="for-you">{request.forYou}</p>
      <dl className="facts">
        <div>
          <dt>Status</dt>
          <dd>
            <span className="tag">{request.status}</span>
          </dd>
        </div>
        <div>
          <dt>You asked on</dt>
          <dd>{when(request.arrived)}</dd>
        </div>
        <div>
          <dt>Zip code</dt>
          <dd>{request.zipCode}</dd>
        </div>
        {request.callAt && (
          <div>
            <dt>Our call</dt>
            <dd>
              {when(request.callAt)}
              {request.callWords && <> ("{request.callWords}")</>}
            </dd>
          </div>
        )}
      </dl>

      {request.asksForATime && <GoodTime request={request} isMaya={isMaya} onAnswered={show} />}

      {request.status === 'Waiting for photos' && (
        <>
          {request.homeCheck && <HomeCheckPart request={request} isMaya={isMaya} onChanged={show} />}
          <div className="actions">
            <Link className="button button-light" to="/check-your-home">
              Read the guide: Check your home yourself
            </Link>
          </div>
        </>
      )}
      {request.status === 'Visit requested' && <PickAVisit request={request} onChanged={show} />}
      {request.status === 'Visit booked' && <BookedVisit request={request} />}
      {request.status === 'Quote sent' && <QuotePart request={request} onChanged={show} />}
      {request.signed && <InstallationPart request={request} onChanged={show} />}

      {request.requirements && (
        <Fold level={3} title="What we wrote down on our call" fact={`You said yes on ${when(request.requirements.confirmedAt)}`}>
          <RequirementsView requirements={request.requirements} name={firstName} yours />
          <p className="quiet">Is something wrong or missing? Tell us on our next call, or use the contact page.</p>
        </Fold>
      )}
    </section>
  );
}

/** What we would email the customer: the newest first, each one line that opens. The newest is open. */
function YourEmails({ emails, again }: { emails: Loaded<Email[]>; again: () => void }) {
  return (
    <section className="card" aria-labelledby="your-emails">
      <h2 id="your-emails">Emails from us</h2>
      <p className="quiet">Homeification is a demo, so no real email is sent. What we would email you is here, the newest first.</p>
      <Answer loaded={emails} again={again} loading="Looking for your emails…">
        {(list) =>
          list.length === 0 ? (
            <p className="empty">We haven't emailed you yet.</p>
          ) : (
            <div className="folds">
              {list.map((email, index) => (
                <EmailRow key={email.id} email={{ ...email, link: null }} open={index === 0}>
                  {email.kind === 'test-list' && <p className="quiet">Your list is under "Your home".</p>}
                  {(email.kind === 'finished' || email.kind === 'last-payment-paid') && email.requestId !== null && (
                    <p className="email-link">
                      {email.kind === 'finished' && (
                        <>
                          <Link to={`/portal/customer/list/${email.requestId}`}>Your signed list</Link>
                          {' · '}
                        </>
                      )}
                      <Link to={`/portal/customer/receipt/${email.requestId}`}>Your receipt</Link>
                    </p>
                  )}
                  {email.link !== null && /^\/portal\/customer\/tickets\/\d+$/.test(email.link) && (
                    <p className="email-link">
                      <Link to={email.link}>Read our message, and answer</Link>
                    </p>
                  )}
                  {(email.kind === 'happy' || email.kind === 'happy-again') && <p className="quiet">The question is under "Your home".</p>}
                  {email.kind === 'signed' && email.requestId !== null && (
                    <p className="email-link">
                      <Link to={`/portal/customer/agreement/${email.requestId}`}>Your signed agreement</Link>
                      {' · '}
                      <Link to={`/portal/customer/receipt/${email.requestId}`}>Your receipt</Link>
                    </p>
                  )}
                </EmailRow>
              ))}
            </div>
          )
        }
      </Answer>
    </section>
  );
}

/** The answer to "We tried to call you. When is a good time?". It stands in for a reply to our email. */
function GoodTime({
  request,
  isMaya,
  onAnswered,
}: {
  request: MyRequest;
  isMaya: boolean;
  onAnswered: (requests: MyRequest[]) => void;
}) {
  const [text, setText] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const working = useRef(false);

  async function send(event: FormEvent) {
    event.preventDefault();
    // A second click while the first is still on its way does nothing.
    if (working.current) return;
    working.current = true;
    setBusy(true);
    setError(null);
    try {
      onAnswered(await api.goodTime(request.id, text));
      setText('');
    } catch (e) {
      setError(messageOf(e));
    } finally {
      working.current = false;
      setBusy(false);
    }
  }

  return (
    <form className="plain-form work-form" onSubmit={send} noValidate aria-label="When is a good time?">
      {request.yourAnswer && (
        <p role="status" className="done-note long-words">
          You told us: "{request.yourAnswer}"
        </p>
      )}
      <label>
        {request.yourAnswer ? 'Would another time suit you better?' : 'When is a good time for our call?'}
        <span className="hint">A day and a time, in your own words.</span>
        <input type="text" value={text} maxLength={200} onChange={(e) => setText(e.target.value)} />
      </label>
      <DemoWarning />
      {error && (
        <p className="form-error" role="alert">
          {error}
        </p>
      )}
      <div className="actions">
        <button type="submit" className="button" disabled={busy}>
          {busy ? 'Sending…' : 'Send my answer'}
        </button>
        {isMaya && (
          <button type="button" className="button button-light" disabled={busy} onClick={() => setText('Tomorrow, at lunchtime')}>
            Load sample data
          </button>
        )}
      </div>
    </form>
  );
}
