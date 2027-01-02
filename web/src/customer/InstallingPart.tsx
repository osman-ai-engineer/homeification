import { useState, type FormEvent } from 'react';
import type { Extra, MyInstalling, MyRequest } from '../shared/api';
import { api } from '../shared/api';
import { Avatar } from '../shared/Avatar';
import { Fold } from '../shared/Fold';
import { OrderLines, PiecesByRoom, smartDevices } from '../shared/InstallationViews';
import { useWork } from '../shared/useWork';
import { dollars, when, weekday } from '../shared/words';
import { DayPicker } from './DayPicker';
import { NOT_SIGNED, SignaturePad, type Signature } from './SignaturePad';
import { TestingPart } from './TestingPart';

type Changed = (requests: MyRequest[]) => void;

/**
 * Step 6 on the customer's own page, from "Signed and paid" to "Testing": who is coming, what has
 * arrived, a new day when we ask for one, extras to say yes or no to, and at the end the list of
 * things to try.
 */
export function InstallingPart({ request, onChanged }: { request: MyRequest; onChanged: Changed }) {
  const mine = request.installing;
  if (!mine) return null;
  const before = ['Signed and paid', 'Ordered', 'Smart devices arrived', 'Ready to install'].includes(request.status);
  const toAnswer = mine.extras.filter((extra) => extra.kind === 'Added' && extra.answer === null);
  const answered = mine.extras.filter((extra) => extra.kind === 'Taken out' || extra.answer !== null);

  return (
    <>
      {mine.mayMove && <NewDay request={request} mine={mine} onChanged={onChanged} />}

      {request.testing && <TestingPart request={request} onChanged={onChanged} />}

      {toAnswer.map((extra) => (
        <AnswerExtra key={extra.id} request={request} extra={extra} onChanged={onChanged} />
      ))}

      {(before || request.status === 'Installing') && !mine.mayMove && (
        <section aria-labelledby={`coming-${request.id}`}>
          <h3 id={`coming-${request.id}`} className="work-title">
            Who is coming
          </h3>
          {mine.whoComes.length === 0 ? (
            <p>We choose two of our installers for your day. The day before, we tell you here, and by email, who is coming.</p>
          ) : (
            <>
              <p>
                {request.status === 'Installing'
                  ? 'Our installers are in your home today.'
                  : `On ${mine.day ? weekday(mine.day) : 'your day'}, between 9 and 9:30 am, these two come to your home.`}
              </p>
              <div className="people-row">
                {mine.whoComes.map((person) => (
                  <div className="person" key={person.id}>
                    <Avatar avatar={person.avatar} name={person.name} />
                    <div>
                      <strong>{person.name}</strong>
                      <br />
                      <span className="quiet">{person.role === 'Installer' ? 'Installer' : person.role}</span>
                    </div>
                  </div>
                ))}
              </div>
              <p className="quiet">The pictures are drawings, not photos. Our installers never ask for your password.</p>
            </>
          )}
        </section>
      )}

      {(before || request.status === 'Installing') && (
        <section aria-labelledby={`pieces-${request.id}`}>
          <h3 id={`pieces-${request.id}`} className="work-title">
            Your smart devices
          </h3>
          {mine.orderedAt === null ? (
            <p>We are about to order your smart devices. You don't need to do anything.</p>
          ) : (
            <>
              <p role="status" className={mine.arrivedAt ? 'done-note' : undefined}>
                {mine.arrivedAt
                  ? `Everything has arrived, on ${when(mine.arrivedAt)}.`
                  : `We ordered your smart devices on ${when(mine.orderedAt)}. We tick them off here as they arrive.`}
              </p>
              <OrderLines lines={mine.order} label="Your smart devices, and what has arrived" />
            </>
          )}
        </section>
      )}

      {answered.length > 0 && (
        <section aria-labelledby={`extras-${request.id}`}>
          <h3 id={`extras-${request.id}`} className="work-title">
            What changed in your home
          </h3>
          <ul className="plain-list">
            {answered.map((extra) => (
              <li key={extra.id} className="long-words">
                {extra.kind === 'Taken out' ? (
                  <>
                    <strong>Not installed: 1 x {extra.piece}.</strong> {extra.why} We did not use it. Please call a licensed
                    electrician. {dollars(extra.totalCents)} comes off your last payment.
                  </>
                ) : extra.answer === 'Yes' ? (
                  <>
                    <strong>
                      Added: {extra.howMany} x {extra.piece}, {dollars(extra.totalCents)}.
                    </strong>{' '}
                    You said yes in writing{extra.answeredAt ? ` on ${when(extra.answeredAt)}` : ''}. It is added to your last
                    payment.
                  </>
                ) : (
                  <>
                    <strong>
                      Not added: {extra.howMany} x {extra.piece}.
                    </strong>{' '}
                    You said no, so nothing changed.
                  </>
                )}
              </li>
            ))}
          </ul>
        </section>
      )}

      {request.status !== 'Finished' && (mine.extras.length > 0 || request.status === 'Testing') && (
        <p className="quiet">Your last payment, after you have tested everything: {dollars(mine.lastPaymentCents)}.</p>
      )}

      {(request.status === 'Testing' || request.status === 'Something to fix') && mine.pieces.length > 0 && (
        <Fold level={3} title="What we installed, room by room" fact={smartDevices(mine.pieces)}>
          <PiecesByRoom pieces={mine.pieces} label="What we installed, room by room" />
        </Fold>
      )}
    </>
  );
}

