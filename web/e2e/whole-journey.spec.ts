import { expect, test } from '@playwright/test';
import { moveToTheNextWorkingDay, signOut, startTheDemoOver, tryAs } from './demo';
import {
  answerTheList,
  askAsMaya,
  everyProblemOf,
  moveToJanuary,
  openTheRecord,
  salesPart,
  statusRow,
  seeStatus,
  openEmail,
  openFold,
  openTab,
  openTheLineOf,
} from './journey';

// Maya's whole journey in one walk, steps 0 to 9, from a brand-new company and only through the
// pages: she asks, Sales calls and sends her price, she signs and pays, the smart devices are ordered and
// installed, she tests and pays the rest, gets help once, and says she is happy. Nothing is
// refused on the way, so any error in the console, any failed request and any answer of 400 or
// above fails the walk. The part specs test each step's "what if"s.

const MAYAS_TICKET = "The living room light goes off while I'm reading.";
const SAMS_ANSWER =
  'Hi Maya. Your sensor looks for movement, and when you read, you hardly move. In the app, open Living room, then Sensor, and change 10 minutes to 30.';
const MAYAS_ANSWER = "Yes. I don't walk around at night anymore.";

test.beforeEach(startTheDemoOver);
test.afterAll(startTheDemoOver);

test("Maya's whole journey, from the chatbot to \"Yes. I don't walk around at night anymore.\"", async ({ page }) => {
  test.setTimeout(600_000);
  const problems = everyProblemOf(page);

  // ------------------------------------------------------------------ steps 0 to 2: she asks
  // Tuesday, January 12, in the evening. Nobody has asked for anything yet.
  await tryAs(page, /^Sales specialist/);
  await expect(page.getByText('Nobody is waiting for Sales and Marketing right now.')).toBeVisible();
  await signOut(page);

  await askAsMaya(page);
  await tryAs(page, /^Maya, a customer/);
  await expect(page.getByRole('heading', { level: 2, name: 'I want to automate my home' })).toBeVisible();
  await expect(page.getByText('New', { exact: true })).toBeVisible();
  await signOut(page);

  // ------------------------------------------------------------------ step 3: the first call
  // Wednesday. A sales specialist takes her row, calls, and writes down what she wants.
  await moveToTheNextWorkingDay();
  await tryAs(page, /^Sales specialist/);
  const waiting = page.getByRole('table', { name: 'Customers waiting for Sales and Marketing' });
  await expect(waiting.getByRole('row', { name: /Maya Okafor/ })).toContainText('First call');
  await openTheRecord(page, 'Maya Okafor');
  await seeStatus(page, /^New/, 'Sales and Marketing');
  await salesPart(page).getByRole('button', { name: 'Take this customer' }).click();
  await expect(salesPart(page).getByRole('status')).toHaveText("You have Maya's request now.");
  await salesPart(page).getByRole('button', { name: 'Maya answered: write down what they want' }).click();
  const requirements = page.getByRole('form', { name: "Maya's requirements" });
  await requirements.getByRole('button', { name: 'Load sample data' }).click();
  await expect(requirements.getByLabel(/What is your street address/)).toHaveValue('123 Example Street, 17011');
  await requirements.getByRole('button', { name: 'Read it back to Maya' }).click();
  await page.getByRole('checkbox', { name: 'Maya said: "Yes."' }).check();
  await page.getByRole('button', { name: 'Confirm the requirements' }).click();
  await expect(salesPart(page).getByRole('status')).toHaveText("Maya's requirements are confirmed. Next: email the private link.");
  await seeStatus(page, /^Requirements confirmed/, 'Sales and Marketing');
  await salesPart(page).getByRole('button', { name: 'Email the private link' }).click();
  await expect(salesPart(page).getByRole('status')).toHaveText('Emailed. The request now waits for Maya.');
  await seeStatus(page, /^Waiting for photos/, 'Maya');
  await signOut(page);

  // ------------------------------------------------------------------ step 4: the home check and the price
  // Maya counts her outlets and lights, and sends three photos.
  await tryAs(page, /^Maya, a customer/);
  await expect(page.getByText('Waiting for photos', { exact: true })).toBeVisible();
  await expect(page.getByRole('heading', { name: 'What we wrote down on our call' })).toBeVisible();
  const herList = page.getByRole('form', { name: 'Your list and photos' });
  await herList.getByRole('button', { name: 'Load sample data' }).click();
  await expect(herList.getByText(/50 outlets/)).toBeVisible();
  // "Load sample data" also attaches her three photos, each in the row of its room.
  await expect(herList.getByRole('list', { name: 'Kitchen: photos' }).getByRole('img')).toHaveCount(1);
  await expect(herList.getByRole('list', { name: 'Storage room: photos' }).getByRole('img')).toHaveCount(1);
  await expect(herList.getByRole('list', { name: 'Living room: photos' }).getByRole('img')).toHaveCount(1);
  await herList.getByRole('button', { name: 'Send my list and photos' }).click();
  await expect(page.getByText('Photos received', { exact: true })).toBeVisible();
  await signOut(page);

  // The sales specialist goes through them, and sends the price: $3,000.
  await tryAs(page, /^Sales specialist/);
  await expect(waiting.getByRole('row', { name: /Maya Okafor/ })).toContainText('Go through the list and photos');
  await openTheRecord(page, 'Maya Okafor');
  await openTab(page, 'Request');
  await openFold(page, "Maya's photos");
  await expect(page.getByRole('list', { name: "Maya's photos" }).getByRole('listitem')).toHaveCount(3);
  await openTab(page, 'Overview');
  await salesPart(page).getByRole('button', { name: 'Mark outlets for an electrician' }).click();
  const electrician = page.getByRole('form', { name: 'Outlets for an electrician first' });
  await electrician.getByRole('textbox', { name: 'Storage room: outlets for an electrician' }).fill('2');
  await electrician.getByRole('combobox', { name: 'Storage room: why' }).selectOption('only two holes');
  await electrician.getByRole('button', { name: 'Save the outlets for an electrician' }).click();
  await expect(salesPart(page).getByRole('status')).toHaveText('Saved the outlets for an electrician.');
  await salesPart(page).getByRole('button', { name: 'The list and photos are complete' }).click();
  await expect(salesPart(page).getByRole('status')).toHaveText("Saved: Maya's list and photos are complete. Next: the quote.");
  await salesPart(page).getByRole('button', { name: 'Write the quote' }).click();
  const quote = page.getByRole('form', { name: 'The quote for Maya' });
  await expect(quote.getByRole('textbox', { name: 'Smart plugs, inside: how many' })).toHaveValue('20');
  await expect(quote.getByRole('textbox', { name: 'Smart bulbs: how many' })).toHaveValue('40');
  await quote.getByRole('checkbox', { name: 'Is everything Maya asked for in it?' }).check();
  await quote.getByRole('checkbox', { name: "Do the numbers match Maya's list?" }).check();
  await quote.getByRole('checkbox', { name: "Does each plug and bulb fit what is in Maya's photos?" }).check();
  await quote.getByRole('button', { name: 'Send this price: $3,000' }).click();
  await expect(salesPart(page).getByRole('status')).toHaveText('The quote of $3,000 is sent. Maya sees it on their own page.');
  await seeStatus(page, /^Quote sent/, 'Maya');
  await signOut(page);

  // ------------------------------------------------------------------ step 5: yes, a day, a signature, $1,500
  await tryAs(page, /^Maya, a customer/);
  await expect(page.getByText('Quote sent', { exact: true })).toBeVisible();
  await expect(page.getByRole('table', { name: 'Your price, for each smart device' }).getByRole('row', { name: /^Total/ })).toContainText('$3,000');
  await page.getByRole('button', { name: 'Yes, go ahead' }).click();
  const yes = page.getByRole('form', { name: 'Yes, go ahead' });
  await yes.getByRole('radio', { name: 'Tuesday, January 26' }).check();
  await expect(yes.getByRole('region', { name: 'Your agreement' })).toContainText('$3,000');
  await yes.getByRole('checkbox', { name: 'I read the agreement, and I agree to it' }).check();
  await yes.getByRole('radio', { name: 'Type my name to sign' }).check();
  await yes.getByRole('textbox', { name: /Your full name/ }).fill('Maya Okafor');
  await yes.getByRole('button', { name: 'Sign and pay $1,500' }).click();
  await expect(page.getByText('Signed and paid', { exact: true })).toBeVisible();
  await expect(page.getByText('Your day').locator('xpath=following-sibling::dd')).toHaveText('Tuesday, January 26');
  await expect(page.getByText('You paid', { exact: true }).locator('xpath=following-sibling::dd')).toHaveText('$1,500');
  await page.getByRole('link', { name: 'Read and print your agreement' }).click();
  await expect(page.getByText(/Signed by Maya Okafor on .*, by typing their name\./)).toBeVisible();
  await page.getByRole('link', { name: 'Back to your page' }).click();
  // Her page has loaded again before she signs out: a request still on its way would be answered "Sign in first."
  await expect(page.getByText('Signed and paid', { exact: true })).toBeVisible();
  await signOut(page);

  // ------------------------------------------------------------------ step 6: the project, the order, the installation
  // The project specialist takes the project, and orders the smart devices: the order goes to Supply Chain.
  await tryAs(page, /^Project specialist/);
  const fresh = page.getByRole('table', { name: 'New projects' }).getByRole('row', { name: /Maya Okafor/ });
  await expect(fresh).toContainText('Tuesday, January 26');
  await expect(fresh).toContainText('$1,500');
  await page.getByRole('button', { name: 'Take the project of Maya Okafor' }).click();
  await expect(page.getByRole('heading', { level: 2, name: 'Maya Okafor' })).toBeVisible();
  await page.getByRole('button', { name: 'Order smart devices' }).click();
  await expect(page.getByRole('status')).toContainText('The order went to Supply Chain.');
  await signOut(page);

  // The supply chain specialist places it.
  await tryAs(page, /^Supply chain specialist/);
  const toPlace = page.getByRole('form', { name: 'Place the order for Maya Okafor' });
  await toPlace.getByRole('textbox', { name: /The supplier's bill, in dollars/ }).fill('1400');
  await toPlace.getByRole('button', { name: 'Place the order' }).click();
  await expect(page.getByRole('status')).toContainText('The order for Maya Okafor is placed. The request is "Ordered", and the bill of $1,400 is with Finance.');
  await signOut(page);

  // An accounting associate pays the supplier.
  await tryAs(page, /^Accounting associate/);
  await page.getByRole('link', { name: 'Supplier bills' }).click();
  await page.getByRole('button', { name: "Pay the supplier $1,400 for Maya Okafor's order" }).click();
  await expect(page.getByRole('status')).toContainText("You paid the supplier $1,400 for Maya Okafor's order.");
  await signOut(page);

  // Everything arrives.
  await tryAs(page, /^Supply chain specialist/);
  const arrived = page.getByRole('form', { name: 'What arrived for Maya Okafor' });
  await arrived.getByRole('button', { name: 'Load sample data' }).click();
  await arrived.getByRole('button', { name: 'Save what arrived' }).click();
  await expect(page.getByRole('status')).toContainText('Everything for Maya Okafor has arrived. The request is "Smart devices arrived"');
  await expect(page.getByRole('table', { name: 'Orders that arrived' }).getByRole('row', { name: /Maya Okafor/ })).toContainText('87');
  await signOut(page);

  // The project specialist schedules the installation: it goes to the installation manager.
  await tryAs(page, /^Project specialist/);
  await page.getByRole('link', { name: 'My projects' }).click();
  await page.getByRole('table', { name: 'Projects you run' }).getByRole('link', { name: 'Maya Okafor' }).click();
  await page.getByRole('button', { name: 'Schedule the installation' }).click();
  await expect(page.getByRole('status')).toContainText('The installation went to the installation manager, who chooses the team.');
  await signOut(page);

  // The installation manager chooses the team: an installation specialist, and one more.
  await tryAs(page, /^Installation manager/);
  await page.getByRole('link', { name: 'Installations to schedule' }).click();
  const team = page.getByRole('form', { name: 'The team for Maya Okafor' });
  await team.getByRole('combobox', { name: 'Installation specialist' }).selectOption({ label: 'Dana Brooks, North crew (leads it) · no other home that week' });
  await team.getByRole('combobox', { name: 'One more installer' }).selectOption({ label: 'Birch Dunmore, North crew · no other home that week' });
  await team.getByRole('button', { name: 'Choose this team' }).click();
  await expect(page.getByRole('status')).toContainText('The team for Maya Okafor on Tuesday, January 26 is chosen. The request is "Ready to install".');
  await expect(page.getByText('No installation waits for its team.')).toBeVisible();
  await signOut(page);

  // Monday, January 25: Maya is told who is coming.
  await moveToJanuary(25, 13);
  await tryAs(page, /^Maya, a customer/);
  await expect(page.getByText('Ready to install', { exact: true })).toBeVisible();
  await expect(await openEmail(page, "We'll be with you tomorrow")).toHaveCount(1);
  await signOut(page);

  // Tuesday, January 26: the installation specialist installs, room by room.
  await moveToJanuary(26, 25);
  await tryAs(page, /^Installation specialist/);
  await page.getByRole('link', { name: 'Jobs', exact: true }).click();
  await page.getByRole('link', { name: 'Open the job at Maya Okafor' }).click();
  await page.getByRole('button', { name: 'We are in the home: start the installation' }).click();
  await expect(page.getByText('Installing', { exact: true })).toBeVisible();
  await page.getByRole('form', { name: 'Start with the hub' }).getByRole('button', { name: 'The hub is installed here' }).click();
  await expect(page.getByRole('status')).toContainText('The hub is marked. Now go from room to room.');
  // Only the room to do now is open: the others are one line each.
  const rooms = page.locator('form[aria-label^="Mark smart devices in the "]').filter({ has: page.locator('input[type="checkbox"]') });
  await expect(page.getByRole('form', { name: /^Mark smart devices in the / }).filter({ has: page.getByRole('checkbox') })).toHaveCount(1);
  for (let left = await rooms.count(); left > 0; left = await rooms.count()) {
    const name = (await rooms.first().getAttribute('aria-label'))!.replace('Mark smart devices in the ', '');
    await openTheLineOf(rooms.first());
    await rooms.first().getByRole('button', { name: `Mark as installed in the ${name}` }).click();
    await expect(page.getByRole('status').first()).toContainText(`Marked in the ${name}.`);
    await expect(rooms).toHaveCount(left - 1);
  }
  await expect(page.getByText(/Every smart device is marked\./)).toBeVisible();
  await page.getByRole('button', { name: 'Finish the installation' }).click();
  await expect(page.getByRole('heading', { level: 3, name: 'Maya is testing' })).toBeVisible();
  await expect(page.getByText('Testing', { exact: true })).toBeVisible();
  await signOut(page);

  // ------------------------------------------------------------------ step 7: she tests, signs and pays the rest
  await tryAs(page, /^Maya, a customer/);
  await expect(page.getByText('Testing', { exact: true })).toBeVisible();
  // Nobody asks her to pay before every answer is Yes.
  await expect(page.getByRole('form', { name: 'Sign your list and pay' })).toHaveCount(0);
  await answerTheList(page, 'Try these this evening', null);
  const sign = page.getByRole('form', { name: 'Sign your list and pay' });
  await sign.getByRole('radio', { name: 'Type my name to sign' }).check();
  await sign.getByRole('textbox').fill('Maya Okafor');
  await sign.getByRole('button', { name: 'Sign and pay $1,500' }).click();
  const finished = page.getByRole('region', { name: 'Your home is finished' });
  await expect(finished).toBeVisible();
  await expect(page.getByText('Finished', { exact: true })).toBeVisible();
  await expect(finished).toContainText('$1,500, paid');
  // Signed on January 26: 30 days of free help, and a 12-month warranty.
  await expect(finished).toContainText('February 25, 2027');
  await expect(finished).toContainText('January 26, 2028');
  await finished.getByRole('link', { name: 'Read and print your signed list' }).click();
  await expect(page.getByRole('region', { name: 'The list you signed' })).toContainText('Signed by Maya Okafor on Tuesday, January 26, 2027');
  await page.getByRole('link', { name: 'Open your receipt' }).click();
  const receipt = page.getByRole('table', { name: 'What you paid' });
  await expect(receipt.getByRole('row', { name: /First payment/ })).toContainText('$1,500');
  await expect(receipt.getByRole('row', { name: /Last payment/ })).toContainText('$1,500');
  await expect(receipt.getByRole('row', { name: /You paid/ }).last()).toContainText('$3,000');
  await page.goto('/portal/customer');
  await expect(finished).toBeVisible();
  await signOut(page);

  // The project specialist closes the project.
  await tryAs(page, /^Project specialist/);
  await page.getByRole('link', { name: 'My projects' }).click();
  await page.getByRole('table', { name: 'Projects to close' }).getByRole('link', { name: 'Maya Okafor' }).click();
  await page.getByRole('button', { name: 'Close the project' }).click();
  await expect(page.getByRole('status')).toContainText('The project is closed. Maya is with Customer Service now.');
  await signOut(page);

  // Finance has both payments: $3,000 in all, and nothing is open.
  await tryAs(page, /^Accounting associate/);
  await expect(page.getByText('No last payment is open.')).toBeVisible();
  await expect(page.getByRole('table', { name: 'Payments', exact: true }).getByRole('row', { name: /Maya Okafor/ })).toHaveCount(2);
  await page.getByRole('table', { name: 'Last payments that are paid' }).getByRole('link', { name: 'Maya Okafor' }).click();
  await openTab(page, 'Money');
  await expect(page.getByRole('table', { name: 'Payments of this request' }).getByRole('row', { name: /Paid in all/ })).toContainText('$3,000');
  await seeStatus(page, /^Finished/, 'Customer Service');
  await signOut(page);

  // ------------------------------------------------------------------ step 8: a ticket
  // The next working day, Maya writes one sentence under Help.
  await moveToTheNextWorkingDay();
  await tryAs(page, /^Maya, a customer/);
  await expect(page.getByRole('heading', { level: 2, name: 'I want to automate my home' })).toBeVisible();
  await expect(page.getByRole('region', { name: 'Are you happy with your home?' })).toHaveCount(0);
  await openTab(page, 'Help');
  const help = page.getByRole('region', { name: 'Help', exact: true });
  await expect(help).toContainText('Free help until');
  const ask = help.getByRole('form', { name: 'Ask for help' });
  await ask.getByRole('button', { name: 'Load sample data' }).click();
  await ask.getByRole('button', { name: 'Send', exact: true }).click();
  await expect(help.getByRole('status')).toContainText('Thank you, Maya. A team member will answer you on the next working day.');
  await expect(help.getByRole('table', { name: 'Your questions, and our answers' })).toContainText(MAYAS_TICKET);
  await signOut(page);

  // A customer support specialist takes it, and answers.
  await moveToTheNextWorkingDay();
  await tryAs(page, /^Customer support specialist/);
  const tickets = page.getByRole('table', { name: 'Tickets waiting for us' });
  await expect(tickets).toContainText(MAYAS_TICKET);
  await tickets.getByRole('link', { name: /Open the ticket of Maya Okafor/ }).click();
  await page.getByRole('button', { name: 'Take this ticket' }).click();
  await expect(page.getByRole('status')).toContainText('You have this ticket now.');
  const answer = page.getByRole('form', { name: 'Answer this ticket' });
  await answer.getByRole('textbox', { name: /Your answer/ }).fill(SAMS_ANSWER);
  await answer.getByRole('button', { name: 'Send my answer' }).click();
  await expect(page.getByRole('status')).toContainText('Maya got an email that we answered. The ticket waits for Maya now.');
  await expect(page.getByRole('table', { name: 'Every status of this ticket' }).getByRole('row', { name: /^Answered/ })).toContainText('Sam Carter');
  await signOut(page);

  // Only Maya says that it is solved.
  await tryAs(page, /^Maya, a customer/);
  await (await openEmail(page, 'We answered you')).first().getByRole('link', { name: 'Read our message, and answer' }).click();
  await expect(page.getByRole('list', { name: 'Messages' })).toContainText('change 10 minutes to 30');
  await page.getByRole('button', { name: 'Load sample data' }).click();
  await page.getByRole('button', { name: 'This solved it' }).click();
  await expect(page.getByRole('status')).toContainText("Thank you, Maya. We're glad it's solved.");
  await page.getByRole('link', { name: 'Back to your page' }).click();
  await openTab(page, 'Help');
  await expect(page.getByRole('table', { name: 'Your questions, and our answers' })).toContainText('Solved');
  await openTab(page, 'Your home');

  // ------------------------------------------------------------------ step 9: "Are you happy with your home?"
  // Her 30 days of free help end on Thursday, February 25. On the next working day we ask, once.
  const question = page.getByRole('region', { name: 'Are you happy with your home?' });
  let days = 0;
  for (; days < 30; days++) {
    await moveToTheNextWorkingDay();
    await page.reload();
    await expect(page.getByRole('heading', { level: 2, name: 'I want to automate my home' })).toBeVisible();
    // The question comes with the same answer as the Help part, after the request itself.
    await expect(page.getByRole('tab', { name: 'Help', exact: true })).toBeVisible();
    if ((await question.count()) > 0) break;
  }
  // From Thursday, January 28 to Friday, February 26 is 21 working days.
  expect(days + 1).toBe(21);
  await expect(question).toContainText('Your 30 days of free help ended on February 25, 2027.');
  await expect(await openEmail(page, 'Are you happy with your home?')).toHaveCount(1);
  await openTab(page, 'Your home');
  await question.getByRole('button', { name: 'Load sample data' }).click();
  await question.getByRole('button', { name: 'Send my answer' }).click();
  await expect(question.getByRole('status')).toContainText('You answered Yes');
  await expect(question.getByRole('status')).toContainText(MAYAS_ANSWER);
  await signOut(page);

  // The chief executive officer reads it on "What customers say".
  await tryAs(page, /^Chief executive officer/);
  await page.getByRole('link', { name: 'What customers say' }).click();
  const thisWeek = page.getByRole('list', { name: "This week's answers" });
  await expect(thisWeek).toContainText(`Maya: "${MAYAS_ANSWER}"`);
  await expect(thisWeek).toContainText('From the first request to the signed list: 14 days.');
  await signOut(page);

  // The customer's record tells the whole journey, status by status.
  await tryAs(page, /^Customer support specialist/);
  await page.getByRole('link', { name: 'Customers', exact: true }).click();
  await page.getByRole('table', { name: 'Customers' }).getByRole('link', { name: 'Maya Okafor' }).first().click();
  await expect(page.getByRole('heading', { level: 2, name: 'Maya Okafor' })).toBeVisible();
  // A finished journey opens short: its statuses are one closed line under "History".
  await openTab(page, 'History');
  await expect(statusRow(page, /^New/).first()).toBeHidden();
  await openFold(page, 'Every status');
  for (const status of [/^New/, /^Requirements confirmed/, /^Waiting for photos/, /^Photos received/, /^Quote sent/,
    /^Signed and paid/, /^Ordered/, /^Smart devices arrived/, /^Ready to install/, /^Installing/, /^Testing/, /^Finished/]) {
    await expect(statusRow(page, status).first()).toBeVisible();
  }

  expect(problems).toEqual([]);
});
