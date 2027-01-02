import { expect, test, type Page } from '@playwright/test';
import { signInAsAdmin, signOut, startTheDemoOver, tryAs } from './demo';
import { onTab, openFold, seeStatus } from './journey';

// Steps 1 and 2 of Maya's journey: she reads about Homeification, asks for help, and a sales specialist sees her request.

test.beforeEach(startTheDemoOver);

function chatbot(page: Page) {
  return page.getByRole('region', { name: "Homeification's chatbot" });
}

/** Goes through the chatbot as Maya: one choice, her zip code, her details. */
async function askAsMaya(page: Page) {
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
  await expect(bot.getByRole('note')).toContainText('This is a demo');
  await bot.getByRole('button', { name: 'Load sample data' }).click();
  await expect(bot.getByLabel('First name')).toHaveValue('Maya');
  await expect(bot.getByLabel('Phone number')).toHaveValue('717-555-0101');
  await expect(bot.getByLabel('Email address')).toHaveValue('maya.okafor@example.com');
  await bot.getByRole('button', { name: 'Send my details' }).click();

  await expect(
    bot.getByText(
      "Thank you, Maya. Our sales team will call you, usually within two working days. If it takes longer, we'll email you.",
    ),
  ).toBeVisible();
}

test('a visitor reads How it works, Pricing and Help', async ({ page }) => {
  const problems: string[] = [];
  page.on('console', (message) => message.type() === 'error' && problems.push(message.text()));
  page.on('pageerror', (error) => problems.push(error.message));

  await page.goto('/');
  await expect(page.getByRole('heading', { name: 'We turn the home you already have into a smart home.' })).toBeVisible();
  const menu = page.getByRole('navigation', { name: 'Homeification', exact: true });

  await menu.getByRole('link', { name: 'How it works' }).click();
  await expect(page.getByRole('heading', { level: 1, name: 'How it works' })).toBeVisible();
  await expect(page.getByRole('heading', { name: 'Ask for help' })).toBeVisible();

  await menu.getByRole('link', { name: 'Pricing' }).click();
  await expect(page.getByRole('heading', { name: 'A typical home: $3,000' })).toBeVisible();
  await expect(page.getByText(/You pay half when you sign, and half after you have tested everything/)).toBeVisible();

  await menu.getByRole('link', { name: 'Help' }).click();
  await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
  await page.getByRole('searchbox', { name: 'Search the help articles' }).fill('refund');
  await page.getByRole('button', { name: 'Search' }).click();
  await expect(page.getByText(/matching “refund”/)).toBeVisible();
  await page.getByRole('searchbox').fill('');
  await page.getByRole('button', { name: 'Search' }).click();
  await page.getByRole('link', { name: /Check your home yourself/ }).first().click();
  await expect(page.getByRole('heading', { level: 1, name: 'Check your home yourself' })).toBeVisible();
  await expect(page.getByText(/Homeification is a fictional company/)).toBeVisible();

  expect(problems).toEqual([]);
});

test('Maya asks for help, and a sales specialist sees her request and opens her record', async ({ page }) => {
  await askAsMaya(page);

  await tryAs(page, /^Sales specialist/);
  await expect(page.getByRole('heading', { level: 2, name: 'Customers waiting' })).toBeVisible();
  const rows = page.getByRole('row', { name: /Maya Okafor/ });
  await expect(rows).toHaveCount(1);
  await expect(rows.getByRole('cell').nth(0)).toHaveText('New');
  await expect(rows.getByRole('cell').nth(1)).toHaveText('I want to automate my home');
  await expect(rows.getByRole('cell').nth(2)).toHaveText('17011');
  await expect(rows.getByRole('cell').nth(3)).toHaveText('717-555-0101');
  await expect(rows.getByRole('cell').nth(4)).toHaveText('maya.okafor@example.com');
  await expect(rows.getByRole('cell').nth(5)).toContainText('Tue, Jan 12');
  await expect(rows.getByRole('cell').nth(6)).toHaveText('Sales and Marketing');

  await rows.getByRole('link', { name: 'Maya Okafor' }).click();
  await expect(page.getByRole('heading', { level: 2, name: 'Maya Okafor' })).toBeVisible();
  await expect(page.getByRole('heading', { name: 'Request 1: I want to automate my home' })).toBeVisible();
  await seeStatus(page, /^New/, 'Nobody yet');
  await seeStatus(page, /^New/, 'Sales and Marketing');
  await onTab(page, 'History', async () => {
    await expect(page.getByText('Asked for help: I want to automate my home')).toBeVisible();
  });
});

