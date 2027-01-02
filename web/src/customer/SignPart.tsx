import { useRef, useState, type FormEvent } from 'react';
import { api, type MyRequest } from '../shared/api';
import { AgreementText } from '../shared/AgreementText';
import { DemoWarning } from '../shared/Logo';
import { useFocusSwap, useFocusWhenLost } from '../shared/useFocusSwap';
import { useWork } from '../shared/useWork';
import { dollars, when, weekday } from '../shared/words';
import { DayPicker } from './DayPicker';
import { NOT_SIGNED, SignaturePad, type Signature } from './SignaturePad';

/**
 * "Yes, go ahead": the customer picks a day, reads the agreement, signs and pays, in one step.
 * Nothing is saved until all of it is there and the payment works.
 */
export function SignPart({ request, onChanged }: { request: MyRequest; onChanged: (requests: MyRequest[]) => void }) {
  const signing = request.signing;
  // After a payment that failed we keep their day, so the form is open when they come back.
  const [open, setOpen] = useState(Boolean(signing?.keptDay));
  const [day, setDay] = useState(signing?.keptDay ?? '');
  const [address, setAddress] = useState('');
  const [agreed, setAgreed] = useState(false);
  const [signature, setSignature] = useState<Signature>(NOT_SIGNED);
  const { busy, error, setError, run } = useWork();
  const { opened, opener } = useFocusSwap(open);

  if (!signing) return null;
  const pay = dollars(signing.payNowCents);
  const nothingToPay = signing.payNowCents === 0;

  if (signing.whyNot) {
    return (
      <section className="aside-card" aria-labelledby={`yes-${request.id}`}>
        <h3 id={`yes-${request.id}`}>Yes, go ahead</h3>
        <p>{signing.whyNot}</p>
      </section>
    );
  }

  if (!open) {
    return (
      <section className="say-yes" aria-labelledby={`yes-${request.id}`}>
        <h3 id={`yes-${request.id}`} className="work-title">
          Ready to go ahead?
        </h3>
        <p>
          You pick a day for your installation, read and sign your agreement, and pay{' '}
          {nothingToPay ? 'nothing today' : `${pay} today`}. It takes a few minutes.
        </p>
        <div className="actions">
          <button type="button" className="button" ref={opener()} onClick={() => setOpen(true)}>
            Yes, go ahead
          </button>
        </div>
      </section>
    );
  }

  function send(paymentWorks: boolean) {
    if (!signing) return;
    if (day === '') return setError('Pick a day for your installation.');
    if (signing.addressNeeded && address.trim() === '') return setError("Type the address of your home. We can't come without it.");
    if (!agreed) return setError('Tick the box to say that you read the agreement and agree to it.');
    const drawn = signature.how === 'draw' ? signature.drawn : null;
    const typedName = signature.how === 'type' ? signature.typedName.trim() : '';
    if (drawn === null && typedName === '') return setError('Sign the agreement: draw your signature, or type your name.');
    void run(async () =>
      onChanged(
        await api.sign(request.id, {
          quoteId: signing.quoteId,
          day,
          agreed,
          typedName: typedName === '' ? null : typedName,
          drawn,
          address: signing.addressNeeded ? address : null,
          paymentWorks,
        }),
      ),
    );
  }

  function submit(event: FormEvent) {
    event.preventDefault();
    send(true);
  }

  return (
    <form ref={opened} className="plain-form work-form sign-form" aria-label="Yes, go ahead" noValidate onSubmit={submit}>
      <h3 className="work-title">Yes, go ahead</h3>
      <p>Four things, on this one page. Nothing is saved until you press the button at the end.</p>

      {signing.keptDay && signing.keptUntil && (
        <p role="status" className="done-note">
          Your last payment didn't work, so nothing is signed or ordered yet. We keep {weekday(signing.keptDay)} for
          you until {when(signing.keptUntil)}. You can try again now.
        </p>
      )}

      <fieldset>
        <legend>1. Pick a day for your installation</legend>
        <p className="hint">
          These are the days when our installers have time. The first one is five working days away, because your
          smart devices have to arrive first. Please make sure an adult is home.
        </p>
        <DayPicker
          name={`day-${request.id}`}
          days={signing.days}
          value={day}
          disabled={busy}
          noteOf={(each) => (each === signing.keptDay ? ' (we keep it for you)' : '')}
          onChange={setDay}
        />
      </fieldset>

      {signing.addressNeeded && (
        <label>
          The street address of your home
          <span className="hint">We ask again now, because we can't come without it.</span>
          <input
            type="text"
            value={address}
            maxLength={200}
            autoComplete="off"
            disabled={busy}
            onChange={(e) => setAddress(e.target.value)}
          />
        </label>
      )}

      <fieldset>
        <legend>2. Read your agreement</legend>
        <p className="hint">
          The first lines say what you get, what it costs, when you pay and how you can cancel. After you sign, you
          can read and print it from your page.
        </p>
        <div className="agreement-box" tabIndex={0} role="region" aria-label="Your agreement">
          <AgreementText text={signing.text} />
        </div>
        <label className="choice agree">
          <input type="checkbox" checked={agreed} disabled={busy} onChange={(e) => setAgreed(e.target.checked)} />
          I read the agreement, and I agree to it
        </label>
      </fieldset>

      <SignaturePad id={String(request.id)} legend="3. Sign here" value={signature} disabled={busy} onChange={setSignature} />

      <fieldset>
        <legend>4. {nothingToPay ? 'Nothing to pay today' : `Pay ${pay} today`}</legend>
        {nothingToPay ? (
          <p className="hint">The visit you paid for covers your first payment. You pay the rest only when everything works.</p>
        ) : (
          <>
            <p className="hint">
              This is the first half of your price. You pay the other half only after you have tested everything and
              it works.
            </p>
            <p className="demo-warning" role="note">
              <strong>This is a pretend payment.</strong> No card is needed, and no money moves.
            </p>
          </>
        )}
      </fieldset>

      <DemoWarning />
      {error && (
        <p className="form-error" role="alert">
          {error}
        </p>
      )}
      <div className="actions">
        <button type="submit" className="button" disabled={busy}>
          {busy ? 'One moment…' : nothingToPay ? 'Sign my agreement' : `Sign and pay ${pay}`}
        </button>
        {!nothingToPay && (
          <button type="button" className="button button-light" disabled={busy} onClick={() => send(false)}>
            Try a payment that fails
          </button>
        )}
        <button type="button" className="button button-light" disabled={busy} onClick={() => setOpen(false)}>
          Not now
        </button>
      </div>
    </form>
  );
}

