import { weekday } from '../shared/words';

const MONTHS = ['January', 'February', 'March', 'April', 'May', 'June', 'July', 'August', 'September', 'October', 'November', 'December'];
const WEEK = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'];

const two = (n: number) => String(n).padStart(2, '0');

/** The months from the first open day to the last, as [year, month] with January as 0. */
function monthsOf(days: string[]): [number, number][] {
  const sorted = [...days].sort();
  if (sorted.length === 0) return [];
  const [firstYear, firstMonth] = sorted[0].split('-').map(Number);
  const [lastYear, lastMonth] = sorted[sorted.length - 1].split('-').map(Number);
  const months: [number, number][] = [];
  for (let year = firstYear, month = firstMonth - 1; year < lastYear || (year === lastYear && month <= lastMonth - 1); month += 1) {
    if (month === 12) {
      month = 0;
      year += 1;
    }
    months.push([year, month]);
  }
  return months;
}

/**
 * A calendar to pick one day from the days that are open. Each open day is a radio button that looks
 * like a round day of the month, so the keyboard and a screen reader use it as any list of choices:
 * the arrow keys move between the open days, and each one is read with its whole date.
 */
export function DayPicker({
  name,
  days,
  value,
  disabled,
  noteOf,
  onChange,
}: {
  name: string;
  /** The open days, such as 2027-01-26. */
  days: string[];
  value: string;
  disabled: boolean;
  /** Words to add to a day, such as " (we keep it for you)". */
  noteOf?: (day: string) => string;
  onChange: (day: string) => void;
}) {
  const open = new Set(days);
  return (
    <div className="day-picker">
      <div className="day-months">
        {monthsOf(days).map(([year, month]) => {
          const blanks = new Date(Date.UTC(year, month, 1)).getUTCDay();
          const length = new Date(Date.UTC(year, month + 1, 0)).getUTCDate();
          return (
            <div className="day-month" key={`${year}-${month}`}>
              <p className="day-month-name">
                {MONTHS[month]} {year}
              </p>
              <div className="day-grid">
                {WEEK.map((each) => (
                  <span key={each} className="day-week" aria-hidden="true">
                    {each}
                  </span>
                ))}
                {Array.from({ length: blanks }, (_, index) => (
                  <span key={`blank-${index}`} aria-hidden="true" />
                ))}
                {Array.from({ length }, (_, index) => {
                  const iso = `${year}-${two(month + 1)}-${two(index + 1)}`;
                  if (!open.has(iso))
                    return (
                      <span key={iso} className="day-closed" aria-hidden="true">
                        {index + 1}
                      </span>
                    );
                  const note = noteOf?.(iso) ?? '';
                  return (
                    <label key={iso} className={note ? 'day-open day-noted' : 'day-open'}>
                      <input
                        type="radio"
                        name={name}
                        value={iso}
                        aria-label={weekday(iso) + note}
                        checked={value === iso}
                        disabled={disabled}
                        onChange={() => onChange(iso)}
                      />
                      <span aria-hidden="true">{index + 1}</span>
                    </label>
                  );
                })}
              </div>
            </div>
          );
        })}
      </div>
      <p className="day-picked" aria-live="polite">
        {value === '' ? 'No day picked yet.' : `You picked ${weekday(value)}${noteOf?.(value) ?? ''}.`}
      </p>
    </div>
  );
}
