import { expect, test, type Page } from '@playwright/test';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { moveToTheNextWorkingDay, signOut, startTheDemoAt, startTheDemoOver, tryAs } from './demo';
import { onTab, openEmail, openFold, openTab, openTheRecord, salesPart, seeStatus, statusRow } from './journey';

// Step 4 of Maya's journey: she checks her home and sends her list and photos, a sales specialist
// goes through them and sends the price, and she sees $3,000 with every smart device.

const FILES = resolve(dirname(fileURLToPath(import.meta.url)), 'files');

const JOURNEYS_SENTENCE =
  "Two of your outlets have only two holes, so our plugs won't fit. If you want to use them, a licensed electrician has to change them first. That isn't in our price.";

test.afterAll(startTheDemoOver);


/** Everything the browser complains about, except the refusals a test asks for on purpose. */
function problemsOf(page: Page): string[] {
  const problems: string[] = [];
  page.on('console', (message) => {
    if (message.type() === 'error' && !message.text().includes('status of 400')) problems.push(message.text());
  });
  page.on('pageerror', (error) => problems.push(error.message));
  return problems;
}

/**
 * Sends one photo in the row of its room, and waits until it is there. `group` says which kind:
 * a name with "light sockets" is a light socket, and any other is a wall outlet.
 */
async function sendAPhoto(page: Page, group: RegExp, room: string, file: string) {
  await page.getByRole('button', { name: `Add photos for ${room}`, exact: true }).click();
  const kinds = page.getByRole('group', { name: `${room}: what does the photo show?` });
  const chooser = page.waitForEvent('filechooser');
  await kinds.getByRole('button', { name: /light sockets/.test(group.source) ? /^A light socket/ : /^A wall outlet/ }).click();
  await (await chooser).setFiles(resolve(FILES, file));
  const photos = page.getByRole('list', { name: `${room}: photos` });
  await expect(photos.getByRole('img', { name: new RegExp(file.replace('.', '\\.')) })).toBeVisible();
}

