/**
 * The story on the home page: one night before Homeification, and the same night after it.
 * Everything is worked out from one number, the seconds since the start, so the story can be
 * paused, moved and tested at any moment. Positions are in the drawing's own units (NightHouse).
 */

export type RoomKey =
  | 'primaryBath' | 'primary' | 'bedroom2' | 'bedroom3' | 'bedroom4' | 'sharedBath'
  | 'living' | 'dining' | 'kitchen' | 'powder' | 'basement' | 'basementBath';
export type DeviceKey = 'livingTv' | 'coffee' | 'basementTv' | 'console';

/** What lights a room: its room light, only the small lamp, or nothing. */
export type Light = 'room' | 'lamp' | 'off';

/** Where somebody stands, which way they face (1 is right), and how far apart their feet are. */
export type Walker = { x: number; y: number; face: 1 | -1; stride: number };

const KIDS_FIRST = 3.8;
const UPSTAIRS = 8.5;
const BASEMENT = 12.2;
const FIRST_FLOOR = 16.6;
const BACK_UP = 22.9;
const EVERY_NIGHT = 25.6;
const OUTLETS = 30.2;
const BULBS = 33;
const KIDS_AGAIN = 38;
const TO_BED = 42.7;
const TAP = 45.6;
const PRESSED = 47.2;
const OFF = 47.8;
const STAYS = 50;
const NIGHT = 53.6;
const NO_ROUNDS = 55.6;

/** How long the story lasts, in seconds. */
export const END = 61;

export const TAGLINE = ['We make your home smart,', 'starting with the home you have.'] as const;

/** One line of words for one piece of action. */
const LINES: [from: number, words: string][] = [
  [KIDS_FIRST, 'Maya puts the kids to bed.'],
  [UPSTAIRS, 'She switches off upstairs.'],
  [BASEMENT, 'Her husband does the basement.'],
  [FIRST_FLOOR, 'Then the first floor.'],
  [BACK_UP, 'Back up the stairs, to bed.'],
  [EVERY_NIGHT, 'Every single night.'],
  [OUTLETS, 'Smart outlets.'],
  [BULBS, 'Smart lights.'],
  [BULBS + 3.1, 'Empty room? Light off.'],
  [KIDS_AGAIN, 'Maya puts the kids to bed.'],
  [TO_BED, 'Then to her own bed.'],
  [TAP, 'One tap.'],
  [OFF, 'The extras go off.'],
  [STAYS, 'What matters stays on.'],
  [NIGHT, 'Goodnight.'],
  [NO_ROUNDS, 'No more rounds.'],
];

/** Before: the moment somebody switches each room off by hand. */
const BY_HAND: Record<RoomKey, number> = {
  bedroom2: 6, bedroom3: 7.1, bedroom4: 8.2, sharedBath: 9.3, primaryBath: 11.1, basementBath: 14.9,
  basement: 16.4, powder: 19.3, kitchen: 20.5, dining: 21.3, living: 22.7, primary: 25.2,
};
const DEVICE_BY_HAND: Record<DeviceKey, number> = { basementTv: 15.6, console: 16, coffee: 20.1, livingTv: 22.3 };

/** After: one tap, and the house goes dark from the basement up. */
const BY_TAP: Record<RoomKey, number> = {
  basementBath: 48.2, basement: 48.4, powder: 48.6, kitchen: 48.75, dining: 48.9, living: 49.05,
  sharedBath: 49.25, primaryBath: 49.4, bedroom2: 49.4, bedroom3: 49.4, bedroom4: 49.4, primary: 49.6,
};
const DEVICE_BY_TAP: Record<DeviceKey, number> = { console: 48.4, basementTv: 48.4, coffee: 48.75, livingTv: 49.05 };

const KIDS_ROOMS: RoomKey[] = ['bedroom2', 'bedroom3', 'bedroom4'];
const ROOM_KEYS = Object.keys(BY_HAND) as RoomKey[];
const DEVICE_KEYS = Object.keys(DEVICE_BY_HAND) as DeviceKey[];

type Path = [at: number, x: number, y: number][];

const STAIRS = 320;
const SECOND = 203;
const FIRST = 323;
const LOWER = 440;
/** Where each child gets into bed. */
const BEDSIDE = [400, 540, 680];
const LIES_DOWN = [2.1, 3.1, 4.2];

