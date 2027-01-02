import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import type { AgreementTermsPage, Refund } from '../shared/api';
import { ticket } from '../shared/step-eight-fixtures';
import {
  A_COMPLIANCE_SPECIALIST,
  A_LEGAL_MANAGER,
  AMARA,
  answer,
  backend,
  foldOf,
  ELENA,
  open,
  openTab,
  panel,
  pretendBrowser,
  PRIYA,
  RUTH,
  SAM,
} from '../shared/test-backend';

// Step 5 of the journey in the staff portals: Legal's terms, Project Management's new projects,
// Customer Service's refunds to decide, Finance's refunds to pay, and the customer's record.

function portal(key: string, name: string) {
  return { [`GET /api/portals/${key}`]: { key, name, ledBy: 'A chief', teams: [] } };
}
const LEGAL = portal('legal', 'Legal and Compliance');
const PROJECTS = portal('projects', 'Project Management');
const SERVICE = portal('service', 'Customer Service');
const FINANCE = { ...portal('finance', 'Finance'), 'GET /api/finance/payments': [] as unknown };
const SALES = portal('sales', 'Sales and Marketing');

beforeEach(pretendBrowser);
afterEach(() => vi.unstubAllGlobals());

// ------------------------------------------------------------------ Legal: the agreement's terms

const V1 = { id: 1, version: 1, text: 'THE TERMS\nWe put in what the quote lists.', validFrom: '2026-01-05', writtenBy: null, writtenAt: '2026-01-05T14:00:00Z', current: true };
const TERMS: AgreementTermsPage = { versions: [V1], youMayWrite: true, today: '2027-01-15' };

test('Legal reads every version of the terms, and who cannot write sees no form', async () => {
  backend(A_COMPLIANCE_SPECIALIST, {
    ...LEGAL,
    'GET /api/legal/agreement-terms': {
      ...TERMS,
      youMayWrite: false,
      versions: [
        { ...V1, id: 3, version: 3, validFrom: '2027-03-01', writtenBy: 'Nadia Rahman, Legal manager', writtenAt: '2027-01-15T15:00:00Z', current: false },
        { ...V1, id: 2, version: 2, validFrom: '2027-01-04', writtenBy: 'Nadia Rahman, Legal manager', writtenAt: '2027-01-04T15:00:00Z' },
        { ...V1, current: false },
      ],
    },
  });
  open('/portal/legal');
  expect(await screen.findByRole('heading', { level: 2, name: "The agreement's terms" })).toBeInTheDocument();
  const third = await screen.findByRole('article', { name: 'Version 3' });
  expect(third).toHaveTextContent('Not valid yet');
  expect(third).toHaveTextContent('Valid from March 1, 2027. Nadia Rahman, Legal manager added it on Fri, Jan 15, 10:00 am.');
  const second = screen.getByRole('article', { name: 'Version 2' });
  expect(second).toHaveTextContent('Customers sign this one today');
  expect(within(second).getByRole('heading', { name: 'The terms' })).toBeInTheDocument();
  const first = screen.getByRole('article', { name: 'Version 1' });
  expect(first).toHaveTextContent('Replaced');
  expect(first).toHaveTextContent('The company started with it.');
  expect(screen.queryByRole('form', { name: 'Add a new version' })).not.toBeInTheDocument();
  expect(screen.getByText('The Legal team writes the agreement: its manager and its specialist add a new version.')).toBeInTheDocument();
});

