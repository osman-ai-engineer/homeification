import { useEffect, useRef, useState, type FormEvent } from 'react';
import type { Answers, Want } from '../../shared/api';
import { DemoWarning } from '../../shared/Logo';
import { MAYA, MAYAS_ANSWERS } from '../../public/maya';
import { GuideBesideTheCall } from '../product/OutletGuide';

const EMPTY: Answers = {
  ownsOrRents: '',
  address: '',
  ownWords: '',
  whatElse: '',
  plugsOff: '',
  neverOff: '',
  kind: '',
  roomsInside: [],
  outside: [],
  counts: '',
  firstCheck: '',
  heardFrom: '',
  wants: [{ what: '', howToTry: '' }],
};

function lines(text: string): string[] {
  return text
    .split('\n')
    .map((line) => line.trim())
    .filter((line) => line !== '');
}

/**
 * The answered call: the journey's twelve questions, with the outlet guide beside them.
 * The last question is the read-back. Nothing is saved until the customer says yes.
 */
export function RequirementsForm({
  customer,
  busy,
  error,
  onConfirm,
  onCancel,
}: {
  customer: { firstName: string; email: string };
  busy: boolean;
  error: string | null;
  onConfirm: (answers: Answers, saidYes: boolean) => void;
  onCancel: () => void;
}) {
  const name = customer.firstName;
  const [answers, setAnswers] = useState<Answers>(EMPTY);
  const [inside, setInside] = useState('');
  const [outside, setOutside] = useState('');
  const [readingBack, setReadingBack] = useState(false);
  const [saidYes, setSaidYes] = useState(false);
  const [missing, setMissing] = useState<string | null>(null);
  const top = useRef<HTMLHeadingElement>(null);

  // Each of the two steps starts at its heading, for the keyboard and the screen reader.
  useEffect(() => {
    top.current?.focus();
  }, [readingBack]);

  function set<K extends keyof Answers>(key: K, value: Answers[K]) {
    setAnswers((before) => ({ ...before, [key]: value }));
  }

  function setWant(index: number, change: Partial<Want>) {
    set(
      'wants',
      answers.wants.map((want, i) => (i === index ? { ...want, ...change } : want)),
    );
  }

  const complete: Answers = { ...answers, roomsInside: lines(inside), outside: lines(outside) };

  function readBack(event: FormEvent) {
    event.preventDefault();
    const wants = complete.wants.filter((want) => want.what.trim() !== '' || want.howToTry.trim() !== '');
    const problem =
      complete.ownsOrRents === ''
        ? 'Do they own or rent their home?'
        : complete.ownWords.trim() === ''
          ? 'What do they want? Write it in their own words.'
          : complete.kind.trim() === ''
            ? 'What kind of home is it?'
            : complete.roomsInside.length === 0
              ? 'Which rooms are inside? Write one on each line.'
              : complete.firstCheck === ''
                ? 'Who does the first check: the customer with our guide, or our visit?'
                : complete.heardFrom.trim() === ''
                  ? 'How did they hear about us?'
                  : wants.length === 0
                    ? 'What do they ask for? Write at least one thing, and how they try it at the end.'
                    : wants.some((want) => want.what.trim() === '')
                      ? 'One of the things they ask for is empty. Write what it is.'
                      : wants.some((want) => want.howToTry.trim() === '')
                        ? 'Each thing they ask for needs a way to try it at the end.'
                        : null;
    setMissing(problem);
    if (problem === null) {
      setSaidYes(false);
      setReadingBack(true);
    }
  }

  if (readingBack) {
    return (
      <div className="work-form">
        <h4 tabIndex={-1} ref={top}>
          Read it back to {name}
        </h4>
        <p>Read every line aloud. We save it only when {name} says yes.</p>
        <dl className="readback">
          <ReadBack question="Do you own or rent your home?" answer={complete.ownsOrRents} />
          <ReadBack question="What is your street address?" answer={complete.address || 'Not given yet. We ask again when they sign.'} />
          <ReadBack question="What do you want?" answer={complete.ownWords} />
          <ReadBack question="What else?" answer={complete.whatElse || 'Nothing else'} />
          <ReadBack
            question="Which plugs go off by themselves?"
            answer={`${complete.plugsOff || 'None named yet'}\nNever: ${complete.neverOff || 'none named yet'}`}
          />
          <ReadBack question="What kind of home is it?" answer={complete.kind} />
          <div>
            <dt>Which rooms are inside?</dt>
            <dd>{complete.roomsInside.join(', ')}</dd>
          </div>
          <ReadBack question="What is outside?" answer={complete.outside.join(', ') || 'Nothing outside'} />
          <ReadBack
            question="How many outlets and lights?"
            answer={
              complete.counts ||
              (complete.firstCheck === 'Customer' ? `${name} will count them, inside and outside` : 'We count them at the visit')
            }
          />
          <ReadBack
            question="Who does the first check?"
            answer={complete.firstCheck === 'Customer' ? `${name}, with our guide` : 'Our visit, for $199'}
          />
          <ReadBack question="How did you hear about us?" answer={complete.heardFrom} />
          <div>
            <dt>What {name} asks for, and how to try it at the end</dt>
            <dd>
              <ol>
                {complete.wants
                  .filter((want) => want.what.trim() !== '')
                  .map((want, index) => (
                    <li key={index}>
                      {want.what}. To try it: {want.howToTry}
                    </li>
                  ))}
              </ol>
            </dd>
          </div>
        </dl>
        <div className="plain-form">
          <fieldset>
            <legend>Did we get it right?</legend>
            <label className="choice">
              <input type="checkbox" checked={saidYes} onChange={(e) => setSaidYes(e.target.checked)} />
              {name} said: "Yes."
            </label>
          </fieldset>
          {error && (
            <p className="form-error" role="alert">
              {error}
            </p>
          )}
          <div className="actions">
            <button type="button" className="button" disabled={busy} onClick={() => onConfirm(complete, saidYes)}>
              {busy ? 'Saving…' : 'Confirm the requirements'}
            </button>
            <button type="button" className="button button-light" disabled={busy} onClick={() => setReadingBack(false)}>
              Change the answers
            </button>
          </div>
        </div>
      </div>
    );
  }

  return (
    <div className="work-form split">
      <form className="plain-form" onSubmit={readBack} noValidate aria-label={`${name}'s requirements`}>
        <h4 tabIndex={-1} ref={top}>
          The call: what {name} wants
        </h4>
        <p className="rule-line">
          We never explain wiring, because it's dangerous. If {name} asks how to change an outlet, say that a licensed
          electrician does that.
        </p>
        <DemoWarning />
        {customer.email === MAYA.email && (
          <button
            type="button"
            className="button button-light button-small"
            onClick={() => {
              setAnswers({ ...MAYAS_ANSWERS, wants: MAYAS_ANSWERS.wants.map((want) => ({ ...want })) });
              setInside(MAYAS_ANSWERS.roomsInside.join('\n'));
              setOutside(MAYAS_ANSWERS.outside.join('\n'));
              setMissing(null);
            }}
          >
            Load sample data
          </button>
        )}

        <fieldset>
          <legend>Do you own or rent your home?</legend>
          {['Owns', 'Rents'].map((choice) => (
            <label className="choice" key={choice}>
              <input
                type="radio"
                name="owns-or-rents"
                checked={answers.ownsOrRents === choice}
                onChange={() => set('ownsOrRents', choice)}
              />
              {choice}
            </label>
          ))}
          {answers.ownsOrRents === 'Rents' && (
            <p className="hint">
              We do the work for renters too. Ask for a valid document, like the lease. The email with the private link
              asks for it.
            </p>
          )}
        </fieldset>
        <label>
          What is your street address?
          <span className="hint">They may not want to give it yet. That's fine: we ask again when they sign.</span>
          <input type="text" value={answers.address} maxLength={200} onChange={(e) => set('address', e.target.value)} />
        </label>
        <label>
          What do you want?
          <span className="hint">In their own words.</span>
          <textarea rows={3} value={answers.ownWords} maxLength={2000} onChange={(e) => set('ownWords', e.target.value)} />
        </label>
        <label>
          What else?
          <textarea rows={2} value={answers.whatElse} maxLength={2000} onChange={(e) => set('whatElse', e.target.value)} />
        </label>
        <fieldset>
          <legend>Which plugs go off by themselves?</legend>
          <label className="sub-label">
            These go off by themselves
            <input type="text" value={answers.plugsOff} maxLength={300} onChange={(e) => set('plugsOff', e.target.value)} />
          </label>
          <label className="sub-label">
            These must never go off
            <input type="text" value={answers.neverOff} maxLength={300} onChange={(e) => set('neverOff', e.target.value)} />
          </label>
        </fieldset>
        <label>
          What kind of home is it?
          <input type="text" value={answers.kind} maxLength={200} onChange={(e) => set('kind', e.target.value)} />
        </label>
        <label>
          Which rooms are inside?
          <span className="hint">One room on each line. Give each its own name, such as Bedroom 2.</span>
          <textarea rows={6} value={inside} onChange={(e) => setInside(e.target.value)} />
        </label>
        <label>
          What is outside?
          <span className="hint">One place on each line, such as Front yard.</span>
          <textarea rows={2} value={outside} onChange={(e) => setOutside(e.target.value)} />
        </label>
        <label>
          How many outlets and lights?
          <span className="hint">Leave it empty if they are still to be counted.</span>
          <input type="text" value={answers.counts} maxLength={200} onChange={(e) => set('counts', e.target.value)} />
        </label>
        <fieldset>
          <legend>Who does the first check?</legend>
          <label className="choice">
            <input
              type="radio"
              name="first-check"
              checked={answers.firstCheck === 'Customer'}
              onChange={() => set('firstCheck', 'Customer')}
            />
            {name}, with our guide. It is free.
          </label>
          <label className="choice">
            <input
              type="radio"
              name="first-check"
              checked={answers.firstCheck === 'Visit'}
              onChange={() => set('firstCheck', 'Visit')}
            />
            Our visit. It costs $199, and we take it off the price if they go ahead.
          </label>
        </fieldset>
        <label>
          How did you hear about us?
          <input type="text" value={answers.heardFrom} maxLength={120} onChange={(e) => set('heardFrom', e.target.value)} />
        </label>

        <fieldset>
          <legend>What {name} asks for, and how to try each thing at the end</legend>
          <span className="hint">One row for each thing. At the end, {name} tries each one at home.</span>
          {answers.wants.map((want, index) => (
            <div className="want" key={index}>
              <label className="sub-label">
                Thing {index + 1}
                <input type="text" value={want.what} maxLength={300} onChange={(e) => setWant(index, { what: e.target.value })} />
              </label>
              <label className="sub-label">
                How to try thing {index + 1}
                <input
                  type="text"
                  value={want.howToTry}
                  maxLength={300}
                  onChange={(e) => setWant(index, { howToTry: e.target.value })}
                />
              </label>
              {answers.wants.length > 1 && (
                <button
                  type="button"
                  className="button button-light button-small"
                  aria-label={`Take out thing ${index + 1}`}
                  onClick={() =>
                    set(
                      'wants',
                      answers.wants.filter((_, i) => i !== index),
                    )
                  }
                >
                  Take out
                </button>
              )}
            </div>
          ))}
          {answers.wants.length < 20 && (
            <button
              type="button"
              className="button button-light button-small"
              onClick={() => set('wants', [...answers.wants, { what: '', howToTry: '' }])}
            >
              Add another thing
            </button>
          )}
        </fieldset>

        {missing && (
          <p className="form-error" role="alert">
            {missing}
          </p>
        )}
        <div className="actions">
          <button type="submit" className="button">
            Read it back to {name}
          </button>
          <button type="button" className="button button-light" onClick={onCancel}>
            Not now
          </button>
        </div>
      </form>
      <GuideBesideTheCall />
    </div>
  );
}

function ReadBack({ question, answer }: { question: string; answer: string }) {
  return (
    <div>
      <dt>{question}</dt>
      <dd>{answer}</dd>
    </div>
  );
}
