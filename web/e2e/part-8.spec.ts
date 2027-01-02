import { expect, test, type Locator, type Page } from '@playwright/test';
import { signInAsAdmin, signOut, startTheDemoAt, startTheDemoOver, tryAs } from './demo';
import { openTab } from './journey';

// Part 8: the simple pages for People and Security, and the weekly results. The admin works through
// Security's pages, the chief executive officer reads the results of Maya's finished journey and of
// a busy week, and a sales specialist finds a colleague without seeing anything private.

test.afterAll(startTheDemoOver);

/** Everything the browser complains about, except the refusals these tests cause on purpose. */
function problemsOf(page: Page): string[] {
  const problems: string[] = [];
  page.on('console', (message) => {
    if (message.type() === 'error' && !/status of (400|401|403)/.test(message.text())) problems.push(message.text());
  });
  page.on('pageerror', (error) => problems.push(error.message));
  return problems;
}

async function fitsTheScreen(page: Page) {
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true);
}

/** The numbers of one step of the funnel: this week, and the week before. */
async function funnelRow(page: Page, step: string): Promise<string[]> {
  const row = page.getByRole('table', { name: "The week's funnel" }).getByRole('row', { name: new RegExp('^' + step) });
  return [await row.getByRole('cell').nth(0).innerText(), await row.getByRole('cell').nth(1).innerText()].map((text) => text.trim());
}

/** Goes to the next page of a list until the row is on the page. A long list shows 20 rows at a time. */
async function pageTo(page: Page, row: Locator, pages: string) {
  const next = page.getByRole('navigation', { name: pages }).getByRole('button', { name: 'Next' });
  // The list has loaded once the row or the pages are there.
  await row.or(next).first().waitFor();
  while ((await row.count()) === 0 && (await next.isEnabled())) await next.click();
  await expect(row).toBeVisible();
}

