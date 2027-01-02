import { expect, test, type Page } from '@playwright/test';
import { moveToTheNextWorkingDay, signOut, startTheDemoAt, startTheDemoOver, tryAs } from './demo';
import { openEmail, openFold, openTab, openTheRecord, seeStatus } from './journey';

// Step 5 of Maya's journey: she says "Yes, go ahead", picks a day, signs and pays the first half.
// Then Project Management has her request. And what happens if a payment fails, or she cancels.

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


/** Opens "Yes, go ahead" on Maya's page, and fills in everything except the signature. */
async function sayYes(page: Page) {
  await page.getByRole('button', { name: 'Yes, go ahead' }).click();
  const form = page.getByRole('form', { name: 'Yes, go ahead' });
  await form.getByRole('radio', { name: 'Tuesday, January 26' }).check();
  await expect(form.getByRole('region', { name: 'Your agreement' })).toContainText('$3,000');
  await form.getByRole('checkbox', { name: 'I read the agreement, and I agree to it' }).check();
  return form;
}

/** Draws a scribble in the place to sign, with the mouse. */
async function drawASignature(page: Page) {
  const pad = page.getByRole('img', { name: 'An empty place to draw your signature' });
  await pad.scrollIntoViewIfNeeded();
  const box = (await pad.boundingBox())!;
  await page.mouse.move(box.x + 30, box.y + box.height / 2);
  await page.mouse.down();
  await page.mouse.move(box.x + 90, box.y + 20, { steps: 5 });
  await page.mouse.move(box.x + 150, box.y + box.height - 20, { steps: 5 });
  await page.mouse.move(box.x + 230, box.y + 30, { steps: 5 });
  await page.mouse.up();
  await expect(page.getByRole('img', { name: 'Your drawn signature' })).toBeVisible();
}

test('Maya says "Yes, go ahead": Tuesday January 26, her signature and $1,500, and Project Management has it', async ({ page }) => {
  const problems = problemsOf(page);
  await startTheDemoAt('quote-sent');

  await tryAs(page, /^Maya, a customer/);
  await expect(page.getByText('Quote sent', { exact: true })).toBeVisible();
  const form = await sayYes(page);

  // The agreement starts with what she gets, what it costs, when she pays and how she can cancel.
  const agreement = form.getByRole('region', { name: 'Your agreement' });
  await expect(agreement).toContainText('What you get');
  await expect(agreement).toContainText('When you pay');
  await expect(agreement).toContainText('How you can cancel');
  await expect(agreement).toContainText('fictional');

  // Without a signature, nothing is signed.
  await form.getByRole('button', { name: 'Sign and pay $1,500' }).click();
  await expect(form.getByRole('alert')).toHaveText('Sign the agreement: draw your signature, or type your name.');

  await drawASignature(page);
  // Clicking twice signs and pays once.
  await form.getByRole('button', { name: 'Sign and pay $1,500' }).dblclick();

  await expect(page.getByText('Signed and paid', { exact: true })).toBeVisible();
  await expect(page.getByText('Thank you. You signed and paid, and your installation day is yours. Next, we order your smart devices.')).toBeVisible();
  await expect(page.getByText('Your day').locator('xpath=following-sibling::dd')).toHaveText('Tuesday, January 26');
  await expect(page.getByText('You paid', { exact: true }).locator('xpath=following-sibling::dd')).toHaveText('$1,500');
  await expect(page.getByRole('heading', { name: 'What happens next' })).toBeVisible();

  // The email, with the signed agreement and the receipt.
  await page.reload();
  await expect((await openEmail(page, "Thank you, Maya. We'll see you on January 26.")).first()).toBeVisible();
  await page.getByRole('link', { name: 'Your signed agreement' }).click();
  await expect(page.getByRole('heading', { level: 1, name: 'Your agreement' })).toBeVisible();
  const signed = page.getByRole('region', { name: 'The agreement you signed' });
  await expect(signed).toContainText('Tuesday, January 26');
  await expect(signed).toContainText('$3,000');
  const signature = signed.getByRole('img', { name: 'Your drawn signature' });
  await expect(signature).toBeVisible();
  expect(await signature.evaluate((img: HTMLImageElement) => img.naturalWidth)).toBeGreaterThan(0);
  await expect(signed.getByText(/Signed by Maya Okafor on Friday, January 15, 2027/)).toBeVisible();

  await page.getByRole('link', { name: 'Open your receipt' }).click();
  await expect(page.getByRole('heading', { level: 1, name: 'Your receipt' })).toBeVisible();
  await expect(page.getByRole('table', { name: 'What you paid' }).getByRole('row', { name: /First payment/ })).toContainText('$1,500');

  // The back button after paying shows her page as it is now: nothing can be paid twice.
  await page.goBack();
  await page.goBack();
  await openTab(page, 'Your home');
  await expect(page.getByRole('heading', { name: 'Your installation' })).toBeVisible();
  await expect(page.getByRole('button', { name: 'Yes, go ahead' })).toHaveCount(0);
  await signOut(page);

  // Project Management has the request now.
  await tryAs(page, /^Project specialist/);
  await expect(page.getByRole('heading', { level: 2, name: 'New projects' })).toBeVisible();
  const row = page.getByRole('table', { name: 'New projects' }).getByRole('row', { name: /Maya Okafor/ });
  await expect(row).toContainText('Tuesday, January 26');
  await expect(row).toContainText('$3,000');
  await expect(row).toContainText('$1,500');
  await openTheRecord(page, 'Maya Okafor');
  await seeStatus(page, /Signed and paid/, 'Project Management');
  const panel = page.getByRole('tabpanel');
  await expect(panel.getByText('Installation day', { exact: true }).locator('xpath=following-sibling::dd')).toContainText('Tuesday, January 26');
  // The agreement is one closed line under "Installation": its words are never on the page until someone asks.
  await openTab(page, 'Installation');
  await openFold(page, 'Signing and the day');
  await expect(panel.getByText('Installation day', { exact: true }).locator('xpath=following-sibling::dd')).toContainText('Booked');
  await expect(page.getByRole('img', { name: 'The signature Maya Okafor drew' })).toBeHidden();
  await page.getByText('Read the agreement Maya signed').click();
  await expect(page.getByRole('img', { name: 'The signature Maya Okafor drew' })).toBeVisible();
  await openTab(page, 'Money');
  await expect(page.getByRole('table', { name: 'Payments of this request' }).getByRole('row', { name: /First payment/ })).toContainText('Paid');

  expect(problems).toEqual([]);
});

