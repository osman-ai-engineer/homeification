import { expect, test, type Page } from '@playwright/test';
import { moveToTheNextWorkingDay, signInAsAdmin, signOut, startTheDemoAt, startTheDemoOver, tryAs } from './demo';
import { openEmail, openFold, openTab } from './journey';

// Steps 8 and 9 of Maya's journey: tickets, refunds and "Are you happy with your home?". From
// "Finished": Maya writes under Help, a customer support specialist answers, and only Maya says it
// works. A $50 refund is approved at once, and a $150 one waits for the manager; an accounting
// associate pays both. After her 30 days of free help we ask the one question, and the CEO reads
// her answer.

test.afterAll(startTheDemoOver);

const MAYAS_TICKET = "The living room light goes off while I'm reading.";
const SAMS_ANSWER =
  "Hi Maya. Your sensor looks for movement, and when you read, you hardly move. So it thinks the room is empty. In the app, open Living room, then Sensor, and change 10 minutes to 30. If that doesn't help, write back, and I'll call you.";
const MAYAS_ANSWER = "Yes. I don't walk around at night anymore.";

/** Everything the browser complains about, except the refusals this journey causes on purpose. */
function problemsOf(page: Page): string[] {
  const problems: string[] = [];
  page.on('console', (message) => {
    if (message.type() === 'error' && !message.text().includes('status of 400')) problems.push(message.text());
  });
  page.on('pageerror', (error) => problems.push(error.message));
  return problems;
}

async function fitsTheScreen(page: Page) {
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true);
}

