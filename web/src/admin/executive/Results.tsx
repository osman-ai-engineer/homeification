import { useState, type FormEvent } from 'react';
import { api, type Goal, type Results as Page, type ResultsMoney, type ResultsWeek } from '../../shared/api';
import { Tabs } from '../../shared/Tabs';
import { Answer, useLoaded } from '../../shared/useLoaded';
import { useWork } from '../../shared/useWork';
import { day, dollars } from '../../shared/words';
import { useLastAnswer } from '../useLastAnswer';
import { WaitsBreakdown } from './WaitsBreakdown';

const STEPS: { key: keyof Pick<ResultsWeek, 'asked' | 'gotAPrice' | 'signed' | 'finished' | 'closed'>; label: string }[] = [
  { key: 'asked', label: 'Asked for help' },
  { key: 'gotAPrice', label: 'Got a price' },
  { key: 'signed', label: 'Signed' },
  { key: 'finished', label: 'Home finished' },
  { key: 'closed', label: 'Closed without a home' },
];

const MONEY: { key: keyof ResultsMoney; label: string }[] = [
  { key: 'salesSignedCents', label: 'Sales signed' },
  { key: 'paymentsCents', label: 'Payments received' },
  { key: 'refundsCents', label: 'Refunds paid' },
  { key: 'supplierBillsCents', label: 'Supplier bills paid' },
];

const MEASURES = [
  { key: 'asked', label: 'People who ask for help each week' },
  { key: 'got-a-price', label: 'Customers who get a price each week' },
  { key: 'signed', label: 'Customers who sign each week' },
  { key: 'finished', label: 'Homes made smart each week' },
];

function daysFrom(isoDate: string, days: number): string {
  const date = new Date(isoDate + 'T12:00:00Z');
  date.setUTCDate(date.getUTCDate() + days);
  return date.toISOString().slice(0, 10);
}

/** The Monday a number of weeks before or after a Monday, such as 2027-03-01. */
function weeksFrom(monday: string, weeks: number): string {
  return daysFrom(monday, weeks * 7);
}

/** The Monday of the week a day is in. */
function mondayOf(isoDate: string): string {
  const daysAfterMonday = (new Date(isoDate + 'T12:00:00Z').getUTCDay() + 6) % 7;
  return daysFrom(isoDate, -daysAfterMonday);
}

/** "5 more", "2 fewer" or "the same" beside the week before. */
function against(now: number, before: number): string {
  if (now === before) return 'The same';
  return now > before ? `${now - before} more` : `${before - now} fewer`;
}

/**
 * The results of a week, for the founder and the chief executive officer: how many people asked,
 * got a price, signed and got a finished home, the money, how long customers wait and for whom, and
 * the goals. Nothing is kept for this page: every number is counted from the other departments' work.
 */
export function Results() {
  const [week, setWeek] = useState('');
  const [results, again, show] = useLoaded(() => api.results(week), [week]);
  const last = useLastAnswer(results);

  return (
    <section className="card" aria-labelledby="results">
      <div className="card-top">
        <h2 id="results">The week's results</h2>
        <button type="button" className="button button-light button-small" onClick={again}>
          Count again
        </button>
      </div>
      {/* While a week is being counted, the picker shows that week already. */}
      {last && (
        <WeekPicker
          monday={results.state === 'ready' || week === '' ? last.week.from : mondayOf(week)}
          thisWeek={last.thisWeek}
          onPick={setWeek}
        />
      )}
      <Answer loaded={results} again={again} loading="Counting the week…">
        {(r) => (
          <>
            <Tabs
              label="The parts of the week's results"
              tabs={[
                {
                  key: 'week',
                  label: 'The week',
                  content: () => (
                    <>
                      <Funnel results={r} />
                      <Money results={r} />
                    </>
                  ),
                },
                {
                  key: 'waits',
                  label: 'How long customers wait',
                  content: () => (
                    <>
                      <h3 className="work-title">How long customers wait</h3>
                      {r.waits === null ? (
                        <p className="empty">No home was finished in the eight weeks up to this one, so there is nothing to add up yet.</p>
                      ) : (
                        <>
                          <p className="quiet">
                            Every status is kept with its time, so the days can be added up by who we waited for. This counts{' '}
                            {r.waits.homes === 1 ? 'the one home' : `the ${r.waits.homes} homes`} finished in the eight weeks up to this one.
                          </p>
                          <WaitsBreakdown waits={r.waits} label="How long customers waited, by who we waited for" />
                        </>
                      )}
                    </>
                  ),
                },
                { key: 'goals', label: 'Goals', content: () => <Goals results={r} week={week} onSet={show} /> },
                { key: 'weeks', label: 'The last eight weeks', content: () => <EightWeeks weeks={r.weeks} /> },
              ]}
            />
          </>
        )}
      </Answer>
    </section>
  );
}