test("the admin works through Security's pages", async ({ page, browser }) => {
  test.setTimeout(180_000);
  const problems = problemsOf(page);
  // The busy week has customers with accounts of their own, which the sign-in page doesn't show.
  await startTheDemoAt('a-busy-week');

  // A moment ago: a sales specialist asks for the list of accounts, and is refused.
  const theirs = await browser.newContext();
  const priyasPage = await theirs.newPage();
  await tryAs(priyasPage, /^Sales specialist/);
  expect(await priyasPage.evaluate(() => fetch('/api/security/accounts').then((answer) => answer.status))).toBe(403);

  await signInAsAdmin(page);
  const menu = page.getByRole('navigation', { name: 'Security: pages' });
  for (const name of ['Accounts', 'Who may do what', 'Who is signed in', 'History', 'Incidents']) {
    await expect(menu.getByRole('link', { name, exact: true })).toBeVisible();
  }

  // Accounts: a demo account stays open, and a customer's own account is closed and reopened.
  const accounts = page.getByRole('table', { name: 'Accounts' });
  await expect(accounts.getByRole('row')).toHaveCount(21);
  await expect(page.getByRole('navigation', { name: 'Pages of the accounts' })).toContainText(/Showing 1 to 20 of \d+/);
  await pageTo(page, accounts.getByRole('row', { name: /Maya Okafor/ }), 'Pages of the accounts');
  await expect(accounts.getByRole('row', { name: /Maya Okafor/ })).toContainText('Stays open');
  const daniel = accounts.getByRole('row', { name: /Daniel Kowalczyk/ });
  await pageTo(page, daniel, 'Pages of the accounts');
  await daniel.getByRole('button', { name: 'Close the account of Daniel Kowalczyk' }).click();
  await expect(page.getByText('The account of Daniel Kowalczyk is closed.')).toBeVisible();
  await expect(daniel).toContainText('Closed');
  await expect(daniel.getByRole('button', { name: /new link/ })).toHaveCount(0);
  await daniel.getByRole('button', { name: 'Reopen the account of Daniel Kowalczyk' }).click();
  await expect(page.getByText('The account of Daniel Kowalczyk is open again.')).toBeVisible();
  await daniel.getByRole('button', { name: 'Send a new link to choose a password to Daniel Kowalczyk' }).click();
  await expect(page.getByText('We emailed Daniel Kowalczyk a new link to choose a password.')).toBeVisible();

  // Who may do what: read only, and searchable.
  await menu.getByRole('link', { name: 'Who may do what' }).click();
  await expect(page.getByText(/^\d+ roles$/)).toBeVisible();
  await page.getByRole('searchbox', { name: 'Search' }).fill('security.history');
  await expect(page.getByText(/^\d+ of \d+ roles$/)).toBeVisible();
  const who = page.getByRole('table', { name: 'Who may do what' });
  await expect(who.getByRole('row', { name: /Chief security officer/ })).toContainText('security.history.read');
  await expect(who.getByRole('row', { name: /Sales specialist/ })).toHaveCount(0);
  await expect(who.getByRole('button')).toHaveCount(0);

  // The history: the refusal of a moment ago, found by person and marked.
  await menu.getByRole('link', { name: 'History' }).click();
  const filter = page.getByRole('form', { name: 'Filter the history' });
  await filter.getByLabel('Person').fill('Priya');
  await filter.getByLabel('What they did').fill('the accounts');
  await filter.getByLabel('Only what was refused').check();
  await filter.getByRole('button', { name: 'Show', exact: true }).click();
  const refusal = page.getByRole('table', { name: 'History' }).getByRole('row').nth(1);
  await expect(refusal).toContainText('Priya Raman');
  await expect(refusal).toContainText('Sales specialist');
  await expect(refusal).toContainText('Refused');
  await expect(refusal).toContainText('Tried to see the accounts, and was refused');
  await filter.getByRole('button', { name: 'Show everything' }).click();
  await expect(page.getByText(/lines, the newest first\. Page 1 of \d+\./)).toBeVisible();
  await expect(page.getByRole('table', { name: 'History' }).getByRole('row')).toHaveCount(26);
  const pages = page.getByRole('navigation', { name: 'Pages of the history' });
  await pages.getByRole('button', { name: 'Next' }).click();
  await expect(page.getByText(/lines, the newest first\. Page 2 of \d+\./)).toBeVisible();
  await expect(pages.getByRole('button', { name: 'Page 2', exact: true })).toHaveAttribute('aria-current', 'page');
  await pages.getByRole('button', { name: 'Previous' }).click();
  await expect(page.getByText(/lines, the newest first\. Page 1 of \d+\./)).toBeVisible();

  // Who is signed in: the sales specialist is signed out, and their next page asks them to sign in.
  await menu.getByRole('link', { name: 'Who is signed in' }).click();
  const signedIn = page.getByRole('table', { name: 'Who is signed in' });
  const own = signedIn.getByRole('row').filter({ hasText: 'This is you' });
  await pageTo(page, own, 'Pages of who is signed in');
  await expect(own).toHaveCount(1);
  await expect(own).toContainText('Ines Moreau');
  // The newest session is first: the one the sales specialist opened a moment ago.
  await signedIn.getByRole('button', { name: /^Sign out Priya Raman/ }).first().click();
  await expect(page.getByText('Priya Raman is signed out.')).toBeVisible();
  await priyasPage.goto('/portal/sales');
  await expect(priyasPage).toHaveURL(/\/sign-in$/);
  await theirs.close();

  // Incidents: entered, then closed with what we did.
  await menu.getByRole('link', { name: 'Incidents' }).click();
  await expect(page.getByText('No incident is written down.')).toBeVisible();
  const enter = page.getByRole('form', { name: 'Enter an incident' });
  await enter.getByLabel('What happened?').fill('A made-up laptop was left on a made-up train.');
  await enter.getByRole('button', { name: 'Enter the incident' }).click();
  await expect(page.getByText('The incident is entered.')).toBeVisible();
  const incidents = page.getByRole('list', { name: 'Incidents' });
  await expect(incidents).toContainText('Open');
  const close = incidents.getByRole('form', { name: /Close the incident/ });
  await close.getByLabel('What we did').fill('Closed its account, and gave out a new laptop.');
  await close.getByRole('button', { name: 'Close the incident' }).click();
  await expect(page.getByText('The incident is closed.')).toBeVisible();
  await expect(incidents).toContainText('What we did: Closed its account, and gave out a new laptop.');

  // On a phone, every one of these pages fits.
  await page.setViewportSize({ width: 390, height: 844 });
  for (const name of ['Accounts', 'Who may do what', 'Who is signed in', 'History', 'Incidents']) {
    await menu.getByRole('link', { name, exact: true }).click();
    await expect(page.getByRole('heading', { level: 2, name })).toBeVisible();
    await fitsTheScreen(page);
  }
  await signOut(page);
  expect(problems).toEqual([]);
});

