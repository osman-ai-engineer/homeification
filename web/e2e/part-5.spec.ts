import { expect, test, type Page } from '@playwright/test';
import { moveToTheNextWorkingDay, signOut, startTheDemoAt, startTheDemoOver, tryAs } from './demo';
import { openEmail, openFold, openTab, openTheLineOf, seeStatus } from './journey';

// Step 6 of Maya's journey: the project, the order and the installation. From "Signed and paid" to
// "Testing": Elena takes the project, Omar orders, Amara pays the supplier, everything arrives, the
// team is chosen, Maya is told who is coming, and Dana installs one smart device at a time on her phone.

test.afterAll(startTheDemoOver);

/** Everything the browser complains about. Nothing in this journey is refused, so nothing is left out. */
function problemsOf(page: Page): string[] {
  const problems: string[] = [];
  page.on('console', (message) => {
    if (message.type() === 'error') problems.push(message.text());
  });
  page.on('pageerror', (error) => problems.push(error.message));
  return problems;
}

async function moveTo(dayOfJanuary: number, from: number) {
  // Each move goes to the next working day. Saturdays and Sundays are skipped.
  for (let day = from; day < dayOfJanuary; ) {
    await moveToTheNextWorkingDay();
    day += new Date(Date.UTC(2027, 0, day)).getUTCDay() === 5 ? 3 : 1;
  }
}

