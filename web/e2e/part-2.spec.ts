import { expect, test } from '@playwright/test';
import { moveToTheNextWorkingDay, signInAsAdmin, signOut, startTheDemoAt, startTheDemoOver, tryAs } from './demo';

// Step 3 of Maya's journey: a sales specialist takes her row, calls, writes down what she wants,
// reads it back, and emails her the private link.

test.afterAll(startTheDemoOver);

import { onTab, openEmail, openFold, openTab, openTheRecord, salesPart, seeStatus } from './journey';

test('the first call: from Maya’s row to "Waiting for photos"', async ({ page }) => {
  const problems: string[] = [];
  // A refusal is an answer with status 400, and the browser reports each one in its console too.
  page.on('console', (message) => {
    if (message.type() === 'error' && !message.text().includes('status of 400')) problems.push(message.text());
  });
  page.on('pageerror', (error) => problems.push(error.message));
  await startTheDemoAt('new-request');

  // Wednesday morning. Priya opens the list, and takes Maya's row.
  await tryAs(page, /^Sales specialist/);
  const today = page.getByRole('table', { name: 'Customers waiting for Sales and Marketing' });
  const row = today.getByRole('row', { name: /Maya Okafor/ });
  await expect(row).toContainText('Nobody yet');
  await expect(row).toContainText('First call');
  await openTheRecord(page, 'Maya Okafor');
  await salesPart(page).getByRole('button', { name: 'Take this customer' }).click();
  await expect(salesPart(page).getByRole('status')).toHaveText("You have Maya's request now.");
  await expect(page.getByText('Who has it').locator('xpath=following-sibling::dd')).toHaveText('Priya Raman, Sales specialist');

  // She calls. Maya can't answer. Clicking twice saves one call.
  await salesPart(page).getByRole('button', { name: 'Called, no answer' }).dblclick();
  await expect(salesPart(page).getByRole('status')).toHaveText(
    'Saved the call. We emailed Maya: "We tried to call you. When is a good time?"',
  );
  await seeStatus(page, /^Called, no answer/, 'Maya');
  await onTab(page, 'History', async () => {
    await openFold(page, 'Calls');
    const calls = page.getByRole('table', { name: 'Calls' });
    await expect(calls.getByRole('row')).toHaveCount(2);
    await expect(calls.getByRole('row').nth(1)).toContainText('No answer');
  });
  await signOut(page);

  // Maya reads the email on her own page, and answers.
  await tryAs(page, /^Maya, a customer/);
  await expect((await openEmail(page, 'We tried to call you. When is a good time?')).first()).toBeVisible();
  await openTab(page, 'Your home');
  const reply = page.getByRole('form', { name: 'When is a good time?' });
  await reply.getByLabel(/When is a good time for our call/).fill('Tomorrow, at lunchtime');
  await reply.getByRole('button', { name: 'Send my answer' }).click();
  await expect(page.getByText('You told us: "Tomorrow, at lunchtime"')).toBeVisible();
  await expect(page.getByText('Thank you. We have your answer, and a sales specialist will call you then.')).toBeVisible();
  await signOut(page);

  // Her answer brings the row back to Priya's list. Priya agrees the time.
  await tryAs(page, /^Sales specialist/);
  await expect(page.getByRole('table', { name: 'Customers waiting for Sales and Marketing' }).getByRole('row', { name: /Maya Okafor/ }))
    .toContainText('Agree a time: the customer answered our email');
  await openTheRecord(page, 'Maya Okafor');
  await expect(page.getByText('Maya answered our email').locator('xpath=following-sibling::dd')).toHaveText('"Tomorrow, at lunchtime"');
  await salesPart(page).getByRole('button', { name: 'Agree a time for the call' }).click();
  const time = page.getByRole('form', { name: 'Agree a time for the call' });
  await time.getByLabel(/The time, in Maya's words/).fill('Thursday, lunchtime');
  await time.getByLabel(/Day and time/).fill('2027-01-14T12:30');
  await time.getByRole('button', { name: 'Save the agreed time' }).click();
  await expect(salesPart(page).getByRole('status')).toHaveText('Saved. Maya waits for our call: Thursday, lunchtime.');
  await seeStatus(page, /^Call agreed/, 'Thursday, lunchtime');

  // Until Thursday there is nothing to do: the row waits in the second list.
  await page.getByRole('link', { name: 'Back to the list' }).click();
  await expect(page.getByText('Nobody is waiting for Sales and Marketing right now.')).toBeVisible();
  await expect(page.getByRole('table', { name: 'Requests waiting for the customer' }).getByRole('row', { name: /Maya Okafor/ }))
    .toContainText('Wait for the call: Thu, Jan 14, 12:30 pm');

  // Thursday. The call is due, and Maya answers.
  await moveToTheNextWorkingDay();
  await page.getByRole('button', { name: 'Look again' }).click();
  await expect(page.getByRole('table', { name: 'Customers waiting for Sales and Marketing' }).getByRole('row', { name: /Maya Okafor/ }))
    .toContainText('Call: Thu, Jan 14, 12:30 pm');
  await openTheRecord(page, 'Maya Okafor');
  await salesPart(page).getByRole('button', { name: 'Maya answered: write down what they want' }).click();
  const form = page.getByRole('form', { name: "Maya's requirements" });
  await expect(form).toContainText("We never explain wiring, because it's dangerous.");
  const guide = page.getByRole('complementary', { name: 'The outlet guide' });
  await expect(guide.getByText('Fridge and freezer')).toBeVisible();
  await expect(guide.getByText('We never cut the power')).toBeVisible();

  await form.getByRole('button', { name: 'Load sample data' }).click();
  await expect(form.getByLabel(/What is your street address/)).toHaveValue('123 Example Street, 17011');
  await form.getByRole('button', { name: 'Read it back to Maya' }).click();

  // Priya reads everything back. Without Maya's yes, nothing is saved.
  await expect(page.getByRole('heading', { name: 'Read it back to Maya' })).toBeFocused();
  await page.getByRole('button', { name: 'Confirm the requirements' }).click();
  await expect(salesPart(page).getByRole('alert')).toHaveText('Read everything back first. We save it only when the customer says yes.');
  await page.getByRole('checkbox', { name: 'Maya said: "Yes."' }).check();
  await page.getByRole('button', { name: 'Confirm the requirements' }).click();
  await expect(salesPart(page).getByRole('status')).toHaveText("Maya's requirements are confirmed. Next: email the private link.");
  await seeStatus(page, /^Requirements confirmed/, 'Sales and Marketing');
  await onTab(page, 'Request', async () => {
    await expect(page.getByRole('heading', { name: "Maya's requirements" })).toBeVisible();
    await openFold(page, "Maya's requirements");
    await expect(page.getByRole('tabpanel').getByText('123 Example Street, 17011').first()).toBeVisible();
  });
  await expect(page.getByText('Street address: 123 Example Street, 17011')).toBeVisible();

  await salesPart(page).getByRole('button', { name: 'Email the private link' }).click();
  await expect(salesPart(page).getByRole('status')).toHaveText('Emailed. The request now waits for Maya.');
  await seeStatus(page, /^Waiting for photos/, 'Maya');
  await onTab(page, 'Emails', async () => {
    await expect(page.getByRole('heading', { name: 'Emails we sent' }).locator('..')).toContainText('Check your home yourself');
  });
  await signOut(page);

  // Maya's page says what to do next, and shows what she said yes to.
  await tryAs(page, /^Maya, a customer/);
  await expect(page.getByText(/It's your turn: check your home yourself\./)).toBeVisible();
  await expect(page.getByText('Waiting for photos', { exact: true })).toBeVisible();
  // What she said yes to is one closed line, which opens.
  await expect(page.getByRole('heading', { name: 'What we wrote down on our call' })).toBeVisible();
  await expect(page.getByText('Switch everything on and off from a phone app, with smart plugs in the outlets she has')).toBeHidden();
  await openFold(page, 'What we wrote down on our call');
  await expect(page.getByText('Switch everything on and off from a phone app, with smart plugs in the outlets she has')).toBeVisible();
  // The newest email is the first, and it is open.
  await openTab(page, 'Emails');
  await expect(page.locator('details.fold[open]:visible').first()).toContainText('Check your home yourself');
  await openTab(page, 'Your home');
  await page.getByRole('link', { name: 'Read the guide: Check your home yourself' }).click();
  await expect(page.getByRole('heading', { level: 1, name: 'Check your home yourself' })).toBeVisible();

  expect(problems).toEqual([]);
});

test('another sales role takes over, and another department can only read', async ({ page }) => {
  await startTheDemoAt('new-request');

  await tryAs(page, /^Sales specialist/);
  await openTheRecord(page, 'Maya Okafor');
  await salesPart(page).getByRole('button', { name: 'Take this customer' }).click();
  await expect(salesPart(page).getByRole('button', { name: 'Called, no answer' })).toBeVisible();
  await signOut(page);

  // Priya is out sick. The sales manager sees who has the row, and takes over.
  await tryAs(page, /^Sales manager/);
  // Her portal opens on the quotes to check. The customers waiting are one click away.
  await expect(page.getByRole('heading', { level: 2, name: 'Quotes above $5,000' })).toBeVisible();
  await page.getByRole('link', { name: 'Customers waiting' }).click();
  await expect(page.getByRole('table', { name: 'Customers waiting for Sales and Marketing' }).getByRole('row', { name: /Maya Okafor/ }))
    .toContainText('Priya Raman, Sales specialist');
  await openTheRecord(page, 'Maya Okafor');
  await expect(salesPart(page)).toContainText('Priya Raman, Sales specialist has this customer.');
  await expect(salesPart(page).getByRole('button', { name: 'Called, no answer' })).toHaveCount(0);
  await salesPart(page).getByRole('button', { name: 'Take over' }).click();
  await expect(salesPart(page).getByRole('status')).toHaveText("You have Maya's request now.");
  await expect(salesPart(page).getByRole('button', { name: 'Called, no answer' })).toBeVisible();
  await expect(page.getByText('Who has it').locator('xpath=following-sibling::dd')).toHaveText('Grace Liu, Sales manager');
  await signOut(page);

  // Back at work, Priya sees that the manager has it now.
  await tryAs(page, /^Sales specialist/);
  await openTheRecord(page, 'Maya Okafor');
  await expect(salesPart(page)).toContainText('Grace Liu, Sales manager has this customer.');
  await expect(salesPart(page).getByRole('button', { name: 'Called, no answer' })).toHaveCount(0);
  await signOut(page);

  // Customer Service reads the same record, and has nothing to press. The backend refuses the rest.
  await tryAs(page, /^Customer support specialist/);
  await page.goto('/portal/service/customers/1');
  await expect(page.getByRole('heading', { level: 2, name: 'Maya Okafor' })).toBeVisible();
  await expect(page.getByText('Who has it').locator('xpath=following-sibling::dd')).toHaveText('Grace Liu, Sales manager');
  await expect(salesPart(page)).toHaveCount(0);
  const refused = await page.evaluate(async () => {
    const token = document.cookie.split('; ').find((part) => part.startsWith('XSRF-TOKEN='))?.slice('XSRF-TOKEN='.length) ?? '';
    const headers = { 'Content-Type': 'application/json', 'X-XSRF-TOKEN': decodeURIComponent(token) };
    const body = JSON.stringify({ seen: { statusId: 1, calls: 0 }, reason: 'changed their mind', said: 'No' });
    const statuses: number[] = [];
    for (const action of ['take-over', 'no-answer', 'close']) {
      statuses.push((await fetch(`/api/sales/requests/1/${action}`, { method: 'POST', headers, body })).status);
    }
    statuses.push((await fetch('/api/product/outlet-guide')).status);
    statuses.push((await fetch('/api/technology/emails')).status);
    return statuses;
  });
  expect(refused).toEqual([403, 403, 403, 403, 403]);
  await page.goto('/portal/sales');
  await expect(page.getByRole('heading', { name: 'This page belongs to another role' })).toBeVisible();
});

test('a customer without a button on the sign-in page chooses a password with the private link', async ({ page }) => {
  const password = 'made-up-for-this-test-2027';
  await startTheDemoOver();

  // Jordan asks through the chatbot.
  await page.goto('/');
  const bot = page.getByRole('region', { name: "Homeification's chatbot" });
  await bot.getByRole('button', { name: 'I want to explore my options' }).click();
  await bot.getByLabel('Your zip code').fill('17011');
  await bot.getByRole('button', { name: 'Send' }).click();
  await bot.getByLabel('First name').fill('Jordan');
  await bot.getByLabel('Last name').fill('Lee');
  await bot.getByLabel('Phone number').fill('717-555-0199');
  await bot.getByLabel('Email address').fill('jordan.lee@example.com');
  await bot.getByRole('button', { name: 'Send my details' }).click();
  await expect(bot.getByText(/Thank you, Jordan\./)).toBeVisible();

  // The sales specialist reaches Jordan on the first call. Jordan rents, and wants our visit.
  await tryAs(page, /^Sales specialist/);
  await openTheRecord(page, 'Jordan Lee');
  await salesPart(page).getByRole('button', { name: 'Take this customer' }).click();
  await salesPart(page).getByRole('button', { name: 'Jordan answered: write down what they want' }).click();
  const form = page.getByRole('form', { name: "Jordan's requirements" });
  await expect(form.getByRole('button', { name: 'Load sample data' })).toHaveCount(0);
  await form.getByRole('radio', { name: 'Rents' }).check();
  await expect(form).toContainText('We do the work for renters too.');
  await form.getByLabel(/What do you want/).fill('Lamps that go off at bedtime');
  await form.getByLabel(/What kind of home is it/).fill('A two-bedroom apartment');
  await form.getByLabel(/Which rooms are inside/).fill('Bedroom 1\nBedroom 2\nLiving room\nKitchen');
  await form.getByRole('radio', { name: /Our visit\. It costs \$199/ }).check();
  await form.getByLabel(/How did you hear about us/).fill('A neighbor');
  await form.getByLabel('Thing 1', { exact: true }).fill('Lamps go off at bedtime');
  await form.getByLabel('How to try thing 1').fill('Press Goodnight, and look at the lamps');
  await form.getByRole('button', { name: 'Read it back to Jordan' }).click();
  await expect(page.getByText('Not given yet. We ask again when they sign.')).toBeVisible();
  await page.getByRole('checkbox', { name: 'Jordan said: "Yes."' }).check();
  await page.getByRole('button', { name: 'Confirm the requirements' }).click();
  await expect(page.getByText('What happens next').locator('xpath=following-sibling::dd')).toHaveText('Email the link to pick a day for the visit');
  await salesPart(page).getByRole('button', { name: 'Email the private link' }).click();
  await seeStatus(page, /^Visit requested/, 'Jordan');
  // The record shows the email, but not the link: that is Jordan's alone.
  await openTab(page, 'Emails');
  await expect(page.getByRole('heading', { name: 'Pick a day for your home visit' })).toBeVisible();
  await expect(page.getByRole('link', { name: 'Choose your password' })).toHaveCount(0);
  await signOut(page);

  // No real email exists, so the test inbox stands in for Jordan's mailbox.
  await signInAsAdmin(page);
  await page.getByRole('link', { name: 'Emails sent' }).click();
  const email = (await openEmail(page, 'Pick a day for your home visit', 'page')).first();
  await expect(email).toContainText('To jordan.lee@example.com');
  await expect(email).toContainText('First, choose a password for your own page.');
  await expect(email).toContainText('You rent your home, so please also send us a document such as your lease.');
  const link = await email.getByRole('link', { name: 'Choose your password' }).getAttribute('href');
  expect(link).toMatch(/^\/choose-password#.{40,}$/);
  await signOut(page);

  // Jordan follows the link, chooses a password, and is on their own page.
  await page.goto(link!);
  await expect(page.getByRole('heading', { name: 'A password for your own page' })).toBeVisible();
  await page.getByLabel('Password', { exact: true }).fill('short1');
  await page.getByLabel('The same password again').fill('short1');
  await page.getByRole('button', { name: 'Save my password' }).click();
  await expect(page.getByRole('alert')).toHaveText('Please choose a password with at least 12 characters.');
  await page.getByLabel('Password', { exact: true }).fill(password);
  await page.getByLabel('The same password again').fill(password);
  await page.getByRole('button', { name: 'Save my password' }).click();
  await expect(page).toHaveURL(/\/portal\/customer$/);
  await expect(page.getByRole('heading', { level: 1, name: 'Welcome, Jordan' })).toBeVisible();
  await expect(page.getByText(/You chose our visit\. It costs \$199/)).toBeVisible();
  await expect(page.getByText('Visit requested', { exact: true })).toBeVisible();

  // Only Jordan's own page opens, and the link works once.
  await page.goto('/portal/sales');
  await expect(page.getByRole('heading', { name: 'This page belongs to another role' })).toBeVisible();
  await page.goto('/portal/customer');
  await signOut(page);
  await page.goto(link!);
  await expect(page.getByRole('alert')).toContainText("This link doesn't work anymore.");
  await expect(page.getByRole('heading', { name: 'Send me a new link' })).toBeVisible();

  // From now on Jordan signs in with the password.
  await page.goto('/sign-in');
  await page.getByRole('textbox', { name: 'Email address' }).fill('jordan.lee@example.com');
  await page.getByRole('textbox', { name: 'Password' }).fill(password);
  await page.getByRole('button', { name: 'Sign in', exact: true }).click();
  await expect(page.getByRole('heading', { level: 1, name: 'Welcome, Jordan' })).toBeVisible();
});

test('a request nobody called in two working days: the sales manager is told, and Maya gets an email', async ({ page }) => {
  await startTheDemoAt('new-request');
  await tryAs(page, /^Sales manager/);
  await page.getByRole('link', { name: 'Waiting too long' }).click();
  await expect(page.getByText('Nothing has waited too long.')).toBeVisible();

  // Thursday morning: two working days after she asked.
  await moveToTheNextWorkingDay();
  await page.getByRole('button', { name: 'Look again' }).click();
  const late = page.getByRole('table', { name: 'Requests that have waited too long' }).getByRole('row', { name: /Maya Okafor/ });
  await expect(late).toContainText('First call. It is late: the sales manager is told');
  await expect(late.getByText('Late', { exact: true })).toBeVisible();
  await signOut(page);

  await tryAs(page, /^Maya, a customer/);
  const email = (await openEmail(page, "We haven't forgotten you")).first();
  await expect(email).toContainText("It's taking us longer than usual to call you, and we're sorry.");
});

test('the admin starts the demo at "Waiting for photos", and the record shows the journey’s statuses', async ({ page }) => {
  await startTheDemoOver();
  await signInAsAdmin(page);
  await page.getByRole('link', { name: 'Demo controls' }).click();
  await page.getByRole('button', { name: 'Start the demo over' }).click();
  await expect(page.getByRole('radio')).toHaveCount(17);
  await page.getByRole('radio', { name: 'She has the link to check her home (Jan 14)' }).check();
  await page.getByRole('button', { name: 'Yes, start over' }).click();
  await expect(page.getByText(/^The demo started over\. It is Thursday, January 14, 2027, 12:45 pm\./)).toBeVisible();
  await signOut(page);

  await tryAs(page, /^Sales specialist/);
  await expect(page.getByText('Nobody is waiting for Sales and Marketing right now.')).toBeVisible();
  await openTheRecord(page, 'Maya Okafor');
  await openTab(page, 'History');
  const rows = page.getByRole('table', { name: 'Every status' }).getByRole('row');
  await expect(rows).toHaveCount(6);
  await expect(rows.nth(1).getByRole('cell')).toHaveText(['Tue, Jan 12, 7:42 pm', 'Nobody yet', 'Sales and Marketing', '14 hours 33 minutes']);
  await expect(rows.nth(2).getByRole('cell')).toHaveText(['Wed, Jan 13, 10:15 am', 'Priya Raman, Sales specialist', 'Maya', '25 minutes']);
  await expect(rows.nth(3).getByRole('cell')).toHaveText(['Wed, Jan 13, 10:40 am', 'Priya Raman, Sales specialist', 'Thursday, lunchtime', '1 day 1 hour']);
  await expect(rows.nth(4).getByRole('cell')).toHaveText(['Thu, Jan 14, 12:30 pm', 'Priya Raman, Sales specialist', 'Sales and Marketing', '15 minutes']);
  await expect(rows.nth(5).getByRole('rowheader')).toHaveText('Waiting for photos');
  await expect(rows.nth(5).getByRole('cell').nth(0)).toHaveText('Thu, Jan 14, 12:45 pm');
  await expect(rows.nth(5).getByRole('cell').nth(2)).toHaveText('Maya');
});

test('a request is closed with its reason, and Maya’s page says so', async ({ page }) => {
  await startTheDemoAt('new-request');
  await tryAs(page, /^Sales specialist/);
  await openTheRecord(page, 'Maya Okafor');
  await salesPart(page).getByRole('button', { name: 'Take this customer' }).click();
  await salesPart(page).getByRole('button', { name: 'Close this request' }).click();
  const close = page.getByRole('form', { name: 'Close this request' });

  // "Closed" always comes with a reason, and with her own words when she changed her mind.
  await close.getByRole('button', { name: 'Close the request' }).click();
  await expect(salesPart(page).getByRole('alert')).toContainText('Closed always comes with a reason.');
  await close.getByRole('combobox').selectOption('changed their mind');
  await close.getByRole('button', { name: 'Close the request' }).click();
  await expect(salesPart(page).getByRole('alert')).toContainText('What did they say?');
  await close.getByLabel(/What did Maya say/).fill('We are moving next year');
  await close.getByRole('button', { name: 'Close the request' }).click();

  // "Every status" closes by itself when the request does, so wait for that before opening it.
  await expect(salesPart(page)).toHaveCount(0);
  await seeStatus(page, /^Closed: changed their mind/);
  await onTab(page, 'History', async () => {
    await openFold(page, 'Notes');
    await expect(page.getByText('Closed: changed their mind. They said: "We are moving next year"').first()).toBeVisible();
  });
  await page.getByRole('link', { name: 'Back to the list' }).click();
  await expect(page.getByText('Nobody is waiting for Sales and Marketing right now.')).toBeVisible();
  await expect(page.getByText('No request is waiting for a customer right now.')).toBeVisible();
  await signOut(page);

  await tryAs(page, /^Maya, a customer/);
  await expect(page.getByText("This request is closed. If you'd like our help again, ask us any time.")).toBeVisible();
});
