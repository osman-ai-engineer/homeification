import { MAYAS_ROOMS } from '../public/maya';
import type { CheckPhoto, CheckRoom, HomeCheck, MyQuote, Piece, QuoteLine } from './api';

// What the page tests of step 4 share: Maya's rooms, her photos, the price guide and her $3,000 quote.

export const EMPTY_ROOMS: CheckRoom[] = MAYAS_ROOMS.map((room, index) => ({
  id: index + 1,
  name: room.name,
  outside: room.outside,
  outlets: null,
  lights: null,
  pluggedIn: null,
  toControl: null,
  added: false,
  askedAgain: null,
  forElectrician: 0,
  forElectricianWhy: null,
}));

export const COUNTED_ROOMS: CheckRoom[] = MAYAS_ROOMS.map((room, index) => ({
  ...EMPTY_ROOMS[index],
  outlets: room.outlets,
  lights: room.lights,
  pluggedIn: room.pluggedIn,
  toControl: room.toControl,
}));

export function photo(more: Partial<CheckPhoto> = {}): CheckPhoto {
  return {
    id: 1,
    kind: 'Outlet',
    roomId: 8,
    room: 'Kitchen',
    fileName: 'kitchen-outlet.png',
    contentType: 'image/png',
    sizeBytes: 2048,
    sentAt: '2027-01-15T15:00:00Z',
    sentBy: 'Maya Okafor',
    askedAgain: null,
    unsafe: false,
    address: '/api/photos/1',
    ...more,
  };
}

export function homeCheck(more: Partial<HomeCheck> = {}): HomeCheck {
  return {
    rooms: EMPTY_ROOMS,
    photos: [],
    rents: false,
    outletsInside: 0,
    outletsOutside: 0,
    lights: 0,
    toControl: 0,
    listCheckedBy: null,
    listCheckedAt: null,
    ...more,
  };
}

export const MAYAS_CHECK = homeCheck({
  rooms: COUNTED_ROOMS,
  photos: [photo(), photo({ id: 2, kind: 'Light socket', roomId: 7, room: 'Living room', fileName: 'living-room-light.png', address: '/api/photos/2' })],
  outletsInside: 45,
  outletsOutside: 5,
  lights: 40,
  toControl: 22,
});

export const PIECES: Piece[] = [
  { id: 1, key: 'plug-inside', name: 'Smart plugs, inside', unit: 'each', priceCents: 2500, sold: true },
  { id: 2, key: 'plug-outside', name: 'Smart plugs, outside (weatherproof)', unit: 'each', priceCents: 5000, sold: true },
  { id: 3, key: 'bulb', name: 'Smart bulbs', unit: 'each', priceCents: 2000, sold: true },
  { id: 4, key: 'sensor', name: 'Sensors that turn off the lights', unit: 'a room', priceCents: 5000, sold: true },
  { id: 5, key: 'hub', name: 'Hub', unit: 'each', priceCents: 20000, sold: true },
  { id: 6, key: 'installation', name: 'Installation, app, set-up and switch covers', unit: 'a home', priceCents: 80000, sold: true },
];

const HOW_MANY = [20, 2, 40, 12, 1, 1];

/** The six lines of Maya's quote: 500 + 100 + 800 + 600 + 200 + 800 = $3,000. */
export const MAYAS_LINES: QuoteLine[] = PIECES.map((piece, index) => ({
  piece: piece.name,
  unit: piece.unit,
  howMany: HOW_MANY[index],
  priceCents: piece.priceCents,
  totalCents: piece.priceCents * HOW_MANY[index],
}));

export const MAYAS_SUGGESTED = PIECES.map((piece, index) => ({ pieceId: piece.id, howMany: HOW_MANY[index] }));

export const MAYAS_QUOTE: MyQuote = {
  id: 1,
  lines: MAYAS_LINES,
  totalCents: 300000,
  visitCreditCents: 0,
  atSigningCents: 150000,
  afterTestingCents: 150000,
  electrician: null,
  sentAt: '2027-01-18T15:00:00Z',
  validUntil: '2027-02-17',
  valid: true,
};
