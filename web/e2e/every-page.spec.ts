import { expect, test } from '@playwright/test';
import { mkdirSync, writeFileSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { startTheDemoAt, startTheDemoOver } from './demo';
import { lookAround, PUBLIC_PAGES, signedIn, STAFF, STATES, type Seen } from './every-page';

// "Each page opens in under a second", and "it works well on a phone, and with a keyboard and a
// screen reader": every public page, the customer's own page at every step of the journey, and every
// page of the twelve staff accounts, each tab of the pages that have tabs, each opened in a fresh browser window. On each page: the time
// it took, an accessibility check at 1280 and 390 pixels, whether it fits a phone's screen, and how
// many screens long it is.

const PROJECT = resolve(dirname(fileURLToPath(import.meta.url)), '..', '..');
const all: Seen[] = [];

/**
 * How long a page may be, in screens. A portal page: three at the desk. The customer's own page:
 * two and a half at the desk and five on the phone. The first tab of a customer's record: one and a half.
 */
function target(each: Seen): { desk?: number; phone?: number } {
  if (each.address.startsWith('/portal/customer')) return { desk: 2.5, phone: 5 };
  if (/^\/portal\/[a-z]+\/customers\/\d+$/.test(each.address)) return { desk: 1.5 };
  if (each.address.startsWith('/portal')) return { desk: 3 };
  return {};
}

/** Pages that may be longer than their target, each with its reason. `state` limits it to one state of the demo. */
const LONGER: { page: RegExp; state?: string; why: string }[] = [
  {
    page: /^\/portal\/customer$/,
    state: 'waiting-for-photos',
    why: 'it is the list she fills in, with one row for each room of her home, and her photos',
  },
];

function allowed(each: Seen) {
  return LONGER.find((one) => one.page.test(each.address) && (one.state === undefined || one.state === each.state));
}

function tooLong(each: Seen): boolean {
  const { desk, phone } = target(each);
  if (allowed(each)) return false;
  return (desk !== undefined && each.desk > desk) || (phone !== undefined && each.phone > phone);
}

function targetInWords(each: Seen): string {
  const { desk, phone } = target(each);
  const longer = allowed(each);
  if (longer) return `None: ${longer.why}`;
  if (desk === undefined) return 'None';
  return phone === undefined ? `${desk} at the desk` : `${desk} at the desk, ${phone} on the phone`;
}

test.afterAll(async () => {
  await startTheDemoOver();
  // `HOMEIFICATION_SPEED_TABLE=<file>` writes the times down, for docs/speed.md.
  const file = process.env.HOMEIFICATION_SPEED_TABLE;
  if (file && all.length > 0) {
    const rows = [...all].sort((a, b) => b.opened - a.opened);
    const lines = ['| Who | State of the demo | Page | Opened in |', '|---|---|---|---|'];
    for (const each of rows) lines.push(`| ${each.who} | ${each.state} | \`${each.address}\` | ${each.opened} ms |`);
    const target = resolve(PROJECT, file);
    mkdirSync(dirname(target), { recursive: true });
    writeFileSync(target, lines.join('\n') + '\n');
  }
  // `HOMEIFICATION_LENGTH_TABLE=<file>` writes the lengths down, for docs/page-lengths.md.
  const lengths = process.env.HOMEIFICATION_LENGTH_TABLE;
  if (lengths && all.length > 0) {
    const rows = [...all].sort((a, b) => b.desk - a.desk || b.phone - a.phone);
    const lines = [
      '| Who | State of the demo | Page | Screens at the desk (1280 x 800) | Screens on the phone (390 x 844) | Target |',
      '|---|---|---|---|---|---|',
    ];
    for (const each of rows) {
      lines.push(
        `| ${each.who} | ${each.state} | \`${each.address}\` | ${each.desk.toFixed(1)} | ${each.phone.toFixed(1)} | ${targetInWords(each)} |`,
      );
    }
    const file = resolve(PROJECT, lengths);
    mkdirSync(dirname(file), { recursive: true });
    writeFileSync(file, lines.join('\n') + '\n');
  }
});

/** Fails with everything that is wrong at once, so one run shows the whole list. */
function check(seen: Seen[], expectedRefusals: RegExp[] = []) {
  all.push(...seen);
  const where = (each: Seen) => `${each.who} at ${each.state}: ${each.address}`;
  const slow = seen.filter((each) => each.opened >= 1000).map((each) => `${where(each)} took ${each.opened} ms`);
  const found = seen.flatMap((each) => each.findings.map((finding) => `${where(each)}: ${finding}`));
  const wide = seen.filter((each) => each.tooWide > 0).map((each) => `${where(each)} is ${each.tooWide}px wider than a phone`);
  const problems = seen.flatMap((each) =>
    each.problems.filter((problem) => !expectedRefusals.some((ok) => ok.test(problem))).map((problem) => `${where(each)}: ${problem}`),
  );
  expect.soft(slow, 'every page opens in under a second').toEqual([]);
  expect.soft(found, 'no serious or critical accessibility finding').toEqual([]);
  expect.soft(wide, 'no page is wider than a phone').toEqual([]);
  const long = seen.filter(tooLong).map((each) => `${where(each)} is ${each.desk} screens at the desk and ${each.phone} on the phone`);
  expect.soft(long, 'no portal page is longer than its target').toEqual([]);
  expect.soft(problems, 'no error in the console, and no answer that is an error').toEqual([]);
}

test('the public pages', async ({ browser }) => {
  test.setTimeout(300_000);
  await startTheDemoOver();
  const seen = await lookAround(browser, 'A visitor', 'brand-new', undefined, PUBLIC_PAGES, (link) => link.startsWith('/help/'));
  expect(seen.length).toBeGreaterThan(PUBLIC_PAGES.length);
  // The page of a question without its secret link says so, and the backend answers 404 for an address that isn't there.
  check(seen, [/404/, /400/]);
});

test("the customer's own pages, at every step of the journey", async ({ browser }) => {
  test.setTimeout(900_000);
  const seen: Seen[] = [];
  for (const state of STATES) {
    await startTheDemoAt(state);
    const maya = await signedIn('maya');
    seen.push(...(await lookAround(browser, 'Maya', state, maya, ['/portal/customer'], (link) => link.startsWith('/portal/customer/'))));
  }
  expect(seen.length).toBeGreaterThan(STATES.length);
  check(seen);
});

test('every page of the twelve staff accounts, in a busy week', async ({ browser }) => {
  test.setTimeout(1_800_000);
  await startTheDemoAt('a-busy-week');
  const seen: Seen[] = [];
  for (const key of STAFF) {
    const account = await signedIn(key);
    // "Emails sent" links to customers' own pages, which are not this account's to open.
    const mine = await lookAround(browser, key, 'a-busy-week', account, ['/portal'], (link) => link.startsWith('/portal/') && !link.startsWith('/portal/customer'));
    expect(mine.length, `${key} has pages`).toBeGreaterThan(1);
    seen.push(...mine);
  }
  check(seen);
});