/** "It costs too much": the customer asks for a price with fewer rooms, and a sales specialist writes a new quote. */
export function FewerRooms({ request, onChanged }: { request: MyRequest; onChanged: (requests: MyRequest[]) => void }) {
  const [open, setOpen] = useState(false);
  const [text, setText] = useState('');
  const { busy, error, run } = useWork();
  const { opened, opener } = useFocusSwap(open);
  const note = useRef<HTMLParagraphElement>(null);
  useFocusWhenLost(request.askedForFewerRooms ?? null, note);

  if (request.askedForFewerRooms) {
    return (
      <p role="status" className="done-note" ref={note}>
        You asked for a price with fewer rooms. A sales specialist writes it, and we email you when it's ready. The
        price above stays as it is until then.
      </p>
    );
  }
  if (!open) {
    return (
      <div className="actions">
        <button type="button" className="button button-light" ref={opener()} onClick={() => setOpen(true)}>
          It costs too much
        </button>
      </div>
    );
  }
  return (
    <form
      ref={opened}
      className="plain-form work-form"
      aria-label="It costs too much"
      noValidate
      onSubmit={(event) => {
        event.preventDefault();
        void run(async () => onChanged(await api.askForFewerRooms(request.id, text)));
      }}
    >
      <h3 className="work-title">It costs too much</h3>
      <p>
        We can start with fewer rooms. A sales specialist writes you a new, smaller price. The price above stays as it
        is until then.
      </p>
      <label>
        Which rooms matter most to you?
        <textarea rows={3} value={text} maxLength={500} disabled={busy} onChange={(e) => setText(e.target.value)} />
      </label>
      <DemoWarning />
      {error && (
        <p className="form-error" role="alert">
          {error}
        </p>
      )}
      <div className="actions">
        <button type="submit" className="button" disabled={busy}>
          {busy ? 'Sending…' : 'Ask for a smaller price'}
        </button>
        <button type="button" className="button button-light" disabled={busy} onClick={() => setOpen(false)}>
          Not now
        </button>
      </div>
    </form>
  );
}