test('from "Signed and paid" to "Testing": the project, the order, the team and the installation', async ({ page, browser }) => {
  test.setTimeout(240_000);
  const problems = problemsOf(page);
  // Friday, January 15, 9:20 pm: Maya has signed and paid, and picked Tuesday, January 26.
  await startTheDemoAt('signed-and-paid');

  // The project specialist takes Maya's project, and orders the smart devices: the order goes to Supply Chain.
  await tryAs(page, /^Project specialist/);
  await page.getByRole('button', { name: 'Take the project of Maya Okafor' }).click();
  await expect(page.getByRole('heading', { level: 2, name: 'Maya Okafor' })).toBeVisible();
  await expect(page).toHaveURL(/\/portal\/projects\/projects\/\d+$/);
  await expect(page.getByRole('table', { name: 'The plan' }).getByRole('row', { name: /The order/ })).toContainText('Not asked for yet');
  await page.getByRole('button', { name: 'Order smart devices' }).click();
  await expect(page.getByRole('status')).toContainText('The order went to Supply Chain. It is on their "Orders" page now.');
  await expect(page.getByText('Wait for Supply Chain to place the order')).toBeVisible();
  await page.getByRole('link', { name: 'My projects' }).click();
  await expect(page.getByRole('table', { name: 'Projects you run' }).getByRole('row', { name: /Maya Okafor/ })).toContainText('Signed and paid');
  await signOut(page);

  // The supply chain specialist places it: the quote's lines, and a switch cover for each sensor room.
  await tryAs(page, /^Supply chain specialist/);
  await expect(page.getByRole('heading', { level: 2, name: 'Orders' })).toBeVisible();
  const lines = page.getByRole('table', { name: 'The order for Maya Okafor' }).getByRole('row');
  await expect(lines).toHaveText([
    /Smart device\s*How many/,
    /Smart plugs, inside\s*20$/,
    /Smart plugs, outside \(weatherproof\)\s*2$/,
    /Smart bulbs\s*40$/,
    /Sensors that turn off the lights\s*12$/,
    /Switch covers with a button\s*12$/,
    /Hub\s*1$/,
  ]);
  const toPlace = page.getByRole('form', { name: 'Place the order for Maya Okafor' });
  await toPlace.getByRole('textbox', { name: /The supplier's bill, in dollars/ }).fill('1400');
  await toPlace.getByRole('button', { name: 'Place the order' }).click();
  await expect(page.getByRole('status')).toContainText('The order for Maya Okafor is placed. The request is "Ordered", and the bill of $1,400 is with Finance.');
  await expect(page.getByRole('form', { name: 'What arrived for Maya Okafor' })).toBeVisible();
  await signOut(page);

  // Finance pays the supplier.
  await tryAs(page, /^Accounting associate/);
  await page.getByRole('link', { name: 'Supplier bills' }).click();
  const bill = page.getByRole('table', { name: 'Supplier bills to pay' }).getByRole('row', { name: /Maya Okafor/ });
  await expect(bill).toContainText('$1,400');
  await bill.getByRole('button', { name: "Pay the supplier $1,400 for Maya Okafor's order" }).click();
  await expect(page.getByRole('status')).toContainText("You paid the supplier $1,400 for Maya Okafor's order.");
  await expect(page.getByRole('table', { name: 'Supplier bills paid' }).getByRole('row', { name: /Maya Okafor/ })).toContainText('Amara Nwosu');
  await signOut(page);

  // The smart devices arrive, all but the hub: nothing is ready to install with a smart device missing.
  await tryAs(page, /^Supply chain specialist/);
  let arrived = page.getByRole('form', { name: 'What arrived for Maya Okafor' });
  await arrived.getByRole('button', { name: 'Load sample data' }).click();
  await arrived.getByRole('textbox', { name: 'How many of "Hub" arrived, of 1' }).fill('0');
  await arrived.getByRole('button', { name: 'Save what arrived' }).click();
  await expect(page.getByRole('status')).toContainText('Saved. The order for Maya Okafor still waits for smart devices.');
  await expect(page.getByText('No order has arrived yet.')).toBeVisible();
  // Then the hub comes too.
  arrived = page.getByRole('form', { name: 'What arrived for Maya Okafor' });
  await arrived.getByRole('textbox', { name: 'How many of "Hub" arrived, of 1' }).fill('1');
  await arrived.getByRole('button', { name: 'Save what arrived' }).click();
  await expect(page.getByRole('status')).toContainText('Everything for Maya Okafor has arrived. The request is "Smart devices arrived"');
  await expect(page.getByRole('table', { name: 'Orders that arrived' }).getByRole('row', { name: /Maya Okafor/ })).toContainText('87');
  await signOut(page);

  // The project specialist schedules the installation: it goes to the installation manager. She chooses no team.
  await tryAs(page, /^Project specialist/);
  await page.getByRole('link', { name: 'My projects' }).click();
  await page.getByRole('table', { name: 'Projects you run' }).getByRole('link', { name: 'Maya Okafor' }).click();
  await expect(page.getByText('Schedule the installation', { exact: true }).first()).toBeVisible();
  await expect(page.getByRole('form', { name: 'The team for Maya Okafor' })).toHaveCount(0);
  await page.getByRole('button', { name: 'Schedule the installation' }).click();
  await expect(page.getByRole('status')).toContainText('The installation went to the installation manager, who chooses the team.');
  await expect(page.getByText('Wait for the installation manager to choose the team')).toBeVisible();
  await expect(page.getByRole('button', { name: 'Schedule the installation' })).toHaveCount(0);
  await signOut(page);

  // The installation manager sees who is free and how full their week is, and chooses Dana and one more.
  await tryAs(page, /^Installation manager/);
  await page.getByRole('link', { name: 'Installations to schedule' }).click();
  await expect(page.getByRole('heading', { level: 3, name: 'Maya Okafor, Tuesday, January 26' })).toBeVisible();
  await expect(page.getByText(/Elena Petrova, the project specialist, scheduled it on/)).toBeVisible();
  const team = page.getByRole('form', { name: 'The team for Maya Okafor' });
  await team.getByRole('combobox', { name: 'Installation specialist' }).selectOption({ label: 'Dana Brooks, North crew (leads it) · no other home that week' });
  await team.getByRole('combobox', { name: 'One more installer' }).selectOption({ label: 'Birch Dunmore, North crew · no other home that week' });
  await team.getByRole('button', { name: 'Choose this team' }).click();
  await expect(page.getByRole('status')).toContainText('The team for Maya Okafor on Tuesday, January 26 is chosen. The request is "Ready to install".');
  await expect(page.getByText('No installation waits for its team.')).toBeVisible();
  // It is on the calendar, where the manager can change who goes.
  await page.getByRole('link', { name: 'Calendar' }).click();
  const tuesday = page.getByRole('region', { name: 'Tuesday, January 26' });
  await expect(tuesday).toContainText('Installation: Maya Okafor');
  await expect(tuesday).toContainText('Who goes: Dana Brooks (installation specialist), Birch Dunmore (installer)');
  await expect(tuesday.getByRole('button', { name: 'Change who goes to Maya' })).toBeVisible();
  await expect(page.getByRole('form', { name: 'Enter a day away' })).toBeVisible();
  await signOut(page);

  // The project specialist sees the team, and the email that goes out the day before.
  await tryAs(page, /^Project specialist/);
  await page.getByRole('link', { name: 'My projects' }).click();
  await page.getByRole('table', { name: 'Projects you run' }).getByRole('link', { name: 'Maya Okafor' }).click();
  await expect(page.getByRole('table', { name: 'The plan' }).getByRole('row', { name: /The team/ })).toContainText('Dana Brooks and Birch Dunmore');
  await expect(page.getByText('"Dana and one more team member will be with you tomorrow, between 9 and 9:30 am."')).toBeVisible();
  await expect(page.getByText('Goes out on Monday, January 25, by itself')).toBeVisible();
  await signOut(page);

  // Friday: too early for the email. Monday is the working day before.
  await moveTo(22, 15);
  await tryAs(page, /^Maya, a customer/);
  await expect(page.getByText('Everything has arrived', { exact: false }).first()).toBeVisible();
  await openTab(page, 'Emails');
  await expect(page.getByRole('heading', { name: 'Emails from us' })).toBeVisible();
  await expect(page.getByRole('heading', { name: "We'll be with you tomorrow" })).toHaveCount(0);
  await signOut(page);
  await moveTo(25, 22);
  await tryAs(page, /^Maya, a customer/);
  const email = await openEmail(page, "We'll be with you tomorrow");
  await expect(email).toHaveCount(1);
  await expect(email).toContainText('Hi Maya. Dana and one more team member will be with you tomorrow, between 9 and 9:30 am.');
  await expect(email.getByRole('img', { name: 'A drawing of Dana Brooks' })).toBeVisible();
  await openTab(page, 'Your home');
  await expect(page.getByText('On Tuesday, January 26, between 9 and 9:30 am, these two come to your home.')).toBeVisible();
  await signOut(page);

  // Tuesday, January 26: Dana is in Maya's home, with her phone.
  await moveTo(26, 25);
  await page.setViewportSize({ width: 390, height: 844 });
  await tryAs(page, /^Installation specialist/);
  await page.getByRole('link', { name: 'Jobs', exact: true }).click();
  await page.getByRole('link', { name: 'Open the job at Maya Okafor' }).click();
  await expect(page.getByRole('note', { name: 'What we never do' })).toContainText('We never ask the customer for their password.');
  await page.getByRole('button', { name: 'We are in the home: start the installation' }).click();
  await expect(page.getByText('Installing', { exact: true })).toBeVisible();

  // The hub first.
  await page.getByRole('form', { name: 'Start with the hub' }).getByRole('button', { name: 'The hub is installed here' }).click();
  await expect(page.getByRole('status')).toContainText('The hub is marked. Now go from room to room.');

  // Maya forgot the hallway: one more sensor, as an extra. Dana offers it, and Maya says yes in writing.
  await page.getByText('Maya forgot something: offer an extra').click();
  const offer = page.getByRole('form', { name: 'Offer an extra' });
  await offer.getByRole('combobox', { name: 'Smart device' }).selectOption({ label: 'Sensors that turn off the lights, $50 a room' });
  await expect(offer.getByRole('status')).toContainText('This costs $50: 1 x Sensors that turn off the lights.');
  await offer.getByRole('button', { name: 'Offer this extra' }).click();
  await expect(page.getByRole('status').first()).toContainText('Offered. It is added only if Maya says yes in writing on their own page.');
  await expect(page.getByRole('button', { name: 'Finish the installation' })).toBeDisabled();

  const hers = await browser.newContext();
  const mayasPage = await hers.newPage();
  const herProblems = problemsOf(mayasPage);
  await tryAs(mayasPage, /^Maya, a customer/);
  const extra = mayasPage.getByRole('form', { name: 'An extra: 1 x Sensors that turn off the lights' });
  await expect(extra).toContainText('$50');
  await extra.getByRole('radio', { name: 'Type my name to sign' }).check();
  await extra.getByRole('textbox', { name: /Your full name/ }).fill('Maya Okafor');
  await extra.getByRole('button', { name: 'Yes, add it for $50' }).click();
  await expect(mayasPage.getByText(/You said yes in writing/)).toBeVisible();
  await expect(mayasPage.getByText('Your last payment, after you have tested everything: $1,550.')).toBeVisible();

  // Dana looks again: 13 sensors and 13 switch covers are to install now.
  await page.reload();
  const bought = page.getByRole('table', { name: 'What the customer bought' });
  await expect(bought.getByRole('row', { name: /Sensors that turn off the lights/ })).toContainText('13');

  // Room by room, as the page suggests from Maya's list. Only the room to do now is open: the others are one line each.
  const rooms = page.locator('form[aria-label^="Mark smart devices in the "]').filter({ has: page.locator('input[type="checkbox"]') });
  await expect(page.getByRole('form', { name: /^Mark smart devices in the / }).filter({ has: page.getByRole('checkbox') })).toHaveCount(1);
  for (let left = await rooms.count(); left > 0; left = await rooms.count()) {
    const name = (await rooms.first().getAttribute('aria-label'))!.replace('Mark smart devices in the ', '');
    await openTheLineOf(rooms.first());
    await rooms.first().getByRole('button', { name: `Mark as installed in the ${name}` }).click();
    await expect(page.getByRole('status').first()).toContainText(`Marked in the ${name}.`);
    await expect(rooms).toHaveCount(left - 1);
  }

  // The extra sensor and its switch cover go in the living room.
  for (const [piece, controls] of [
    ['Sensors that turn off the lights', 'The hallway light'],
    ['Switch covers with a button', 'The hallway light, by hand'],
  ]) {
    const livingRoom = page.locator('form[aria-label="Mark smart devices in the Living room"]');
    await openTheLineOf(livingRoom);
    await livingRoom.getByText('Another smart device in this room').click();
    await livingRoom.getByRole('combobox', { name: 'Smart device' }).selectOption({ label: `${piece} (1 to go)` });
    await livingRoom.getByRole('textbox', { name: 'What it controls' }).fill(controls);
    await livingRoom.getByRole('button', { name: 'Mark as installed in the Living room' }).click();
    // The room is done again, so it is one line again. Opened, it lists the smart device.
    await expect(page.getByRole('status').first()).toContainText('Marked in the Living room.');
    await openTheLineOf(page.locator('[aria-label="Installed in the Living room"]'));
    await expect(page.getByRole('list', { name: 'Installed in the Living room' })).toContainText(controls);
  }
  await expect(page.getByText(/Every smart device is marked\./)).toBeVisible();

  // Nothing on the phone is wider than the screen.
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true);

  await page.getByRole('button', { name: 'Finish the installation' }).click();
  await expect(page.getByRole('heading', { level: 3, name: 'Maya is testing' })).toBeVisible();
  await expect(page.getByText('Testing', { exact: true })).toBeVisible();
  await signOut(page);

  // Maya sees her list of things to try this evening.
  await mayasPage.reload();
  const list = mayasPage.getByRole('region', { name: 'Try these this evening' });
  await expect(list).toBeVisible();
  expect(await list.getByRole('group').count()).toBeGreaterThan(2);
  await expect(mayasPage.getByText('Testing', { exact: true })).toBeVisible();
  await expect(await openEmail(mayasPage, 'Everything is installed. Try these this evening')).toHaveCount(1);
  await expect(await openEmail(mayasPage, "We'll be with you tomorrow")).toHaveCount(1);
  await hers.close();

  // The record tells the whole of step 6.
  await page.setViewportSize({ width: 1280, height: 800 });
  await tryAs(page, /^Project specialist/);
  await page.getByRole('link', { name: 'My projects' }).click();
  await page.getByRole('table', { name: 'Projects you run' }).getByRole('link', { name: 'Maya Okafor' }).click();
  await page.getByRole('link', { name: "Open Maya's record" }).click();
  await seeStatus(page, /^Ordered/, 'Elena Petrova, Project specialist');
  await seeStatus(page, /^Ordered/, 'The supplier');
  await seeStatus(page, /^Smart devices arrived/);
  await seeStatus(page, /^Ready to install/, 'The day Maya picked');
  await seeStatus(page, /^Installing/, 'Dana Brooks, Installation specialist');
  await seeStatus(page, /^Testing/, 'Maya');
  await openTab(page, 'Installation');
  await openFold(page, 'Extras, and smart devices taken out');
  await expect(page.getByRole('list', { name: 'Extras, and smart devices taken out' })).toContainText('Maya said yes in writing');
  await expect(page.getByText('The last payment, after testing: $1,550.')).toBeVisible();
  await openFold(page, 'Installed smart devices, room by room');
  const pieces = page.getByRole('table', { name: 'Installed smart devices, room by room' });
  await expect(pieces.getByRole('row', { name: /Living room Hub/ })).toContainText('Every smart device in the home');

  expect(problems).toEqual([]);
  expect(herProblems).toEqual([]);
});

test('one click moves the company to the installation day, and the job can start', async ({ page }) => {
  const problems = problemsOf(page);
  // Thursday, January 21: everything has arrived, and the installation is on Tuesday, January 26.
  await startTheDemoAt('ready-to-install');

  // The cyber security specialist's button of the sign-in page opens the admin's portal.
  await tryAs(page, /^Cyber security specialist/);
  await expect(page).toHaveURL(/\/portal\/security$/);
  await page.getByRole('link', { name: 'Demo controls' }).click();
  await expect(page.getByRole('button', { name: 'Move to the next working day' })).toBeVisible();

  // The button names the day it goes to. A double click goes there once, and never past it.
  await page.getByRole('button', { name: 'Move to the installation day: Tuesday, January 26' }).dblclick();
  await expect(page.getByText(/^The company moved to the installation day\. It is now Tuesday, January 26, 2027/)).toBeVisible();
  await expect(page.getByText(/^Tuesday, January 26, 2027/)).toBeVisible();
  // No other installation is planned, so the button makes way for one line that says so.
  await expect(page.getByText('No installation is planned after today.')).toBeVisible();
  await expect(page.getByRole('button', { name: /^Move to the installation day/ })).toHaveCount(0);
  await signOut(page);

  // The days in between happened: on Monday, Maya was told who is coming.
  await tryAs(page, /^Maya, a customer/);
  await expect(await openEmail(page, "We'll be with you tomorrow")).toHaveCount(1);
  await signOut(page);

  // It is the day: the installation specialist starts the job.
  await tryAs(page, /^Installation specialist/);
  await page.getByRole('link', { name: 'Jobs', exact: true }).click();
  await page.getByRole('link', { name: 'Open the job at Maya Okafor' }).click();
  await page.getByRole('button', { name: 'We are in the home: start the installation' }).click();
  await expect(page.getByText('Installing', { exact: true })).toBeVisible();

  expect(problems).toEqual([]);
});