test('from "Finished": a ticket, two refunds, a lesson, and "Are you happy with your home?"', async ({ page, browser }) => {
  test.setTimeout(300_000);
  const problems = problemsOf(page);
  // Thursday, January 28, 9:30 pm: Maya signed her list. The clock moves to the next working day.
  await startTheDemoAt('finished');
  await moveToTheNextWorkingDay();

  // Maya opens Help on her phone, and writes one sentence.
  const hers = await browser.newContext({ viewport: { width: 390, height: 844 } });
  const mayasPage = await hers.newPage();
  const herProblems = problemsOf(mayasPage);
  await tryAs(mayasPage, /^Maya, a customer/);
  // Her page opens on "Your home". Nobody asks her yet whether she is happy. Help is its own tab.
  await expect(mayasPage.getByRole('tab', { name: 'Your home' })).toHaveAttribute('aria-selected', 'true');
  await expect(mayasPage.getByRole('region', { name: 'Are you happy with your home?' })).toHaveCount(0);
  await openTab(mayasPage, 'Help');
  const help = mayasPage.getByRole('region', { name: 'Help', exact: true });
  await expect(help).toContainText('Free help until');
  await expect(help).toContainText('February 27, 2027');
  const ask = help.getByRole('form', { name: 'Ask for help' });
  await ask.getByRole('button', { name: 'Send', exact: true }).click();
  await expect(ask.getByRole('alert')).toContainText('Please write what you need help with.');
  await ask.getByRole('button', { name: 'Load sample data' }).click();
  await ask.getByRole('button', { name: 'Send', exact: true }).click();
  await expect(help.getByRole('status')).toContainText('Thank you, Maya. A team member will answer you on the next working day.');
  const hersListed = help.getByRole('table', { name: 'Your questions, and our answers' });
  await expect(hersListed.getByRole('row')).toHaveCount(2);
  await expect(hersListed).toContainText(MAYAS_TICKET);
  await expect(hersListed).toContainText('New');
  await fitsTheScreen(mayasPage);

  // A customer support specialist finds it on "Tickets", takes it, and answers.
  await tryAs(page, /^Customer support specialist/);
  await expect(page.getByRole('heading', { level: 2, name: 'Tickets' })).toBeVisible();
  const waiting = page.getByRole('table', { name: 'Tickets waiting for us' });
  await expect(waiting).toContainText(MAYAS_TICKET);
  await expect(waiting).toContainText('Nobody yet');
  await waiting.getByRole('link', { name: /Open the ticket of Maya Okafor/ }).click();
  await expect(page.getByRole('heading', { level: 2, name: 'Maya Okafor' })).toBeVisible();
  // The rest of her record is beside it: which sensor is in which room, and what was fixed.
  const beside = page.getByRole('complementary', { name: "The rest of Maya's record" });
  await beside.getByText('What is in the home, and where').click();
  await expect(beside.getByRole('table', { name: 'What is in the home, room by room' })).toContainText('Living room');
  await expect(beside.getByRole('table', { name: 'What is in the home, room by room' })).toContainText('Sensors that turn off the lights');
  await expect(beside.getByRole('list', { name: 'Fixes' })).toContainText('Fixed');
  await expect(page.getByRole('form', { name: 'Answer this ticket' })).toHaveCount(0);
  await page.getByRole('button', { name: 'Take this ticket' }).click();
  await expect(page.getByRole('status')).toContainText('You have this ticket now.');
  const answer = page.getByRole('form', { name: 'Answer this ticket' });
  await answer.getByRole('button', { name: 'Send my answer' }).click();
  await expect(answer.getByRole('alert')).toContainText('Write your answer.');
  await answer.getByRole('textbox', { name: /Your answer/ }).fill(SAMS_ANSWER);
  await answer.getByRole('button', { name: 'Send my answer' }).click();
  await expect(page.getByRole('status')).toContainText('Maya got an email that we answered. The ticket waits for Maya now.');
  const statuses = page.getByRole('table', { name: 'Every status of this ticket' });
  await expect(statuses.getByRole('row', { name: /^New/ })).toContainText('Nobody yet');
  await expect(statuses.getByRole('row', { name: /^Answered/ })).toContainText('Sam Carter');
  await expect(statuses.getByRole('row', { name: /^Answered/ })).toContainText('Maya');

  // A $50 refund is within the $100 for one customer: approved at once.
  let refund = page.getByRole('form', { name: 'Give money back' });
  await expect(refund).toContainText('Maya has had $0 so far, so up to $100 is approved at once.');
  await refund.getByRole('textbox', { name: /Amount in dollars/ }).fill('50');
  await refund.getByRole('textbox', { name: /Why/ }).fill('The sensor was set up for someone who moves, and she lost an evening.');
  await refund.getByRole('button', { name: 'Ask for this refund' }).click();
  await expect(page.getByRole('status')).toContainText('You approved $50. Finance pays it, and Maya got an email.');
  // $150 more would be $200 in all: it waits for the customer support manager.
  refund = page.getByRole('form', { name: 'Give money back' });
  await expect(refund).toContainText('Maya has had $50 so far, so up to $50 is approved at once.');
  await refund.getByRole('textbox', { name: /Amount in dollars/ }).fill('150');
  await refund.getByRole('textbox', { name: /Why/ }).fill('Two more evenings without light.');
  await refund.getByRole('button', { name: 'Ask for this refund' }).click();
  await expect(page.getByRole('status')).toContainText('$150 is more than you may approve alone for Maya');
  const asked = page.getByRole('list', { name: 'Refunds from this ticket' });
  await expect(asked.getByRole('listitem')).toHaveCount(2);
  await expect(asked).toContainText('$50 approved by Sam Carter alone, within the $100 for one customer');
  await expect(asked).toContainText('Waits for the customer support manager');
  await signOut(page);

  // Maya reads the answer, and says it works: only she can.
  await mayasPage.reload();
  const email = (await openEmail(mayasPage, 'We answered you')).first();
  await email.getByRole('link', { name: 'Read our message, and answer' }).click();
  await expect(mayasPage.getByRole('heading', { level: 1, name: 'Your question, and our answers' })).toBeVisible();
  await expect(mayasPage.getByRole('list', { name: 'Messages' })).toContainText('change 10 minutes to 30');
  await expect(mayasPage.getByText('We answered. Did it solve it? Only you can say so.')).toBeVisible();
  await fitsTheScreen(mayasPage);
  await mayasPage.getByRole('button', { name: 'Load sample data' }).click();
  await mayasPage.getByRole('button', { name: 'This solved it' }).click();
  await expect(mayasPage.getByRole('status')).toContainText("Thank you, Maya. We're glad it's solved.");
  await expect(mayasPage.getByRole('list', { name: 'Messages' })).toContainText('It works. Thank you.');
  await expect(mayasPage.getByRole('button', { name: 'This solved it' })).toHaveCount(0);

  // The customer support manager decides the $150, and never one they asked for themselves.
  await tryAs(page, /^Customer support manager/);
  await page.getByRole('link', { name: 'Refunds to decide' }).click();
  const toDecide = page.getByRole('article', { name: 'Refund for Maya Okafor' });
  await expect(toDecide).toContainText('Two more evenings without light.');
  await expect(toDecide.getByRole('link', { name: /^Ticket \d+$/ })).toBeVisible();
  const decide = toDecide.getByRole('form', { name: 'Decide the refund for Maya Okafor' });
  await decide.getByRole('radio', { name: 'Approve an amount' }).check();
  await decide.getByRole('textbox', { name: /Amount in dollars/ }).fill('150');
  await decide.getByRole('textbox', { name: /Your reason/ }).fill('Three evenings without light in the living room.');
  await decide.getByRole('button', { name: 'Save my decision' }).click();
  await expect(page.getByRole('status')).toContainText('You approved $150 for Maya Okafor.');
  await signOut(page);

  // An accounting associate pays both.
  await tryAs(page, /^Accounting associate/);
  const toPay = page.getByRole('table', { name: 'Refunds to pay' });
  await expect(toPay.getByRole('row')).toHaveCount(3);
  await toPay.getByRole('button', { name: 'Pay the refund of $50 to Maya Okafor' }).click();
  await expect(toPay.getByRole('row')).toHaveCount(2);
  await page.getByRole('table', { name: 'Refunds to pay' }).getByRole('button', { name: 'Pay the refund of $150 to Maya Okafor' }).click();
  const paid = page.getByRole('table', { name: 'Refunds paid' });
  await expect(paid.getByRole('row')).toHaveCount(3);
  await expect(paid).toContainText('$50');
  await expect(paid).toContainText('$150');
  await signOut(page);

  // The specialist tells Operations and Product and Services what happened.
  await tryAs(page, /^Customer support specialist/);
  await page.getByRole('table', { name: 'Tickets that are solved or closed' }).getByRole('link', { name: /Open the ticket of Maya Okafor/ }).click();
  await expect(page.getByRole('table', { name: 'Every status of this ticket' }).getByRole('row', { name: /^Solved/ })).toContainText('Nobody');
  await expect(page.getByRole('form', { name: 'Answer this ticket' })).toHaveCount(0);
  const lesson = page.getByRole('form', { name: 'Tell Operations and Product and Services what happened' });
  await lesson.getByRole('textbox', { name: 'What happened' }).fill('A customer read in her living room, and the light went off every ten minutes.');
  await lesson.getByRole('textbox', { name: /What we do from now on/ }).fill('From now on, Dana asks every customer: "Where do you sit still?" Those rooms get 30 minutes from the first day.');
  await lesson.getByRole('button', { name: 'Tell Operations and Product and Services what happened' }).click();
  await expect(page.getByRole('status')).toContainText('Operations and Product and Services can read it now, on "What we learned".');
  // Her record has the ticket, with its statuses, the messages and both refunds.
  await page.getByRole('link', { name: "Open Maya's whole record" }).click();
  await openTab(page, 'Help');
  await expect(page.getByRole('heading', { name: /^Ticket \d+: / })).toBeVisible();
  await openFold(page, /^Ticket \d+: /);
  const onRecord = page.getByRole('tabpanel');
  await expect(onRecord.getByRole('row', { name: /^Solved/ })).toBeVisible();
  await expect(onRecord.getByRole('list', { name: 'Refunds from this ticket' }).getByRole('listitem')).toHaveCount(2);
  await expect(onRecord.getByRole('list', { name: 'Messages' })).toContainText('It works. Thank you.');
  await signOut(page);

  await tryAs(page, /^Installation specialist/);
  await page.getByRole('link', { name: 'What we learned' }).click();
  const learned = page.getByRole('article', { name: /^What we learned on/ });
  await expect(learned).toContainText('Where do you sit still?');
  await expect(learned).not.toContainText('Maya');
  await learned.getByRole('button', { name: 'We took this up' }).click();
  await expect(page.getByRole('list', { name: 'Who took it up' })).toContainText('Operations');
  await signOut(page);

  // Maya takes the Plus package, and the email about it is in her list without loading the page again.
  await mayasPage.getByRole('link', { name: 'Back to your page' }).click();
  await openTab(mayasPage, 'Emails');
  const plusEmails = mayasPage.locator('details.fold').filter({ hasText: 'You have the Plus package' });
  await expect(mayasPage.getByRole('heading', { name: 'Emails from us' })).toBeVisible();
  await expect(plusEmails).toHaveCount(0);
  await openTab(mayasPage, 'Support package');
  const herPackage = mayasPage.getByRole('region', { name: 'Your support package' });
  await herPackage.getByRole('button', { name: 'Take Plus and pay $12' }).click();
  await expect(herPackage).toContainText('You have');
  await expect(plusEmails).toHaveCount(1);
  await herPackage.getByRole('button', { name: 'Stop my package' }).click();
  await herPackage.getByRole('button', { name: 'Yes, stop it' }).click();
  await expect(herPackage.getByRole('button', { name: 'Take Plus and pay $12' })).toBeVisible();
  await fitsTheScreen(mayasPage);

  // Her 30 days of free help end on Saturday, February 27. On the next working day we ask.
  // The question comes first on "Your home", above her request.
  await openTab(mayasPage, 'Your home');
  const question = mayasPage.getByRole('region', { name: 'Are you happy with your home?' });
  for (let day = 0; day < 30; day++) {
    await moveToTheNextWorkingDay();
    await mayasPage.reload();
    await expect(mayasPage.getByRole('heading', { level: 2, name: 'I want to automate my home' })).toBeVisible();
    // The question comes with the same answer as the Help part, after the request itself.
    await expect(mayasPage.getByRole('tab', { name: 'Help', exact: true })).toBeVisible();
    if ((await question.count()) > 0) break;
  }
  await expect(question).toContainText('Your 30 days of free help ended on February 27, 2027.');
  expect(await question.evaluate((card) => card.getBoundingClientRect().top + window.scrollY)).toBeLessThan(
    await mayasPage.getByRole('heading', { level: 2, name: 'I want to automate my home' }).evaluate((h) => h.getBoundingClientRect().top + window.scrollY),
  );
  await expect(await openEmail(mayasPage, 'Are you happy with your home?')).toHaveCount(1);
  // The free help is over, and she has no package: a question shows the articles and the packages.
  await openTab(mayasPage, 'Help');
  await expect(help.getByRole('form', { name: 'Ask for help' }).getByRole('note')).toContainText('Your 30 days of free help ended on February 27, 2027');
  await openTab(mayasPage, 'Your home');
  await question.getByRole('button', { name: 'Send my answer' }).click();
  await expect(question.getByRole('alert')).toContainText('Choose yes or no.');
  await question.getByRole('button', { name: 'Load sample data' }).click();
  await question.getByRole('button', { name: 'Send my answer' }).click();
  await expect(question.getByRole('status')).toContainText(`You answered Yes`);
  await expect(question.getByRole('status')).toContainText(MAYAS_ANSWER);
  await fitsTheScreen(mayasPage);

  // The chief executive officer reads it on "What customers say".
  await tryAs(page, /^Chief executive officer/);
  await page.getByRole('link', { name: 'What customers say' }).click();
  await expect(page.getByRole('heading', { level: 2, name: 'What customers say' })).toBeVisible();
  const thisWeek = page.getByRole('list', { name: "This week's answers" });
  await expect(thisWeek).toContainText(`Maya: "${MAYAS_ANSWER}"`);
  await expect(thisWeek).toContainText('From the first request to the signed list: 16 days.');
  await expect(thisWeek.getByRole('link')).toHaveCount(0);

  expect(problems).toEqual([]);
  expect(herProblems).toEqual([]);
  await hers.close();
});

