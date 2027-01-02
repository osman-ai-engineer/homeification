import { expect, test, type Page } from '@playwright/test';
import { moveToTheNextWorkingDay, signOut, startTheDemoAt, startTheDemoOver, tryAs } from './demo';
import { openEmail, openFold, openTab, seeStatus } from './journey';

// Step 7 of Maya's journey: the test list, the fix and the last payment. From "Testing" to
// "Finished": Maya answers with one No, Dana calls, plans and does the fix, Maya answers Yes all
// the way down, signs and pays the last $1,500. Then Elena closes the project, and Finance sees
// both payments. And once more with a last payment that fails, and is paid later.

test.afterAll(startTheDemoOver);

/** Everything the browser complains about, except the refusals this journey causes on purpose. */
function problemsOf(page: Page): string[] {
  const problems: string[] = [];
  page.on('console', (message) => {
    if (message.type() === 'error' && !message.text().includes('status of 400')) problems.push(message.text());
  });
  page.on('pageerror', (error) => problems.push(error.message));
  return problems;
}

async function answerTheList(page: Page, title: string, no: RegExp | null, words = '') {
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

test('from "Testing" to "Finished": one No, the fix, every Yes, the signature and the last $1,500', async ({ page, browser }) => {
  test.setTimeout(240_000);
  const problems = problemsOf(page);
  // Tuesday, January 26, 3:00 pm: Dana has finished the installation, and Maya has her list.
  await startTheDemoAt('testing');

  const hers = await browser.newContext({ viewport: { width: 390, height: 844 } });
  const mayasPage = await hers.newPage();
  const herProblems = problemsOf(mayasPage);
  await tryAs(mayasPage, /^Maya, a customer/);
  await expect(mayasPage.getByRole('region', { name: 'Try these this evening' })).toBeVisible();
  // Nobody asks her to pay while she tests.
  await expect(mayasPage.getByRole('button', { name: /pay/i })).toHaveCount(0);
  // A No without her own words is not sent.
  const first = mayasPage.getByRole('region', { name: 'Try these this evening' });
  await first.getByRole('button', { name: 'Send my list' }).click();
  await expect(first.getByRole('alert')).toContainText('Choose Yes or No for every line.');
  await answerTheList(mayasPage, 'Try these this evening', /Lights off when nobody/, "Not in one of the kids' rooms.");
  const fixing = mayasPage.getByRole('region', { name: 'We come back and fix it' });
  await expect(fixing).toContainText("Not in one of the kids' rooms.");
  await expect(fixing).toContainText('Our installation specialist calls you, and you agree on a time together.');
  await expect(mayasPage.getByText('Something to fix', { exact: true })).toBeVisible();
  await expect(mayasPage.getByRole('button', { name: /pay/i })).toHaveCount(0);
  expect(await mayasPage.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true);

  // The installation specialist sees the No on "Jobs", calls Maya, and plans a time.
  await page.setViewportSize({ width: 390, height: 844 });
  await tryAs(page, /^Installation specialist/);
  await page.getByRole('link', { name: 'Jobs' }).click();
  const toFix = page.getByRole('list', { name: 'Something to fix' });
  await expect(toFix).toContainText('Call Maya, and plan the fix');
  await toFix.getByRole('link', { name: 'Open the job at Maya Okafor' }).click();
  await expect(page.getByRole('heading', { level: 3, name: 'Something to fix' })).toBeVisible();
  await expect(page.getByRole('table', { name: 'The test list, round by round' })).toContainText("Not in one of the kids' rooms.");
  const call = page.getByRole('form', { name: 'Save a call' });
  await call.getByRole('radio', { name: 'Yes' }).check();
  await call.getByRole('textbox', { name: 'What Maya said' }).fill('Only the curtain moves in that room. It is above the heater. Wednesday morning suits her.');
  await call.getByRole('button', { name: 'Save the call' }).click();
  await expect(page.getByRole('status')).toContainText('The call is saved on the record.');
  const plan = page.getByRole('form', { name: 'Plan the fix' });
  await plan.getByLabel('Day').fill('2027-01-27');
  await plan.getByLabel('Time').fill('09:30');
  await plan.getByRole('combobox', { name: 'Who goes' }).selectOption({ label: 'Dana Brooks' });
  await plan.getByRole('button', { name: 'Plan the fix' }).click();
  await expect(page.getByRole('status')).toContainText('The fix is planned. We emailed Maya the day and the time.');
  await expect(page.getByRole('list', { name: 'Fixes' })).toContainText('Dana Brooks goes back on Wednesday, January 27, at 9:30 am.');
  // The fix is for tomorrow: today it can't be marked as done.
  const early = page.getByRole('form', { name: 'What we did' });
  await early.getByRole('textbox', { name: /What did you do/ }).fill('Nothing yet.');
  await early.getByRole('radio', { name: 'We fixed it' }).check();
  await early.getByRole('button', { name: 'Save what we did' }).click();
  await expect(page.getByRole('alert').first()).toContainText('This fix is planned for Wednesday, January 27.');
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true);
  await signOut(page);

  // Maya reads when Dana comes back.
  await mayasPage.reload();
  await expect(mayasPage.getByRole('list', { name: 'When we come back' })).toContainText('Dana Brooks comes back on Wednesday, January 27, at 9:30 am.');
  await expect(await openEmail(mayasPage, 'We come back on Wednesday, January 27, at 9:30 am')).toHaveCount(1);
  await openTab(mayasPage, 'Your home');

  // Wednesday: Dana is back in the home, and moves the sensor. It costs nothing.
  await moveToTheNextWorkingDay();
  await tryAs(page, /^Installation specialist/);
  await page.getByRole('link', { name: 'Jobs' }).click();
  await expect(page.getByRole('list', { name: 'Something to fix' })).toContainText('Fix today, at 9:30 am');
  await page.getByRole('link', { name: 'Open the job at Maya Okafor' }).click();
  const did = page.getByRole('form', { name: 'What we did' });
  await did.getByRole('textbox', { name: /What did you do/ }).fill('The sensor saw the curtain moving in the warm air. I put the sensor on another wall');
  await did.getByRole('radio', { name: 'We fixed it' }).check();
  await did.getByRole('button', { name: 'Save what we did' }).click();
  await expect(page.getByRole('status')).toContainText('Saved. It cost Maya nothing.');
  await expect(page.getByRole('heading', { level: 3, name: 'Maya is testing' })).toBeVisible();
  await expect(page.getByRole('form', { name: 'What we did' })).toHaveCount(0);
  await signOut(page);

  // Maya tries the list again: Yes all the way down. Only now the page lets her sign and pay.
  await mayasPage.reload();
  const again = mayasPage.getByRole('region', { name: 'Try your list again' });
  await expect(again.getByRole('list', { name: 'What we fixed' })).toContainText('I put the sensor on another wall');
  await expect(mayasPage.getByRole('form', { name: 'Sign your list and pay' })).toHaveCount(0);
  await answerTheList(mayasPage, 'Try your list again', null);
  const sign = mayasPage.getByRole('form', { name: 'Sign your list and pay' });
  await expect(sign).toBeVisible();
  // Somebody else's name doesn't sign her list.
  await sign.getByRole('radio', { name: 'Type my name to sign' }).check();
  await sign.getByRole('textbox').fill('Jordan Lee');
  await sign.getByRole('button', { name: 'Sign and pay $1,500' }).click();
  await expect(sign.getByRole('alert')).toContainText('Type your own name to sign: Maya Okafor.');
  await sign.getByRole('textbox').fill('Maya Okafor');
  await sign.getByRole('button', { name: 'Sign and pay $1,500' }).dblclick();
  const finished = mayasPage.getByRole('region', { name: 'Your home is finished' });
  await expect(finished).toBeVisible();
  await expect(mayasPage.getByText('Finished', { exact: true })).toBeVisible();
  await expect(finished).toContainText('$1,500, paid');
  // Signed on January 27: 30 days of free help, and a 12-month warranty.
  await expect(finished).toContainText('February 26, 2027');
  await expect(finished).toContainText('January 27, 2028');
  await mayasPage.getByText('What is in your home, room by room').click();
  await expect(mayasPage.getByRole('table', { name: 'What is in your home, room by room' }).getByRole('row', { name: /Living room.*Hub/ })).toBeVisible();
  await mayasPage.reload();
  await expect(await openEmail(mayasPage, 'Your home is finished')).toHaveCount(1);
  await openTab(mayasPage, 'Your home');
  expect(await mayasPage.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true);
  // Her signed list, and a receipt with both payments, paid once each.
  await finished.getByRole('link', { name: 'Read and print your signed list' }).click();
  await expect(mayasPage.getByRole('region', { name: 'The list you signed' })).toContainText('Signed by Maya Okafor on Wednesday, January 27, 2027');
  await expect(mayasPage.getByRole('table', { name: 'Your list, with every answer' })).toContainText("Not in one of the kids' rooms.");
  await mayasPage.getByRole('link', { name: 'Open your receipt' }).click();
  const receipt = mayasPage.getByRole('table', { name: 'What you paid' });
  await expect(receipt.getByRole('row', { name: /Last payment/ })).toHaveCount(1);
  await expect(receipt.getByRole('row', { name: /You paid/ }).last()).toContainText('$3,000');
  await hers.close();

  // The project specialist closes the project.
  await page.setViewportSize({ width: 1280, height: 800 });
  await tryAs(page, /^Project specialist/);
  await page.getByRole('link', { name: 'My projects' }).click();
  await page.getByRole('table', { name: 'Projects to close' }).getByRole('link', { name: 'Maya Okafor' }).click();
  await page.getByRole('button', { name: 'Close the project' }).click();
  await expect(page.getByRole('status')).toContainText('The project is closed. Maya is with Customer Service now.');
  await expect(page.getByRole('button', { name: 'Close the project' })).toHaveCount(0);
  await page.getByRole('link', { name: 'My projects' }).click();
  await expect(page.getByRole('heading', { level: 2, name: 'My projects' })).toBeVisible();
  await expect(page.getByRole('link', { name: 'Maya Okafor' })).toHaveCount(0);
  await signOut(page);

  // Customer Service has Maya now, with what is in her home.
  await tryAs(page, /^Customer support specialist/);
  await page.getByRole('link', { name: 'Customers', exact: true }).click();
  const handed = page.getByRole('table', { name: 'Customers' }).getByRole('row', { name: /Maya Okafor/ });
  await expect(handed).toContainText('Free now');
  await expect(handed).toContainText('Under warranty');
  await expect(handed).toContainText('Paid');
  await signOut(page);

  // The accounting associate sees both payments, $3,000 in all, and nothing is open.
  await tryAs(page, /^Accounting associate/);
  await expect(page.getByText('No last payment is open.')).toBeVisible();
  await expect(page.getByRole('table', { name: 'Payments', exact: true }).getByRole('row', { name: /Maya Okafor/ })).toHaveCount(2);
  await page.getByRole('table', { name: 'Last payments that are paid' }).getByRole('link', { name: 'Maya Okafor' }).click();
  await openTab(page, 'Money');
  await expect(page.getByRole('table', { name: 'Payments of this request' }).getByRole('row', { name: /Paid in all/ })).toContainText('$3,000');
  await seeStatus(page, /^Something to fix/, 'Dana Brooks, Installation specialist');
  await seeStatus(page, /^Something to fix/, 'Operations');
  await seeStatus(page, /^Finished/, 'Customer Service');
  await seeStatus(page, /^Finished/, 'Nobody');
  // The finished steps are closed lines under "Installation".
  await openTab(page, 'Installation');
  await openFold(page, 'The test list');
  await expect(page.getByRole('table', { name: 'The test list, round by round' })).toContainText("Not in one of the kids' rooms.");
  await openFold(page, 'Fixes');
  await expect(page.getByRole('list', { name: 'Fixes' })).toContainText('I put the sensor on another wall');

  expect(problems).toEqual([]);
  expect(herProblems).toEqual([]);
});

