import { Link } from 'react-router-dom';
import type { DemoAccount, JourneyNow } from '../shared/api';
import { STEPS } from '../shared/journey';

/**
 * "Where the journey is now": Maya's step, what happens next, and one button for whoever does it.
 * When a day has to come first, the button opens the demo controls, where the clock is moved.
 */
export function JourneyStrip({
  now,
  demos,
  busy,
  onTry,
}: {
  now: JourneyNow;
  demos: DemoAccount[];
  busy: string | null;
  onTry: (key: string, page?: string) => void;
}) {
  // The cyber security specialist's button can be switched off. Then the strip has no button for the clock.
  const next = demos.find((demo) => demo.key === now.next);
  return (
    <section className="journey" aria-labelledby="journey-title">
      <h2 id="journey-title">Where the journey is now</h2>
      <ol className="journey-steps" start={0}>
        {STEPS.map((name, step) => (
          <li
            key={name}
            className={step < now.step ? 'journey-done' : step === now.step ? 'journey-current' : undefined}
            aria-current={step === now.step ? 'step' : undefined}
          >
            {step} <span className="journey-name">{name}</span>
          </li>
        ))}
      </ol>
      <div className="journey-now">
        <div>
          <p className="journey-status">
            Step {now.step}, {STEPS[now.step]}: {now.status}
          </p>
          <p>{now.waits}</p>
        </div>
        {now.action === 'ask' && (
          <Link className="button button-on-dark" to="/#ask">
            Next: Ask the chatbot, as Maya
          </Link>
        )}
        {now.action !== 'ask' && next && (
          <button
            type="button"
            className="button button-on-dark"
            disabled={busy !== null}
            onClick={() => (now.action === 'clock' ? onTry(next.key, '/demo') : onTry(next.key))}
          >
            Next: {now.action === 'clock' ? 'Move the clock' : next.label}
          </button>
        )}
      </div>
    </section>
  );
}
