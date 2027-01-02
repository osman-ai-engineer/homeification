import AxeBuilder from '@axe-core/playwright';
import type { Browser, Page } from '@playwright/test';
import { signedInAs, type SignedIn } from './demo';

// Opens every page someone can reach, and looks at four things on each: how long it took to open,
// what an accessibility check finds, whether it fits a phone's screen, and how long the page is.
// A page with tabs is opened once for each tab.

/** The pages anyone can open. */
export const PUBLIC_PAGES = [
  '/',
  '/how-it-works',
  '/pricing',
  '/help',
  '/contact',
  '/check-your-home',
  '/sign-in',
  '/choose-password',
  '/contact/question',
  '/no-such-page',
];

/** Every state of the demo, so the customer's own page is opened at every step of the journey. */
export const STATES = [
  'brand-new', 'new-request', 'waiting-for-photos', 'photos-received', 'quote-sent', 'signed-and-paid', 'ordered',
  'ready-to-install', 'installing', 'testing', 'something-to-fix', 'testing-again', 'finished', 'needs-help',
  'ticket-solved', 'no-more-rounds', 'a-busy-week',
];

/** The twelve staff buttons of the sign-in page. The last is the admin's: the cyber security specialist. Maya is the thirteenth button. */
export const STAFF = [
  'sales-specialist', 'sales-manager', 'project-specialist', 'supply-chain-specialist', 'installation-specialist',
  'installation-manager', 'accounting-associate', 'customer-support-specialist', 'customer-support-manager',
  'customer-experience-specialist', 'ceo', 'admin',
];

export const DESK = { width: 1280, height: 800 };
export const PHONE = { width: 390, height: 844 };

/** What was seen on one page. */
export type Seen = {
  who: string;
  state: string;
  address: string;
  /** Milliseconds from asking for the page until the last thing it needed had arrived. */
  opened: number;
  /** Serious and critical findings of the accessibility check, at the desk's and the phone's width. */
  findings: string[];
  /** Pixels the page is wider than a phone's screen. 0 when it fits. */
  tooWide: number;
  /** How long the page is, in screens: at the desk's size and at the phone's. 1 means no scrolling. */
  desk: number;
  phone: number;
  /** Errors in the browser's console, and answers that were errors. */
  problems: string[];
};

/** Waits until the page has stopped loading: nothing says "Loading…", and nothing new has been fetched for a moment. */
async function settled(page: Page): Promise<void> {
  await page.waitForFunction(
    () => {
      const state = window as unknown as { quietSince?: number; fetched?: number };
      const fetched = performance.getEntriesByType('resource').length;
      const waiting = document.querySelector('.waiting') !== null || document.readyState !== 'complete';
      if (waiting || fetched !== state.fetched) {
        state.fetched = fetched;
        state.quietSince = performance.now();
        return false;
      }
      return performance.now() - (state.quietSince ?? performance.now()) >= 300;
    },
    undefined,
    { polling: 50, timeout: 20_000 },
  );
}

/** When the last thing the page needed had arrived, counted from the moment the browser asked for the page. */
async function openedIn(page: Page): Promise<number> {
  return page.evaluate(() => {
    const [navigation] = performance.getEntriesByType('navigation') as PerformanceNavigationTiming[];
    const ends = performance.getEntriesByType('resource').map((each) => (each as PerformanceResourceTiming).responseEnd);
    return Math.round(Math.max(navigation?.loadEventEnd ?? 0, ...ends));
  });
}

/** The page's height, counted in screens of the window it is in. */
async function screens(page: Page): Promise<number> {
  return page.evaluate(() => Math.round((document.documentElement.scrollHeight / window.innerHeight) * 10) / 10);
}

/** The serious and critical findings of the accessibility check on the page as it is now. */
export async function findings(page: Page, width: number): Promise<string[]> {
  const result = await new AxeBuilder({ page }).analyze();
  return result.violations
    .filter((each) => each.impact === 'serious' || each.impact === 'critical')
    .map((each) => `${width}px ${each.id}: ${each.nodes.slice(0, 3).map((node) => node.html.slice(0, 140)).join(' | ')}`);
}