test('the three states of steps 8 and 9 show the journey as it is told', async ({ page }) => {
  test.setTimeout(120_000);
  const problems = problemsOf(page);

  // Tuesday, February 9, 8:40 pm: Maya wrote under Help.
  await startTheDemoAt('needs-help');
  await tryAs(page, /^Customer support specialist/);
  const waiting = page.getByRole('table', { name: 'Tickets waiting for us' });
  await expect(waiting.getByRole('row')).toHaveCount(2);
  await expect(waiting).toContainText(`${MAYAS_TICKET}Tue, Feb 9, 8:40 pmNewNobody yetCustomer Service`);
  await signOut(page);

  // Wednesday: Sam answered at 9:05 am, word for word, and Maya said "It works. Thank you." at 9:00 pm.
  await startTheDemoAt('ticket-solved');
  await tryAs(page, /^Customer support specialist/);
  await page.getByRole('table', { name: 'Tickets that are solved or closed' }).getByRole('link', { name: /Open the ticket of Maya Okafor/ }).click();
  const rows = page.getByRole('table', { name: 'Every status of this ticket' }).getByRole('row');
  await expect(rows).toHaveCount(4);
  await expect(rows.nth(1)).toContainText('NewTue, Feb 9, 8:40 pmNobody yetCustomer Service');
  await expect(rows.nth(2)).toContainText('AnsweredWed, Feb 10, 9:05 amSam Carter, Customer support specialistMaya');
  await expect(rows.nth(3)).toContainText('SolvedWed, Feb 10, 9:00 pmSam Carter, Customer support specialistNobody');
  await expect(page.getByRole('list', { name: 'Messages' })).toContainText(SAMS_ANSWER);
  await expect(page.getByRole('list', { name: 'Messages' })).toContainText('It works. Thank you.');
  await expect(page.getByText('Where do you sit still?', { exact: false })).toBeVisible();
  await signOut(page);
  await tryAs(page, /^Maya, a customer/);
  await openTab(page, 'Help');
  await expect(page.getByRole('table', { name: 'Your questions, and our answers' })).toContainText('Solved');
  await signOut(page);

  // Monday, March 1: we asked, and Maya answered that night.
  await startTheDemoAt('no-more-rounds');
  await tryAs(page, /^Maya, a customer/);
  await expect(page.getByRole('region', { name: 'Are you happy with your home?' }).getByRole('status')).toContainText(`You answered Yes on Mon, Mar 1, 10:00 pm: "${MAYAS_ANSWER}"`);
  await signOut(page);
  await tryAs(page, /^Customer experience specialist/);
  await page.getByRole('link', { name: 'What customers say' }).click();
  await expect(page.getByRole('list', { name: "This week's answers" })).toContainText(MAYAS_ANSWER);
  await page.getByRole('link', { name: 'Help articles' }).click();
  await expect(page.getByRole('button', { name: 'Add an article' })).toBeVisible();

  expect(problems).toEqual([]);
});

