import { useState, type FormEvent } from 'react';
import { api, type MyRequest } from '../shared/api';
import { DemoWarning } from '../shared/Logo';
import { QuoteTable } from '../shared/QuoteTable';
import { useFocusSwap } from '../shared/useFocusSwap';
import { useWork } from '../shared/useWork';
import { FewerRooms, SignPart } from './SignPart';
import { day, dollars } from '../shared/words';

/** "Quote sent": the price with every smart device, how long it is valid, when they pay, and how to say yes, ask, or say no. */
export function QuotePart({ request, onChanged }: { request: MyRequest; onChanged: (requests: MyRequest[]) => void }) {
  const quote = request.quote;
  if (!quote) return null;
  return (
    <>
      <section className="your-price" aria-labelledby={`price-${request.id}`}>
        <h3 id={`price-${request.id}`} className="work-title">
          Your price
        </h3>
        <p className="big-price">{dollars(quote.totalCents)}</p>
        <p>One fixed price, with every smart device listed. It is a quote, not a guess.</p>
        <QuoteTable lines={quote.lines} totalCents={quote.totalCents} visitCreditCents={quote.visitCreditCents} yours label="Your price, for each smart device" />
        {quote.electrician && <p className="rule-line long-words">{quote.electrician}</p>}
        {quote.valid ? (
          <p>
            This price is valid until {day(quote.validUntil.slice(0, 10))}. It stays the same even if our prices change.
          </p>
        ) : (
          <p className="form-error" role="alert">
            This price was valid until {day(quote.validUntil.slice(0, 10))}. We write you a new one.
          </p>
        )}
        <p>
          You pay <strong>{dollars(quote.atSigningCents)}</strong> when you sign, and{' '}
          <strong>{dollars(quote.afterTestingCents)}</strong> after you have tested everything yourself.
          {quote.visitCreditCents > 0 && ` We have taken off the ${dollars(quote.visitCreditCents)} you paid for our visit.`}
        </p>
      </section>

      {/* A new price has its own agreement, so it needs its own yes and its own signature. */}
      <SignPart key={quote.id} request={request} onChanged={onChanged} />
      <AskAQuestion request={request} onChanged={onChanged} />
      <FewerRooms request={request} onChanged={onChanged} />
      <NoThankYou request={request} onChanged={onChanged} />
    </>
  );
}

function AskAQuestion({ request, onChanged }: { request: MyRequest; onChanged: (requests: MyRequest[]) => void }) {
  const [text, setText] = useState('');
  const { busy, error, run } = useWork();

  function send(event: FormEvent) {
    event.preventDefault();
    void run(async () => {
      onChanged(await api.askAboutMyPrice(request.id, text));
      setText('');
    });
  }

  return (
    <form className="plain-form work-form" aria-label="Ask a question about your price" noValidate onSubmit={send}>
      <h3 className="work-title">Ask a question about your price</h3>
      <p>Write to us here, or call us. A sales specialist answers you.</p>
      {request.yourQuestion && (
        <p role="status" className="done-note long-words">
          You asked: "{request.yourQuestion}" A sales specialist will answer you.
        </p>
      )}
      <label>
        {request.yourQuestion ? 'Another question' : 'Your question'}
        <textarea rows={3} value={text} maxLength={1000} onChange={(e) => setText(e.target.value)} />
      </label>
      <DemoWarning />
      {error && (
        <p className="form-error" role="alert">
          {error}
        </p>
      )}
      <div className="actions">
        <button type="submit" className="button" disabled={busy}>
          {busy ? 'Sending…' : 'Send my question'}
        </button>
      </div>
    </form>
  );
}

function NoThankYou({ request, onChanged }: { request: MyRequest; onChanged: (requests: MyRequest[]) => void }) {
  const [open, setOpen] = useState(false);
  const [sure, setSure] = useState(false);
  const [reason, setReason] = useState('');
  const { busy, error, run } = useWork();
  const form = useFocusSwap(open);
  const question = useFocusSwap<HTMLDivElement>(sure);

  if (!open) {
    return (
      <div className="actions">
        <button type="button" className="button button-light" ref={form.opener()} onClick={() => setOpen(true)}>
          No, thank you
        </button>
      </div>
    );
  }

  return (
    <form
      ref={form.opened}
      className="plain-form work-form"
      aria-label="No, thank you"
      noValidate
      onSubmit={(event) => {
        event.preventDefault();
        setSure(true);
      }}
    >
      <h3 className="work-title">No, thank you</h3>
      <p>That's fine, and thank you for looking at our price. Would you tell us why? It helps us do better.</p>
      <label>
        Your reason
        <textarea rows={3} value={reason} maxLength={500} disabled={sure} onChange={(e) => setReason(e.target.value)} />
      </label>
      <DemoWarning />
      {error && (
        <p className="form-error" role="alert">
          {error}
        </p>
      )}
      {!sure ? (
        <div className="actions">
          <button type="submit" className="button button-danger" ref={question.opener()}>
            Say no to this price
          </button>
          <button type="button" className="button button-light" onClick={() => setOpen(false)}>
            Not now
          </button>
        </div>
      ) : (
        <div ref={question.opened} className="confirm" role="group" aria-label="Are you sure?">
          <p>
            <strong>Are you sure?</strong> We close your request. If you change your mind later, you can ask us again.
          </p>
          <div className="actions">
            <button
              type="button"
              className="button button-danger"
              disabled={busy}
              onClick={() => run(async () => onChanged(await api.sayNo(request.id, reason)))}
            >
              {busy ? 'Closing…' : 'Yes, close my request'}
            </button>
            <button type="button" className="button button-light" disabled={busy} onClick={() => setSure(false)}>
              Go back
            </button>
          </div>
        </div>
      )}
    </form>
  );
}