test('a last payment that fails: the home is still finished, Finance waits for it, and Maya pays it later', async ({ page, browser }) => {
  test.setTimeout(180_000);
  // Thursday, January 28, 5:30 pm: Dana has done the fix, and Maya tries her list again.
  await startTheDemoAt('testing-again');

  const hers = await browser.newContext();
  const mayasPage = await hers.newPage();
  await tryAs(mayasPage, /^Maya, a customer/);
  await answerTheList(mayasPage, 'Try your list again', null);
  const sign = mayasPage.getByRole('form', { name: 'Sign your list and pay' });
  await sign.getByRole('radio', { name: 'Type my name to sign' }).check();
  await sign.getByRole('textbox').fill('Maya Okafor');
  await sign.getByRole('button', { name: 'Try a payment that fails' }).click();
  // The list is signed, and her help and her warranty go on.
  const finished = mayasPage.getByRole('region', { name: 'Your home is finished' });
  await expect(finished).toContainText('$1,500, still open');
  await expect(finished).toContainText('January 28, 2028');
  await expect(mayasPage.getByText('Finished', { exact: true })).toBeVisible();
  const open = mayasPage.getByRole('group', { name: 'Your last payment is open' });
  await expect(open).toContainText("Your payment didn't work, so $1,500 is still open.");

  // Finance sees the payment it is waiting for.
  await tryAs(page, /^Accounting associate/);
  const waiting = page.getByRole('list', { name: "Payments we're waiting for" });
  await expect(waiting).toContainText('Maya Okafor');
  await expect(waiting).toContainText('$1,500 open');
  await waiting.getByText('Save a call to Maya').click();
  const call = page.getByRole('form', { name: 'Save a call to Maya' });
  await call.getByRole('radio', { name: 'Yes' }).check();
  await call.getByRole('textbox', { name: 'What Maya said' }).fill('Her card was blocked. She pays this evening.');
  await call.getByRole('button', { name: 'Save the call' }).click();
  await expect(waiting).toContainText(/Our calls\s*1/);
  // It is not day 30: no way to pay in parts yet.
  await expect(waiting.getByText('Agree on a way to pay in parts')).toHaveCount(0);

  // Maya pays later, once, also with a double click.
  await open.getByRole('button', { name: 'Pay $1,500' }).dblclick();
  await expect(finished).toContainText('$1,500, paid');
  await expect(mayasPage.getByRole('group', { name: 'Your last payment is open' })).toHaveCount(0);
  await mayasPage.goto('/portal/customer');
  // Her installation is a finished step: one line, with the receipt inside.
  await openFold(mayasPage, 'Your installation');
  await mayasPage.getByRole('link', { name: 'Open your receipt' }).first().click();
  const receipt = mayasPage.getByRole('table', { name: 'What you paid' });
  await expect(receipt.getByRole('row', { name: /Last payment/ })).toHaveCount(1);
  await expect(receipt.getByRole('row', { name: /You paid/ }).last()).toContainText('$3,000');
  await hers.close();

  await page.reload();
  await expect(page.getByText('No last payment is open.')).toBeVisible();
  await expect(page.getByRole('table', { name: 'Last payments that are paid' }).getByRole('row', { name: /Maya Okafor/ })).toContainText('$1,500');
  // The payment that failed is kept, and is not counted.
  const payments = page.getByRole('table', { name: 'Payments', exact: true });
  await expect(payments.getByRole('row', { name: /Maya Okafor.*Last payment.*Failed/ })).toHaveCount(1);
  await expect(payments.getByRole('row', { name: /Maya Okafor.*Last payment.*Paid/ })).toHaveCount(1);
});