test('from "no-more-rounds": the chief executive officer reads one finished home and its 16 days', async ({ page }) => {
  test.setTimeout(120_000);
  const problems = problemsOf(page);
  await startTheDemoAt('no-more-rounds');

  await tryAs(page, /^Chief executive officer/);
  await expect(page.getByRole('heading', { level: 2, name: "The week's results" })).toBeVisible();
  await expect(page.locator('.week-name')).toContainText('Week of March 1, 2027 to March 7, 2027');

  // One home was finished in the last eight weeks: Maya's, in the week of January 25.
  // The results open on the week. The other parts are tabs.
  await expect(page.getByRole('tab', { name: 'The week', exact: true })).toHaveAttribute('aria-selected', 'true');
  await openTab(page, 'The last eight weeks');
  const eight = page.getByRole('table', { name: 'The last eight weeks' });
  await expect(eight.getByRole('row')).toHaveCount(9);
  const finishedWeek = eight.getByRole('row', { name: /January 25, 2027/ });
  await expect(finishedWeek.getByRole('cell').nth(3)).toHaveText('1');
  await expect(eight.getByRole('row', { name: /January 11, 2027/ }).getByRole('cell').nth(0)).toHaveText('1');

  // Her 16 days, and who we waited for.
  await openTab(page, 'How long customers wait');
  await expect(page.locator('.waits-whole')).toContainText('16 days from the first request to the last test.');
  const waits = page.getByRole('list', { name: 'How long customers waited, by who we waited for' });
  await expect(waits.getByRole('listitem')).toHaveCount(4);
  await expect(waits.getByRole('listitem').nth(0)).toContainText('Homeification');
  await expect(waits.getByRole('listitem').nth(0)).toContainText('Almost 6 days');
  await expect(waits.getByRole('listitem').nth(1)).toContainText('The day the customer picked');
  await expect(waits.getByRole('listitem').nth(1)).toContainText('Almost 5 days');
  await expect(waits.getByRole('listitem').nth(2)).toContainText('The supplier');
  await expect(waits.getByRole('listitem').nth(2)).toContainText('Just over 3 days');
  await expect(waits.getByRole('listitem').nth(3)).toContainText('The customer');
  await expect(waits.getByRole('listitem').nth(3)).toContainText('Just over 2 days');
  await expect(page.locator('.waits .quiet')).toContainText('after "Signed and paid", from Fri, Jan 15, 9:20 pm to Mon, Jan 18, 9:00 am, over a weekend.');

  // The goal of the business plan stands beside the week's number.
  await openTab(page, 'Goals');
  await expect(page.getByRole('list', { name: 'Goals' })).toContainText('Homes made smart each week');
  await expect(page.getByRole('list', { name: 'Goals' })).toContainText('Goal: 100 by December 31, 2027.');

  // The week she finished, chosen by one of its days.
  await page.getByLabel('Or choose a day').fill('2027-01-28');
  await expect(page.locator('.week-name')).toContainText('Week of January 25, 2027 to January 31, 2027');
  await openTab(page, 'The week');
  expect(await funnelRow(page, 'Home finished')).toEqual(['1', '0']);
  await expect(page.getByRole('table', { name: "The week's money" }).getByRole('row', { name: /Payments received/ })).toContainText('$1,500');
  await openTab(page, 'Goals');
  await expect(page.getByRole('list', { name: 'Goals' })).toContainText('1 this week.');

  // The chief executive officer sets a goal, and it stands beside the same week.
  const goal = page.getByRole('form', { name: 'Set a goal' });
  await goal.getByLabel('What does it count?').selectOption({ label: 'Customers who sign each week' });
  await goal.getByLabel('Where we stand today, each week').fill('85');
  await goal.getByLabel('The goal, each week').fill('110');
  await goal.getByLabel('By when?').fill('2027-12-31');
  await goal.getByRole('button', { name: 'Set the goal' }).click();
  await expect(page.getByText('The goal is set.')).toBeVisible();
  await expect(page.getByRole('list', { name: 'Goals' })).toContainText('Customers who sign each week');
  await expect(page.getByRole('list', { name: 'Goals' })).toContainText('85 a week when the goal was set, by Victor Adeyemi.');

  await page.setViewportSize({ width: 390, height: 844 });
  await fitsTheScreen(page);

  // "My page": the chief executive officer's own record, with what only they and People see.
  await page.getByRole('link', { name: 'My page' }).click();
  await expect(page.getByRole('heading', { level: 2, name: /Victor Adeyemi/ })).toContainText('You');
  await expect(page.getByText('Only People and you see these.')).toBeVisible();
  await expect(page.getByRole('table', { name: 'Employment of Victor Adeyemi' })).toContainText('an hour');
  await fitsTheScreen(page);
  await signOut(page);

  // The same breakdown is on Maya's record, in her name.
  await page.setViewportSize({ width: 1280, height: 900 });
  await tryAs(page, /^Customer support specialist/);
  await page.goto('/portal/service/customers');
  await page.getByRole('link', { name: 'Maya Okafor' }).first().click();
  await openTab(page, 'History');
  const hers = page.getByRole('list', { name: /How long request \d+ took, by who we waited for/ });
  await expect(hers).toContainText('The day Maya picked');
  await expect(hers.getByRole('listitem').nth(3)).toContainText('Maya');
  await expect(hers.getByRole('listitem').nth(3)).toContainText('Just over 2 days');
  await signOut(page);
  expect(problems).toEqual([]);
});

