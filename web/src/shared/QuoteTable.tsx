import type { QuoteLine } from './api';
import { dollars } from './words';

/** How many of a smart device, as the journey's table says it: "20", or "12 rooms". */
export function howManyOf(line: QuoteLine): string {
  const unit = line.unit.toLowerCase();
  if (unit === 'a room' || unit === 'per room') return `${line.howMany} ${line.howMany === 1 ? 'room' : 'rooms'}`;
  return String(line.howMany);
}

/** A quote's smart devices, as the journey prints them: what, how many, the price for each, and the total. */
export function QuoteTable({
  lines,
  totalCents,
  visitCreditCents,
  yours = false,
  label,
}: {
  lines: QuoteLine[];
  totalCents: number;
  visitCreditCents: number;
  yours?: boolean;
  label: string;
}) {
  return (
    <div className="table-wrap">
      <table className="stack price-table" aria-label={label}>
        <thead>
          <tr>
            <th scope="col">{yours ? 'What you get' : 'What they get'}</th>
            <th scope="col">How many</th>
            <th scope="col">Price for each</th>
            <th scope="col">Total</th>
          </tr>
        </thead>
        <tbody>
          {lines.map((line) => (
            <tr key={line.piece}>
              <th scope="row">{line.piece}</th>
              <td data-label="How many">{howManyOf(line)}</td>
              <td data-label="Price for each">{dollars(line.priceCents)}</td>
              <td data-label="Total">{dollars(line.totalCents)}</td>
            </tr>
          ))}
        </tbody>
        <tfoot>
          <tr>
            <th scope="row" colSpan={3}>
              Total
            </th>
            <td data-label="Total">{dollars(totalCents)}</td>
          </tr>
          {visitCreditCents > 0 && (
            <tr className="credit-line">
              <th scope="row" colSpan={3}>
                Already paid for our visit
              </th>
              <td data-label="Taken off">{dollars(-visitCreditCents)}</td>
            </tr>
          )}
        </tfoot>
      </table>
    </div>
  );
}
