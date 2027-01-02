import { expect, test } from 'vitest';
import { centsOf, clock, day, dollars, howLong, weekday, weekdayWithYear, when, whenExactly, whenInFull } from './words';

test('a time is shown as the clock on the office wall shows it', () => {
  // 7:42 pm on Tuesday in Pennsylvania is already Wednesday in London.
  expect(when('2027-01-13T00:42:00Z')).toBe('Tue, Jan 12, 7:42 pm');
  expect(when('2027-01-13T15:15:00Z')).toBe('Wed, Jan 13, 10:15 am');
  expect(whenInFull('2027-01-13T00:42:00Z')).toBe('Tuesday, January 12, 2027, 7:42 pm');
  expect(day('2027-01-04')).toBe('January 4, 2027');
  expect(whenExactly('2027-01-13T00:42:05Z')).toBe('Jan 12, 2027, 7:42:05 pm');
});

test('a length of time is said in words', () => {
  expect(howLong(20)).toBe('Less than a minute');
  expect(howLong(25 * 60)).toBe('25 minutes');
  expect(howLong(60 * 60)).toBe('1 hour');
  expect(howLong(14 * 3600 + 30 * 60)).toBe('14 hours 30 minutes');
  expect(howLong(26 * 3600 - 60)).toBe('1 day 1 hour');
  expect(howLong(3 * 86400)).toBe('3 days');
});

test('dollars says whole dollars without cents, cents only when there are some, and money taken off with a minus', () => {
  expect(dollars(300000)).toBe('$3,000');
  expect(dollars(19900)).toBe('$199');
  expect(dollars(2550)).toBe('$25.50');
  expect(dollars(5)).toBe('$0.05');
  expect(dollars(0)).toBe('$0');
  expect(dollars(500001)).toBe('$5,000.01');
  expect(dollars(-19900)).toBe('−$199');
});

test('centsOf reads what someone typed as dollars, and refuses what is not an amount', () => {
  expect(centsOf('25')).toBe(2500);
  expect(centsOf(' $25.50 ')).toBe(2550);
  expect(centsOf('1,200')).toBe(120000);
  expect(centsOf('19.99')).toBe(1999);
  expect(centsOf('0.5')).toBe(50);
  expect(centsOf('')).toBeNull();
  expect(centsOf('twenty')).toBeNull();
  expect(centsOf('-5')).toBeNull();
  expect(centsOf('2.505')).toBeNull();
});

test('weekday names a day without a time', () => {
  expect(weekday('2027-01-19')).toBe('Tuesday, January 19');
  expect(weekday('2027-02-01')).toBe('Monday, February 1');
});

test('a day in another year is named with its year', () => {
  expect(weekdayWithYear('2028-01-31')).toBe('Monday, January 31, 2028');
});

test('a time of day is said as a clock says it', () => {
  expect(clock('17:30')).toBe('5:30 pm');
  expect(clock('09:05')).toBe('9:05 am');
  expect(clock('00:00')).toBe('12:00 am');
  expect(clock('12:15:00')).toBe('12:15 pm');
});
