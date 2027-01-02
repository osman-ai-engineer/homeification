import { useRef, useState, type FormEvent } from 'react';
import { api, type Answers, type CustomerRecord, type RequestRecord } from '../../shared/api';
import { DemoWarning } from '../../shared/Logo';
import { useFocusSwap, useFocusWhenLost } from '../../shared/useFocusSwap';
import { useWork } from '../../shared/useWork';
import { dollars, when } from '../../shared/words';
import { isSecondClick } from '../secondClick';
import { RequirementsForm } from './RequirementsForm';
import {
  AnswerQuestionForm,
  AskAgainForm,
  CallForm,
  ElectricianForm,
  ProductQuestionForm,
  QuoteForm,
  UnsafeOutletForm,
} from './StepFour';

const CHANGED_THEIR_MIND = 'changed their mind';
const REASONS = [CHANGED_THEIR_MIND, 'we do not do what they need', 'asked by mistake'];
const ANOTHER = 'another reason';

type Open =
  | 'time'
  | 'requirements'
  | 'close'
  | 'call'
  | 'ask-again'
  | 'unsafe-outlet'
  | 'electrician'
  | 'product-question'
  | 'quote'
  | 'answer-question'
  | null;

// What step 4 adds: going through the list and photos, and the quote.
const STEP_FOUR: RequestRecord['actions'] = [
  'call',
  'ask-again',
  'unsafe-outlet',
  'electrician',
  'list-complete',
  'product-question',
  'quote',
  'quote-done',
  'quote-take-back',
  'answer-question',
];

/**
 * Sales and Marketing's part of a request before the customer signs: taking it, the calls, the
 * requirements, the private link, the list and photos, the quote, and closing it. The backend says which of these this person may
 * do now, and checks again when a button is pressed.
 */