test('a payment that fails signs nothing and keeps her day; she tries again, and it works', async ({ page }) => {
  const problems = problemsOf(page);
  await startTheDemoAt('quote-sent');

  await tryAs(page, /^Maya, a customer/);
  const form = await sayYes(page);
  // The keyboard way to sign.
  await form.getByRole('radio', { name: 'Type my name to sign' }).check();
  await form.getByRole('textbox', { name: /Your full name/ }).fill('Maya Okafor');
  await form.getByRole('button', { name: 'Try a payment that fails' }).click();
  await expect(form.getByRole('alert')).toContainText("The payment didn't work, so nothing is signed");
  await expect(page.getByText('Quote sent', { exact: true })).toBeVisible();

  // She comes back later: her day is kept, and nothing is signed.
  await page.reload();
  const again = page.getByRole('form', { name: 'Yes, go ahead' });
  await expect(again.getByText(/Your last payment didn't work, so nothing is signed or ordered yet\. We keep Tuesday, January 26 for\s+you until/)).toBeVisible();
  await expect(again.getByRole('radio', { name: 'Tuesday, January 26 (we keep it for you)' })).toBeChecked();
  await again.getByRole('checkbox', { name: 'I read the agreement, and I agree to it' }).check();
  await again.getByRole('radio', { name: 'Type my name to sign' }).check();
  await again.getByRole('textbox', { name: /Your full name/ }).fill('Maya Okafor');
  await again.getByRole('button', { name: 'Sign and pay $1,500' }).click();
  await expect(page.getByText('Signed and paid', { exact: true })).toBeVisible();

  await page.getByRole('link', { name: 'Read and print your agreement' }).click();
  await expect(page.getByText(/Signed by Maya Okafor on .*, by typing their name\./)).toBeVisible();
  await page.getByRole('link', { name: 'Back to your page' }).click();
  // Her page has loaded before she signs out: a request that is still on its way would be answered "Sign in first."
  await expect(page.getByText('Signed and paid', { exact: true })).toBeVisible();
  await signOut(page);

  // Finance sees both tries: the one that failed, and the one that worked.
  await tryAs(page, /^Accounting associate/);
  const payments = page.getByRole('table', { name: 'Payments', exact: true });
  await expect(payments.getByRole('row', { name: /First payment/ })).toHaveCount(2);
  await expect(payments.getByRole('row', { name: /First payment/ }).first()).toContainText('Paid');
  await expect(payments.getByRole('row', { name: /First payment/ }).last()).toContainText('Failed');

  expect(problems).toEqual([]);
});

test('Maya cancels in time: the policy approves her $1,500, and the accounting associate pays it', async ({ page }) => {
  const problems = problemsOf(page);
  await startTheDemoAt('signed-and-paid');

  await tryAs(page, /^Maya, a customer/);
  await expect(page.getByText('Signed and paid', { exact: true })).toBeVisible();
  await page.getByRole('button', { name: 'Cancel my installation' }).click();
  const sure = page.getByRole('group', { name: 'Cancel my installation' });
  // Before she confirms, the page says honestly what she gets back.
  await expect(sure).toContainText('You get back the $1,500 you paid when you signed.');
  await sure.getByRole('button', { name: 'Yes, cancel my installation' }).dblclick();
  await expect(page.getByRole('heading', { name: 'Your cancelled installation' })).toBeVisible();
  await expect(page.getByText("You get back $1,500. Our Finance team pays it, and we email you when it's done.")).toBeVisible();
  await expect(page.getByText('Closed', { exact: true })).toBeVisible();
  await signOut(page);

  // No decision is needed: the policy approved it. Finance pays it, once.
  await tryAs(page, /^Accounting associate/);
  const toPay = page.getByRole('table', { name: 'Refunds to pay' });
  await expect(toPay.getByRole('row', { name: /Maya Okafor/ })).toContainText('By our refund policy');
  await toPay.getByRole('button', { name: 'Pay the refund of $1,500 to Maya Okafor' }).dblclick();
  await expect(page.getByText('You paid $1,500 back to Maya Okafor. The customer got an email.')).toBeVisible();
  await expect(page.getByText('No refund waits to be paid.')).toBeVisible();
  const paid = page.getByRole('table', { name: 'Refunds paid' });
  await expect(paid.getByRole('row', { name: /Maya Okafor/ })).toHaveCount(1);
  await expect(paid.getByRole('row', { name: /Maya Okafor/ })).toContainText('Amara Nwosu');

  // The record says why it is closed, and that the day is free again.
  await openTheRecord(page, 'Maya Okafor');
  await seeStatus(page, /Closed/, 'cancelled');
  await openTab(page, 'Installation');
  await openFold(page, 'Signing and the day');
  await expect(page.getByRole('tabpanel').getByText('Installation day', { exact: true }).locator('xpath=following-sibling::dd')).toContainText('Given back');
  await openTab(page, 'Money');
  await expect(page.getByRole('list', { name: 'Refunds of this request' })).toContainText('$1,500 approved by our refund policy');
  await signOut(page);

  // Maya reads it on her page, in her email and on her receipt.
  await tryAs(page, /^Maya, a customer/);
  await expect(page.getByText(/We paid back \$1,500 on /)).toBeVisible();
  await expect((await openEmail(page, 'We paid your refund')).first()).toBeVisible();
  await openTab(page, 'Your home');
  await page.getByRole('link', { name: 'Open your receipt' }).click();
  const receipt = page.getByRole('table', { name: 'What you paid' });
  await expect(receipt.getByRole('row', { name: /we paid this back to you/ })).toContainText('−$1,500');
  await expect(receipt.getByRole('row', { name: /You paid, after what we paid back/ })).toContainText('$0');

  expect(problems).toEqual([]);
});

test('Maya cancels the day before: the customer support manager decides what she gets back', async ({ page }) => {
  const problems = problemsOf(page);
  await startTheDemoAt('signed-and-paid');
  // From Friday evening to Monday, January 25: the installation is tomorrow.
  for (let day = 0; day < 6; day += 1) await moveToTheNextWorkingDay();

  await tryAs(page, /^Maya, a customer/);
  await page.getByRole('button', { name: 'Cancel my installation' }).click();
  const sure = page.getByRole('group', { name: 'Cancel my installation' });
  await expect(sure).toContainText('Your installation is less than two working days away.');
  await expect(sure).toContainText('It may be less than the $1,500 you paid, or nothing.');
  await sure.getByRole('button', { name: 'Yes, cancel my installation' }).click();
  await expect(page.getByText('Our customer support manager is deciding what you get back. We email you the decision, with the reason.')).toBeVisible();
  await signOut(page);

  // Finance can't pay what nobody approved.
  await tryAs(page, /^Accounting associate/);
  await expect(page.getByText('No refund waits to be paid.')).toBeVisible();
  await signOut(page);

  await tryAs(page, /^Customer support manager/);
  await page.getByRole('link', { name: 'Refunds to decide' }).click();
  const decide = page.getByRole('form', { name: 'Decide the refund for Maya Okafor' });
  await decide.getByRole('radio', { name: 'Approve an amount' }).check();
  // Never more than she paid.
  await decide.getByRole('textbox', { name: /Amount in dollars/ }).fill('1501');
  await decide.getByRole('textbox', { name: /Your reason/ }).fill('The smart devices go back to the supplier for a fee.');
  await decide.getByRole('button', { name: 'Save my decision' }).click();
  await expect(decide.getByRole('alert')).toContainText('A refund is never more than what the customer paid.');
  await decide.getByRole('textbox', { name: /Amount in dollars/ }).fill('1000');
  await decide.getByRole('button', { name: 'Save my decision' }).click();
  await expect(page.getByText('You approved $1,000 for Maya Okafor. Finance pays it, and the customer got an email.')).toBeVisible();
  await expect(page.getByText('No refund waits for a decision.')).toBeVisible();
  await signOut(page);

  await tryAs(page, /^Accounting associate/);
  await page.getByRole('button', { name: 'Pay the refund of $1,000 to Maya Okafor' }).click();
  await expect(page.getByText('You paid $1,000 back to Maya Okafor. The customer got an email.')).toBeVisible();
  await signOut(page);

  await tryAs(page, /^Maya, a customer/);
  await expect(page.getByText(/We paid back \$1,000 on .* Our reason: The smart devices go back to the supplier for a fee\./)).toBeVisible();

  expect(problems).toEqual([]);
});
