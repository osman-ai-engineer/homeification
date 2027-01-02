import { expect, test, type Locator, type Page } from '@playwright/test';
import { startTheDemoAt, startTheDemoOver } from './demo';
import { findings } from './every-page';

// "It works with a keyboard": the main things a visitor and a customer do, done with Tab, Enter,
// Space and typing only. The mouse is never used. Wherever the keyboard stops, the page shows it.

test.afterAll(startTheDemoOver);

/** The page draws a ring around whatever the keyboard is on. */
async function theFocusShows(page: Page): Promise<void> {
  const ring = await page.evaluate(() => {
    const style = getComputedStyle(document.activeElement!);
    return { style: style.outlineStyle, width: parseFloat(style.outlineWidth), shadow: style.boxShadow };
  });
  expect(ring.style !== 'none' && ring.width >= 2, `a focus ring shows (${JSON.stringify(ring)})`).toBe(true);
}

/** Presses Tab until the keyboard is on `target`: it can be reached without a mouse. */
async function tabTo(page: Page, target: Locator): Promise<void> {
  await expect(target).toBeVisible();
  for (let presses = 0; presses < 200; presses += 1) {
    if (await target.evaluate((element) => element === document.activeElement)) {
      await theFocusShows(page);
      return;
    }
    await page.keyboard.press('Tab');
  }
  throw new Error('Tab never reached ' + target);
}

test('the chatbot, with the keyboard only', async ({ page }) => {
  await startTheDemoOver();
  await page.goto('/');
  const bot = page.getByRole('region', { name: "Homeification's chatbot" });

  await tabTo(page, bot.getByRole('button', { name: 'I want to automate my home' }));
  await page.keyboard.press('Enter');
  await expect(bot.getByText("Great! First, what's your zip code?")).toBeVisible();

  await tabTo(page, bot.getByLabel('Your zip code'));
  await page.keyboard.type('17011');
  await page.keyboard.press('Enter');
  await expect(bot.getByText(/Good news, we work in your area/)).toBeVisible();

  // The form that is open now also passes the accessibility check.
  expect(await findings(page, 1280)).toEqual([]);
  await tabTo(page, bot.getByLabel('First name'));
  await page.keyboard.type('Maya');
  await page.keyboard.press('Tab');
  await page.keyboard.type('Okafor');
  await tabTo(page, bot.getByLabel('Phone number'));
  await page.keyboard.type('717-555-0101');
  await tabTo(page, bot.getByLabel('Email address'));
  await page.keyboard.type('maya.okafor@example.com');
  await tabTo(page, bot.getByRole('button', { name: 'Send my details' }));
  await page.keyboard.press('Enter');
  await expect(bot.getByText(/Thank you, Maya\. Our sales team will call you/)).toBeVisible();
});

test('signing in, with the keyboard only', async ({ page }) => {
  await startTheDemoOver();
  await page.goto('/sign-in');

  // A wrong password first: the reason is said, and the keyboard is still in the form.
  await tabTo(page, page.getByRole('textbox', { name: 'Email address' }));
  await page.keyboard.type('priya.raman@homeification.example');
  await page.keyboard.press('Tab');
  await page.keyboard.type('not-her-password');
  await page.keyboard.press('Enter');
  await expect(page.getByRole('alert')).toContainText("don't match");

  // Then one of the roles' buttons.
  await page.goto('/sign-in');
  await tabTo(page, page.getByRole('button', { name: /^Sales specialist/ }));
  await page.keyboard.press('Enter');
  await expect(page).toHaveURL(/\/portal\/sales$/);

  // And out again.
  await tabTo(page, page.getByRole('button', { name: 'Sign out' }));
  await page.keyboard.press('Enter');
  await expect(page).toHaveURL(/\/sign-in$/);
});