export function SalesPart({
  request,
  customer,
  onChanged,
  again,
}: {
  request: RequestRecord;
  customer: CustomerRecord['customer'];
  onChanged: (record: CustomerRecord) => void;
  again: () => void;
}) {
  const name = customer.firstName;
  const [open, setOpen] = useState<Open>(null);
  const [done, setDone] = useState<string | null>(null);
  const { busy, error, setError, run } = useWork();
  const { opened, opener } = useFocusSwap<HTMLDivElement>(open);
  const note = useRef<HTMLParagraphElement>(null);
  useFocusWhenLost(done, note);
  const may = (action: RequestRecord['actions'][number]) => request.actions.includes(action);

  function act(action: string, said: string, more: Record<string, unknown> = {}) {
    setDone(null);
    // A second click while the first is still on its way does nothing. The backend refuses it too.
    void run(async () => {
      onChanged(await api.salesAction(request.id, action, request.seen, more));
      setDone(said);
      setOpen(null);
    });
  }

  function show(which: Open) {
    setOpen(which);
    setError(null);
    setDone(null);
  }

  const homeCheck = request.homeCheck;
  const firstNoAnswer = request.status !== 'Called, no answer';

  return (
    <div className="work" role="group" aria-label={`Sales and Marketing's part of request ${request.id}`}>
      <h4>Sales and Marketing's part</h4>

      <p role="status" className={done ? 'done-note' : undefined} ref={note}>
        {done}
      </p>

      {may('take') && (
        <>
          <p>Nobody has this customer yet. Take it, so the other sales specialists know not to call {name} too.</p>
          <div className="actions">
            <button type="button" className="button" disabled={busy} onClick={() => act('take', `You have ${name}'s request now.`)}>
              Take this customer
            </button>
          </div>
        </>
      )}

      {may('take-over') && (
        <>
          <p>
            <strong>{request.whoHasIt}</strong> has this customer. Take over only when they can't do it, for example
            when they are out sick.
          </p>
          <div className="actions">
            <button
              type="button"
              className="button"
              disabled={busy}
              onClick={() => act('take-over', `You have ${name}'s request now.`)}
            >
              Take over
            </button>
          </div>
        </>
      )}

      {may('answer-question') && request.customerQuestion && open === null && (
        <p className="rule-line">
          {name} asked about the price: <span className="long-words">"{request.customerQuestion}"</span>
        </p>
      )}

      {(may('no-answer') || may('send-link') || may('close') || STEP_FOUR.some(may)) && open === null && (
        <div className="actions">
          {may('requirements') && (
            <button type="button" className="button" disabled={busy} ref={opener('requirements')} onClick={() => show('requirements')}>
              {name} answered: write down what they want
            </button>
          )}
          {may('no-answer') && (
            <button
              type="button"
              className="button button-light"
              disabled={busy}
              onClick={(event) => {
                // The button stays where it is once the call is saved, so a double click would save two calls.
                if (isSecondClick(event)) return;
                act(
                  'no-answer',
                  firstNoAnswer
                    ? `Saved the call. We emailed ${name}: "We tried to call you. When is a good time?"`
                    : 'Saved the call.',
                );
              }}
            >
              Called, no answer
            </button>
          )}
          {may('agree-time') && (
            <button type="button" className="button button-light" disabled={busy} ref={opener('time')} onClick={() => show('time')}>
              Agree a time for the call
            </button>
          )}
          {may('send-link') && (
            <button
              type="button"
              className="button"
              disabled={busy}
              onClick={() => act('link', `Emailed. The request now waits for ${name}.`)}
            >
              Email the private link
            </button>
          )}
          {may('answer-question') && (
            <button type="button" className="button" disabled={busy} ref={opener('answer-question')} onClick={() => show('answer-question')}>
              Answer {name}'s question
            </button>
          )}
          {may('quote') && request.quoteDraft && (
            <button
              type="button"
              className={may('answer-question') ? 'button button-light' : 'button'}
              disabled={busy}
              ref={opener('quote')}
              onClick={() => show('quote')}
            >
              {request.status === 'Quote sent' ? 'Write a new quote' : 'Write the quote'}
            </button>
          )}
          {may('quote-done') && (
            <button type="button" className="button button-light" disabled>
              Write the quote
            </button>
          )}
          {may('list-complete') && (
            <button
              type="button"
              className="button"
              disabled={busy}
              onClick={() => act('list-complete', `Saved: ${name}'s list and photos are complete. Next: the quote.`)}
            >
              The list and photos are complete
            </button>
          )}
          {may('ask-again') && homeCheck && (
            <button type="button" className="button button-light" disabled={busy} ref={opener('ask-again')} onClick={() => show('ask-again')}>
              Ask for one thing again
            </button>
          )}
          {may('electrician') && homeCheck && (
            <button type="button" className="button button-light" disabled={busy} ref={opener('electrician')} onClick={() => show('electrician')}>
              Mark outlets for an electrician
            </button>
          )}
          {may('unsafe-outlet') && homeCheck && (
            <button type="button" className="button button-light" disabled={busy} ref={opener('unsafe-outlet')} onClick={() => show('unsafe-outlet')}>
              A photo shows a burnt or broken outlet
            </button>
          )}
          {may('product-question') && (
            <button type="button" className="button button-light" disabled={busy} ref={opener('product-question')} onClick={() => show('product-question')}>
              Ask Product and Services
            </button>
          )}
          {may('quote-take-back') && (
            <button
              type="button"
              className="button button-light"
              disabled={busy}
              onClick={() => act('quote-take-back', 'You took the quote back. You can change it and send it again.')}
            >
              Take the quote back
            </button>
          )}
          {may('call') && (
            <button type="button" className="button button-light" disabled={busy} ref={opener('call')} onClick={() => show('call')}>
              Save a phone call
            </button>
          )}
          {may('close') && (
            <button type="button" className="button button-light" disabled={busy} ref={opener('close')} onClick={() => show('close')}>
              Close this request
            </button>
          )}
        </div>
      )}

      {open !== null && (
        <div ref={opened}>
          {open === 'time' && (
            <AgreeTime
              name={name}
              answered={request.answered}
              busy={busy}
              onSave={(words, at) => act('call-time', `Saved. ${name} waits for our call: ${words.trim()}.`, { words, at })}
              onCancel={() => show(null)}
            />
          )}

          {open === 'requirements' && (
            <RequirementsForm
              customer={customer}
              busy={busy}
              error={error}
              onConfirm={(answers: Answers, saidYes) =>
                act('requirements', `${name}'s requirements are confirmed. Next: email the private link.`, { ...answers, saidYes })
              }
              onCancel={() => show(null)}
            />
          )}

          {open === 'call' && (
            <CallForm
              name={name}
              busy={busy}
              onSave={(answered, about) => act('call', 'Saved the call.', { answered, about })}
              onCancel={() => show(null)}
            />
          )}

          {open === 'ask-again' && homeCheck && (
            <AskAgainForm
              name={name}
              busy={busy}
              homeCheck={homeCheck}
              onSave={(more) => act('ask-again', `We asked ${name} for only that again, by email. The request waits for photos.`, more)}
              onCancel={() => show(null)}
            />
          )}

          {open === 'unsafe-outlet' && homeCheck && (
            <UnsafeOutletForm
              name={name}
              busy={busy}
              homeCheck={homeCheck}
              onSave={(photoId, where) => act('unsafe-outlet', 'Saved the call and the note about the outlet.', { photoId, where })}
              onCancel={() => show(null)}
            />
          )}

          {open === 'electrician' && homeCheck && (
            <ElectricianForm
              busy={busy}
              homeCheck={homeCheck}
              onSave={(rooms) => act('electrician', 'Saved the outlets for an electrician.', { rooms })}
              onCancel={() => show(null)}
            />
          )}

          {open === 'product-question' && (
            <ProductQuestionForm
              busy={busy}
              onAsk={(question) => act('product-question', 'Your question is with Product and Services. The quote waits for their answer.', { question })}
              onCancel={() => show(null)}
            />
          )}

          {open === 'quote' && request.quoteDraft && (
            <QuoteForm
              name={name}
              busy={busy}
              draft={request.quoteDraft}
              onSend={(body) => {
                const total = request.quoteDraft!.pieces.reduce(
                  (sum, piece) => sum + piece.priceCents * (body.lines.find((line) => line.pieceId === piece.id)?.howMany ?? 0),
                  0,
                );
                return act(
                  'quote',
                  total > request.quoteDraft!.checkAboveCents
                    ? `The quote of ${dollars(total)} is with the sales manager, who checks it before it is sent.`
                    : `The quote of ${dollars(total)} is sent. ${name} sees it on their own page.`,
                  { ...body },
                );
              }}
              onCancel={() => show(null)}
            />
          )}

          {open === 'answer-question' && (
            <AnswerQuestionForm
              name={name}
              busy={busy}
              question={request.customerQuestion ?? null}
              onSend={(text) => act('answer-question', `Your answer is emailed to ${name}.`, { text })}
              onCancel={() => show(null)}
            />
          )}

          {open === 'close' && (
            <CloseRequest
              name={name}
              busy={busy}
              onClose={(reason, said) => act('close', `The request is closed: ${reason.trim()}.`, { reason, said })}
              onCancel={() => show(null)}
            />
          )}
        </div>
      )}

      {error && open !== 'requirements' && open !== null && (
        <p className="form-error" role="alert">
          {error}
        </p>
      )}
      {error && open === null && (
        <div className="form-error" role="alert">
          <p>{error}</p>
          <button
            type="button"
            className="button button-small"
            onClick={() => {
              setError(null);
              again();
            }}
          >
            Look at it again
          </button>
        </div>
      )}
    </div>
  );
}

