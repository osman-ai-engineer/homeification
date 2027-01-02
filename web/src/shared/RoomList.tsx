import { useState, type ReactNode } from 'react';
import type { CheckRoom, RoomEntry } from './api';

/** A room while someone is typing its counts. The numbers are kept as typed, so a box can be empty. */
export type RoomDraft = {
  key: string;
  id: number | null;
  name: string;
  outside: boolean;
  outlets: string;
  lights: string;
  pluggedIn: string;
  toControl: string;
  added: boolean;
  askedAgain: string | null;
};

export function draftsOf(rooms: CheckRoom[]): RoomDraft[] {
  return rooms.map((room) => ({
    key: `room-${room.id}`,
    id: room.id,
    name: room.name,
    outside: room.outside,
    outlets: room.outlets === null || room.outlets === undefined ? '' : String(room.outlets),
    lights: room.lights === null || room.lights === undefined ? '' : String(room.lights),
    pluggedIn: room.pluggedIn ?? '',
    toControl: room.toControl ?? '',
    added: room.added,
    askedAgain: room.askedAgain ?? null,
  }));
}

function numberOf(typed: string): number | null {
  const text = typed.trim();
  return /^\d{1,4}$/.test(text) ? Number(text) : null;
}

/** The rooms as the backend takes them. A box left empty, or with something that isn't a number, is sent empty. */
export function entriesOf(drafts: RoomDraft[]): RoomEntry[] {
  return drafts.map((room) => ({
    id: room.id,
    name: room.name,
    outside: room.outside,
    outlets: numberOf(room.outlets),
    lights: numberOf(room.lights),
    pluggedIn: room.pluggedIn,
    toControl: room.toControl,
  }));
}

/** The things in a box, where a comma or a new line comes between two things. */
export function things(text: string | null): string[] {
  return (text ?? '')
    .split(/[,\n]/)
    .map((thing) => thing.trim())
    .filter((thing) => thing !== '');
}

export type Counts = { outletsInside: number; outletsOutside: number; lights: number; toControl: number };

export function countsOf(drafts: RoomDraft[]): Counts {
  const counts = { outletsInside: 0, outletsOutside: 0, lights: 0, toControl: 0 };
  for (const room of drafts) {
    const outlets = numberOf(room.outlets) ?? 0;
    if (room.outside) counts.outletsOutside += outlets;
    else counts.outletsInside += outlets;
    counts.lights += numberOf(room.lights) ?? 0;
    counts.toControl += things(room.toControl).length;
  }
  return counts;
}

function some(n: number, one: string, many: string): string {
  return `${n} ${n === 1 ? one : many}`;
}

/** "50 outlets: 45 inside and 5 outside. 40 lights. 22 things to control." */
export function countsInWords(counts: Counts): string {
  const outlets = counts.outletsInside + counts.outletsOutside;
  return (
    `${some(outlets, 'outlet', 'outlets')}: ${counts.outletsInside} inside and ${counts.outletsOutside} outside. ` +
    `${some(counts.lights, 'light', 'lights')}. ${some(counts.toControl, 'thing', 'things')} to control.`
  );
}

let made = 0;

/**
 * The list of rooms with their counts: the customer fills it in on their own page, and the person
 * who went fills it in after our visit. Whoever uses it keeps the rooms, and gets every change.
 */
