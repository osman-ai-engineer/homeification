// How the website says a time or a length of time. Homeification is in central Pennsylvania,
// so every time is shown as a clock on the office wall shows it, wherever the reader is.

const COMPANY_TIME = 'America/New_York';

function parts(iso: string, options: Intl.DateTimeFormatOptions): Record<string, string> {
  const found: Record<string, string> = {};
  for (const part of new Intl.DateTimeFormat('en-US', { timeZone: COMPANY_TIME, ...options }).formatToParts(new Date(iso))) {
    found[part.type] = part.value;
  }
  return found;
}

/** "Tue, Jan 12, 7:42 pm" */
export function when(iso: string): string {
  const p = parts(iso, { weekday: 'short', month: 'short', day: 'numeric', hour: 'numeric', minute: '2-digit', hour12: true });
  return `${p.weekday}, ${p.month} ${p.day}, ${p.hour}:${p.minute} ${p.dayPeriod.toLowerCase()}`;
}

/** "Tuesday, January 12, 2027, 7:42 pm" */
export function whenInFull(iso: string): string {
  const p = parts(iso, {
    weekday: 'long',
    month: 'long',
    day: 'numeric',
    year: 'numeric',
    hour: 'numeric',
    minute: '2-digit',
    hour12: true,
  });
  return `${p.weekday}, ${p.month} ${p.day}, ${p.year}, ${p.hour}:${p.minute} ${p.dayPeriod.toLowerCase()}`;
}

/** "Jan 12, 2027, 7:42:05 pm": short, with the year and the seconds, for a list where the order matters. */
export function whenExactly(iso: string): string {
  const p = parts(iso, { month: 'short', day: 'numeric', year: 'numeric', hour: 'numeric', minute: '2-digit', second: '2-digit', hour12: true });
  return `${p.month} ${p.day}, ${p.year}, ${p.hour}:${p.minute}:${p.second} ${p.dayPeriod.toLowerCase()}`;
}

/** "January 4, 2027", for a date without a time, such as 2027-01-04. */
export function day(isoDate: string): string {
  const p = parts(isoDate + 'T12:00:00Z', { month: 'long', day: 'numeric', year: 'numeric' });
  return `${p.month} ${p.day}, ${p.year}`;
}

function count(n: number, one: string): string {
  return `${n} ${one}${n === 1 ? '' : 's'}`;
}

/** "14 hours 30 minutes", "2 days 3 hours", "25 minutes", or "Less than a minute". */
export function howLong(seconds: number): string {
  const minutes = Math.floor(seconds / 60);
  if (minutes < 1) return 'Less than a minute';
  const days = Math.floor(minutes / 1440);
  const hours = Math.floor((minutes % 1440) / 60);
  const rest = minutes % 60;
  if (days > 0) return hours > 0 ? `${count(days, 'day')} ${count(hours, 'hour')}` : count(days, 'day');
  if (hours > 0) return rest > 0 ? `${count(hours, 'hour')} ${count(rest, 'minute')}` : count(hours, 'hour');
  return count(rest, 'minute');
}

/** "$3,000", "$25.50" only when it isn't whole dollars, and "−$199" for money taken off. Money is whole cents. */
export function dollars(cents: number): string {
  const amount = Math.abs(cents);
  const digits = amount % 100 === 0 ? 0 : 2;
  const text = (amount / 100).toLocaleString('en-US', { minimumFractionDigits: digits, maximumFractionDigits: digits });
  return `${cents < 0 ? '−' : ''}$${text}`;
}

/** What someone typed as dollars, such as "25" or "25.50", in cents. Nothing when it isn't an amount. */
export function centsOf(typed: string): number | null {
  const text = typed.trim().replace(/^\$/, '').replaceAll(',', '');
  if (!/^\d{1,7}(\.\d{1,2})?$/.test(text)) return null;
  return Math.round(Number(text) * 100);
}

/** "Tuesday, January 19", for a day without a time, such as 2027-01-19. */
export function weekday(isoDate: string): string {
  const p = parts(isoDate + 'T12:00:00Z', { weekday: 'long', month: 'long', day: 'numeric' });
  return `${p.weekday}, ${p.month} ${p.day}`;
}

/** "Monday, January 31, 2028", for a day that may be in another year. */
export function weekdayWithYear(isoDate: string): string {
  return `${weekday(isoDate)}, ${isoDate.slice(0, 4)}`;
}

/** "5:30 pm", for a time of day without a date, such as 17:30. */
export function clock(time: string): string {
  const [hour, minute] = time.split(':').map(Number);
  return `${hour % 12 === 0 ? 12 : hour % 12}:${String(minute).padStart(2, '0')} ${hour < 12 ? 'am' : 'pm'}`;
}