function AgreeTime({
  name,
  answered,
  busy,
  onSave,
  onCancel,
}: {
  name: string;
  answered: string | null;
  busy: boolean;
  onSave: (words: string, at: string) => void;
  onCancel: () => void;
}) {
  const [words, setWords] = useState('');
  const [at, setAt] = useState('');

  function submit(event: FormEvent) {
    event.preventDefault();
    onSave(words, at);
  }

  return (
    <form className="plain-form work-form" onSubmit={submit} noValidate aria-label="Agree a time for the call">
      <h4>Agree a time for the call</h4>
      {answered && (
        <p>
          {name} wrote: <strong className="long-words">"{answered}"</strong>
        </p>
      )}
      <div className="form-row">
        <label>
          The time, in {name}'s words
          <span className="hint">Such as "Thursday, lunchtime". The record shows who we wait for with these words.</span>
          <input type="text" value={words} maxLength={80} onChange={(e) => setWords(e.target.value)} />
        </label>
        <label>
          Day and time
          <span className="hint">On the office clock, so whoever is here that day can make the call.</span>
          <input type="datetime-local" value={at} onChange={(e) => setAt(e.target.value)} />
        </label>
      </div>
      <div className="actions">
        <button type="submit" className="button" disabled={busy}>
          {busy ? 'Saving…' : 'Save the agreed time'}
        </button>
        <button type="button" className="button button-light" disabled={busy} onClick={onCancel}>
          Not now
        </button>
      </div>
    </form>
  );
}