test('saying yes, signing the agreement and paying, with the keyboard only', async ({ page }) => {
  await startTheDemoAt('quote-sent');
  await page.goto('/sign-in');
  await tabTo(page, page.getByRole('button', { name: /^Maya, a customer/ }));
  await page.keyboard.press('Enter');
  await expect(page).toHaveURL(/\/portal\/customer$/);

  await tabTo(page, page.getByRole('button', { name: 'Yes, go ahead' }));
  await page.keyboard.press('Enter');
  const form = page.getByRole('form', { name: 'Yes, go ahead' });

  // 1. The day: Space picks the first one the keyboard lands on.
  await tabTo(page, form.getByRole('radio').first());
  await page.keyboard.press('Space');
  await expect(form.getByRole('radio').first()).toBeChecked();

  // 2. The agreement can be scrolled with the keyboard, and agreed to with Space.
  await tabTo(page, form.getByRole('region', { name: 'Your agreement' }));
  await tabTo(page, form.getByRole('checkbox', { name: 'I read the agreement, and I agree to it' }));
  await page.keyboard.press('Space');

  // 3. The signature: typing a name needs no mouse and no finger.
  // The arrow key moves from "Draw my signature" to "Type my name to sign".
  await tabTo(page, form.getByRole('radio', { name: 'Draw my signature' }));
  await page.keyboard.press('ArrowDown');
  await expect(form.getByRole('radio', { name: 'Type my name to sign' })).toBeChecked();
  await tabTo(page, form.getByRole('textbox', { name: /Your full name/ }));
  await page.keyboard.type('Maya Okafor');

  expect(await findings(page, 1280)).toEqual([]);

  // 4. The pretend payment.
  await tabTo(page, form.getByRole('button', { name: 'Sign and pay $1,500' }));
  await page.keyboard.press('Enter');
  await expect(page.getByText('Signed and paid', { exact: true })).toBeVisible();
});

test("the tabs of the customer's own page, with the keyboard only", async ({ page }) => {
  await startTheDemoAt('finished');
  await page.goto('/sign-in');
  await tabTo(page, page.getByRole('button', { name: /^Maya, a customer/ }));
  await page.keyboard.press('Enter');
  await expect(page).toHaveURL(/\/portal\/customer$/);

  // Tab stops once on the row of tabs: on the one that is open.
  const tabs = page.getByRole('tablist', { name: 'The parts of your page' });
  await expect(tabs.getByRole('tab')).toHaveText(['Your home', 'Help', 'Support package', 'Emails']);
  await tabTo(page, tabs.getByRole('tab', { name: 'Your home' }));

  // The arrow keys, Home and End move between the parts, and the address keeps the one that is open.
  await page.keyboard.press('ArrowRight');
  await expect(tabs.getByRole('tab', { name: 'Help' })).toBeFocused();
  await expect(tabs.getByRole('tab', { name: 'Help' })).toHaveAttribute('aria-selected', 'true');
  await theFocusShows(page);
  await expect(page).toHaveURL(/\?tab=help$/);
  await expect(page.getByRole('tabpanel', { name: 'Help' }).getByRole('form', { name: 'Ask for help' })).toBeVisible();
  await expect(page.getByRole('tabpanel')).toHaveCount(1);

  await page.keyboard.press('End');
  await expect(tabs.getByRole('tab', { name: 'Emails' })).toBeFocused();
  await expect(page).toHaveURL(/\?tab=emails$/);
  await expect(page.getByRole('heading', { name: 'Emails from us' })).toBeVisible();
  expect(await findings(page, 1280)).toEqual([]);

  // The next Tab goes into the part that is open, and Enter opens an email that was one line.
  await page.keyboard.press('Tab');
  await expect(page.getByRole('tabpanel', { name: 'Emails' })).toBeFocused();
  const closed = page.locator('details.fold:not([open]):visible').first();
  await tabTo(page, closed.locator('summary'));
  await page.keyboard.press('Enter');
  await expect(page.locator('details.fold[open]:visible')).toHaveCount(2);

  // Loading the page again opens the same part. Home goes back to the first.
  await page.reload();
  await expect(tabs.getByRole('tab', { name: 'Emails' })).toHaveAttribute('aria-selected', 'true');
  await tabTo(page, tabs.getByRole('tab', { name: 'Emails' }));
  await page.keyboard.press('Home');
  await expect(tabs.getByRole('tab', { name: 'Your home' })).toBeFocused();
  await expect(page).toHaveURL(/\/portal\/customer$/);
});