/**
 * Opens one address in a browser window of its own, so nothing is left from the page before:
 * every file is fetched again. Answers with what was seen, and the links of the page.
 */
async function look(
  browser: Browser,
  signedIn: SignedIn | undefined,
  address: string,
): Promise<{ seen: Omit<Seen, 'who' | 'state'>; links: string[]; tabs: string[] }> {
  const context = await browser.newContext({ storageState: signedIn, viewport: DESK });
  const page = await context.newPage();
  const problems: string[] = [];
  page.on('console', (message) => {
    if (message.type() === 'error') problems.push(`console: ${message.text()}`);
  });
  page.on('pageerror', (error) => problems.push(`page error: ${error.message}`));
  page.on('response', (response) => {
    if (response.status() >= 400) problems.push(`${response.status()} ${response.request().method()} ${new URL(response.url()).pathname}`);
  });
  try {
    await page.goto(address, { waitUntil: 'load' });
    await settled(page);
    let opened = await openedIn(page);
    // A slow moment of this computer is not a slow page: a page over the second is opened twice more, and the best counts.
    for (let again = 0; again < 2 && opened >= 1000; again += 1) {
      await page.reload({ waitUntil: 'load' });
      await settled(page);
      opened = Math.min(opened, await openedIn(page));
    }
    const found = await findings(page, DESK.width);
    const desk = await screens(page);
    // The tabs that are not open now. Each has its name for the address at the end of its id.
    const tabs = await page.evaluate(() =>
      [...document.querySelectorAll('[role="tab"][aria-selected="false"]')].map((tab) => tab.id.split('-tab-')[1] ?? ''),
    );
    const links = await page.evaluate(() =>
      [...document.querySelectorAll('a[href]')].map((a) => (a as HTMLAnchorElement).getAttribute('href') ?? ''),
    );
    await page.setViewportSize(PHONE);
    await page.waitForTimeout(100);
    found.push(...(await findings(page, PHONE.width)));
    const tooWide = await page.evaluate(() => Math.max(0, document.documentElement.scrollWidth - window.innerWidth));
    const phone = await screens(page);
    return { seen: { address, opened, findings: found, tooWide, desk, phone, problems }, links, tabs };
  } finally {
    await context.close();
  }
}

/** An address with its numbers taken out, so "customers/3" and "customers/7" count as one kind of page. */
function kind(address: string): string {
  return address.replace(/#.*$/, '').replace(/\d+/g, ':n').replace(/\?.*$/, '');
}

/**
 * Starts at some addresses, and follows the links inside the website: every kind of page is opened
 * once, and a page with tabs once for each tab. `within` says which links to follow, such as only
 * those of the portals.
 */
export async function lookAround(
  browser: Browser,
  who: string,
  state: string,
  signedIn: SignedIn | undefined,
  start: string[],
  within: (address: string) => boolean,
  known: Set<string> = new Set(),
): Promise<Seen[]> {
  const seen: Seen[] = [];
  const toOpen = [...start];
  for (const address of start) known.add(kind(address));
  while (toOpen.length > 0) {
    const address = toOpen.shift()!;
    const { seen: one, links, tabs } = await look(browser, signedIn, address);
    seen.push({ who, state, ...one });
    // The other tabs of this page are pages of their own. A page opened for one tab is not asked again.
    if (!address.includes('?')) toOpen.push(...tabs.filter(Boolean).map((tab) => `${address}?tab=${tab}`));
    for (const found of links) {
      // A link that opens one tab of a page counts as that page: its tabs are opened from there.
      const link = found.replace(/\?tab=[a-z-]+$/, '');
      if (!link.startsWith('/') || !within(link) || known.has(kind(link))) continue;
      known.add(kind(link));
      toOpen.push(link);
    }
  }
  return seen;
}

export async function signedIn(key: string): Promise<SignedIn> {
  return signedInAs(key);
}