test('from "a-busy-week": the funnel counts what a dozen customers did', async ({ page }) => {
  test.setTimeout(120_000);
  const problems = problemsOf(page);
  await startTheDemoAt('a-busy-week');

  await tryAs(page, /^Chief executive officer/);
  await expect(page.locator('.week-name')).toContainText('Week of March 1, 2027 to March 7, 2027');
  expect(await funnelRow(page, 'Asked for help')).toEqual(['3', '3']);
  expect(await funnelRow(page, 'Got a price')).toEqual(['2', '2']);
  expect(await funnelRow(page, 'Signed')).toEqual(['1', '2']);
  expect(await funnelRow(page, 'Home finished')).toEqual(['2', '1']);
  expect(await funnelRow(page, 'Closed without a home')).toEqual(['3', '1']);
  await expect(page.getByRole('list', { name: 'Why requests were closed this week' }).getByRole('listitem')).toHaveCount(3);
  await expect(page.getByRole('table', { name: "The week's money" }).getByRole('row', { name: /Refunds paid/ })).not.toContainText('$0$0');
  // Four homes were finished in the eight weeks, and the waits are their average.
  await openTab(page, 'How long customers wait');
  await expect(page.locator('.waits-whole')).toContainText('on average, for 4 homes');
  await openTab(page, 'Goals');
  await expect(page.getByRole('list', { name: 'Goals' })).toContainText('2 this week. Goal: 100');
  await openTab(page, 'The week');

  // The week before, and back.
  await page.getByRole('button', { name: 'The week before' }).click();
  await expect(page.locator('.week-name')).toContainText('Week of February 22, 2027');
  expect(await funnelRow(page, 'Signed')).toEqual(['2', '0']);
  await page.getByRole('button', { name: 'The week after' }).click();
  await expect(page.getByRole('button', { name: 'The week after' })).toBeDisabled();
  await signOut(page);

  // The busy week is on the list of demo states.
  await signInAsAdmin(page);
  await page.goto('/portal/security/demo');
  await page.getByRole('button', { name: 'Start the demo over' }).click();
  await expect(page.getByRole('group', { name: 'A busy week' }).getByRole('radio')).toHaveCount(1);
  await page.getByRole('button', { name: 'No, keep everything' }).click();
  await signOut(page);
  expect(problems).toEqual([]);
});

test('a sales specialist finds a colleague, sees nothing private, and reads their own page', async ({ page }) => {
  const problems = problemsOf(page);
  await startTheDemoOver();
  await tryAs(page, /^Sales specialist/);

  await page.getByRole('navigation', { name: 'Sales and Marketing: pages' }).getByRole('link', { name: 'Who is who' }).click();
  await expect(page.getByText('100 people')).toBeVisible();
  await page.getByRole('searchbox', { name: 'Search' }).fill('Dana');
  await page.getByRole('link', { name: 'Dana Brooks' }).click();
  await expect(page.getByRole('heading', { level: 2, name: 'Dana Brooks' })).toBeVisible();
  await expect(page.getByRole('table', { name: 'Roles of Dana Brooks' })).toContainText('Installation specialist');
  await expect(page.getByText('Private details')).toHaveCount(0);
  await expect(page.getByText('Employment and pay')).toHaveCount(0);
  await expect(page.getByRole('form', { name: 'Propose a change' })).toHaveCount(0);
  // Asking the backend straight for what the page doesn't show is refused.
  const person = page.url().split('/').pop();
  expect(await page.evaluate((id) => fetch(`/api/people/${id}/pay`).then((answer) => answer.status), person)).toBe(403);
  expect(await page.evaluate((id) => fetch(`/api/people/${id}/private`).then((answer) => answer.status), person)).toBe(403);
  expect(await page.evaluate(() => fetch('/api/people/company').then((answer) => answer.status))).toBe(403);

  await page.getByRole('link', { name: 'My page' }).click();
  await expect(page.getByRole('heading', { level: 2, name: /Priya Raman/ })).toContainText('You');
  await expect(page.getByRole('table', { name: 'Employment of Priya Raman' })).toContainText('Full-time');
  await expect(page.getByText(/Example Street, Harrisburg/)).toBeVisible();
  await page.setViewportSize({ width: 390, height: 844 });
  await fitsTheScreen(page);
  await signOut(page);
  expect(problems).toEqual([]);
});