/** We can't keep the day: the customer picks a new one, for free. */
function NewDay({ request, mine, onChanged }: { request: MyRequest; mine: MyInstalling; onChanged: Changed }) {
  const [day, setDay] = useState('');
  const [wrong, setWrong] = useState<string | null>(null);
  const { busy, error, run } = useWork();

  function send(event: FormEvent) {
    event.preventDefault();
    if (day === '') return setWrong('Pick a day for your installation.');
    setWrong(null);
    void run(async () => onChanged(await api.pickNewDay(request.id, day)));
  }

  return (
    <form className="plain-form work-form" onSubmit={send} noValidate aria-label="Pick a new day">
      <h3>Please pick a new day</h3>
      <p className="rule-line">
        {mine.moveWhy}. {mine.day && `We can't install on ${weekday(mine.day)}.`} We're sorry.
      </p>
      <p>Moving your installation costs you nothing.</p>
      {mine.days.length === 0 ? (
        <p>We have no free day right now. Please contact us, and we find one together.</p>
      ) : (
        <fieldset>
          <legend>Which day suits you?</legend>
          <DayPicker name={`new-day-${request.id}`} days={mine.days} value={day} disabled={false} onChange={setDay} />
        </fieldset>
      )}
      {mine.moneyBack && (
        <p>
          If no day suits you, you can cancel below. Because we couldn't come, you get back everything you paid.
        </p>
      )}
      {(wrong ?? error) && (
        <p className="form-error" role="alert">
          {wrong ?? error}
        </p>
      )}
      {mine.days.length > 0 && (
        <div className="actions">
          <button type="submit" className="button" disabled={busy}>
            {busy ? 'Moving…' : 'Move my installation to this day'}
          </button>
        </div>
      )}
    </form>
  );
}

/** An extra our installer offered. It is added only when the customer says yes in writing. */
function AnswerExtra({ request, extra, onChanged }: { request: MyRequest; extra: Extra; onChanged: Changed }) {
  const [signature, setSignature] = useState<Signature>(NOT_SIGNED);
  const [wrong, setWrong] = useState<string | null>(null);
  const { busy, error, run } = useWork();
  const what = `${extra.howMany} x ${extra.piece}`;

  function yes(event: FormEvent) {
    event.preventDefault();
    const drawn = signature.how === 'draw' ? signature.drawn : null;
    const typedName = signature.how === 'type' ? signature.typedName.trim() : '';
    if (drawn === null && typedName === '') return setWrong('To say yes, sign: draw your signature, or type your name.');
    setWrong(null);
    void run(async () => onChanged(await api.answerExtra(request.id, extra.id, true, typedName === '' ? null : typedName, drawn)));
  }

  return (
    <form className="plain-form work-form say-yes" onSubmit={yes} noValidate aria-label={`An extra: ${what}`}>
      <h3>An extra for your home: yes or no?</h3>
      <p>
        {extra.offeredBy}, our installer, can add <strong>{what}</strong>.
      </p>
      <p className="big-price">{dollars(extra.totalCents)}</p>
      <p>
        That is {dollars(extra.priceCents)} each, from our price guide. It is added to your last payment only if you say
        yes here, in writing. If you say no, nothing changes.
      </p>
      <SignaturePad id={`extra-${extra.id}`} legend="To say yes, sign here" value={signature} disabled={busy} onChange={setSignature} />
      {(wrong ?? error) && (
        <p className="form-error" role="alert">
          {wrong ?? error}
        </p>
      )}
      <div className="actions">
        <button type="submit" className="button" disabled={busy}>
          {busy ? 'Saving…' : `Yes, add it for ${dollars(extra.totalCents)}`}
        </button>
        <button
          type="button"
          className="button button-light"
          disabled={busy}
          onClick={() => run(async () => onChanged(await api.answerExtra(request.id, extra.id, false, null, null)))}
        >
          No, don't add it
        </button>
      </div>
    </form>
  );
}