test('the home check and the quote: from "Waiting for photos" to Maya’s $3,000', async ({ page }) => {
  const problems = problemsOf(page);
  await startTheDemoAt('waiting-for-photos');

  // Anyone can read the guide, without signing in.
  await page.goto('/check-your-home');
  await expect(page.getByRole('heading', { level: 1, name: 'Check your home yourself' })).toBeVisible();
  await expect(page.getByText('Go from room to room. Count the outlets and the lights.')).toBeVisible();
  await expect(page.getByText('If an outlet is burnt, broken or hot, stop using it and call us.')).toBeVisible();

  // Thursday night. Maya goes from room to room with the guide open, and counts.
  await tryAs(page, /^Maya, a customer/);
  const list = page.getByRole('form', { name: 'Your list and photos' });
  await expect(list.getByRole('textbox', { name: 'Kitchen: outlets' })).toHaveValue('');

  // Without her counts and a photo, nothing is sent.
  await list.getByRole('button', { name: 'Send my list and photos' }).click();
  await expect(list.getByRole('alert').last()).toBeVisible();
  await expect(page.getByText('Waiting for photos', { exact: true })).toBeVisible();

  await list.getByRole('button', { name: 'Load sample data' }).click();
  await expect(list.getByRole('textbox', { name: 'Kitchen: outlets' })).toHaveValue('6');
  await expect(list.getByRole('textbox', { name: 'Kitchen: what is plugged into each outlet' })).toHaveValue('Fridge, coffee machine, radio');
  await expect(list.getByText(/50 outlets/)).toBeVisible();
  await list.getByRole('button', { name: 'Save my list for later' }).click();
  await expect(list.getByText('Your list is saved. You can go on later.')).toBeVisible();

  // The sample data brought three photos. She takes them out, and sends her own by hand.
  for (const [room, file] of [['Kitchen', 'kitchen-outlet.png'], ['Storage room', 'storage-room-outlet.png'], ['Living room', 'living-room-light.png']]) {
    await list.getByRole('list', { name: `${room}: photos` }).getByRole('button', { name: `Remove ${file}` }).click();
    await expect(list.getByRole('list', { name: `${room}: photos` })).toHaveCount(0);
  }
  await sendAPhoto(page, /^Photos of your wall outlets/, 'Kitchen', 'outlet.png');
  await sendAPhoto(page, /^Photos of your wall outlets/, 'Storage room', 'two-hole-outlet.png');
  await sendAPhoto(page, /^Photos of your light sockets/, 'Living room', 'light-socket.png');

  // Clicking twice sends it once.
  await list.getByRole('button', { name: 'Send my list and photos' }).dblclick();
  await expect(page.getByText('Photos received', { exact: true })).toBeVisible();
  await expect(page.getByText(/^We have your list and photos\./)).toBeVisible();
  await expect(page.getByRole('form', { name: 'Your list and photos' })).toHaveCount(0);
  await signOut(page);

  // Friday morning. Priya opens them, and goes through the list.
  await tryAs(page, /^Sales specialist/);
  await expect(page.getByRole('table', { name: 'Customers waiting for Sales and Marketing' }).getByRole('row', { name: /Maya Okafor/ }))
    .toContainText('Go through the list and photos');
  await openTheRecord(page, 'Maya Okafor');
  await seeStatus(page, /^Photos received/, 'Sales and Marketing');
  // Her list and her photos are on the "Request" tab.
  await openTab(page, 'Request');
  await expect(page.getByRole('heading', { name: "Maya's list" })).toBeVisible();
  await openFold(page, "Maya's list");
  const herList = page.getByRole('table', { name: "Maya's list" });
  await expect(herList.getByRole('row', { name: /^Kitchen/ })).toContainText('Fridge, coffee machine, radio');
  await expect(page.getByText(/45 inside/).first()).toBeVisible();

  // Then she looks at the photos: each one opens larger, and closes again.
  await openFold(page, "Maya's photos");
  await expect(page.getByRole('list', { name: "Maya's photos" }).getByRole('listitem')).toHaveCount(3);
  await page.getByRole('button', { name: 'Enlarge: Outlet, Storage room: two-hole-outlet.png' }).click();
  const larger = page.getByRole('dialog', { name: 'Outlet, Storage room: two-hole-outlet.png' });
  await expect(larger.getByRole('img')).toBeVisible();
  await larger.getByRole('button', { name: 'Close' }).click();
  await expect(larger).toHaveCount(0);

  // The quote waits until the list is found complete.
  await openTab(page, 'Overview');
  await expect(salesPart(page).getByRole('button', { name: 'Write the quote' })).toHaveCount(0);

  // Two outlets have only two holes, and our plugs need three. Those two are for an electrician.
  await salesPart(page).getByRole('button', { name: 'Mark outlets for an electrician' }).click();
  const electrician = page.getByRole('form', { name: 'Outlets for an electrician first' });
  await electrician.getByRole('textbox', { name: 'Storage room: outlets for an electrician' }).fill('2');
  await electrician.getByRole('combobox', { name: 'Storage room: why' }).selectOption('only two holes');
  await electrician.getByRole('button', { name: 'Save the outlets for an electrician' }).click();
  await expect(salesPart(page).getByRole('status')).toHaveText('Saved the outlets for an electrician.');

  await salesPart(page).getByRole('button', { name: 'The list and photos are complete' }).click();
  await expect(salesPart(page).getByRole('status')).toHaveText("Saved: Maya's list and photos are complete. Next: the quote.");

  // The quote starts from her list and the price guide: the journey's six lines.
  await salesPart(page).getByRole('button', { name: 'Write the quote' }).click();
  const quote = page.getByRole('form', { name: 'The quote for Maya' });
  await expect(quote.getByRole('textbox', { name: 'Smart plugs, inside: how many' })).toHaveValue('20');
  await expect(quote.getByRole('textbox', { name: 'Smart plugs, outside (weatherproof): how many' })).toHaveValue('2');
  await expect(quote.getByRole('textbox', { name: 'Smart bulbs: how many' })).toHaveValue('40');
  await expect(quote.getByRole('textbox', { name: 'Sensors that turn off the lights: how many' })).toHaveValue('12');
  await expect(quote.getByRole('textbox', { name: 'Hub: how many' })).toHaveValue('1');
  await expect(quote.getByRole('textbox', { name: 'Installation, app, set-up and switch covers: how many' })).toHaveValue('1');
  await expect(quote.getByRole('textbox', { name: 'What an electrician must do first' })).toHaveValue(JOURNEYS_SENTENCE);

  // Before sending it, Priya asks three questions. Without a yes to each, it is not sent.
  await quote.getByRole('button', { name: 'Send this price: $3,000' }).click();
  await expect(salesPart(page).getByRole('alert')).toContainText('Answer the three questions of the check with yes');
  await quote.getByRole('checkbox', { name: 'Is everything Maya asked for in it?' }).check();
  await quote.getByRole('checkbox', { name: "Do the numbers match Maya's list?" }).check();
  await quote.getByRole('checkbox', { name: "Does each plug and bulb fit what is in Maya's photos?" }).check();
  await quote.getByRole('button', { name: 'Send this price: $3,000' }).dblclick();
  await expect(salesPart(page).getByRole('status')).toHaveText('The quote of $3,000 is sent. Maya sees it on their own page.');
  await seeStatus(page, /^Quote sent/, 'Maya');
  await openTab(page, 'Request');
  await openFold(page, 'Quotes');
  await expect(page.getByRole('article', { name: /^Quote \d+: \$3,000$/ })).toHaveCount(1);
  await expect(page.getByRole('article', { name: /^Quote \d+: \$3,000$/ })).toContainText('Sent: this is the price now');
  await signOut(page);

  // Maya gets the email "Your price is ready", and sees $3,000 with every smart device.
  await tryAs(page, /^Maya, a customer/);
  await expect((await openEmail(page, 'Your price is ready')).first()).toBeVisible();
  await openTab(page, 'Your home');
  await expect(page.getByRole('heading', { name: 'Your price', exact: true })).toBeVisible();
  const price = page.getByRole('table', { name: 'Your price, for each smart device' });
  await expect(price.getByRole('row', { name: /^Smart plugs, inside/ })).toContainText('$500');
  await expect(price.getByRole('row', { name: /^Smart plugs, outside \(weatherproof\)/ })).toContainText('$100');
  await expect(price.getByRole('row', { name: /^Smart bulbs/ })).toContainText('$800');
  await expect(price.getByRole('row', { name: /^Sensors that turn off the lights/ })).toContainText('12 rooms');
  await expect(price.getByRole('row', { name: /^Sensors that turn off the lights/ })).toContainText('$600');
  await expect(price.getByRole('row', { name: /^Hub/ })).toContainText('$200');
  await expect(price.getByRole('row', { name: /^Installation, app, set-up and switch covers/ })).toContainText('$800');
  await expect(price.getByRole('row', { name: /^Total/ })).toContainText('$3,000');
  await expect(page.getByText(JOURNEYS_SENTENCE)).toBeVisible();
  await expect(page.getByText(/valid until February 13, 2027/).first()).toBeVisible();
  // Saying yes is the next step of the journey: the page offers it, and nothing is signed yet.
  await expect(page.getByRole('button', { name: 'Yes, go ahead' })).toBeVisible();

  // She asks a question about her price, and Sales and Marketing sees it on her record.
  const ask = page.getByRole('form', { name: 'Ask a question about your price' });
  await ask.getByRole('textbox', { name: 'Your question' }).fill('Why do I need 12 sensors?');
  await ask.getByRole('button', { name: 'Send my question' }).click();
  await expect(page.getByText('You asked: "Why do I need 12 sensors?" A sales specialist will answer you.')).toBeVisible();
  await signOut(page);

  await tryAs(page, /^Sales specialist/);
  await expect(page.getByRole('table', { name: 'Customers waiting for Sales and Marketing' }).getByRole('row', { name: /Maya Okafor/ }))
    .toContainText("Answer the customer's question about the price");
  await openTheRecord(page, 'Maya Okafor');
  await expect(salesPart(page)).toContainText('Maya asked about the price: "Why do I need 12 sensors?"');
  await salesPart(page).getByRole('button', { name: "Answer Maya's question" }).click();
  const answer = page.getByRole('form', { name: "Answer Maya's question" });
  await answer.getByRole('textbox', { name: 'Your answer' }).fill('One for each room with a light, so each light goes off by itself.');
  await answer.getByRole('button', { name: 'Send the answer' }).click();
  await expect(salesPart(page).getByRole('status')).toHaveText('Your answer is emailed to Maya.');
  await signOut(page);

  expect(problems).toEqual([]);
});