test('one click moves the company to the end of the free help, and another to the end of the warranty', async ({ page }) => {
  test.setTimeout(180_000);
  const problems = problemsOf(page);
  // Thursday, January 28, 9:30 pm: Maya signed her list. Her free help ends on Saturday, February 27.
  await startTheDemoAt('finished');
  await tryAs(page, /^Cyber security specialist/);
  await page.getByRole('link', { name: 'Demo controls' }).click();
  await expect(page.getByRole('button', { name: 'Move to the end of the warranty: Monday, January 31, 2028' })).toBeVisible();

  // The button names the day it goes to. A double click goes there once, and never past it.
  await page.getByRole('button', { name: 'Move to the end of the free help: Monday, March 1' }).dblclick();
  await expect(page.getByText(/^The company moved to the end of the free help\. It is now Monday, March 1, 2027/)).toBeVisible({ timeout: 30_000 });
  await expect(page.getByRole('button', { name: /^Move to the end of the free help/ })).toHaveCount(0);
  await signOut(page);

  // The days in between happened, and on the day we arrived we asked Maya the one question.
  await tryAs(page, /^Maya, a customer/);
  await expect(page.getByRole('region', { name: 'Are you happy with your home?' })).toBeVisible();
  await expect(await openEmail(page, 'Are you happy with your home?')).toHaveCount(1);
  await openTab(page, 'Help');
  await expect(page.getByRole('region', { name: 'Help', exact: true })).toContainText('Under warranty');
  await signOut(page);

  // A whole year of working days: the page says it is moving, and then where it is.
  await tryAs(page, /^Cyber security specialist/);
  await page.getByRole('link', { name: 'Demo controls' }).click();
  await page.getByRole('button', { name: 'Move to the end of the warranty: Monday, January 31, 2028' }).click();
  await expect(page.getByText('The company is moving there, one working day at a time. A whole year takes a little while.')).toBeVisible();
  await expect(page.getByText(/^The company moved to the end of the warranty\. It is now Monday, January 31, 2028/)).toBeVisible({ timeout: 120_000 });
  await expect(page.getByRole('button', { name: /^Move to the end of/ })).toHaveCount(0);
  await expect(page.getByRole('button', { name: 'Move to the next working day' })).toBeEnabled();
  await signOut(page);

  // Her warranty ended on Friday, January 28, 2028: a repair is now a new quote.
  await tryAs(page, /^Maya, a customer/);
  await openTab(page, 'Help');
  await expect(page.getByRole('region', { name: 'Help', exact: true })).toContainText('Warranty until');
  await expect(page.getByRole('region', { name: 'Help', exact: true })).toContainText('January 28, 2028 Over');

  expect(problems).toEqual([]);
});