function CloseRequest({
  name,
  busy,
  onClose,
  onCancel,
}: {
  name: string;
  busy: boolean;
  onClose: (reason: string, said: string) => void;
  onCancel: () => void;
}) {
  const [choice, setChoice] = useState('');
  const [other, setOther] = useState('');
  const [said, setSaid] = useState('');

  function submit(event: FormEvent) {
    event.preventDefault();
    onClose(choice === ANOTHER ? other : choice, said);
  }

  return (
    <form className="plain-form work-form" onSubmit={submit} noValidate aria-label="Close this request">
      <h4>Close this request</h4>
      <p>"Closed" always comes with a reason, so later we can count why people leave. A closed request stays closed.</p>
      <DemoWarning />
      <div className="form-row">
        <label>
          The reason
          <select value={choice} onChange={(e) => setChoice(e.target.value)}>
            <option value="">Choose one</option>
            {[...REASONS, ANOTHER].map((reason) => (
              <option key={reason} value={reason}>
                Closed: {reason}
              </option>
            ))}
          </select>
        </label>
        {choice === ANOTHER && (
          <label>
            The reason, in a few words
            <input type="text" value={other} maxLength={80} onChange={(e) => setOther(e.target.value)} />
          </label>
        )}
      </div>
      <label>
        What did {name} say?
        <span className="hint">
          In their own words. {choice === CHANGED_THEIR_MIND ? 'We always save it when someone changes their mind.' : 'You may leave it empty.'}
        </span>
        <textarea rows={3} value={said} maxLength={500} onChange={(e) => setSaid(e.target.value)} />
      </label>
      <div className="actions">
        <button type="submit" className="button button-danger" disabled={busy}>
          {busy ? 'Closing…' : 'Close the request'}
        </button>
        <button type="button" className="button button-light" disabled={busy} onClick={onCancel}>
          Keep it open
        </button>
      </div>
    </form>
  );
}

/** What everyone reads about the call: the agreed time, the customer's answer, and what happens next. */
export function CallFacts({ request, name }: { request: RequestRecord; name: string }) {
  return (
    <dl className="facts">
      <div>
        <dt>Status</dt>
        <dd>
          <span className="tag">{request.status}</span>
        </dd>
      </div>
      <div>
        <dt>Who has it</dt>
        <dd>{request.whoHasIt}</dd>
      </div>
      <div>
        <dt>Waiting for</dt>
        <dd>{request.waitingFor ?? 'Nobody'}</dd>
      </div>
      {request.toDo && (
        <div>
          <dt>What happens next</dt>
          <dd>
            {request.toDo} {request.late && <span className="tag tag-late">Late</span>}
          </dd>
        </div>
      )}
      {request.callAt && (
        <div>
          <dt>Agreed time for the call</dt>
          <dd>
            {when(request.callAt)}
            {request.callWords && <> ("{request.callWords}")</>}
          </dd>
        </div>
      )}
      {request.answered && (
        <div>
          <dt>{name} answered our email</dt>
          <dd className="long-words">"{request.answered}"</dd>
        </div>
      )}
    </dl>
  );
}
