import type { Waits } from '../../shared/api';
import { howLong, when } from '../../shared/words';

/**
 * "We kept every status with its time, so now we can add them up": the whole time from the first
 * request to the last test, split by who we waited for. The bar shows the shares, and the list
 * says the same in words.
 */
export function WaitsBreakdown({ waits, label }: { waits: Waits; label: string }) {
  const whole = Math.max(1, waits.seconds);
  return (
    <div className="waits">
      <p className="waits-whole">
        <strong>{waits.inWords}</strong> from the first request to the last test
        {waits.homes > 1 ? `, on average, for ${waits.homes} homes` : ''}.
      </p>
      <div className="waits-bar" aria-hidden="true">
        {waits.by.map((wait, index) => (
          <span key={wait.who} className={`waits-part waits-part-${index + 1}`} style={{ flexGrow: Math.max(wait.seconds, whole / 200) }} />
        ))}
      </div>
      <ul className="plain-list waits-list" aria-label={label}>
        {waits.by.map((wait, index) => (
          <li key={wait.who}>
            <span className={`waits-key waits-part-${index + 1}`} aria-hidden="true" />
            <span className="waits-who">{wait.who}</span>
            <span className="waits-long">
              {wait.inWords} <span className="by">{Math.round((wait.seconds / whole) * 100)}%</span>
            </span>
          </li>
        ))}
      </ul>
      {waits.longest && (
        <p className="quiet">
          <strong>Our longest wait:</strong> {howLong(waits.longest.seconds)} after "{waits.longest.status}", from {when(waits.longest.from)} to{' '}
          {when(waits.longest.to)}
          {waits.longest.overAWeekend ? ', over a weekend' : ''}.
        </p>
      )}
    </div>
  );
}