test('Maya signs in and sees her own request', async ({ page }) => {
  await askAsMaya(page);
  await tryAs(page, /^Maya, a customer/);
  await expect(page.getByRole('heading', { level: 2, name: 'I want to automate my home' })).toBeVisible();
  await expect(page.getByText('New', { exact: true })).toBeVisible();
});

test('a zip code outside the service area gets the sentence, and no request', async ({ page }) => {
  await page.goto('/');
  const bot = chatbot(page);
  await bot.getByRole('button', { name: 'I want to lower my energy bills' }).click();
  await bot.getByLabel('Your zip code').fill('90210');
  await bot.getByRole('button', { name: 'Send' }).click();
  await expect(bot.getByText("Sorry, we don't work in your area yet.")).toBeVisible();
  await expect(bot.getByLabel('First name')).toHaveCount(0);
  await expect(bot.getByRole('button', { name: 'Try another zip code' })).toBeFocused();

  await tryAs(page, /^Sales specialist/);
  await expect(page.getByText('Nobody is waiting for Sales and Marketing right now.')).toBeVisible();

  await signOut(page);
  await tryAs(page, /^Customer support specialist/);
  await page.getByRole('link', { name: 'Chatbot' }).click();
  const thisWeek = page.getByRole('row', { name: /January 11, 2027/ });
  await expect(thisWeek.getByRole('cell')).toHaveText(['1', '0', '1', '1']);
});

test("sending Maya's details twice leaves one row", async ({ page }) => {
  await askAsMaya(page);
  await askAsMaya(page);

  await tryAs(page, /^Sales specialist/);
  await expect(page.getByRole('heading', { level: 2, name: 'Customers waiting' })).toBeVisible();
  await expect(page.getByRole('row', { name: /Maya Okafor/ })).toHaveCount(1);
  await expect(page.getByRole('table').getByRole('row')).toHaveCount(2);

  await page.getByRole('link', { name: 'Maya Okafor' }).click();
  // Once among the notes, once in the order it happened.
  await expect(page.getByRole('heading', { name: /^Request \d/ })).toHaveCount(1);
  await onTab(page, 'History', async () => {
    await openFold(page, 'Notes');
    await expect(page.getByRole('listitem').filter({ hasText: /Sent their details again, Tue, \d+:\d\d [ap]m\./ })).toHaveCount(2);
  });
});

test('a question from the contact form reaches Customer Service', async ({ page }) => {
  await page.goto('/contact');
  await page.getByLabel('Your name').fill('Jordan Lee');
  await page.getByLabel('Email address').fill('jordan.lee@example.com');
  await page.getByLabel('Your question').fill('Do you install door locks?');
  await page.getByRole('button', { name: 'Send' }).click();
  await expect(page.getByText('Thank you, Jordan. A team member will answer you on the next working day.')).toBeVisible();

  await tryAs(page, /^Customer support specialist/);
  const question = page.getByRole('row', { name: /Jordan Lee/ });
  await expect(question).toContainText('Do you install door locks?');
  await expect(question).toContainText('Customer Service');
});

test('the admin moves the company to the next working day, then starts the demo over', async ({ page }) => {
  await askAsMaya(page);

  await signInAsAdmin(page);
  await page.getByRole('link', { name: 'Demo controls' }).click();
  await expect(page.getByText(/^Tuesday, January 12, 2027/)).toBeVisible();
  await page.getByRole('button', { name: 'Move to the next working day' }).click();
  await expect(page.getByText(/^The company moved on\. It is now Wednesday, January 13, 2027/)).toBeVisible();

  await page.getByRole('button', { name: 'Start the demo over' }).click();
  await page.getByRole('button', { name: 'Yes, start over' }).click();
  await expect(page.getByText(/^The demo started over\. It is Tuesday, January 12, 2027/)).toBeVisible();

  await signOut(page);
  await tryAs(page, /^Sales specialist/);
  await expect(page.getByText('Nobody is waiting for Sales and Marketing right now.')).toBeVisible();
});