test('the legal manager adds a new version: it needs a text and a day, and asks "Are you sure?"', async () => {
  const sent: unknown[] = [];
  const V2 = { ...V1, id: 2, version: 2, text: 'THE TERMS\nNew words.', validFrom: '2027-02-01', writtenBy: 'Nadia Rahman, Legal manager', writtenAt: '2027-01-15T15:00:00Z', current: false };
  backend(A_LEGAL_MANAGER, {
    ...LEGAL,
    'GET /api/legal/agreement-terms': TERMS,
    'POST /api/legal/agreement-terms': (body: unknown) => {
      sent.push(body);
      return { ...TERMS, versions: [V2, V1] };
    },
  });
  const user = userEvent.setup();
  open('/portal/legal/agreement-terms');
  const form = await screen.findByRole('form', { name: 'Add a new version' });
  expect(within(form).getByRole('heading', { name: 'Add version 2' })).toBeInTheDocument();

  await user.click(within(form).getByRole('button', { name: 'Add version 2' }));
  expect(within(form).getByRole('alert')).toHaveTextContent('Write the terms.');
  await user.click(within(form).getByRole('button', { name: 'Start from version 1' }));
  expect(within(form).getByLabelText('The terms')).toHaveValue('THE TERMS\nWe put in what the quote lists.');
  await user.clear(within(form).getByLabelText('The terms'));
  await user.type(within(form).getByLabelText('The terms'), 'THE TERMS{Enter}New words.');
  await user.click(within(form).getByRole('button', { name: 'Add version 2' }));
  expect(within(form).getByRole('alert')).toHaveTextContent('From which day are these terms valid? Pick a day.');
  await user.type(within(form).getByLabelText(/Valid from/), '2027-02-01');
  await user.click(within(form).getByRole('button', { name: 'Add version 2' }));

  // Nothing is saved before the second yes.
  const sure = within(form).getByRole('group', { name: 'Are you sure?' });
  expect(sure).toHaveTextContent("From February 1, 2027, every customer who signs gets version 2. A version can't be changed or taken back afterwards");
  expect(sent).toHaveLength(0);
  await user.click(within(sure).getByRole('button', { name: 'Go back' }));
  expect(within(form).queryByRole('group', { name: 'Are you sure?' })).not.toBeInTheDocument();
  await user.click(within(form).getByRole('button', { name: 'Add version 2' }));
  await user.dblClick(within(form).getByRole('button', { name: 'Yes, add version 2' }));

  expect(await screen.findByText('Version 2 is added. It is valid from February 1, 2027.')).toBeInTheDocument();
  expect(sent).toEqual([{ text: 'THE TERMS\nNew words.', validFrom: '2027-02-01' }]);
  expect(screen.getByRole('article', { name: 'Version 2' })).toHaveTextContent('Not valid yet');
  expect(screen.getByRole('heading', { name: 'Add version 3' })).toBeInTheDocument();
});

test("the terms page shows the backend's refusal, loading, and is not there for another department", async () => {
  backend(A_LEGAL_MANAGER, {
    ...LEGAL,
    'GET /api/legal/agreement-terms': TERMS,
    'POST /api/legal/agreement-terms': answer(400, { message: 'A new version starts later than the newest one.' }),
  });
  const user = userEvent.setup();
  const first = open('/portal/legal/agreement-terms');
  const form = await screen.findByRole('form', { name: 'Add a new version' });
  await user.type(within(form).getByLabelText('The terms'), 'Words');
  await user.type(within(form).getByLabelText(/Valid from/), '2027-02-01');
  await user.click(within(form).getByRole('button', { name: 'Add version 2' }));
  await user.click(within(form).getByRole('button', { name: 'Yes, add version 2' }));
  expect(await within(form).findByRole('alert')).toHaveTextContent('A new version starts later than the newest one.');
  expect(within(form).getByLabelText('The terms')).toHaveValue('Words');
  first.unmount();

  backend(A_LEGAL_MANAGER, { ...LEGAL, 'GET /api/legal/agreement-terms': answer(403, {}) });
  const refused = open('/portal/legal/agreement-terms');
  expect(await screen.findByRole('alert')).toHaveTextContent('This belongs to another role. Each role opens only its own pages.');
  refused.unmount();

  backend(PRIYA, SALES);
  open('/portal/sales/agreement-terms');
  expect(await screen.findByRole('heading', { name: "This page doesn't exist" })).toBeInTheDocument();
});

// ------------------------------------------------------------------ Project Management: new projects

test("Project Management's first page lists the requests that are signed and paid", async () => {
  backend(ELENA, {
    ...PROJECTS,
    'GET /api/projects/new': [
      { requestId: 1, customerId: 5, customer: 'Maya Okafor', address: '12 Orchard Road', zipCode: '17011', since: '2027-01-16T02:20:00Z', day: '2027-01-26', totalCents: 300000, paidCents: 150000 },
      { requestId: 2, customerId: 6, customer: 'Jordan Reyes', address: null, zipCode: '17050', since: '2027-01-16T03:00:00Z', day: '2027-01-27', totalCents: 120000, paidCents: 40100 },
    ],
  });
  open('/portal/projects');
  expect(await screen.findByRole('heading', { level: 2, name: 'New projects' })).toBeInTheDocument();
  const rows = within(await screen.findByRole('table', { name: 'New projects' })).getAllByRole('row');
  expect(rows[1]).toHaveTextContent('Maya OkaforFri, Jan 15, 9:20 pmTuesday, January 2612 Orchard Road$3,000$1,500');
  expect(rows[2]).toHaveTextContent('Jordan ReyesFri, Jan 15, 10:00 pmWednesday, January 27Zip code 17050$1,200$401');
  expect(within(rows[1]).getByRole('link', { name: 'Maya Okafor' })).toHaveAttribute('href', '/portal/projects/customers/5');
});