test('the $199 visit: Maya picks a day and pays, Operations goes, and the request goes on to Sales', async ({ page }) => {
  const problems = problemsOf(page);
  await startTheDemoAt('waiting-for-photos');

  // Maya finds the check too much work, and switches to the visit.
  await tryAs(page, /^Maya, a customer/);
  await page.getByRole('button', { name: "I'd like a visit instead" }).click();
  await expect(page.getByText('Visit requested', { exact: true })).toBeVisible();
  const pick = page.getByRole('form', { name: 'Pick a day for our visit' });
  await pick.getByRole('button', { name: 'Book and pay $199' }).click();
  await expect(pick.getByRole('alert')).toHaveText('Pick a day first.');
  await pick.getByRole('radio', { name: 'Friday, January 15', exact: true }).check();
  await pick.getByRole('radio', { name: 'Friday, January 15, morning' }).check();

  // A payment that fails books nothing.
  await pick.getByRole('button', { name: 'Try a payment that fails' }).click();
  await expect(pick.getByRole('alert')).toHaveText("The payment didn't work, so nothing is booked and nothing was paid. Please try again.");
  await expect(page.getByText('Visit requested', { exact: true })).toBeVisible();

  await pick.getByRole('button', { name: 'Book and pay $199' }).dblclick();
  await expect(page.getByText('Visit booked', { exact: true })).toBeVisible();
  const visit = page.getByRole('region', { name: 'Your visit' });
  await expect(visit).toContainText('Friday, January 15, in the morning');
  await expect(visit).toContainText('$199. We take it off the price if you go ahead.');
  await signOut(page);

  // The installation manager chooses who goes.
  await tryAs(page, /^Installation manager/);
  await expect(page.getByRole('heading', { level: 2, name: 'Visits' })).toBeVisible();
  await page.getByRole('combobox', { name: 'Who goes to Maya Okafor' }).selectOption({ label: 'Dana Brooks' });
  await page.getByRole('button', { name: 'Choose who goes to Maya Okafor' }).click();
  await expect(page.getByRole('row', { name: /Maya Okafor/ })).toContainText('Dana Brooks');
  await page.getByRole('link', { name: 'Open days' }).click();
  await expect(page.getByRole('row', { name: /Friday, January 15/ })).toBeVisible();
  await signOut(page);

  // Friday: Dana was there, and enters the counts and the photos for Maya.
  await moveToTheNextWorkingDay();
  await tryAs(page, /^Installation specialist/);
  await page.getByRole('button', { name: 'Enter the counts and photos for Maya Okafor' }).click();
  const check = page.getByRole('form', { name: "The check at Maya Okafor's home" });
  await expect(check.getByRole('textbox', { name: 'Kitchen: outlets' })).toBeVisible();
  for (const box of await check.getByRole('textbox', { name: /: outlets$/ }).all()) await box.fill('3');
  for (const box of await check.getByRole('textbox', { name: /: lights$/ }).all()) await box.fill('2');
  await check.getByRole('textbox', { name: 'Kitchen: what is plugged into each outlet' }).fill('Fridge, radio');
  await check.getByRole('textbox', { name: 'Kitchen: what to control from the phone' }).fill('Radio');
  await sendAPhoto(page, /^Photos of the wall outlets/, 'Kitchen', 'outlet.png');
  await check.getByRole('button', { name: 'The check is done: give it to Sales and Marketing' }).click();
  await expect(page.getByRole('form', { name: "The check at Maya Okafor's home" })).toHaveCount(0);
  await expect(page.getByRole('button', { name: 'Enter the counts and photos for Maya Okafor' })).toHaveCount(0);
  await signOut(page);

  // Sales and Marketing goes on exactly as if Maya had sent the list herself.
  await tryAs(page, /^Sales specialist/);
  await expect(page.getByRole('table', { name: 'Customers waiting for Sales and Marketing' }).getByRole('row', { name: /Maya Okafor/ }))
    .toContainText('Go through the list and photos');
  await openTheRecord(page, 'Maya Okafor');
  await seeStatus(page, /^Visit booked/, 'Operations');
  await seeStatus(page, /^Photos received/, 'Sales and Marketing');
  await onTab(page, 'Request', async () => {
    await expect(page.getByRole('heading', { name: 'The visit' })).toBeVisible();
    await openFold(page, 'The visit');
    await expect(page.getByText('Dana Brooks').first()).toBeVisible();
  });

  // The $199 comes off what she pays when she signs: the quote shows it as its own line.
  await salesPart(page).getByRole('button', { name: 'The list and photos are complete' }).click();
  await salesPart(page).getByRole('button', { name: 'Write the quote' }).click();
  const quote = page.getByRole('form', { name: 'The quote for Maya' });
  await expect(quote.getByRole('row', { name: /^Already paid for our visit/ })).toContainText('−$199');
  await signOut(page);

  // Finance sees both payments: the one that failed, and the one that worked.
  await tryAs(page, /^Accounting associate/);
  const payments = page.getByRole('table', { name: 'Payments' });
  await expect(payments.getByRole('row', { name: /Maya Okafor/ })).toHaveCount(2);
  await expect(payments.getByRole('row', { name: /Maya Okafor/ }).first()).toContainText('Paid');
  await expect(payments.getByRole('row', { name: /Maya Okafor/ }).first()).toContainText('$199');
  await expect(payments.getByRole('row', { name: /Maya Okafor/ }).last()).toContainText('Failed');
  await signOut(page);

  expect(problems).toEqual([]);
});

