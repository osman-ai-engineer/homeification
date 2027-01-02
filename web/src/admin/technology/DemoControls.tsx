import { useEffect, useState } from 'react';
import { api, type CompanyClock, type DemoState } from '../../shared/api';
import { STEPS } from '../../shared/journey';
import { Answer, useLoaded } from '../../shared/useLoaded';
import { useFocusSwap } from '../../shared/useFocusSwap';
import { useWork } from '../../shared/useWork';
import { weekday, weekdayWithYear, whenInFull } from '../../shared/words';
import { isSecondClick } from '../secondClick';

/** The states can't always be loaded. Starting over with an empty company always works. */
const BRAND_NEW: DemoState = { key: 'brand-new', step: 0, name: 'No customers yet', day: 'Jan 12' };

/** "6 Installation", as on the strip of the "Follow Maya's journey" page. */
const stepName = (step: number | null) => (step === null ? 'A busy week' : `${step} ${STEPS[step]}`);

/**
 * The days one click goes to, one working day at a time. A button shows only while its day exists,
 * and names it. The warranty ends in another year, so its day is said with the year.
 */
const DAYS: {
  name: string;
  of: (clock: CompanyClock) => string | null;
  go: (day: string) => Promise<CompanyClock>;
  say: (day: string) => string;
}[] = [
  { name: 'the installation day', of: (clock) => clock.nextInstallationDay, go: api.moveToInstallationDay, say: weekday },
  { name: 'the end of the free help', of: (clock) => clock.afterFreeHelp, go: api.moveToEndOfFreeHelp, say: weekday },
  { name: 'the end of the warranty', of: (clock) => clock.afterWarranty, go: api.moveToEndOfWarranty, say: weekdayWithYear },
];

const WALKING = 'The company is moving there, one working day at a time. A whole year takes a little while.';

/**
 * The demo controls: the company's own date and time, moving to the next working day or
 * straight to the next installation day, the end of the free help or the end of the warranty,
 * and starting the demo over. They exist for teaching.
 */
export function DemoControls() {
  const [clock, again, show] = useLoaded(() => api.clock());
  const [asking, setAsking] = useState(false);
  const [done, setDone] = useState<string | null>(null);
  // True while a move to a day is on its way: a year of working days takes a quarter of a minute.
  const [walking, setWalking] = useState(false);
  const { busy, error, run } = useWork();
  const { opened, opener } = useFocusSwap<HTMLDivElement>(asking);
  const [states, setStates] = useState<DemoState[]>([BRAND_NEW]);
  const [state, setState] = useState(BRAND_NEW.key);

  // The states are points on Maya's journey. If they can't be loaded, the empty company is still there.
  useEffect(() => {
    let cancelled = false;
    api
      .demoStates()
      .then((list) => !cancelled && list.length > 0 && setStates(list))
      .catch(() => undefined);
    return () => {
      cancelled = true;
    };
  }, []);

  const chosen = states.find((each) => each.key === state) ?? BRAND_NEW;

  async function move(action: () => Promise<CompanyClock>, said: (clock: CompanyClock) => string, walks = false) {
    setDone(null);
    setWalking(walks);
    await run(async () => {
      const now = await action();
      show(now);
      setDone(said(now));
    });
    setWalking(false);
    setAsking(false);
  }

  return (
    <section className="card" aria-labelledby="demo-controls">
      <h2 id="demo-controls">Demo controls</h2>
      <p className="quiet">
        Homeification keeps its own date, so a class can move to the next day and see what the company does then.
      </p>
      <Answer loaded={clock} again={again} loading="Asking the company's clock…">
        {(now) => (
          <>
            <dl className="facts">
              <div>
                <dt>The company's date and time</dt>
                <dd>
                  <strong>{whenInFull(now.now)}</strong>
                  <br />
                  {now.workingDay ? 'A working day.' : 'Not a working day: the office is closed.'}
                </dd>
              </div>
            </dl>

            <p role="status" className={done ? 'done-note' : undefined}>
              {walking ? WALKING : done}
            </p>
            {error && (
              <p className="form-error" role="alert">
                {error}
              </p>
            )}

            <div className="actions">
              <button
                type="button"
                className="button"
                disabled={busy}
                onClick={(event) => !isSecondClick(event) && move(api.nextWorkingDay, (c) => `The company moved on. It is now ${whenInFull(c.now)}.`)}
              >
                Move to the next working day
              </button>
              {DAYS.map((each) => {
                const day = each.of(now);
                if (!day) return null;
                return (
                  <button
                    type="button"
                    className="button"
                    disabled={busy}
                    key={each.name}
                    // The day goes along, so a second click can never go past the day the button named.
                    onClick={() =>
                      move(() => each.go(day), (c) => `The company moved to ${each.name}. It is now ${whenInFull(c.now)}.`, true)
                    }
                  >
                    Move to {each.name}: {each.say(day)}
                  </button>
                );
              })}
              {!asking && (
                <button type="button" className="button button-light" disabled={busy} ref={opener()} onClick={() => setAsking(true)}>
                  Start the demo over
                </button>
              )}
            </div>

            {!now.nextInstallationDay && <p className="quiet">No installation is planned after today.</p>}

            {asking && (
              <div ref={opened} className="confirm" role="group" aria-labelledby="confirm-start-over">
                <h3 id="confirm-start-over">Start the demo over?</h3>
                <p>
                  This empties everything customers created: every request, status, call, note, chat, question and
                  email. The company, its people and the accounts stay. Then the company starts at the point you choose.
                </p>
                <fieldset className="states">
                  <legend>Start at this point of Maya's journey</legend>
                  {[...new Set(states.map((each) => each.step))].map((step) => (
                    <div className="states-step" role="group" aria-label={stepName(step)} key={stepName(step)}>
                      <h4>{stepName(step)}</h4>
                      <div>
                        {states
                          .filter((each) => each.step === step)
                          .map((each) => (
                            <label className="choice" key={each.key}>
                              <input
                                type="radio"
                                name="demo-state"
                                checked={state === each.key}
                                onChange={() => setState(each.key)}
                              />
                              <span>
                                {each.name} <span className="states-day">({each.day})</span>
                              </span>
                            </label>
                          ))}
                      </div>
                    </div>
                  ))}
                </fieldset>
                <div className="actions">
                  <button
                    type="button"
                    className="button button-danger"
                    disabled={busy}
                    onClick={() =>
                      move(
                        () => api.startOver(state),
                        (c) =>
                          state === BRAND_NEW.key
                            ? `The demo started over. It is ${whenInFull(c.now)}, and Maya is the first customer.`
                            : `The demo started over. It is ${whenInFull(c.now)}. ${stepName(chosen.step)}: ${chosen.name}.`,
                      )
                    }
                  >
                    Yes, start over
                  </button>
                  <button type="button" className="button button-light" disabled={busy} onClick={() => setAsking(false)}>
                    No, keep everything
                  </button>
                </div>
              </div>
            )}
          </>
        )}
      </Answer>
    </section>
  );
}
