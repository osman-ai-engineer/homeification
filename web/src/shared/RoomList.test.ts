import { expect, test } from 'vitest';
import { howManyOf } from './QuoteTable';
import { countsInWords, countsOf, draftsOf, entriesOf, things } from './RoomList';
import { COUNTED_ROOMS, EMPTY_ROOMS } from './step-four-fixtures';

test("Maya's rooms add up to 50 outlets, 40 lights and 22 things to control", () => {
  expect(countsOf(draftsOf(COUNTED_ROOMS))).toEqual({ outletsInside: 45, outletsOutside: 5, lights: 40, toControl: 22 });
  expect(countsInWords(countsOf(draftsOf(COUNTED_ROOMS)))).toBe('50 outlets: 45 inside and 5 outside. 40 lights. 22 things to control.');
  expect(countsInWords({ outletsInside: 1, outletsOutside: 0, lights: 1, toControl: 1 })).toBe('1 outlet: 1 inside and 0 outside. 1 light. 1 thing to control.');
});

test('a box left empty, or with something that is not a number, is sent empty and counts as nothing', () => {
  const drafts = draftsOf(EMPTY_ROOMS.slice(0, 2));
  drafts[0] = { ...drafts[0], outlets: ' 5 ', lights: 'four' };
  expect(entriesOf(drafts)).toEqual([
    { id: 1, name: 'Bedroom 1', outside: false, outlets: 5, lights: null, pluggedIn: '', toControl: '' },
    { id: 2, name: 'Bedroom 2', outside: false, outlets: null, lights: null, pluggedIn: '', toControl: '' },
  ]);
  expect(countsOf(drafts)).toEqual({ outletsInside: 5, outletsOutside: 0, lights: 0, toControl: 0 });
});

test('things are split at commas and new lines', () => {
  expect(things('TV, left lamp,\nright lamp, , iron ')).toEqual(['TV', 'left lamp', 'right lamp', 'iron']);
  expect(things(null)).toEqual([]);
});

test('sensors are counted in rooms, everything else as a number', () => {
  const line = { piece: 'Sensors that turn off the lights', unit: 'a room', howMany: 12, priceCents: 5000, totalCents: 60000 };
  expect(howManyOf(line)).toBe('12 rooms');
  expect(howManyOf({ ...line, howMany: 1 })).toBe('1 room');
  expect(howManyOf({ ...line, unit: 'each' })).toBe('12');
});
