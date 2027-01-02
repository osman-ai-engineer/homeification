import type { Extra, InstalledPiece, OrderLine } from './api';
import { dollars, when } from './words';

/** The lines of an order: how many of each smart device were ordered, and how many have arrived. */
export function OrderLines({ lines, label }: { lines: OrderLine[]; label: string }) {
  return (
    <div className="table-wrap">
      <table className="stack" aria-label={label}>
        <thead>
          <tr>
            <th scope="col">Smart device</th>
            <th scope="col">Ordered</th>
            <th scope="col">Arrived</th>
          </tr>
        </thead>
        <tbody>
          {lines.map((line) => (
            <tr key={line.pieceKey}>
              <th scope="row">{line.piece}</th>
              <td data-label="Ordered">{line.howMany}</td>
              <td data-label="Arrived">
                {line.arrived}{' '}
                {line.arrived >= line.howMany ? <span className="tag">All here</span> : <span className="tag tag-quiet">{line.howMany - line.arrived} to come</span>}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

/** "6 smart devices": one row can hold several, such as five bulbs for the lights of a room. */
export function smartDevices(pieces: InstalledPiece[]): string {
  const howMany = pieces.reduce((sum, piece) => sum + piece.howMany, 0);
  return `${howMany} smart ${howMany === 1 ? 'device' : 'devices'}`;
}

/** Every installed smart device, room by room, with what it controls. */
export function PiecesByRoom({ pieces, label }: { pieces: InstalledPiece[]; label: string }) {
  const rooms: { id: number; name: string; pieces: InstalledPiece[] }[] = [];
  for (const piece of pieces.filter((p) => p.removedAt === null)) {
    let room = rooms.find((r) => r.id === piece.roomId);
    if (!room) rooms.push((room = { id: piece.roomId, name: piece.room, pieces: [] }));
    room.pieces.push(piece);
  }
  return (
    <div className="table-wrap">
      <table className="stack" aria-label={label}>
        <thead>
          <tr>
            <th scope="col">Room</th>
            <th scope="col">Smart device</th>
            <th scope="col">How many</th>
            <th scope="col">What it controls</th>
          </tr>
        </thead>
        <tbody>
          {rooms.flatMap((room) =>
            room.pieces.map((piece) => (
              <tr key={piece.id}>
                <th scope="row">{room.name}</th>
                <td data-label="Smart device">{piece.piece}</td>
                <td data-label="How many">{piece.howMany}</td>
                <td data-label="What it controls" className="long-words">
                  {piece.controls}
                </td>
              </tr>
            )),
          )}
        </tbody>
      </table>
    </div>
  );
}

/** What an extra, or a smart device we took out, does to the last payment, in plain words. */
export function extraOutcome(extra: Extra, name: string): string {
  if (extra.kind === 'Taken out') return `Not installed. ${dollars(extra.totalCents)} comes off the last payment.`;
  if (extra.answer === 'Yes') return `${name} said yes in writing${extra.answeredAt ? ` on ${when(extra.answeredAt)}` : ''}. Added to the last payment.`;
  if (extra.answer === 'No') return `${name} said no. Nothing is added.`;
  return `Waiting for ${name}'s yes or no in writing. Nothing is added yet.`;
}

/** The extras and the smart devices taken out, as our people read them, with the customer's signature on a yes. */
export function ExtrasList({ extras, name }: { extras: Extra[]; name: string }) {
  return (
    <ul className="plain-list" aria-label="Extras, and smart devices taken out">
      {extras.map((extra) => (
        <li key={extra.id} className="long-words">
          <strong>
            {extra.kind === 'Added' ? 'Extra' : 'Taken out'}: {extra.howMany} x {extra.piece}, {dollars(extra.totalCents)}.
          </strong>{' '}
          {extra.why && <>{extra.why} </>}
          {extraOutcome(extra, name)} <span className="by">{extra.offeredBy}</span>
          {extra.answer === 'Yes' && (
            <span className="extra-signed">
              {extra.signatureImage && <img className="signature-image" src={extra.signatureImage} alt={`${name}'s drawn signature`} />}
              {extra.signedName && <> Signed: {extra.signedName}</>}
            </span>
          )}
        </li>
      ))}
    </ul>
  );
}