function WeekPicker({ monday, thisWeek, onPick }: { monday: string; thisWeek: string; onPick: (week: string) => void }) {
  return (
    <div className="week-picker">
      <p className="week-name" role="status">
        Week of <strong>{day(monday)}</strong> to <strong>{day(daysFrom(monday, 6))}</strong>
        {monday === thisWeek && <span className="tag">This week</span>}
      </p>
      <div className="actions">
        <button type="button" className="button button-light button-small" onClick={() => onPick(weeksFrom(monday, -1))}>
          The week before
        </button>
        <button
          type="button"
          className="button button-light button-small"
          disabled={monday >= thisWeek}
          onClick={() => onPick(weeksFrom(monday, 1))}
        >
          The week after
        </button>
        <label className="week-date">
          <span>Or choose a day</span>
          <input type="date" value={monday} max={daysFrom(thisWeek, 6)} onChange={(e) => e.target.value && onPick(e.target.value)} />
        </label>
      </div>
    </div>
  );
}

function Funnel({ results }: { results: Page }) {
  const most = Math.max(1, ...STEPS.map((step) => Math.max(results.week[step.key], results.weekBefore[step.key])));
  return (
    <>
      <h3 className="work-title">From asking to a finished home</h3>
      <div className="table-wrap">
        <table className="stack funnel" aria-label="The week's funnel">
          <thead>
            <tr>
              <th scope="col">Step</th>
              <th scope="col">This week</th>
              <th scope="col">The week before</th>
              <th scope="col">Change</th>
            </tr>
          </thead>
          <tbody>
            {STEPS.map((step) => {
              const now = results.week[step.key];
              const before = results.weekBefore[step.key];
              return (
                <tr key={step.key}>
                  <th scope="row">{step.label}</th>
                  <td data-label="This week">
                    <div>
                      <span className="funnel-number">{now}</span>
                      <span className="funnel-bar" aria-hidden="true" style={{ width: `${(now / most) * 100}%` }} />
                    </div>
                  </td>
                  <td data-label="The week before">
                    <div>
                      <span className="funnel-number">{before}</span>
                      <span className="funnel-bar funnel-bar-before" aria-hidden="true" style={{ width: `${(before / most) * 100}%` }} />
                    </div>
                  </td>
                  <td data-label="Change">{against(now, before)}</td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>
      <p className="quiet">
        Each number counts the requests that reached that step in the week. A request that asked in one week and signed in the next is
        counted in both, once at each step.
      </p>
      {results.closedWhy.length > 0 && (
        <>
          <h4>Why requests were closed this week</h4>
          <ul className="plain-list" aria-label="Why requests were closed this week">
            {results.closedWhy.map((why) => (
              <li key={why.reason} className="long-words">
                {why.howMany} × {why.reason}
              </li>
            ))}
          </ul>
        </>
      )}
    </>
  );
}

function Money({ results }: { results: Page }) {
  return (
    <>
      <h3 className="work-title">Money</h3>
      <div className="table-wrap">
        <table className="stack" aria-label="The week's money">
          <thead>
            <tr>
              <th scope="col">What</th>
              <th scope="col">This week</th>
              <th scope="col">The week before</th>
            </tr>
          </thead>
          <tbody>
            {MONEY.map((line) => (
              <tr key={line.key}>
                <th scope="row">{line.label}</th>
                <td data-label="This week">{dollars(results.money[line.key])}</td>
                <td data-label="The week before">{dollars(results.moneyBefore[line.key])}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      <p className="quiet">
        "Sales signed" is the price of the agreements signed in the week. Customers pay half when they sign and half when the home is
        finished, so the payments come later than the sales.
      </p>
    </>
  );
}

function Goals({ results, week, onSet }: { results: Page; week: string; onSet: (after: Page) => void }) {
  const [said, setSaid] = useState<string | null>(null);
  return (
    <>
      <h3 className="work-title">Goals</h3>
      {said && (
        <p role="status" className="done-note">
          {said}
        </p>
      )}
      {results.goals.length === 0 ? (
        <p className="empty">No goal is set.</p>
      ) : (
        <ul className="plain-list goals" aria-label="Goals">
          {results.goals.map((goal) => (
            <li key={goal.id}>
              <OneGoal goal={goal} />
            </li>
          ))}
        </ul>
      )}
      {results.youMaySetGoals ? (
        <SetGoal
          week={week}
          onSend={() => setSaid(null)}
          onSet={(after) => {
            onSet(after);
            setSaid('The goal is set.');
          }}
        />
      ) : (
        <p className="quiet">The founder and the chief executive officer set the goals.</p>
      )}
    </>
  );
}

function OneGoal({ goal }: { goal: Goal }) {
  const share = Math.min(100, Math.round((goal.thisWeek / goal.howMuch) * 100));
  return (
    <>
      <strong>{goal.what}</strong>
      <span className="goal-numbers">
        {goal.thisWeek} this week. Goal: {goal.howMuch} by {day(goal.byWhen)}.
      </span>
      <span
        className="goal-meter"
        role="meter"
        aria-label={`${goal.what}: ${goal.thisWeek} of ${goal.howMuch}`}
        aria-valuemin={0}
        aria-valuemax={goal.howMuch}
        aria-valuenow={Math.min(goal.thisWeek, goal.howMuch)}
      >
        <span style={{ width: `${share}%` }} />
      </span>
      <span className="small-note">
        {goal.today} a week when the goal was set{goal.setBy ? `, by ${goal.setBy}` : ', in the business plan'}.
      </span>
    </>
  );
}

function SetGoal({ week, onSend, onSet }: { week: string; onSend: () => void; onSet: (after: Page) => void }) {
  const [measure, setMeasure] = useState('finished');
  const [today, setToday] = useState('');
  const [howMuch, setHowMuch] = useState('');
  const [byWhen, setByWhen] = useState('');
  const [wrong, setWrong] = useState<string | null>(null);
  const { busy, error, run } = useWork();

  async function send(event: FormEvent) {
    event.preventDefault();
    if (!/^\d{1,6}$/.test(today.trim())) return setWrong('Write where we stand today, as a whole number.');
    if (!/^\d{1,6}$/.test(howMuch.trim()) || Number(howMuch) < 1) return setWrong('Write how many each week, as a whole number.');
    if (byWhen === '') return setWrong('Choose the day the goal should be reached by.');
    setWrong(null);
    onSend();
    const done = await run(async () => onSet(await api.setGoal(week, measure, Number(today), Number(howMuch), byWhen)));
    if (done) {
      setToday('');
      setHowMuch('');
    }
  }

  return (
    <form className="plain-form work-form" onSubmit={send} noValidate aria-label="Set a goal">
      <h3 className="work-title">Set a goal</h3>
      <p className="quiet">A goal says what, how much and by when. A new goal for the same count takes the place of the old one.</p>
      <div className="form-row">
        <label>
          What does it count?
          <select value={measure} onChange={(e) => setMeasure(e.target.value)}>
            {MEASURES.map((m) => (
              <option key={m.key} value={m.key}>
                {m.label}
              </option>
            ))}
          </select>
        </label>
        <label>
          Where we stand today, each week
          <input type="text" inputMode="numeric" value={today} maxLength={6} onChange={(e) => setToday(e.target.value)} />
        </label>
        <label>
          The goal, each week
          <input type="text" inputMode="numeric" value={howMuch} maxLength={6} onChange={(e) => setHowMuch(e.target.value)} />
        </label>
        <label>
          By when?
          <input type="date" value={byWhen} onChange={(e) => setByWhen(e.target.value)} />
        </label>
      </div>
      {(wrong ?? error) && (
        <p className="form-error" role="alert">
          {wrong ?? error}
        </p>
      )}
      <div className="actions">
        <button type="submit" className="button" disabled={busy}>
          {busy ? 'Saving…' : 'Set the goal'}
        </button>
      </div>
    </form>
  );
}

function EightWeeks({ weeks }: { weeks: ResultsWeek[] }) {
  const most = Math.max(1, ...weeks.map((week) => Math.max(week.asked, week.finished)));
  // The chart reads from the oldest week on the left to the newest on the right.
  const oldestFirst = [...weeks].reverse();
  return (
    <>
      <h3 className="work-title">The last eight weeks</h3>
      <div className="weeks-chart" aria-hidden="true">
        {oldestFirst.map((week) => (
          <div key={week.from} className="weeks-column">
            <div className="weeks-bars">
              <span className="weeks-bar weeks-bar-asked" style={{ height: `${(week.asked / most) * 100}%` }} />
              <span className="weeks-bar weeks-bar-finished" style={{ height: `${(week.finished / most) * 100}%` }} />
            </div>
            <span className="weeks-label">{day(week.from).replace(/, \d{4}$/, '').replace(/^(\w{3})\w*/, '$1')}</span>
          </div>
        ))}
      </div>
      <p className="weeks-legend" aria-hidden="true">
        <span className="weeks-key weeks-bar-asked" /> Asked for help <span className="weeks-key weeks-bar-finished" /> Home finished
      </p>
      <div className="table-wrap">
        <table className="stack" aria-label="The last eight weeks">
          <thead>
            <tr>
              <th scope="col">Week of</th>
              <th scope="col">Asked</th>
              <th scope="col">Got a price</th>
              <th scope="col">Signed</th>
              <th scope="col">Finished</th>
              <th scope="col">Closed</th>
            </tr>
          </thead>
          <tbody>
            {weeks.map((week) => (
              <tr key={week.from}>
                <th scope="row">{day(week.from)}</th>
                <td data-label="Asked">{week.asked}</td>
                <td data-label="Got a price">{week.gotAPrice}</td>
                <td data-label="Signed">{week.signed}</td>
                <td data-label="Finished">{week.finished}</td>
                <td data-label="Closed">{week.closed}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </>
  );
}