test('the new projects page says when it is empty or refused, and Sales has no such page', async () => {
  backend(ELENA, { ...PROJECTS, 'GET /api/projects/new': [] });
  const empty = open('/portal/projects/new-projects');
  expect(await screen.findByText('No new project is waiting.')).toBeInTheDocument();
  empty.unmount();

  backend(ELENA, { ...PROJECTS, 'GET /api/projects/new': answer(403, {}) });
  const refused = open('/portal/projects/new-projects');
  expect(await screen.findByRole('alert')).toHaveTextContent('This belongs to another role. Each role opens only its own pages.');
  refused.unmount();

  backend(PRIYA, SALES);
  open('/portal/sales/new-projects');
  expect(await screen.findByRole('heading', { name: "This page doesn't exist" })).toBeInTheDocument();
});

// ------------------------------------------------------------------ Customer Service: refunds to decide

function refund(more: Partial<Refund> = {}): Refund {
  return {
    ticketId: null,
    withinLimit: false,
    id: 1,
    requestId: 1,
    customerId: 5,
    customer: 'Maya Okafor',
    amountCents: null,
    mostCents: 150000,
    why: 'Cancelled the installation less than two working days before it',
    askedBy: null,
    askedAt: '2027-01-25T15:00:00Z',
    state: 'Waiting',
    byPolicy: false,
    decidedBy: null,
    decidedAt: null,
    decidedWhy: null,
    approvedCents: null,
    paidAt: null,
    paidBy: null,
    youMayDecide: true,
    youMayPay: false,
    ...more,
  };
}
const BY_POLICY = refund({ id: 2, customerId: 6, customer: 'Jordan Reyes', state: 'Approved', byPolicy: true, approvedCents: 40100, decidedAt: '2027-01-18T15:00:00Z', youMayDecide: false, why: 'Cancelled the installation in time' });

test('the customer support manager approves an amount, with a reason, and never more than was paid', async () => {
  const sent: unknown[] = [];
  backend(RUTH, {
    ...SERVICE,
    'GET /api/service/refunds': [refund(), BY_POLICY],
    'POST /api/service/refunds/1/decide': (body: unknown) => {
      sent.push(body);
      return [refund({ state: 'Approved', approvedCents: 100000, decidedBy: 'Ruth Cohen, Customer support manager', decidedWhy: 'The smart devices go back for a fee.', youMayDecide: false }), BY_POLICY];
    },
  });
  const user = userEvent.setup();
  open('/portal/service/refunds');
  expect(await screen.findByRole('heading', { level: 2, name: 'Refunds to decide' })).toBeInTheDocument();
  const card = await screen.findByRole('article', { name: 'Refund for Maya Okafor' });
  expect(card).toHaveTextContent('Cancelled the installation less than two working days before it');
  expect(within(card).getByText('Asked').nextElementSibling).toHaveTextContent('Mon, Jan 25, 10:00 am, by the customer');
  expect(within(card).getByText('At most').nextElementSibling).toHaveTextContent('$1,500');
  expect(within(card).getByRole('link', { name: 'Maya Okafor' })).toHaveAttribute('href', '/portal/service/customers/5');

  const form = within(card).getByRole('form', { name: 'Decide the refund for Maya Okafor' });
  const save = within(form).getByRole('button', { name: 'Save my decision' });
  await user.click(save);
  expect(within(form).getByRole('alert')).toHaveTextContent('Choose: approve an amount, or refuse.');
  await user.click(within(form).getByRole('radio', { name: 'Approve an amount' }));
  await user.type(within(form).getByLabelText(/Amount in dollars/), '1500.01');
  await user.click(save);
  expect(within(form).getByRole('alert')).toHaveTextContent('Type an amount from $0.01 to $1,500. A refund is never more than what the customer paid.');
  await user.clear(within(form).getByLabelText(/Amount in dollars/));
  await user.type(within(form).getByLabelText(/Amount in dollars/), '1000');
  await user.click(save);
  expect(within(form).getByRole('alert')).toHaveTextContent('Write why you approve this amount.');
  expect(sent).toHaveLength(0);
  await user.type(within(form).getByLabelText(/Your reason/), 'The smart devices go back for a fee.');
  await user.dblClick(save);

  expect(await screen.findByText('You approved $1,000 for Maya Okafor. Finance pays it, and the customer got an email.')).toBeInTheDocument();
  expect(sent).toEqual([{ approve: true, amountCents: 100000, why: 'The smart devices go back for a fee.' }]);
  expect(screen.getByText('No refund waits for a decision.')).toBeInTheDocument();
  const rows = within(screen.getByRole('table', { name: 'Refunds that are decided' })).getAllByRole('row');
  expect(rows[1]).toHaveTextContent('$1,000 approved by Ruth Cohen, Customer support manager: The smart devices go back for a fee.. Finance has not paid it yet.');
  expect(rows[2]).toHaveTextContent('Jordan ReyesCancelled the installation in time$401 approved by our refund policy. Finance has not paid it yet.');
});

