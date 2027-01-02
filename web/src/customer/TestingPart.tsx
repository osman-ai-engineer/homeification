import { useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { api, type MyRequest, type MyTesting, type SignedListPage, type TestAnswer, type TestLine, type TestRound } from '../shared/api';
import { Fold } from '../shared/Fold';
import { PiecesByRoom, smartDevices } from '../shared/InstallationViews';
import { DemoWarning } from '../shared/Logo';
import { Answer, useLoaded } from '../shared/useLoaded';
import { useRest, useWork } from '../shared/useWork';
import { clock, day, dollars, when, weekday } from '../shared/words';
import { SignatureLine } from './AgreementPage';
import { NOT_SIGNED, SignaturePad, type Signature } from './SignaturePad';

type Changed = (requests: MyRequest[]) => void;

/**
 * Step 7 on the customer's own page, from "Testing" to "Finished": the list they answer with Yes or
 * No, the fix when something doesn't work, the signature and the last payment, and at the end what
 * is in their home, with the days their free help and their warranty end.
 */
export function TestingPart({ request, onChanged }: { request: MyRequest; onChanged: Changed }) {
  const mine = request.testing;
  if (!mine) return null;
  const newest = mine.rounds.length > 0 ? mine.rounds[mine.rounds.length - 1] : null;

  return (
    <>
      {request.status === 'Testing' && <AtTesting request={request} mine={mine} onChanged={onChanged} />}
      {request.status === 'Something to fix' && newest && <ToFix request={request} mine={mine} newest={newest} />}
      {request.status === 'Finished' && mine.signed && <Finished request={request} mine={mine} onChanged={onChanged} />}

      {mine.rounds.length > 0 && (
        <Fold level={3} title="Your answers so far" fact={`${mine.rounds.length} ${mine.rounds.length === 1 ? 'time' : 'times'} sent · the last on ${when(mine.rounds[mine.rounds.length - 1].answeredAt)}`}>
          <Rounds lines={mine.lines} rounds={mine.rounds} label="Your answers so far" yours />
        </Fold>
      )}

      <SomethingNew request={request} mine={mine} onChanged={onChanged} />
    </>
  );
}

function AtTesting({ request, mine, onChanged }: { request: MyRequest; mine: MyTesting; onChanged: Changed }) {
  const first = mine.rounds.length === 0;
  const fixed = mine.fixes.filter((fix) => fix.doneAt !== null);
  const title = first ? 'Try these this evening' : mine.canSign ? 'Everything works' : 'Try your list again';

  return (
    <section className="aside-card" aria-labelledby={`try-${request.id}`}>
      <h3 id={`try-${request.id}`}>{title}</h3>
      {first && (
        <p>
          Everything is installed. This is your list. You pay the second half only once you have tried everything, and
          it works.
        </p>
      )}
      {!first && !mine.canSign && fixed.length > 0 && (
        <>
          <p>We did the fix. It cost you nothing. Please try everything again, and tell us if it works now.</p>
          <ul className="plain-list" aria-label="What we fixed">
            {fixed.map((fix) => (
              <li key={fix.id} className="long-words">
                <strong>{fix.outcome === 'Took it out' ? 'Taken out' : fix.outcome}:</strong> {fix.whatWeDid}
              </li>
            ))}
          </ul>
        </>
      )}
      {mine.canSign ? (
        <>
          <p role="status" className="done-note">
            Every answer on your list is Yes. Now you can sign your list and pay the last payment.
          </p>
          <SignAndPay request={request} mine={mine} onChanged={onChanged} />
          {mine.canAnswer && (
            <Fold level={4} title="Something doesn't work after all?">
              <TheList request={request} mine={mine} onChanged={onChanged} />
            </Fold>
          )}
        </>
      ) : mine.canAnswer ? (
        <TheList request={request} mine={mine} onChanged={onChanged} />
      ) : (
        <ReadOnly lines={mine.lines} />
      )}
    </section>
  );
}

function ReadOnly({ lines }: { lines: TestLine[] }) {
  return (
    <ol className="check-steps">
      {lines.map((line) => (
        <li key={line.wantId}>
          <strong>{line.what}.</strong>
          <p>{line.takenOut ? 'We took this out. You don\'t pay for it.' : `To try it: ${line.howToTry}`}</p>
        </li>
      ))}
    </ol>
  );
}

type Draft = Record<number, { works: boolean | null; comment: string }>;

/** The list itself: Yes or No for every line, and with a No the customer's own words. */
function TheList({ request, mine, onChanged }: { request: MyRequest; mine: MyTesting; onChanged: Changed }) {
  const [draft, setDraft] = useState<Draft>({});
  const [wrong, setWrong] = useState<string | null>(null);
  const { busy, error, run } = useWork();
  const toAnswer = mine.lines.filter((line) => !line.takenOut);

  function set(wantId: number, works: boolean | null, comment: string) {
    setDraft((old) => ({ ...old, [wantId]: { works, comment } }));
  }

  function send(event: FormEvent) {
    event.preventDefault();
    const answers: TestAnswer[] = [];
    for (const line of toAnswer) {
      const said = draft[line.wantId];
      if (!said || said.works === null) return setWrong(`Choose Yes or No for every line. This one has no answer yet: "${line.what}".`);
      if (!said.works && said.comment.trim() === '') return setWrong(`Tell us in your own words what doesn't work: "${line.what}".`);
      answers.push({ wantId: line.wantId, works: said.works, comment: said.works ? null : said.comment.trim() });
    }
    setWrong(null);
    void run(async () => {
      onChanged(await api.sendTestList(request.id, mine.nextRound, answers));
      setDraft({});
    });
  }

  return (
    <form className="plain-form test-list" onSubmit={send} noValidate aria-label="Your list">
      {mine.lines.map((line, index) => {
        const said = draft[line.wantId] ?? { works: null, comment: '' };
        if (line.takenOut) {
          return (
            <div className="test-line" key={line.wantId}>
              <p>
                <strong>
                  {index + 1}. {line.what}
                </strong>
              </p>
              <p className="rule-line">We couldn't make this work, so we took it out. You don't pay for it, and it needs no answer.</p>
            </div>
          );
        }
        return (
          <fieldset className="test-line" key={line.wantId}>
            <legend>
              {index + 1}. {line.what}
            </legend>
            <p className="hint long-words">To try it: {line.howToTry}</p>
            <div className="times">
              <label className="choice">
                <input
                  type="radio"
                  name={`works-${request.id}-${line.wantId}`}
                  checked={said.works === true}
                  disabled={busy}
                  onChange={() => set(line.wantId, true, said.comment)}
                />
                Yes, it works
              </label>
              <label className="choice">
                <input
                  type="radio"
                  name={`works-${request.id}-${line.wantId}`}
                  checked={said.works === false}
                  disabled={busy}
                  onChange={() => set(line.wantId, false, said.comment)}
                />
                No, it doesn't
              </label>
            </div>
            {said.works === false && (
              <label>
                What doesn't work? Tell us in your own words.
                <textarea
                  rows={2}
                  maxLength={2000}
                  value={said.comment}
                  disabled={busy}
                  onChange={(e) => set(line.wantId, false, e.target.value)}
                />
              </label>
            )}
          </fieldset>
        );
      })}
      <p className="quiet">
        If an answer is No, we come back and fix it, for free. You don't pay, and nobody asks you to, until every answer
        is Yes.
      </p>
      {(wrong ?? error) && (
        <p className="form-error" role="alert">
          {wrong ?? error}
        </p>
      )}
      <div className="actions">
        <button type="submit" className="button" disabled={busy}>
          {busy ? 'Sending…' : 'Send my list'}
        </button>
      </div>
    </form>
  );
}

/** The check: the customer signs the list and pays the last payment, and both are saved together. */
function SignAndPay({ request, mine, onChanged }: { request: MyRequest; mine: MyTesting; onChanged: Changed }) {
  const [signature, setSignature] = useState<Signature>(NOT_SIGNED);
  const [wrong, setWrong] = useState<string | null>(null);
  const { busy, error, run } = useWork();
  const pay = dollars(mine.lastPaymentCents);
  const nothingToPay = mine.lastPaymentCents <= 0;
  const round = mine.nextRound - 1;

  function send(paymentWorks: boolean) {
    const drawn = signature.how === 'draw' ? signature.drawn : null;
    const typedName = signature.how === 'type' ? signature.typedName.trim() : '';
    if (drawn === null && typedName === '') return setWrong('Sign your list: draw your signature, or type your name.');
    setWrong(null);
    void run(async () => onChanged(await api.signTestList(request.id, round, typedName === '' ? null : typedName, drawn, paymentWorks)));
  }

  return (
    <form
      className="plain-form work-form sign-form"
      noValidate
      aria-label="Sign your list and pay"
      onSubmit={(event) => {
        event.preventDefault();
        send(true);
      }}
    >
      <h4>Sign your list{nothingToPay ? '' : `, and pay the last ${pay}`}</h4>
      <p>
        By signing, you say that you tried everything on your list, and that it works. Your 30 days of free help and
        your 12-month warranty start the moment you sign.
      </p>
      <SignaturePad id={`list-${request.id}`} value={signature} disabled={busy} onChange={setSignature} />
      {!nothingToPay && (
        <>
          <p className="big-price">{pay}</p>
          <p className="demo-warning" role="note">
            <strong>This is a pretend payment.</strong> No card is needed, and no money moves.
          </p>
        </>
      )}
      {(wrong ?? error) && (
        <p className="form-error" role="alert">
          {wrong ?? error}
        </p>
      )}
      <div className="actions">
        <button type="submit" className="button" disabled={busy}>
          {busy ? 'One moment…' : nothingToPay ? 'Sign my list' : `Sign and pay ${pay}`}
        </button>
        {!nothingToPay && (
          <button type="button" className="button button-light" disabled={busy} onClick={() => send(false)}>
            Try a payment that fails
          </button>
        )}
      </div>
    </form>
  );
}

/** "Something to fix": what she told us, and when we come back. */
function ToFix({ request, mine, newest }: { request: MyRequest; mine: MyTesting; newest: TestRound }) {
  const open = mine.fixes.filter((fix) => fix.doneAt === null);
  const noes = newest.answers.filter((answer) => !answer.works);
  return (
    <section className="aside-card" aria-labelledby={`fix-${request.id}`}>
      <h3 id={`fix-${request.id}`}>We come back and fix it</h3>
      <p>You told us what doesn't work:</p>
      <ul className="plain-list">
        {noes.map((answer) => (
          <li key={answer.wantId} className="long-words">
            <strong>{mine.lines.find((line) => line.wantId === answer.wantId)?.what}:</strong> "{answer.comment}"
          </li>
        ))}
      </ul>
      {open.every((fix) => fix.day === null) ? (
        <p>Our installation specialist calls you, and you agree on a time together.</p>
      ) : (
        <ul className="plain-list" aria-label="When we come back">
          {open
            .filter((fix) => fix.day !== null)
            .map((fix) => (
              <li key={fix.id}>
                <strong>
                  {fix.whoGoes} comes back on {weekday(fix.day!)}
                  {fix.time && `, at ${clock(fix.time)}`}.
                </strong>
              </li>
            ))}
        </ul>
      )}
      <p className="done-note">The fix costs you nothing. You don't pay until you have tried everything again, and it works.</p>
    </section>
  );
}

/** "Finished": the days that matter from now on, the papers, the last payment if it is open, and every smart device by room. */
function Finished({ request, mine, onChanged }: { request: MyRequest; mine: MyTesting; onChanged: Changed }) {
  const signed = mine.signed!;
  const money = mine.money;
  return (
    <>
      <section className="aside-card" aria-labelledby={`finished-${request.id}`}>
        <h3 id={`finished-${request.id}`}>Your home is finished</h3>
        <dl className="facts">
          <div>
            <dt>You signed your list on</dt>
            <dd>{when(signed.signedAt)}</dd>
          </div>
          <div>
            <dt>Free help until</dt>
            <dd>{day(signed.freeHelpUntil)}</dd>
          </div>
          <div>
            <dt>Warranty until</dt>
            <dd>{day(signed.warrantyUntil)}</dd>
          </div>
          {money && (
            <div>
              <dt>Your last payment</dt>
              <dd>
                {money.lastPaymentCents <= 0
                  ? 'Nothing to pay'
                  : money.openCents <= 0
                    ? `${dollars(money.lastPaymentCents)}, paid`
                    : money.paidCents > 0
                      ? `${dollars(money.lastPaymentCents)}: ${dollars(money.paidCents)} paid, ${dollars(money.openCents)} open`
                      : `${dollars(money.lastPaymentCents)}, still open`}
                {money.openCents > 0 && (
                  <>
                    {' '}
                    <span className="tag tag-late">Open</span>
                  </>
                )}
              </dd>
            </div>
          )}
        </dl>
        <p>
          Your first 30 days of help are free, and everything we installed has a 12-month warranty. Both started the
          moment you signed.
        </p>
        <div className="actions">
          <Link className="button button-light" to={`/portal/customer/list/${request.id}`}>
            Read and print your signed list
          </Link>
        </div>
      </section>

      {money && money.openCents > 0 && <OpenPayment request={request} mine={mine} onChanged={onChanged} />}

      {request.installing && request.installing.pieces.length > 0 && (
        <Fold level={3} title="What is in your home, room by room" fact={smartDevices(request.installing.pieces)}>
          <PiecesByRoom pieces={request.installing.pieces} label="What is in your home, room by room" />
        </Fold>
      )}
    </>
  );
}

/** A last payment that failed: the pretend button again, for all of it or for the next part. */
function OpenPayment({ request, mine, onChanged }: { request: MyRequest; mine: MyTesting; onChanged: Changed }) {
  const money = mine.money!;
  const { busy, error, run } = useWork();
  const [justPaid, rest] = useRest();
  const plan = money.plan;
  const pay = (works: boolean) =>
    run(async () => {
      onChanged(await api.payLastPayment(request.id, money.openCents, works));
      if (works) rest();
    });

  return (
    <section className="plain-form work-form" role="group" aria-label="Your last payment is open">
      <h3>Your last payment is still open</h3>
      <p>
        Your payment didn't work, so {dollars(money.openCents)} is still open. Your list is signed, and your free help
        and your warranty go on.
      </p>
      {plan && (
        <>
          <p>We agreed that you pay in {plan.parts.length} parts:</p>
          <div className="table-wrap">
            <table className="stack" aria-label="Your parts">
              <thead>
                <tr>
                  <th scope="col">Part</th>
                  <th scope="col">Pay by</th>
                  <th scope="col">Amount</th>
                  <th scope="col">Paid?</th>
                </tr>
              </thead>
              <tbody>
                {plan.parts.map((part) => (
                  <tr key={part.position}>
                    <th scope="row">Part {part.position}</th>
                    <td data-label="Pay by">{day(part.dueDay)}</td>
                    <td data-label="Amount">{dollars(part.amountCents)}</td>
                    <td data-label="Paid?">{part.paidAt ? `Paid on ${when(part.paidAt)}` : 'Not yet'}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </>
      )}
      <p className="demo-warning" role="note">
        <strong>This is a pretend payment.</strong> No card is needed, and no money moves.
      </p>
      {error && (
        <p className="form-error" role="alert">
          {error}
        </p>
      )}
      <div className="actions">
        <button type="button" className="button" disabled={busy || justPaid} onClick={() => pay(true)}>
          {busy ? 'One moment…' : justPaid ? 'Paid' : plan ? `Pay the next part: ${dollars(money.nextCents)}` : `Pay ${dollars(money.nextCents)}`}
        </button>
        <button type="button" className="button button-light" disabled={busy} onClick={() => pay(false)}>
          Try a payment that fails
        </button>
      </div>
    </section>
  );
}

/** "She wants something new": a new request for a new quote. This one goes on as it is. */
function SomethingNew({ request, mine, onChanged }: { request: MyRequest; mine: MyTesting; onChanged: Changed }) {
  const [text, setText] = useState('');
  const [wrong, setWrong] = useState<string | null>(null);
  const { busy, error, run } = useWork();

  if (mine.askedForSomethingNew) {
    return (
      <p role="status" className="done-note">
        You asked for something new. It is a new request on this page, with its own price. It doesn't hold up this one.
      </p>
    );
  }
  return (
    <Fold level={3} title="I want something new" fact="A new request, with its own price">
      <form
        className="plain-form"
        noValidate
        aria-label="I want something new"
        onSubmit={(event) => {
          event.preventDefault();
          if (text.trim() === '') return setWrong('Tell us what you would like to add.');
          setWrong(null);
          void run(async () => {
            onChanged(await api.somethingNew(request.id, text.trim()));
            setText('');
          });
        }}
      >
        <p>
          Something you didn't ask for before, such as one more room{request.status === 'Finished' ? ', or a repair after your warranty' : ''}? That is a new
          request, with a new price. A sales specialist calls you.{' '}
          {request.status === 'Finished'
            ? 'Nothing changes for what we installed.'
            : "It doesn't hold up this installation, and it doesn't change your list."}
        </p>
        <label>
          What would you like to add?
          <textarea rows={3} maxLength={5000} value={text} disabled={busy} onChange={(e) => setText(e.target.value)} />
        </label>
        <DemoWarning />
        {(wrong ?? error) && (
          <p className="form-error" role="alert">
            {wrong ?? error}
          </p>
        )}
        <div className="actions">
          <button type="submit" className="button button-light" disabled={busy}>
            {busy ? 'Sending…' : 'Ask for a new price'}
          </button>
        </div>
      </form>
    </Fold>
  );
}

function answerOf(round: TestRound, line: TestLine) {
  return round.answers.find((answer) => answer.wantId === line.wantId);
}

/** "January 26, 10:00 pm" is too long for a column: the weekday says it, as in the journey's table. */
function roundTitle(round: TestRound): string {
  return when(round.answeredAt);
}

/** Every round of the list, side by side: what was asked for, what is tried, and the answer of each round. */
export function Rounds({ lines, rounds, label, yours = false }: { lines: TestLine[]; rounds: TestRound[]; label: string; yours?: boolean }) {
  return (
    <>
      <div className="table-wrap">
        <table className="stack" aria-label={label}>
          <thead>
            <tr>
              <th scope="col">{yours ? 'What you asked for' : 'What the customer asked for'}</th>
              <th scope="col">{yours ? 'What you try' : 'What they try'}</th>
              {rounds.map((round) => (
                <th scope="col" key={round.round}>
                  {roundTitle(round)}
                </th>
              ))}
            </tr>
          </thead>
          <tbody>
            {lines.map((line) => (
              <tr key={line.wantId}>
                <th scope="row" className="long-words">
                  {line.what}
                  {line.takenOut && <span className="tag tag-quiet">Taken out, not charged</span>}
                </th>
                <td data-label={yours ? 'What you try' : 'What they try'} className="long-words">
                  {line.howToTry}
                </td>
                {rounds.map((round) => {
                  const answer = answerOf(round, line);
                  return (
                    <td key={round.round} data-label={roundTitle(round)} className="long-words">
                      {!answer ? (
                        'No answer'
                      ) : answer.works ? (
                        'Yes'
                      ) : (
                        <span>
                          <strong>No</strong>: "{answer.comment}"
                        </span>
                      )}
                    </td>
                  );
                })}
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      {rounds.some((round) => round.enteredBy) && (
        <p className="quiet">
          {rounds
            .filter((round) => round.enteredBy)
            .map((round) => `${roundTitle(round)}: ${round.enteredBy} entered the answers with ${yours ? 'you' : 'the customer'} on the phone.`)
            .join(' ')}
        </p>
      )}
    </>
  );
}

/** The customer's own signed list, to read and to print. */
export function SignedList({ requestId }: { requestId: string }) {
  const [list, again] = useLoaded<SignedListPage>(() => api.mySignedList(requestId), [requestId]);
  return (
    <>
      <p className="back-link no-print">
        <Link to="/portal/customer">Back to your page</Link>
      </p>
      <p className="eyebrow">Your home</p>
      <h1>Your signed list</h1>
      <Answer loaded={list} again={again} loading="Looking for your list…">
        {(l) => (
          <>
            <p className="lede">This is your list exactly as you signed it. It is never changed.</p>
            <div className="actions no-print">
              <button type="button" className="button" onClick={() => window.print()}>
                Print this page
              </button>
              <Link className="button button-light" to={`/portal/customer/receipt/${l.requestId}`}>
                Open your receipt
              </Link>
            </div>
            <section className="card paper" aria-label="The list you signed">
              <p>
                <strong>Homeification</strong>
                <br />
                The test list of {l.customer}, request {l.requestId}
                {l.address && (
                  <>
                    <br />
                    <span className="long-words">{l.address}</span>
                  </>
                )}
              </p>
              <Rounds lines={l.lines} rounds={l.rounds} label="Your list, with every answer" yours />
              <dl className="facts">
                <div>
                  <dt>Free help until</dt>
                  <dd>{day(l.signed.freeHelpUntil)}</dd>
                </div>
                <div>
                  <dt>Warranty until</dt>
                  <dd>{day(l.signed.warrantyUntil)}</dd>
                </div>
                <div>
                  <dt>Last payment</dt>
                  <dd>{dollars(l.signed.lastPaymentCents)}</dd>
                </div>
              </dl>
              <SignatureLine agreement={{ ...l.signed, customer: l.customer }} yours />
            </section>
          </>
        )}
      </Answer>
    </>
  );
}