test('a quote above $5,000 is held for the sales manager, who checks it before it is sent', async ({ page }) => {
  const problems = problemsOf(page);
  await startTheDemoAt('photos-received');

  // Priya writes a quote with 20 hubs: $6,800.
  await tryAs(page, /^Sales specialist/);
  await openTheRecord(page, 'Maya Okafor');
  await salesPart(page).getByRole('button', { name: 'The list and photos are complete' }).click();
  await salesPart(page).getByRole('button', { name: 'Write the quote' }).click();
  const quote = page.getByRole('form', { name: 'The quote for Maya' });
  await quote.getByRole('textbox', { name: 'Hub: how many' }).fill('20');
  await expect(quote.getByRole('note')).toHaveText('Above $5,000: the sales manager checks it before it is sent.');
  await quote.getByRole('checkbox', { name: 'Is everything Maya asked for in it?' }).check();
  await quote.getByRole('checkbox', { name: "Do the numbers match Maya's list?" }).check();
  await quote.getByRole('checkbox', { name: "Does each plug and bulb fit what is in Maya's photos?" }).check();
  await quote.getByRole('button', { name: 'Give it to the sales manager to check: $6,800' }).click();
  await expect(salesPart(page).getByRole('status')).toHaveText(
    'The quote of $6,800 is with the sales manager, who checks it before it is sent.',
  );

  // It is not sent: the status stays, and Priya herself gets no way to check it.
  await openTab(page, 'Request');
  await openFold(page, 'Quotes');
  const held = page.getByRole('article', { name: /^Quote \d+: \$6,800$/ });
  await expect(held).toContainText('Waiting for the sales manager’s check');
  await expect(held.getByRole('button', { name: 'Checked: send it' })).toHaveCount(0);
  await openTab(page, 'History');
  await expect(statusRow(page, /^Photos received/)).toBeVisible();
  await expect(statusRow(page, /^Quote sent/)).toHaveCount(0);
  await signOut(page);

  // Maya sees no price yet.
  await tryAs(page, /^Maya, a customer/);
  await expect(page.getByText('Photos received', { exact: true })).toBeVisible();
  await expect(page.getByRole('heading', { name: 'Your price', exact: true })).toHaveCount(0);
  await signOut(page);

  // The sales manager's portal opens on the quotes above $5,000.
  await tryAs(page, /^Sales manager/);
  await expect(page.getByRole('heading', { level: 2, name: 'Quotes above $5,000' })).toBeVisible();
  await expect(page.getByRole('heading', { level: 2, name: 'Quotes that are late' })).toBeVisible();
  const toCheck = page.getByRole('table', { name: 'Quotes above $5,000 to check' });
  await expect(toCheck.getByRole('row', { name: /Maya Okafor/ })).toContainText('$6,800');
  await expect(toCheck.getByRole('row', { name: /Maya Okafor/ })).toContainText('Priya Raman');
  await toCheck.getByRole('link', { name: 'Maya Okafor' }).click();
  await expect(page.getByRole('heading', { level: 2, name: 'Maya Okafor' })).toBeVisible();
  // The record opens on what to do now: one link to the quote, on the "Request" tab.
  await page.getByRole('link', { name: 'Open the quote' }).click();
  await expect(page.getByRole('tab', { name: 'Request' })).toHaveAttribute('aria-selected', 'true');
  const check = page.getByRole('group', { name: /^The check of quote \d+$/ });
  await check.getByRole('button', { name: 'Checked: send it' }).dblclick();
  await seeStatus(page, /^Quote sent/, 'Maya');
  await openFold(page, 'Quotes');
  await expect(page.getByRole('article', { name: /^Quote \d+: \$6,800$/ })).toContainText('Sent: this is the price now');
  await expect(page.getByRole('article', { name: /^Quote \d+: \$6,800$/ })).toContainText('Grace Liu');
  await expect(page.getByRole('group', { name: /^The check of quote \d+$/ })).toHaveCount(0);
  await signOut(page);

  // Now Maya has her price.
  await tryAs(page, /^Maya, a customer/);
  await expect(page.getByRole('heading', { name: 'Your price', exact: true })).toBeVisible();
  await expect(page.getByRole('table', { name: 'Your price, for each smart device' }).getByRole('row', { name: /^Total/ })).toContainText('$6,800');
  await signOut(page);

  expect(problems).toEqual([]);
});