const bedtime = (s: number): Path => [
  [s, 283, FIRST], [s + 0.3, STAIRS, FIRST], [s + 1, STAIRS, SECOND], [s + 1.7, 425, SECOND], [s + 2.3, 425, SECOND],
  [s + 3, 565, SECOND], [s + 3.4, 565, SECOND], [s + 4.1, 705, SECOND], [s + 4.5, 705, SECOND],
];
const MAYA: Path = [
  [0, 283, FIRST], ...bedtime(KIDS_FIRST),
  [UPSTAIRS, 705, SECOND], [9.2, 795, SECOND], [9.4, 795, SECOND], [11, 100, SECOND], [11.2, 100, SECOND], [11.7, 215, SECOND],
  ...bedtime(KIDS_AGAIN), [TO_BED, 705, SECOND], [45.1, 262, SECOND],
];
const HUSBAND: Path = [
  [0, 215, FIRST], [BASEMENT, 215, FIRST], [12.8, STAIRS, FIRST], [13.5, STAIRS, LOWER], [14.8, 800, LOWER], [14.9, 800, LOWER],
  [15.5, 640, LOWER], [FIRST_FLOOR, 640, LOWER], [17.2, STAIRS, LOWER], [17.9, STAIRS, FIRST], [19.2, 800, FIRST], [19.4, 800, FIRST],
  [20, 645, FIRST], [20.6, 645, FIRST], [21.2, 440, FIRST], [21.4, 440, FIRST], [22.2, 240, FIRST], [BACK_UP, 240, FIRST],
  [23.3, STAIRS, FIRST], [24, STAIRS, SECOND], [24.7, 200, SECOND],
];
const child = (index: number, s: number): Path => {
  const later = index * 0.12;
  const x = 125 + index * 27;
  return [
    [s, x, FIRST], [s + 0.1 + later, x, FIRST], [s + 0.8 + later, STAIRS, FIRST], [s + 1.4 + later, STAIRS, SECOND],
    [s + [2, 3, 3.9][index], BEDSIDE[index], SECOND],
  ];
};

function walk(path: Path, t: number): Walker {
  let next = path.findIndex(([at]) => at > t);
  if (next < 0) next = path.length - 1;
  next = Math.max(1, next);
  const [t0, x0, y0] = path[next - 1];
  const [t1, x1, y1] = path[next];
  const part = Math.min(1, Math.max(0, (t - t0) / (t1 - t0 || 1)));
  const moving = (x0 !== x1 || y0 !== y1) && part < 1;

  // They face the way they walk. Standing still or on the stairs, they keep the way they faced last.
  const sideways = (i: number) => path[i][1] !== path[i - 1][1];
  let step = next;
  while (step > 0 && !sideways(step)) step--;
  if (step === 0) {
    step = next;
    while (step < path.length - 1 && !sideways(step)) step++;
  }
  return {
    x: x0 + (x1 - x0) * part,
    y: y0 + (y1 - y0) * part,
    face: path[step][1] < path[step - 1][1] ? -1 : 1,
    stride: moving ? Math.sin(t * 14) * 7 : 4,
  };
}

function lightIn(room: RoomKey, t: number): Light {
  const kids = KIDS_ROOMS.includes(room);
  if (t >= KIDS_AGAIN) {
    if (t < BY_TAP[room]) return 'room';
    return kids || (room === 'primary' && t < NIGHT + 0.5) ? 'lamp' : 'off';
  }
  if (room === 'primary' && t >= 11.9 && t < BY_HAND.primary) return 'lamp';
  if (t < BY_HAND[room]) return 'room';
  return kids ? 'lamp' : 'off';
}

const forAll = <K extends string, V>(keys: K[], value: (key: K) => V) =>
  Object.fromEntries(keys.map((key) => [key, value(key)])) as Record<K, V>;

/** What the round adds up to. All three can be counted in the drawing. */
export const ROUND = [
  { count: ROOM_KEYS.length, what: 'lights' },
  { count: DEVICE_KEYS.length, what: 'devices' },
  { count: 4, what: 'stair trips' },
];

export type Scene = ReturnType<typeof sceneAt>;

/** Everything there is to see and read at one moment. */
export function sceneAt(t: number) {
  const again = t >= KIDS_AGAIN;
  const bedtimeStarts = again ? KIDS_AGAIN : KIDS_FIRST;
  const lights = forAll(ROOM_KEYS, (room) => lightIn(room, t));
  const devices = forAll(DEVICE_KEYS, (device) => t < DEVICE_BY_HAND[device] || (again && t < DEVICE_BY_TAP[device]));
  const mayaInBed = (t >= 11.8 && !again) || t >= 50.2;
  const husbandInBed = t >= 24.8;
  const staysOn = t >= STAYS && t < NIGHT;

  return {
    /** null at the start and at the end, where the tagline stands instead of a line. */
    line: t < KIDS_FIRST || t >= END ? null : LINES.filter(([from]) => from <= t).at(-1)![1],
    ended: t >= END,
    after: t >= OUTLETS,
    everyNight: t >= EVERY_NIGHT && t < OUTLETS,
    lights,
    devices,
    /** After Homeification, a bedroom's lamp is off while its room light is on. */
    lampsRestUntilTap: again,
    maya: mayaInBed ? null : walk(MAYA, t),
    mayaHoldsPhone: t >= 45.1,
    husband: husbandInBed ? null : walk(HUSBAND, t),
    kids: LIES_DOWN.map((lies, index) => (t >= bedtimeStarts + lies ? null : walk(child(index, bedtimeStarts), t))),
    sensors: !again ? ('none' as const) : staysOn ? ('faint' as const) : ('on' as const),
    staysOn,
    saysOff: t >= 47 && t < 48.6,
    phone: t >= TAP && t < OFF
      ? {
          lights: ROOM_KEYS.filter((room) => lights[room] === 'room').length,
          devices: DEVICE_KEYS.filter((device) => devices[device]).length,
          pressed: t > PRESSED,
        }
      : null,
    /** Seconds into the close-up of the smart outlet, and of the smart bulb. */
    outlet: t >= OUTLETS && t < BULBS ? t - OUTLETS : null,
    bulb: t >= BULBS && t < KIDS_AGAIN ? t - BULBS : null,
  };
}
