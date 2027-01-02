import { useEffect, useId, useRef, useState, type FormEvent } from 'react';
import { api, type ChatbotStart } from '../shared/api';
import { DemoWarning } from '../shared/Logo';
import { messageOf } from '../shared/useLoaded';
import { MAYA } from './maya';

type Line = { from: 'bot' | 'you'; text: string };
type Step = 'loading' | 'failed' | 'choices' | 'zip' | 'details' | 'outside' | 'done';

const NO_DETAILS = { firstName: '', lastName: '', phone: '', email: '' };

/**
 * Homeification's chatbot: the fixed one from step 2 of the journey, with no AI and no box for free text.
 * Three choices, a zip code, then the details. Every word it says comes from the backend.
 */
export function Chatbot() {
  const [start, setStart] = useState<ChatbotStart | null>(null);
  const [step, setStep] = useState<Step>('loading');
  const [lines, setLines] = useState<Line[]>([]);
  const [picked, setPicked] = useState('');
  const [chatId, setChatId] = useState<number | null>(null);
  // The box starts with Maya's zip code, so her journey needs no typing. Any other one can be typed over it.
  const [zipCode, setZipCode] = useState<string>(MAYA.zipCode);
  const [details, setDetails] = useState(NO_DETAILS);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [turn, setTurn] = useState(0);

  const log = useRef<HTMLDivElement>(null);
  const firstChoice = useRef<HTMLButtonElement>(null);
  const zipBox = useRef<HTMLInputElement>(null);
  const firstNameBox = useRef<HTMLInputElement>(null);
  const afterwards = useRef<HTMLButtonElement>(null);
  const moved = useRef(false);
  const id = useId();

  useEffect(() => {
    let cancelled = false;
    setStep('loading');
    setError(null);
    api
      .chatbot()
      .then((s) => {
        if (cancelled) return;
        setStart(s);
        setLines([{ from: 'bot', text: s.greeting }]);
        setStep('choices');
      })
      .catch((e) => {
        if (cancelled) return;
        setError(messageOf(e));
        setStep('failed');
      });
    return () => {
      cancelled = true;
    };
  }, [turn]);

  // The newest line is always in view.
  useEffect(() => {
    if (log.current) log.current.scrollTop = log.current.scrollHeight;
  }, [lines]);

  // After each answer, the keyboard is already where the next thing is typed.
  // Not when it loads: the chatbot must not pull the page to itself.
  useEffect(() => {
    if (!moved.current) return;
    if (step === 'choices') firstChoice.current?.focus();
    else if (step === 'zip') {
      zipBox.current?.focus();
      zipBox.current?.select();
    }
    else if (step === 'details') firstNameBox.current?.focus();
    else if (step === 'outside' || step === 'done') afterwards.current?.focus();
  }, [step]);

  function say(...more: Line[]) {
    setLines((before) => [...before, ...more]);
  }

  async function pick(choice: string) {
    setBusy(true);
    setError(null);
    try {
      const answer = await api.openChat(choice);
      moved.current = true;
      setPicked(choice);
      setChatId(answer.chatId);
      say({ from: 'you', text: choice }, { from: 'bot', text: answer.says });
      setStep('zip');
    } catch (e) {
      setError(messageOf(e));
    } finally {
      setBusy(false);
    }
  }

  async function sendZipCode(event: FormEvent) {
    event.preventDefault();
    setBusy(true);
    setError(null);
    try {
      const answer = await api.checkZipCode(zipCode);
      say({ from: 'you', text: zipCode.trim() }, { from: 'bot', text: answer.says });
      setStep(answer.served ? 'details' : 'outside');
    } catch (e) {
      setError(messageOf(e));
    } finally {
      setBusy(false);
    }
  }

  async function sendDetails(event: FormEvent) {
    event.preventDefault();
    setBusy(true);
    setError(null);
    try {
      // The zip code is the one we checked. The sample details carry their own, so it comes last.
      const answer = await api.leaveDetails({ ...details, chatId, picked, zipCode });
      say({ from: 'you', text: 'Here are my details.' }, { from: 'bot', text: answer.says });
      setStep('done');
    } catch (e) {
      setError(messageOf(e));
    } finally {
      setBusy(false);
    }
  }

  function startAgain() {
    setPicked('');
    setChatId(null);
    setZipCode(MAYA.zipCode);
    setDetails(NO_DETAILS);
    setError(null);
    setLines(start ? [{ from: 'bot', text: start.greeting }] : []);
    setStep('choices');
  }

  function tryAnotherZipCode() {
    setZipCode('');
    setError(null);
    setStep('zip');
  }

  return (
    <section className="chatbot" aria-label="Homeification's chatbot">
      <header className="chatbot-top">
        <span className="chatbot-face" aria-hidden="true" />
        <div>
          <p className="chatbot-name">Customer Support ChatBot</p>
          <p className="chatbot-kind">It offers three choices. Our people do the rest.</p>
        </div>
      </header>

      {step === 'loading' && (
        <p className="waiting" role="status">
          The chatbot is starting…
        </p>
      )}

      {step === 'failed' && (
        <div className="chatbot-step">
          <p className="form-error" role="alert">
            {error}
          </p>
          <button type="button" className="button" onClick={() => setTurn((n) => n + 1)}>
            Try again
          </button>
        </div>
      )}

      {step !== 'loading' && step !== 'failed' && (
        <>
          {/* A log, not a list: a screen reader reads each new line as it comes. */}
          <div className="chat-log" ref={log} role="log" aria-live="polite" aria-label="The conversation" tabIndex={0}>
            {lines.map((line, index) => (
              <p key={index} className={line.from === 'bot' ? 'chat-line chat-line-bot' : 'chat-line chat-line-you'}>
                <span className="visually-hidden">{line.from === 'bot' ? 'The chatbot says: ' : 'You said: '}</span>
                {line.text}
              </p>
            ))}
          </div>

          <div className="chatbot-step">
            {error && (
              <p className="form-error" role="alert">
                {error}
              </p>
            )}

            {step === 'choices' && start && (
              <ul className="chat-choices" aria-label="Pick one">
                {start.choices.map((choice, index) => (
                  <li key={choice}>
                    <button
                      type="button"
                      className="chat-choice"
                      ref={index === 0 ? firstChoice : undefined}
                      disabled={busy}
                      onClick={() => pick(choice)}
                    >
                      {choice}
                    </button>
                  </li>
                ))}
              </ul>
            )}

            {step === 'zip' && (
              <form className="chat-form" onSubmit={sendZipCode} noValidate>
                <label htmlFor={id + 'zip'}>Your zip code</label>
                <div className="chat-row">
                  <input
                    id={id + 'zip'}
                    ref={zipBox}
                    name="zipCode"
                    inputMode="numeric"
                    autoComplete="postal-code"
                    maxLength={10}
                    value={zipCode}
                    onChange={(e) => setZipCode(e.target.value)}
                    aria-describedby={id + 'zip-hint'}
                    required
                  />
                  <button className="button" type="submit" disabled={busy}>
                    {busy ? 'Checking…' : 'Send'}
                  </button>
                </div>
                <p className="chat-hint" id={id + 'zip-hint'}>
                  Following Maya's journey? Her zip code is {MAYA.zipCode}.
                </p>
              </form>
            )}

            {step === 'details' && (
              <form className="chat-form" onSubmit={sendDetails} noValidate>
                <DemoWarning />
                <button type="button" className="button button-light button-small" onClick={() => setDetails(MAYA)}>
                  Load sample data
                </button>
                <div className="chat-pair">
                  <div>
                    <label htmlFor={id + 'first'}>First name</label>
                    <input
                      id={id + 'first'}
                      ref={firstNameBox}
                      name="firstName"
                      autoComplete="given-name"
                      maxLength={60}
                      value={details.firstName}
                      onChange={(e) => setDetails({ ...details, firstName: e.target.value })}
                      required
                    />
                  </div>
                  <div>
                    <label htmlFor={id + 'last'}>Last name</label>
                    <input
                      id={id + 'last'}
                      name="lastName"
                      autoComplete="family-name"
                      maxLength={60}
                      value={details.lastName}
                      onChange={(e) => setDetails({ ...details, lastName: e.target.value })}
                      required
                    />
                  </div>
                </div>
                <label htmlFor={id + 'phone'}>Phone number</label>
                <input
                  id={id + 'phone'}
                  name="phone"
                  type="tel"
                  autoComplete="tel"
                  maxLength={40}
                  value={details.phone}
                  onChange={(e) => setDetails({ ...details, phone: e.target.value })}
                  required
                />
                <label htmlFor={id + 'email'}>Email address</label>
                <input
                  id={id + 'email'}
                  name="email"
                  type="email"
                  autoComplete="email"
                  maxLength={254}
                  value={details.email}
                  onChange={(e) => setDetails({ ...details, email: e.target.value })}
                  required
                />
                <button className="button" type="submit" disabled={busy}>
                  {busy ? 'Sending…' : 'Send my details'}
                </button>
              </form>
            )}

            {step === 'outside' && (
              <button type="button" className="button button-light" ref={afterwards} onClick={tryAnotherZipCode}>
                Try another zip code
              </button>
            )}

            {step === 'done' && (
              <button type="button" className="button button-light" ref={afterwards} onClick={startAgain}>
                Start again
              </button>
            )}
          </div>
        </>
      )}
    </section>
  );
}