test('a question from the contact form is answered by email, and shows nothing about any customer', async ({ page, browser }) => {
  test.setTimeout(120_000);
  const problems = problemsOf(page);
  await startTheDemoAt('finished');

  // Someone asks about a customer's home on the public contact form.
  const theirs = await browser.newContext({ viewport: { width: 390, height: 844 } });
  const asker = await theirs.newPage();
  await asker.goto('/contact');
  await asker.getByRole('textbox', { name: 'Your name' }).fill('Jordan Lee');
  await asker.getByRole('textbox', { name: 'Email address' }).fill('jordan.lee@example.com');
  await asker.getByRole('textbox', { name: 'Your question' }).fill('My neighbor at 123 Example Street has your lights. Which sensors does she have?');
  await asker.getByRole('button', { name: 'Send', exact: true }).click();
  await expect(asker.getByRole('heading', { name: 'Your question is with us' })).toBeVisible();

  await tryAs(page, /^Customer support specialist/);
  await page.getByRole('link', { name: 'Questions' }).click();
  await page.getByRole('link', { name: /Open the question of Jordan Lee/ }).click();
  await expect(page.getByText("If they ask about a customer's home, we tell them nothing", { exact: false })).toBeVisible();
  await expect(page.getByRole('complementary', { name: 'Who is asking' })).toContainText("We don't know who is asking");
  await expect(page.getByRole('link', { name: /record/ })).toHaveCount(0);
  await expect(page.getByRole('form', { name: 'Give money back' })).toHaveCount(0);
  await page.getByRole('button', { name: 'Take this ticket' }).click();
  const answer = page.getByRole('form', { name: 'Answer this ticket' });
  await answer.getByRole('textbox', { name: /Your answer/ }).fill("We can't tell you anything about anyone's home. If you'd like the same for your own home, our chatbot is on the home page.");
  await answer.getByRole('button', { name: 'Send my answer' }).click();
  await expect(page.getByRole('status')).toContainText('The ticket waits for Jordan now.');
  await signOut(page);

  // Our email has the link to the question's own page. "Emails sent" stands in for the asker's mailbox.
  await signInAsAdmin(page);
  await page.getByRole('link', { name: 'Emails sent' }).click();
  const email = (await openEmail(page, 'Our answer to your question', 'page')).first();
  await expect(email).toContainText('To jordan.lee@example.com');
  const link = await email.getByRole('link', { name: "Open your question's page" }).getAttribute('href');
  expect(link).toMatch(/^\/contact\/question#.{20,}$/);

  // The asker opens it without signing in: the question and our answer, and nothing about any home.
  const askerProblems = problemsOf(asker);
  await asker.goto(link!);
  await expect(asker.getByRole('heading', { level: 1, name: 'Your question, and our answers' })).toBeVisible();
  const messages = asker.getByRole('list', { name: 'Messages' });
  await expect(messages.getByRole('listitem')).toHaveCount(2);
  await expect(messages).toContainText("We can't tell you anything about anyone's home.");
  await expect(asker.getByRole('main')).not.toContainText('Maya');
  await expect(asker.getByRole('main')).not.toContainText('Sensors that turn off the lights');
  await fitsTheScreen(asker);
  await asker.getByRole('button', { name: 'This solved it' }).click();
  await expect(asker.getByRole('status')).toContainText("Thank you, Jordan. We're glad it's solved.");
  // Without the secret part, the page opens nothing.
  await asker.goto('/contact/question');
  await expect(asker.getByRole('alert')).toContainText("This link doesn't work. Please use the one in our email.");

  expect(problems).toEqual([]);
  expect(askerProblems.filter((problem) => !problem.includes('status of 404'))).toEqual([]);
  await theirs.close();
});
