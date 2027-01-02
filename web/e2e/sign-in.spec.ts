import { expect, test } from '@playwright/test';
import { readFileSync } from 'node:fs';
import { startTheDemoAt, startTheDemoOver } from './demo';

test.beforeAll(startTheDemoOver);

test('a sales specialist sees Sales, and is refused on Finance', async ({ page }) => {
  await page.goto('/');
  await page.getByRole('link', { name: "Follow Maya's journey" }).first().click();

  await page.getByRole('button', { name: /^Sales specialist/ }).click();
  await expect(page.getByRole('heading', { level: 1, name: 'Sales and Marketing' })).toBeVisible();

  await page.goto('/portal/finance');
  await expect(page.getByRole('heading', { name: 'This page belongs to another role' })).toBeVisible();

  await page.getByRole('button', { name: 'Sign out' }).click();
  await expect(page).toHaveURL(/\/sign-in$/);
  await page.goto('/portal/sales');
  await expect(page.getByRole('heading', { name: "Follow Maya's journey" })).toBeVisible();
});

test("every role's button opens a portal, and each sits under its department", async ({ page }) => {
  await page.goto('/sign-in');
  await expect(page.getByText('Try the site as…')).toBeVisible();
  const groups = page.locator('.try-groups').getByRole('region');
  await expect(groups.getByRole('heading', { level: 2 })).toHaveText([
    'The customer', 'Sales and Marketing', 'Project Management', 'Operations', 'Finance', 'Customer Service',
    'Executive Leadership', 'Security',
  ]);
  await expect(page.getByRole('region', { name: 'Operations' }).getByRole('button')).toHaveText([
    /^Supply chain specialist/, /^Installation specialist/, /^Installation manager/,
  ]);
  await expect(page.getByRole('region', { name: 'Security' }).getByRole('button')).toHaveText([/^Cyber security specialist/]);

  const buttons = groups.getByRole('button');
  await expect(buttons).toHaveCount(13);
  await expect(page.getByRole('button', { name: /^Try as/ })).toHaveCount(0);
  const labels = await buttons.evaluateAll((all) => all.map((b) => b.querySelector('.try-label')?.textContent ?? ''));
  expect(labels[0]).toBe('Maya, a customer');

  for (const label of labels) {
    await page.getByRole('button', { name: new RegExp('^' + label) }).click();
    await expect(page).toHaveURL(/\/portal\/[a-z]+$/);
    await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
    await page.getByRole('button', { name: 'Sign out' }).click();
    await expect(page).toHaveURL(/\/sign-in$/);
  }
});

test('Maya signs in with her email address and password', async ({ page }) => {
  const { accounts } = JSON.parse(readFileSync(new URL('../../database/seed/demo-accounts.json', import.meta.url), 'utf8'));
  const maya = accounts.find((account: { key: string }) => account.key === 'maya');
  await page.goto('/sign-in');
  await page.getByRole('textbox', { name: 'Email address' }).fill(maya.customerEmail);
  await page.getByRole('textbox', { name: 'Password' }).fill(maya.password);
  await page.getByRole('button', { name: 'Sign in', exact: true }).click();
  await expect(page).toHaveURL(/\/portal\/customer$/);
  await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
});

test('the page says where the journey is, and one button leads to whoever acts next', async ({ page }) => {
  const strip = page.getByRole('region', { name: 'Where the journey is now' });
  await page.goto('/sign-in');
  await expect(strip).toContainText('Nobody has asked for anything yet');

  await startTheDemoAt('ready-to-install');
  await page.reload();
  await expect(strip).toContainText('The installation is on Tuesday, January 26. Today is Thursday, January 21.');
  await strip.getByRole('button', { name: 'Next: Move the clock' }).click();
  await expect(page).toHaveURL(/\/portal\/security\/demo$/);
  await page.getByRole('button', { name: 'Move to the installation day: Tuesday, January 26' }).click();
  await expect(page.getByText(/The company moved to the installation day/)).toBeVisible();
  await page.getByRole('button', { name: 'Sign out' }).click();

  await expect(strip).toContainText("The installation specialist starts in Maya's home.");
  await strip.getByRole('button', { name: 'Next: Installation specialist' }).click();
  await expect(page).toHaveURL(/\/portal\/operations$/);
  await startTheDemoOver();
});

test('the story on the home page plays, pauses and ends with the tagline, on a phone too', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 800 });
  await page.goto('/');
  await expect(page.getByText('Maya puts the kids to bed.', { exact: true })).toBeVisible();
  await page.getByRole('button', { name: 'Pause' }).click();
  const bar = page.getByRole('slider', { name: 'Move through the story' });
  const stopped = await bar.inputValue();
  await page.waitForTimeout(400);
  expect(await bar.inputValue()).toBe(stopped);

  await bar.fill('60.5');
  await page.getByRole('button', { name: 'Play' }).click();
  await expect(page.getByText('Your home, looking after itself.')).toBeVisible();
  const sideways = await page.evaluate(() => document.documentElement.scrollWidth > window.innerWidth);
  expect(sideways).toBe(false);
});