test('the manager refuses with a reason, and a refusal by the backend is shown', async () => {
  const sent: unknown[] = [];
  backend(RUTH, {
    ...SERVICE,
    'GET /api/service/refunds': [refund()],
    'POST /api/service/refunds/1/decide': (body: unknown) => {
      sent.push(body);
      return sent.length === 1
        ? answer(409, { message: 'This refund is already decided.' })
        : [refund({ state: 'Refused', decidedBy: 'Ruth Cohen, Customer support manager', decidedWhy: 'The installers were already at the door.', youMayDecide: false })];
    },
  });
  const user = userEvent.setup();
  open('/portal/service/refunds');
  const form = await screen.findByRole('form', { name: 'Decide the refund for Maya Okafor' });
  await user.click(within(form).getByRole('radio', { name: 'Refuse' }));
  expect(within(form).queryByLabelText(/Amount in dollars/)).not.toBeInTheDocument();
  await user.click(within(form).getByRole('button', { name: 'Save my decision' }));
  expect(within(form).getByRole('alert')).toHaveTextContent('Write why you refuse. The customer reads it.');
  await user.type(within(form).getByLabelText(/Your reason/), 'The installers were already at the door.');
  await user.click(within(form).getByRole('button', { name: 'Save my decision' }));
  expect(await within(form).findByRole('alert')).toHaveTextContent('This refund is already decided.');
  await user.click(within(form).getByRole('button', { name: 'Save my decision' }));
  expect(await screen.findByText('You refused the refund for Maya Okafor. The customer got an email with your reason.')).toBeInTheDocument();
  expect(sent[1]).toEqual({ approve: false, amountCents: null, why: 'The installers were already at the door.' });
  expect(screen.getByRole('table', { name: 'Refunds that are decided' })).toHaveTextContent(
    'Refused by Ruth Cohen, Customer support manager: The installers were already at the door.',
  );
});

test('a customer support specialist reads the refunds but does not decide, and other roles have no such page', async () => {
  backend({ ...SAM, permissions: [...SAM.permissions, 'service.refunds.see'] }, { ...SERVICE, 'GET /api/service/refunds': [refund({ youMayDecide: false })] });
  const reader = open('/portal/service/refunds');
  const card = await screen.findByRole('article', { name: 'Refund for Maya Okafor' });
  expect(within(card).getByText('The customer support manager decides this refund.')).toBeInTheDocument();
  expect(screen.queryByRole('form')).not.toBeInTheDocument();
  reader.unmount();

  backend(RUTH, { ...SERVICE, 'GET /api/service/refunds': [] });
  const empty = open('/portal/service/refunds');
  expect(await screen.findByText('No refund waits for a decision.')).toBeInTheDocument();
  expect(screen.queryByRole('table')).not.toBeInTheDocument();
  empty.unmount();

  backend(SAM, SERVICE);
  open('/portal/service/refunds');
  expect(await screen.findByRole('heading', { name: "This page doesn't exist" })).toBeInTheDocument();
});

// ------------------------------------------------------------------ Finance: refunds to pay, and paid

const TO_PAY = refund({ state: 'Approved', byPolicy: true, approvedCents: 150000, decidedAt: '2027-01-18T15:00:00Z', why: 'Cancelled the installation in time', youMayDecide: false, youMayPay: true });
const PAID = refund({ id: 3, customerId: 7, customer: 'Jo Bauer', state: 'Approved', approvedCents: 50000, decidedBy: 'Ruth Cohen, Customer support manager', decidedAt: '2027-01-14T15:00:00Z', youMayDecide: false, paidAt: '2027-01-15T15:00:00Z', paidBy: 'Amara Nwosu, Accounting associate' });

