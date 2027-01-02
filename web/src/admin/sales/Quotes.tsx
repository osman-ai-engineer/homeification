import { useState, type FormEvent } from 'react';
import { api, type CustomerRecord, type Quote } from '../../shared/api';
import { QuoteTable } from '../../shared/QuoteTable';
import { useWork } from '../../shared/useWork';
import { day, dollars, when } from '../../shared/words';

/** Every quote written for a request, oldest first. A sent quote is never changed: a new one replaces it. */
export function Quotes({
  quotes,
  name,
  onChanged,
  heading = true,
}: {
  quotes: Quote[];
  name: string;
  onChanged: (record: CustomerRecord) => void;
  heading?: boolean;
}) {
  return (
    <>
      {heading && <h4 className="work-title">Quotes</h4>}
      {quotes.map((quote) => (
        <QuoteCard key={quote.id} quote={quote} name={name} onChanged={onChanged} />
      ))}
    </>
  );
}

export function stateOf(quote: Quote): string {
  if (quote.state === 'Sent') return quote.current ? 'Sent: this is the price now' : 'Sent, then replaced by a newer quote';
  if (quote.state === 'Waiting for the check') return 'Waiting for the sales manager’s check';
  return quote.state;
}

function QuoteCard({ quote, name, onChanged }: { quote: Quote; name: string; onChanged: (record: CustomerRecord) => void }) {
  return (
    <article className="quote" aria-label={`Quote ${quote.id}: ${dollars(quote.totalCents)}`}>
      <h5>
        Quote {quote.id}: {dollars(quote.totalCents)}{' '}
        <span className={quote.state === 'Sent' && quote.current ? 'tag' : 'tag tag-quiet'}>{stateOf(quote)}</span>
      </h5>
      <QuoteTable lines={quote.lines} totalCents={quote.totalCents} visitCreditCents={quote.visitCreditCents} label={`Quote ${quote.id}, for each smart device`} />
      {quote.electrician && (
        <p className="long-words">
          <strong>For an electrician first:</strong> {quote.electrician}
        </p>
      )}
      <dl className="facts">
        <div>
          <dt>Written</dt>
          <dd>
            {quote.writtenBy}, {when(quote.writtenAt)}
          </dd>
        </div>
        <div>
          <dt>Checked</dt>
          <dd>
            {quote.checkedBy
              ? `${quote.checkedBy}${quote.checkedAt ? `, ${when(quote.checkedAt)}` : ''}`
              : quote.state === 'Waiting for the check'
                ? 'Not yet: it is above $5,000'
                : 'Not needed: $5,000 or less'}
          </dd>
        </div>
        {quote.sentAt && (
          <div>
            <dt>Sent</dt>
            <dd>{when(quote.sentAt)}</dd>
          </div>
        )}
        {quote.validUntil && (
          <div>
            <dt>Valid until</dt>
            <dd>{day(quote.validUntil.slice(0, 10))}, at these prices</dd>
          </div>
        )}
        {quote.sentBackWhy && (
          <div>
            <dt>{quote.state === 'Taken back' ? 'Taken back' : 'Sent back'}</dt>
            <dd className="long-words">{quote.sentBackWhy}</dd>
          </div>
        )}
      </dl>
      {quote.youMayCheck && <Check quote={quote} name={name} onChanged={onChanged} />}
    </article>
  );
}

/** The sales manager's check of a quote above $5,000. Checking it sends it. */
function Check({ quote, name, onChanged }: { quote: Quote; name: string; onChanged: (record: CustomerRecord) => void }) {
  const [back, setBack] = useState(false);
  const [why, setWhy] = useState('');
  const { busy, error, run } = useWork();

  function sendBack(event: FormEvent) {
    event.preventDefault();
    void run(async () => onChanged(await api.sendQuoteBack(quote.id, why)));
  }

  return (
    <div className="work" role="group" aria-label={`The check of quote ${quote.id}`}>
      <h5>The sales manager's check</h5>
      <p>
        This quote is above $5,000, so it can't be sent until someone other than its writer has checked it. Is
        everything {name} asked for in it? Do the numbers match {name}'s list? Does each plug and bulb fit what is in{' '}
        {name}'s photos?
      </p>
      {error && (
        <p className="form-error" role="alert">
          {error}
        </p>
      )}
      {!back ? (
        <div className="actions">
          <button type="button" className="button" disabled={busy} onClick={() => run(async () => onChanged(await api.checkQuote(quote.id)))}>
            {busy ? 'Sending…' : 'Checked: send it'}
          </button>
          <button type="button" className="button button-light" disabled={busy} onClick={() => setBack(true)}>
            Send it back
          </button>
        </div>
      ) : (
        <form className="plain-form work-form" onSubmit={sendBack} noValidate aria-label={`Send quote ${quote.id} back`}>
          <label>
            What has to change?
            <span className="hint">{quote.writtenBy} reads this, and writes a new quote.</span>
            <textarea rows={3} value={why} maxLength={500} onChange={(e) => setWhy(e.target.value)} />
          </label>
          <div className="actions">
            <button type="submit" className="button" disabled={busy}>
              {busy ? 'Sending…' : 'Send it back to its writer'}
            </button>
            <button type="button" className="button button-light" disabled={busy} onClick={() => setBack(false)}>
              Not now
            </button>
          </div>
        </form>
      )}
    </div>
  );
}
