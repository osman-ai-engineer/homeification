import { expect, type Locator, type Page } from '@playwright/test';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { moveToTheNextWorkingDay } from './demo';

// The steps of Maya's journey that more than one spec walks, as the part specs do them.

const FILES = resolve(dirname(fileURLToPath(import.meta.url)), 'files');

/**
 * Everything that goes wrong in a browser window: an error in the console, an error of the page,
 * a request that failed, and an answer of 400 or above. A happy path causes none of them.
 * A request that the browser itself gives up because the page moved on is not a failure.
 */
export function everyProblemOf(page: Page): string[] {
  const problems: string[] = [];
  page.on('console', (message) => {
    if (message.type() === 'error') problems.push(`console: ${message.text()}`);
  });
  page.on('pageerror', (error) => problems.push(`page error: ${error.message}`));
  page.on('requestfailed', (request) => {
    const why = request.failure()?.errorText ?? '';
    if (!why.includes('ERR_ABORTED')) problems.push(`failed: ${request.method()} ${request.url()} ${why}`);
  });
  page.on('response', (response) => {
    if (response.status() >= 400) problems.push(`${response.status()}: ${response.request().method()} ${response.url()}`);
  });
  return problems;
}

export function chatbot(page: Page) {
  return page.getByRole('region', { name: "Homeification's chatbot" });
}

/** Goes through the chatbot as Maya: one choice, her zip code, her details. */
export async function askAsMaya(page: Page) {
  await page.goto('/');
  const bot = chatbot(page);
  await expect(bot.getByText("Hi! I'm Homeification's Customer Support ChatBot. What can we help you with?")).toBeVisible();
  await bot.getByRole('button', { name: 'I want to automate my home' }).click();
  await expect(bot.getByText("Great! First, what's your zip code?")).toBeVisible();
  await bot.getByLabel('Your zip code').fill('17011');
  await bot.getByRole('button', { name: 'Send' }).click();
  await expect(
    bot.getByText('Good news, we work in your area. Please leave your details, and our sales team will call you.'),
  ).toBeVisible();
  await bot.getByRole('button', { name: 'Load sample data' }).click();
  await expect(bot.getByLabel('Email address')).toHaveValue('maya.okafor@example.com');
  await bot.getByRole('button', { name: 'Send my details' }).click();
  await expect(
    bot.getByText(
      "Thank you, Maya. Our sales team will call you, usually within two working days. If it takes longer, we'll email you.",
    ),
  ).toBeVisible();
}

export function salesPart(page: Page) {
  return page.getByRole('group', { name: /Sales and Marketing's part of request \d+/ });
}

/** Opens one tab of a page with tabs, such as "History" on a customer's record or "Emails" on the customer's own page. */
export async function openTab(page: Page, name: string) {
  const tab = page.getByRole('tab', { name, exact: true });
  await tab.click();
  await expect(tab).toHaveAttribute('aria-selected', 'true');
}

/** Opens a line that is closed, such as a finished step. A line that is open stays open. */
export async function openFold(within: Page | Locator, title: string | RegExp) {
  const line = within.locator('summary').filter({ hasText: title }).first();
  await expect(line).toBeVisible();
  if (!(await line.evaluate((summary) => (summary.parentElement as HTMLDetailsElement).open))) await line.click();
}

/** Looks at something on another tab, and comes back to the tab that was open. */
export async function onTab(page: Page, name: string, look: () => Promise<void>) {
  const before = (await page.getByRole('tab', { selected: true }).first().textContent()) ?? '';
  await openTab(page, name);
  await look();
  if (before && before !== name) await openTab(page, before);
}

/** The row of one status on a customer's record. It is on the "History" tab: see `seeStatus`. */
export function statusRow(page: Page, status: RegExp) {
  return page.getByRole('table', { name: 'Every status' }).getByRole('row', { name: status });
}

/**
 * Reads one status on a customer's record: opens "History" and the line "Every status", checks the
 * row, and comes back to the tab that was open.
 */
export async function seeStatus(page: Page, status: RegExp, says?: string | RegExp) {
  await onTab(page, 'History', async () => {
    await openFold(page, 'Every status');
    const row = statusRow(page, status).first();
    await expect(row).toBeVisible();
    if (says !== undefined) await expect(row).toContainText(says);
  });
}

export async function openTheRecord(page: Page, customer: string) {
  await page.getByRole('link', { name: customer }).first().click();
  await expect(page.getByRole('heading', { level: 2, name: customer })).toBeVisible();
}

/**
 * Sends one photo in the row of its room, and waits until it is there. `group` says which kind:
 * a name with "light sockets" is a light socket, and any other is a wall outlet.
 */
export async function sendAPhoto(page: Page, group: RegExp, room: string, file: string) {
  await page.getByRole('button', { name: `Add photos for ${room}`, exact: true }).click();
  const kinds = page.getByRole('group', { name: `${room}: what does the photo show?` });
  const chooser = page.waitForEvent('filechooser');
  await kinds.getByRole('button', { name: /light sockets/.test(group.source) ? /^A light socket/ : /^A wall outlet/ }).click();
  await (await chooser).setFiles(resolve(FILES, file));
  const photos = page.getByRole('list', { name: `${room}: photos` });
  await expect(photos.getByRole('img', { name: new RegExp(file.replace('.', '\\.')) })).toBeVisible();
}

/** Moves the company from one day of January 2027 to a later one. Saturdays and Sundays are skipped. */
export async function moveToJanuary(day: number, from: number) {
  for (let at = from; at < day; ) {
    await moveToTheNextWorkingDay();
    at += new Date(Date.UTC(2027, 0, at)).getUTCDay() === 5 ? 3 : 1;
  }
}

/** Answers every line of the customer's test list with Yes, except the line `no` matches, and sends it. */
export async function answerTheList(page: Page, title: string, no: RegExp | null, words = '') {
  const list = page.getByRole('region', { name: title });
  await expect(list).toBeVisible();
  const lines = list.getByRole('group');
  const howMany = await lines.count();
  expect(howMany).toBeGreaterThan(2);
  for (let index = 0; index < howMany; index++) {
    const line = lines.nth(index);
    if (no && no.test((await line.textContent()) ?? '')) {
      await line.getByRole('radio', { name: "No, it doesn't" }).check();
      await line.getByRole('textbox').fill(words);
    } else {
      await line.getByRole('radio', { name: 'Yes, it works' }).check();
    }
  }
  await list.getByRole('button', { name: 'Send my list' }).click();
}

/**
 * Opens an email in a list of emails, and answers with every email of the list that has the words.
 * The newest is first. On a page with tabs the emails are under "Emails"; "Emails sent" has no tabs.
 */
export async function openEmail(page: Page, words: string | RegExp, where: 'tab' | 'page' = 'tab'): Promise<Locator> {
  if (where === 'tab') await openTab(page, 'Emails');
  const emails = page.locator('details.fold:visible').filter({ hasText: words });
  await expect(emails.first()).toBeVisible();
  if (!(await emails.first().evaluate((email) => (email as HTMLDetailsElement).open))) {
    await emails.first().locator('summary').click();
  }
  return emails;
}

/** Opens the closed line that something is in, such as a room of the job page. */
export async function openTheLineOf(inside: Locator) {
  const line = inside.locator('xpath=ancestor::details[1]');
  if (!(await line.evaluate((details) => (details as HTMLDetailsElement).open))) await line.locator('summary').first().click();
}