test('the accounting associate pays an approved refund once, and it moves to "Refunds paid"', async () => {
  let pressed = 0;
  backend(AMARA, {
    ...FINANCE,
    'GET /api/finance/refunds': [TO_PAY, PAID],
    'POST /api/finance/refunds/1/pay': () => {
      pressed += 1;
      return [{ ...TO_PAY, youMayPay: false, paidAt: '2027-01-18T16:00:00Z', paidBy: 'Amara Nwosu, Accounting associate' }, PAID];
    },
  });
  const user = userEvent.setup();
  open('/portal/finance');
  expect(await screen.findByRole('heading', { level: 2, name: 'Payments' })).toBeInTheDocument();
  expect(screen.getByRole('heading', { level: 2, name: 'Refunds' })).toBeInTheDocument();
  const toPay = await screen.findByRole('table', { name: 'Refunds to pay' });
  expect(within(toPay).getAllByRole('row')[1]).toHaveTextContent('Maya Okafor$1,500By our refund policy, Mon, Jan 18, 10:00 amCancelled the installation in time');
  expect(screen.getByText(/This is a pretend payment\./)).toBeInTheDocument();
  expect(within(screen.getByRole('table', { name: 'Refunds paid' })).getAllByRole('row')).toHaveLength(2);

  await user.dblClick(within(toPay).getByRole('button', { name: 'Pay the refund of $1,500 to Maya Okafor' }));
  expect(await screen.findByText('You paid $1,500 back to Maya Okafor. The customer got an email.')).toBeInTheDocument();
  expect(pressed).toBe(1);
  expect(screen.getByText('No refund waits to be paid.')).toBeInTheDocument();
  const paid = within(screen.getByRole('table', { name: 'Refunds paid' })).getAllByRole('row');
  expect(paid).toHaveLength(3);
  expect(paid[1]).toHaveTextContent('Mon, Jan 18, 11:00 amMaya Okafor$1,500Amara Nwosu, Accounting associateBy our refund policy');
  expect(paid[2]).toHaveTextContent('Jo Bauer$500Amara Nwosu, Accounting associateBy Ruth Cohen, Customer support manager');
});