export function RoomList({
  rooms,
  onChange,
  disabled = false,
  photos,
}: {
  rooms: RoomDraft[];
  onChange: (rooms: RoomDraft[]) => void;
  disabled?: boolean;
  /** What goes in a room's "Photos" box. Without it, the list has no such column. */
  photos?: (room: RoomDraft) => ReactNode;
}) {
  const [name, setName] = useState('');
  const [where, setWhere] = useState('inside');
  const [problem, setProblem] = useState<string | null>(null);

  function change(key: string, what: Partial<RoomDraft>) {
    onChange(rooms.map((room) => (room.key === key ? { ...room, ...what } : room)));
  }

  function add() {
    const tidy = name.trim().replace(/\s+/g, ' ');
    if (tidy === '') {
      setProblem('Type the name of the room first.');
      return;
    }
    if (rooms.some((room) => room.name.toLowerCase() === tidy.toLowerCase())) {
      setProblem(`"${tidy}" is on the list already. Give each room its own name, such as Bedroom 2.`);
      return;
    }
    made += 1;
    onChange([
      ...rooms,
      { key: `new-${made}`, id: null, name: tidy, outside: where === 'outside', outlets: '', lights: '', pluggedIn: '', toControl: '', added: true, askedAgain: null },
    ]);
    setName('');
    setWhere('inside');
    setProblem(null);
  }

  return (
    <>
      <div className="table-wrap">
        <table className="stack rooms" aria-label="The rooms, with their outlets and lights">
          <thead>
            <tr>
              <th scope="col">Room</th>
              <th scope="col">Outlets</th>
              <th scope="col">Lights</th>
              <th scope="col">What is plugged into each outlet</th>
              <th scope="col">What to control from the phone</th>
              {photos && <th scope="col">Photos</th>}
            </tr>
          </thead>
          <tbody>
            {rooms.map((room) => (
              <tr key={room.key}>
                <th scope="row">
                  {room.name}
                  {room.outside && ' (outside)'}
                  {room.askedAgain && <span className="asked-again">We asked again for: {room.askedAgain}</span>}
                  {room.added && (
                    <button
                      type="button"
                      className="button button-light button-small room-remove"
                      disabled={disabled}
                      onClick={() => onChange(rooms.filter((each) => each.key !== room.key))}
                    >
                      Remove{' '}<span className="visually-hidden">{room.name}</span>
                    </button>
                  )}
                </th>
                <td data-label="Outlets">
                  <input
                    type="text"
                    inputMode="numeric"
                    className="count"
                    maxLength={3}
                    aria-label={`${room.name}: outlets`}
                    value={room.outlets}
                    disabled={disabled}
                    onChange={(e) => change(room.key, { outlets: e.target.value })}
                  />
                </td>
                <td data-label="Lights">
                  <input
                    type="text"
                    inputMode="numeric"
                    className="count"
                    maxLength={3}
                    aria-label={`${room.name}: lights`}
                    value={room.lights}
                    disabled={disabled}
                    onChange={(e) => change(room.key, { lights: e.target.value })}
                  />
                </td>
                <td data-label="Plugged in">
                  <input
                    type="text"
                    maxLength={500}
                    placeholder="TV, lamp, fridge"
                    aria-label={`${room.name}: what is plugged into each outlet`}
                    value={room.pluggedIn}
                    disabled={disabled}
                    onChange={(e) => change(room.key, { pluggedIn: e.target.value })}
                  />
                </td>
                <td data-label="To control">
                  <input
                    type="text"
                    maxLength={500}
                    placeholder="TV, lamp"
                    aria-label={`${room.name}: what to control from the phone`}
                    value={room.toControl}
                    disabled={disabled}
                    onChange={(e) => change(room.key, { toControl: e.target.value })}
                  />
                </td>
                {photos && <td data-label="Photos">{photos(room)}</td>}
              </tr>
            ))}
          </tbody>
          {/* A missing room is added in a last row of the same list, so it is typed where it will appear. */}
          <tfoot>
            <tr className="add-room">
              <th scope="row">
                <span className="add-room-ask">Is a room missing? Add it</span>
                <input
                  type="text"
                  aria-label="Name of the room"
                  placeholder="Name of the room"
                  value={name}
                  maxLength={80}
                  disabled={disabled}
                  onChange={(e) => setName(e.target.value)}
                  onKeyDown={(e) => {
                    // Enter adds the room. It must not send the whole list.
                    if (e.key === 'Enter') {
                      e.preventDefault();
                      add();
                    }
                  }}
                />
              </th>
              <td data-label="Where is it?" colSpan={2}>
                <select aria-label="Where is it?" value={where} disabled={disabled} onChange={(e) => setWhere(e.target.value)}>
                  <option value="inside">Inside</option>
                  <option value="outside">Outside</option>
                </select>
              </td>
              <td data-label="" colSpan={photos ? 3 : 2}>
                <div className="add-room-go">
                  <button type="button" className="button button-light button-small" disabled={disabled} onClick={add}>
                    Add this room
                  </button>
                  {problem && (
                    <p className="form-error" role="alert">
                      {problem}
                    </p>
                  )}
                </div>
              </td>
            </tr>
          </tfoot>
        </table>
      </div>
      <p className="quiet">
        Type 0 where there are none. Put a comma between things. Leave out of "what to control" what must always stay
        on, such as the fridge and the Wi-Fi router, and what switches itself off, such as the washer.
      </p>
    </>
  );
}