test('Product and Services keeps the two guides, and answers what Sales asks', async ({ page }) => {
  const problems = problemsOf(page);
  await startTheDemoAt('photos-received');

  // Something isn't in the price guide: Priya asks, and never guesses.
  await tryAs(page, /^Sales specialist/);
  await page.getByRole('link', { name: 'Price guide' }).click();
  await expect(page.getByRole('row', { name: /^Hub/ })).toContainText('$200');
  await page.getByRole('link', { name: 'Customers waiting' }).click();
  await openTheRecord(page, 'Maya Okafor');
  await salesPart(page).getByRole('button', { name: 'Ask Product and Services' }).click();
  const ask = page.getByRole('form', { name: 'Ask Product and Services' });
  await ask.getByRole('textbox', { name: 'Your question' }).fill('Do we sell a smart plug for a 240-volt dryer outlet?');
  await ask.getByRole('button', { name: 'Send the question' }).click();
  await expect(salesPart(page).getByRole('status')).toHaveText(
    'Your question is with Product and Services. The quote waits for their answer.',
  );
  await openTab(page, 'Request');
  await expect(page.getByRole('heading', { name: 'Questions to Product and Services' })).toBeVisible();
  await openFold(page, 'Questions to Product and Services');
  await expect(page.getByText('Do we sell a smart plug for a 240-volt dryer outlet?').first()).toBeVisible();
  await signOut(page);

  expect(problems).toEqual([]);
});