test('who may not pay sees no button, an empty list says so, and a refusal to pay is shown', async () => {
  backend(AMARA, { ...FINANCE, 'GET /api/finance/refunds': [{ ...TO_PAY, youMayPay: false }] });
  const reader = open('/portal/finance/payments');
  const table = await screen.findByRole('table', { name: 'Refunds to pay' });
  expect(within(table).getByText('An accounting role pays it')).toBeInTheDocument();
  expect(screen.queryByRole('button', { name: /Pay the refund/ })).not.toBeInTheDocument();
  expect(screen.getByText('No refund has been paid yet.')).toBeInTheDocument();
  reader.unmount();

  backend(AMARA, { ...FINANCE, 'GET /api/finance/refunds': [] });
  const empty = open('/portal/finance/payments');
  expect(await screen.findByText('No refund waits to be paid.')).toBeInTheDocument();
  empty.unmount();

  backend(AMARA, { ...FINANCE, 'GET /api/finance/refunds': [TO_PAY], 'POST /api/finance/refunds/1/pay': answer(409, { message: 'This refund is already paid.' }) });
  const user = userEvent.setup();
  open('/portal/finance/payments');
  await user.click(await screen.findByRole('button', { name: 'Pay the refund of $1,500 to Maya Okafor' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('This refund is already paid.');
});

// ------------------------------------------------------------------ the customer's record

const SIGNED_STATUS = { id: 12, status: 'Signed and paid', since: '2027-01-16T02:20:00Z', whoHasIt: 'Project Management', waitingFor: 'Project Management', reason: null, lastedSeconds: 60 };

function record(request: Record<string, unknown> = {}) {
  return {
    customer: { id: 5, firstName: 'Maya', lastName: 'Okafor', phone: '717-555-0101', email: 'maya.okafor@example.com' },
    homes: [{ id: 1, address: '12 Orchard Road', zipCode: '17011', ownsOrRents: 'Owns', kind: 'House' }],
    requests: [
      {
        id: 1,
        homeId: 1,
        picked: 'I want to automate my home',
        arrived: '2027-01-13T00:42:00Z',
        heardFrom: null,
        status: 'Signed and paid',
        whoHasIt: 'Project Management',
        waitingFor: 'Project Management',
        statuses: [SIGNED_STATUS],
        callAt: null,
        callWords: null,
        toDo: null,
        late: false,
        answered: null,
        calls: [],
        requirements: null,
        actions: [],
        seen: { statusId: 12, calls: 0 },
        homeCheck: null,
        visit: null,
        quotes: [],
        quoteDraft: null,
        priceQuestions: [],
        customerQuestion: null,
        fewerRooms: null,
        installation: { day: '2027-01-26', state: 'Booked', mayMove: true, takenAt: '2027-01-16T02:20:00Z', heldUntil: null, freedAt: null },
        agreement: { requestId: 1, customer: 'Maya Okafor', termsVersion: 1, text: 'YOUR AGREEMENT WITH HOMEIFICATION\nWhat it costs: $3,000.', signedName: null, signatureImage: 'data:image/png;base64,AAAA', signedAt: '2027-01-16T02:20:00Z' },
        payments: [
          { id: 2, requestId: 1, customerId: 5, customer: 'Maya Okafor', whatFor: 'First payment', amountCents: 150000, worked: true, paidAt: '2027-01-16T02:20:00Z' },
          { id: 1, requestId: 1, customerId: 5, customer: 'Maya Okafor', whatFor: 'First payment', amountCents: 150000, worked: false, paidAt: '2027-01-16T02:19:00Z' },
        ],
        refunds: [],
        ...request,
      },
    ],
    notes: [],
    emails: [],
    timeline: [],
  };
}

test('the record shows the day, the signed agreement with its signature, and every payment', async () => {
  backend(ELENA, { ...PROJECTS, 'GET /api/customers/5/record': record() });
  const user = userEvent.setup();
  open('/portal/projects/customers/5');
  // The overview says it in a few words: the day, the signing and what is paid.
  const overview = await screen.findByRole('tabpanel', { name: 'Overview' });
  expect(within(overview).getByText('Installation day').nextElementSibling).toHaveTextContent('Tuesday, January 26');
  expect(within(overview).getByText('Agreement').nextElementSibling).toHaveTextContent('Signed on Fri, Jan 15, 9:20 pm');
  expect(within(overview).getByText('Paid').nextElementSibling).toHaveTextContent('$1,500');
  expect(within(overview).queryByText('What it costs: $3,000.')).not.toBeInTheDocument();

  await openTab('Installation');
  const signing = foldOf('Signing and the day');
  expect(signing).toHaveAttribute('open');
  expect(within(signing).getByText('Installation day').nextElementSibling).toHaveTextContent('Tuesday, January 26 BookedMaya may pick a new day for free.');
  expect(within(signing).getByText('Agreement').nextElementSibling).toHaveTextContent('Signed on Fri, Jan 15, 9:20 pm, with version 1 of our terms');
  // The agreement's own words stay closed until someone asks for them.
  const words = foldOf('Read the agreement Maya signed');
  expect(words).not.toHaveAttribute('open');
  expect(words.querySelector('summary')).toHaveTextContent('It is never changed, also when our terms change later');
  expect(within(words).getByText('What it costs: $3,000.')).not.toBeVisible();
  await user.click(screen.getByText('Read the agreement Maya signed'));
  const agreement = screen.getByRole('region', { name: 'The agreement Maya signed' });
  expect(within(agreement).getByText('What it costs: $3,000.')).toBeVisible();
  expect(screen.getByRole('img', { name: 'The signature Maya Okafor drew' })).toHaveAttribute('src', 'data:image/png;base64,AAAA');

  await openTab('Money');
  const rows = within(screen.getByRole('table', { name: 'Payments of this request' })).getAllByRole('row');
  expect(rows[1]).toHaveTextContent('Fri, Jan 15, 9:20 pmFirst payment$1,500Paid');
  expect(rows[2]).toHaveTextContent('Fri, Jan 15, 9:19 pmFirst payment$1,500Failed');
  expect(screen.queryByRole('list', { name: 'Refunds of this request' })).not.toBeInTheDocument();
});

test('the record shows a day we keep after a failed payment, a cancellation with its refund, and "fewer rooms"', async () => {
  backend(PRIYA, {
    ...SALES,
    'GET /api/customers/5/record': record({
      status: 'Quote sent',
      fewerRooms: 'Only the kitchen and the living room',
      installation: { day: '2027-01-26', state: 'Kept until the payment works', mayMove: true, takenAt: '2027-01-16T02:20:00Z', heldUntil: '2027-01-17T02:20:00Z', freedAt: null },
      agreement: null,
      payments: [],
    }),
  });
  const kept = open('/portal/sales/customers/5');
  // What Sales has to do now is on the overview.
  expect(await screen.findByText(/Maya says the price is too much, and asks for fewer rooms:/)).toHaveTextContent('"Only the kitchen and the living room" Write a new quote.');
  expect(within(panel()).getByText('Installation day').nextElementSibling).toHaveTextContent('Tuesday, January 26 Kept until the payment works');
  await openTab('Installation');
  expect(within(panel()).getByText('Installation day').nextElementSibling).toHaveTextContent('Tuesday, January 26 Kept until the payment worksWe keep it until Sat, Jan 16, 9:20 pm.');
  expect(within(panel()).getByText('Agreement').nextElementSibling).toHaveTextContent('Not signed');
  kept.unmount();

  backend(PRIYA, {
    ...SALES,
    'GET /api/customers/5/record': record({
      status: 'Closed',
      installation: { day: '2027-01-26', state: 'Given back', mayMove: true, takenAt: '2027-01-16T02:20:00Z', heldUntil: null, freedAt: '2027-01-18T15:00:00Z' },
      refunds: [refund({ state: 'Approved', byPolicy: true, approvedCents: 150000, why: 'Cancelled the installation in time', paidAt: '2027-01-18T16:00:00Z', paidBy: 'Amara Nwosu, Accounting associate' })],
    }),
  });
  open('/portal/sales/customers/5');
  await openTab('Installation');
  expect(within(panel()).getByText('Installation day').nextElementSibling).toHaveTextContent('Tuesday, January 26 Given backGiven back on Mon, Jan 18, 10:00 am.');
  await openTab('Money');
  expect(screen.getByRole('list', { name: 'Refunds of this request' })).toHaveTextContent(
    'Refund. Cancelled the installation in time $1,500 approved by our refund policy. Amara Nwosu, Accounting associate paid it on Mon, Jan 18, 11:00 am.',
  );
});

// ------------------------------------------------------------------ the record, one part at a time

test('the record opens on the overview, and has a tab only for the parts that hold something', async () => {
  backend(ELENA, { ...PROJECTS, 'GET /api/customers/5/record': record() });
  const user = userEvent.setup();
  open('/portal/projects/customers/5');
  expect(await screen.findByRole('heading', { level: 2, name: 'Maya Okafor' })).toBeInTheDocument();
  expect(screen.getByRole('tablist', { name: 'The parts of the record' })).toBeInTheDocument();
  // Signed and paid, with no call notes, no ticket and no email: those parts have no tab.
  expect(screen.getAllByRole('tab').map((tab) => tab.textContent)).toEqual(['Overview', 'Installation', 'Money', 'History']);
  expect(screen.getByRole('tab', { name: 'Overview' })).toHaveAttribute('aria-selected', 'true');

  // The overview: who the customer is, and where the request stands, in a few words.
  expect(within(panel()).getByText('Phone').nextElementSibling).toHaveTextContent('717-555-0101');
  expect(within(panel()).getByText('Home').nextElementSibling).toHaveTextContent('Zip code 17011Street address: 12 Orchard RoadOwns or rents: Owns');
  expect(within(panel()).getByRole('heading', { level: 3, name: 'Request 1: I want to automate my home' })).toBeInTheDocument();
  expect(within(panel()).queryByRole('table')).not.toBeInTheDocument();

  // "History" is the last tab, and End goes to it.
  screen.getByRole('tab', { name: 'Overview' }).focus();
  await user.keyboard('{End}');
  expect(screen.getByRole('tab', { name: 'History' })).toHaveAttribute('aria-selected', 'true');
  expect(within(panel()).getByRole('table', { name: 'Every status' })).toBeVisible();
});

test('a customer who has asked for nothing has an overview and a history, and nothing else', async () => {
  backend(ELENA, { ...PROJECTS, 'GET /api/customers/5/record': { ...record(), homes: [], requests: [] } });
  open('/portal/projects/customers/5');
  expect(await screen.findByText("This customer hasn't asked for anything yet.")).toBeInTheDocument();
  expect(screen.getAllByRole('tab').map((tab) => tab.textContent)).toEqual(['Overview', 'History']);
});

test('the record has every part when there is something in each, and the overview links to the open ticket', async () => {
  const emails = [1, 2, 3].map((id) => ({ id, requestId: 1, kind: 'missed-call', address: 'maya.okafor@example.com', subject: `Email ${id}`, body: `The words of email ${id}.`, link: null, sentAt: `2027-01-1${id}T15:15:00Z` }));
  const full = {
    ...record({
      requirements: {
        ownsOrRents: 'Owns', address: '12 Orchard Road', ownWords: 'Switch everything on and off from a phone app', whatElse: '', plugsOff: 'The iron', neverOff: 'The fridge',
        kind: 'A single-family home', roomsInside: ['Kitchen'], outside: [], counts: 'Maya will count them', firstCheck: 'Customer', heardFrom: 'Billboard',
        wants: [{ what: 'Lights off', howToTry: 'Leave each room' }], confirmedBy: 'Priya Raman', confirmedAt: '2027-01-14T17:30:00Z',
      },
    }),
    emails,
    help: { tickets: [ticket()], packages: [], answers: [] },
  };
  backend(SAM, { ...SERVICE, 'GET /api/customers/5/record': full });
  const user = userEvent.setup();
  open('/portal/service/customers/5');
  await screen.findByRole('heading', { level: 2, name: 'Maya Okafor' });
  expect(screen.getAllByRole('tab').map((tab) => tab.textContent)).toEqual(['Overview', 'Request', 'Installation', 'Money', 'Help', 'Emails', 'History']);

  // The open ticket is one click from the overview.
  await user.click(within(panel()).getByRole('link', { name: '1 open ticket' }));
  expect(screen.getByRole('tab', { name: 'Help' })).toHaveAttribute('aria-selected', 'true');
  // A ticket that waits is open, with the link to its own page.
  expect(foldOf(/^Ticket 4:/)).toHaveAttribute('open');
  expect(within(panel()).getByRole('link', { name: 'Open ticket 4' })).toHaveAttribute('href', '/portal/service/tickets/4');

  // The customer signed, so what came before is closed under "Request", and opens on a click.
  await openTab('Request');
  expect(foldOf("Maya's requirements")).not.toHaveAttribute('open');
  expect(foldOf("Maya's requirements").querySelector('summary')).toHaveTextContent('Maya said yes on Thu, Jan 14, 12:30 pm');
  expect(within(panel()).getByText('Switch everything on and off from a phone app')).not.toBeVisible();
  await user.click(foldOf("Maya's requirements").querySelector('summary') as HTMLElement);
  expect(within(panel()).getByText('Switch everything on and off from a phone app')).toBeVisible();

  // The emails: the newest first and open, the others closed.
  await openTab('Emails');
  expect(within(panel()).getAllByRole('heading', { level: 4 }).map((heading) => heading.textContent)).toEqual(['Email 3', 'Email 2', 'Email 1']);
  expect(foldOf('Email 3')).toHaveAttribute('open');
  expect(foldOf('Email 1')).not.toHaveAttribute('open');
  expect(within(panel()).getByText('The words of email 1.')).not.toBeVisible();
});

test('what happened to a customer comes 20 lines at a time', async () => {
  const timeline = Array.from({ length: 45 }, (_, index) => ({ at: '2027-01-13T00:42:00Z', what: `Thing ${index + 1} happened`, who: 'The website' }));
  backend(ELENA, { ...PROJECTS, 'GET /api/customers/5/record': { ...record(), timeline } });
  const user = userEvent.setup();
  open('/portal/projects/customers/5?tab=history');
  const happened = (await screen.findByRole('heading', { name: 'In the order it happened' })).parentElement as HTMLElement;
  expect(within(happened).getAllByRole('listitem').filter((li) => li.closest('.timeline'))).toHaveLength(20);
  const pages = within(happened).getByRole('navigation', { name: 'Pages of what happened' });
  expect(within(pages).getByRole('status')).toHaveTextContent('Showing 1 to 20 of 45');
  await user.click(within(pages).getByRole('button', { name: 'Page 3' }));
  expect(within(happened).getAllByRole('listitem').filter((li) => li.closest('.timeline')).map((li) => li.textContent)).toEqual([
    'Tue, Jan 12, 7:42 pmThing 41 happened The website',
    'Tue, Jan 12, 7:42 pmThing 42 happened The website',
    'Tue, Jan 12, 7:42 pmThing 43 happened The website',
    'Tue, Jan 12, 7:42 pmThing 44 happened The website',
    'Tue, Jan 12, 7:42 pmThing 45 happened The website',
  ]);
});
