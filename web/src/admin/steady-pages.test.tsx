import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import type { DaysAwayPage, Session, SupplierBill } from '../shared/api';
import { MAYAS_CHECK, MAYAS_SUGGESTED, PIECES } from '../shared/step-four-fixtures';
import { job } from '../shared/step-six-fixtures';
import { fix, onRecord, TUESDAY } from '../shared/step-seven-fixtures';
import { LESSON, refund, SAMS, SHE_WROTE, SOLD, ticket } from '../shared/step-eight-fixtures';
import {
  A_DEVELOPER,
  A_SECURITY_CHIEF,
  AMARA,
  answer,
  backend,
  DANA,
  ELENA,
  LUIS,
  open,
  openTab,
  pretendBrowser,
  PRIYA,
  RUTH,
  SAM,
  SERVICES_SPECIALIST,
  TESS,
  THE_CEO,
} from '../shared/test-backend';

// What every page of the admin portal does the same way: a long list comes 20 rows at a time, a cell
// holds together on a phone, a double click does its work once, and what someone typed, the note they
// read and the button they pressed are still right after the page changed.

const PORTALS = Object.fromEntries(
  ['sales', 'product', 'operations', 'projects', 'finance', 'people', 'service', 'technology', 'security', 'executive'].map((key) => [
    `GET /api/portals/${key}`,
    { key, name: `The ${key} department`, ledBy: null, teams: [] },
  ]),
);

beforeEach(pretendBrowser);
afterEach(() => vi.unstubAllGlobals());

function may(session: Session, ...permissions: string[]): Session {
  return { ...session, permissions: [...session.permissions, ...permissions] };
}

/** The same row many times, each with its own number. */
function many<T>(row: T, key: string, howMany = 21): T[] {
  return Array.from({ length: howMany }, (_, index) => ({ ...row, [key]: index + 1 }));
}

// ------------------------------------------------------------------ long lists

const PAID_REFUND = refund({ paidAt: '2027-02-11T15:00:00Z', paidBy: 'Amara Nwosu' });
const TO_PAY = refund({ youMayPay: true });
const BILL: SupplierBill = { id: 2, orderId: 4, requestId: 1, customerId: 5, customer: 'Maya Okafor', amountCents: 140000, createdAt: '2027-01-18T14:00:00Z', paidAt: null, paidBy: null, youMayPay: true };
const PAYMENT = { id: 1, requestId: 2, customerId: 6, customer: 'Sam Rivera', whatFor: 'Home-check visit', amountCents: 19900, worked: true, paidAt: '2027-01-15T15:05:00Z' };
const NEW_PROJECT = { requestId: 1, customerId: 5, customer: 'Maya Okafor', address: '123 Example Street', zipCode: '17011', since: '2027-01-16T02:20:00Z', day: '2027-01-26', totalCents: 300000, paidCents: 150000 };
const PROJECT = { requestId: 1, customerId: 5, customer: 'Maya Okafor', address: '123 Example Street', status: 'Ordered', waitingFor: 'The supplier', day: '2027-01-26', runBy: 'Elena Petrova', yours: true, due: 'Wait for the smart devices to arrive', late: false };
const HANDED = { requestId: 1, customerId: 5, customer: 'Maya Okafor', address: '123 Example Street, 17011', phone: '717-555-0142', email: 'maya.okafor@example.com', finishedAt: '2027-01-29T02:30:00Z', freeHelpUntil: '2027-02-27', warrantyUntil: '2028-01-28', freeHelpNow: true, warrantyNow: true, pieces: 87, rooms: 14, openCents: 0 };
const WAITING = { requestId: 1, customerId: 5, customer: 'Maya Okafor', status: 'New', picked: 'I want to automate my home', zipCode: '17011', phone: '717-555-0101', email: 'maya.okafor@example.com', arrived: '2027-01-13T00:42:00Z', waitingFor: 'Sales and Marketing', waitingSince: '2027-01-13T00:42:00Z', whoHasIt: 'Nobody yet', toDo: 'First call', late: false };
const QUESTION = { ticketId: 1, name: 'Jordan Lee', email: 'jordan.lee@example.com', text: 'Do you install door locks?', arrived: '2027-01-13T00:42:00Z', status: 'New', whoHasIt: 'Nobody yet', waitingFor: 'Customer Service' };
const INCIDENT = { id: 3, whatHappened: 'A made-up laptop was left on a made-up train', happenedAt: '2027-01-13T14:00:00Z', whatWeDid: 'Closed its account', enteredBy: 'Garrison Vaultmoor', enteredAt: '2027-01-13T15:00:00Z', closedBy: 'Garrison Vaultmoor', closedAt: '2027-01-13T16:00:00Z' };
const RUN = { id: 1, suite: 'Pages', version: '0.1.0', ranAt: '2027-01-13T15:05:00Z', passed: 298, failed: 0 };
const AWAY_DAY = { id: 9, personId: 6, name: 'Dana Brooks', day: '2027-01-26', reason: 'Sick' };
const AWAY: DaysAwayPage = { away: [], people: [{ id: 6, name: 'Dana Brooks', crew: 'North crew' }], youMayEnter: true };

test.each<[string, Session, string, Record<string, unknown>]>([
  ['the payments', AMARA, '/portal/finance/payments', { 'GET /api/finance/payments': many(PAYMENT, 'id'), 'GET /api/finance/refunds': [] }],
  ['the refunds to pay', AMARA, '/portal/finance/payments', { 'GET /api/finance/payments': [], 'GET /api/finance/refunds': many(TO_PAY, 'id') }],
  ['the refunds paid', AMARA, '/portal/finance/payments', { 'GET /api/finance/payments': [], 'GET /api/finance/refunds': many(PAID_REFUND, 'id') }],
  ['the supplier bills to pay', AMARA, '/portal/finance/supplier-bills', { 'GET /api/finance/supplier-bills': many(BILL, 'id') }],
  ['the supplier bills paid', AMARA, '/portal/finance/supplier-bills', { 'GET /api/finance/supplier-bills': many({ ...BILL, paidAt: '2027-01-18T16:00:00Z', paidBy: 'Amara Nwosu' }, 'id') }],
  ['the new projects', ELENA, '/portal/projects', { 'GET /api/projects/new': many(NEW_PROJECT, 'requestId') }],
  ['projects you run', ELENA, '/portal/projects/my-projects', { 'GET /api/projects': many(PROJECT, 'requestId') }],
  ['the customers', SAM, '/portal/service/customers', { 'GET /api/service/customers': many(HANDED, 'requestId') }],
  ['the packages customers have', SAM, '/portal/service/packages', { 'GET /api/service/packages': many(SOLD, 'id'), 'GET /api/product/package-guide': [] }],
  ['the questions', SAM, '/portal/service/questions', { 'GET /api/service/questions': many(QUESTION, 'ticketId') }],
  ['the refunds that are decided', RUTH, '/portal/service/refunds', { 'GET /api/service/refunds': many(refund(), 'id') }],
  ['customers waiting for sales and marketing', PRIYA, '/portal/sales', { 'GET /api/sales/requests': many(WAITING, 'requestId') }],
  ['the days away', LUIS, '/portal/operations/calendar', { 'GET /api/operations/calendar': { today: '2027-01-25', days: [] }, 'GET /api/people/days-away': { ...AWAY, away: many(AWAY_DAY, 'id') } }],
  ['what we learned', may(DANA, 'lessons.read'), '/portal/operations/what-we-learned', { 'GET /api/lessons': many(LESSON, 'id') }],
  ['the incidents', A_SECURITY_CHIEF, '/portal/security/incidents', { 'GET /api/security/incidents': many(INCIDENT, 'id') }],
  ['the test results', may(A_DEVELOPER, 'technology.test-results.read'), '/portal/technology/test-results', { 'GET /api/technology/test-results': many(RUN, 'id') }],
])('a long list comes 20 rows at a time: %s', async (what, who, path, routes) => {
  backend(who, { ...PORTALS, ...routes });
  open(path);
  const pages = await screen.findByRole('navigation', { name: new RegExp(`^Pages of ${what}$`) });
  expect(within(pages).getByRole('status')).toHaveTextContent('Showing 1 to 20 of 21');
  await userEvent.click(within(pages).getByRole('button', { name: 'Next' }));
  expect(within(pages).getByRole('status')).toHaveTextContent('Showing 21 to 21 of 21');
});

// ------------------------------------------------------------------ a cell on a phone

const WEEK = { from: '2027-03-01', to: '2027-03-07', asked: 3, gotAPrice: 2, signed: 1, finished: 2, closed: 3 };
const RESULTS = {
  week: WEEK,
  weekBefore: { ...WEEK, from: '2027-02-22', to: '2027-02-28', signed: 2 },
  closedWhy: [],
  closedWhyBefore: [],
  money: { salesSignedCents: 300000, paymentsCents: 450000, refundsCents: 150000, supplierBillsCents: 140000 },
  moneyBefore: { salesSignedCents: 600000, paymentsCents: 300000, refundsCents: 0, supplierBillsCents: 0 },
  waits: null,
  goals: [],
  weeks: [WEEK],
  thisWeek: '2027-03-01',
  youMaySetGoals: true,
};
const ACCOUNT = { id: 20, email: 'jordan.lee@example.com', name: 'Jordan Lee', kind: 'customer', roles: null, open: true, shownOnSignIn: false, pausedUntil: '2027-01-13T15:15:00Z', signedIn: 1 };
const REFUSED_LINE = { id: 90, at: '2027-01-13T15:01:00Z', who: 'Priya Raman', role: 'Sales specialist', what: 'Tried to see the accounts, and was refused', record: null, refused: true };

// On a phone a cell of these tables is a grid: the name of the column, then one place for the answer.
test.each<[string, Session, string, Record<string, unknown>]>([
  ['Refunds that are decided', RUTH, '/portal/service/refunds', { 'GET /api/service/refunds': [refund()] }],
  ['Accounts', A_SECURITY_CHIEF, '/portal/security/accounts', { 'GET /api/security/accounts': [ACCOUNT] }],
  ['History', A_SECURITY_CHIEF, '/portal/security/history', { 'GET /api/security/history': { lines: [REFUSED_LINE], page: 1, pages: 1, found: 1 } }],
  ['Projects you run', ELENA, '/portal/projects/my-projects', { 'GET /api/projects': [{ ...PROJECT, late: true }] }],
  ['What the customer bought', DANA, '/portal/operations/jobs/1', { 'GET /api/operations/jobs/1': job() }],
  ["The week's funnel", THE_CEO, '/portal/executive', { 'GET /api/executive/results': RESULTS }],
])('on a phone each cell stays in one piece beside the name of its column: %s', async (table, who, path, routes) => {
  backend(who, { ...PORTALS, ...routes });
  open(path);
  const cells = within(await screen.findByRole('table', { name: table })).getAllByRole('cell');
  const fallApart = cells.filter((cell) => cell.children.length > 0 && cell.childNodes.length > 1);
  expect(fallApart.map((cell) => cell.textContent)).toEqual([]);
});

// ------------------------------------------------------------------ a double click

const A_CHANGE = { id: 7, kind: 'Promotion', personId: 9, person: 'Dana Brooks', what: 'A promotion to Installation manager', pay: null, why: 'She leads the crew already.', proposedBy: 'Dove Hawkridge', proposedAt: '2027-01-13T15:00:00Z', state: 'Waiting', decidedBy: null, decidedAt: null, whoDecides: 'The founder', youMayDecide: true };
const myPage = (toDecide: object[]) => ({
  page: { id: 2, name: 'Victor Adeyemi', workEmail: 'victor.adeyemi@homeification.example', avatar: 'b', you: true, roles: [], training: [], may: { privateData: false, pay: false, daysAway: false, changeRoles: false, changePay: false }, rolesToGive: [], waiting: [] },
  privateData: { address: null, phone: null, emergencyContact: null },
  pay: { employment: [], roleFromCents: null, roleToCents: null, lowestCents: 1500 },
  daysAway: [],
  team: null,
  toDecide,
});

/** The second click of a double click lands on another button, as when the first row has gone. */
async function doubleClickOver(first: HTMLElement, second: HTMLElement) {
  await userEvent.setup({ delay: 20 }).pointer([
    { target: first, keys: '[MouseLeft]' },
    { target: second, keys: '[MouseLeft]' },
  ]);
}

test('a double click pays one refund, and not the next one that takes its place', async () => {
  const paid: number[] = [];
  const two = [TO_PAY, { ...TO_PAY, id: 2, customer: 'Jo Bauer' }];
  const pay = (id: number) => () => {
    paid.push(id);
    return two.filter((row) => row.id !== id);
  };
  backend(AMARA, { ...PORTALS, 'GET /api/finance/payments': [], 'GET /api/finance/refunds': two, 'POST /api/finance/refunds/1/pay': pay(1), 'POST /api/finance/refunds/2/pay': pay(2) });
  open('/portal/finance/payments');
  await doubleClickOver(await screen.findByRole('button', { name: /^Pay the refund .* Maya Okafor$/ }), screen.getByRole('button', { name: /^Pay the refund .* Jo Bauer$/ }));
  expect(await screen.findByText(/^You paid \$50 back to Maya Okafor/)).toBeInTheDocument();
  expect(paid).toEqual([1]);
});

test('a double click pays one supplier bill, and not the next one that takes its place', async () => {
  const paid: number[] = [];
  const two = [BILL, { ...BILL, id: 3, customer: 'Jo Bauer' }];
  const pay = (id: number) => () => {
    paid.push(id);
    return two.filter((row) => row.id !== id);
  };
  backend(AMARA, { ...PORTALS, 'GET /api/finance/supplier-bills': two, 'POST /api/finance/supplier-bills/2/pay': pay(2), 'POST /api/finance/supplier-bills/3/pay': pay(3) });
  open('/portal/finance/supplier-bills');
  await doubleClickOver(await screen.findByRole('button', { name: /^Pay the supplier .* Maya Okafor's order$/ }), screen.getByRole('button', { name: /^Pay the supplier .* Jo Bauer's order$/ }));
  expect(await screen.findByText(/^You paid the supplier/)).toHaveTextContent("Maya Okafor's order");
  expect(paid).toEqual([2]);
});

test('a double click takes back one day away', async () => {
  const removed: number[] = [];
  const both = { ...AWAY, away: [AWAY_DAY, { ...AWAY_DAY, id: 10, day: '2027-01-27' }] };
  const remove = (id: number) => () => {
    removed.push(id);
    return { ...both, away: both.away.filter((row) => row.id !== id) };
  };
  backend(LUIS, { ...PORTALS, 'GET /api/operations/calendar': { today: '2027-01-25', days: [] }, 'GET /api/people/days-away': both, 'DELETE /api/people/days-away/9': remove(9), 'DELETE /api/people/days-away/10': remove(10) });
  open('/portal/operations/calendar');
  await doubleClickOver(await screen.findByRole('button', { name: /on Tuesday, January 26$/ }), screen.getByRole('button', { name: /on Wednesday, January 27$/ }));
  expect(await screen.findByText('Dana Brooks is not away on Tuesday, January 26 any more.')).toBeInTheDocument();
  expect(removed).toEqual([9]);
});

test('a double click signs out one person, and not the next one on the list', async () => {
  const ended: number[] = [];
  const session = { id: 6, accountId: 4, name: 'Priya Raman', email: 'priya.raman@homeification.example', roles: 'Sales specialist', since: '2027-01-13T15:00:00Z', until: '2027-01-13T23:00:00Z', you: false };
  const both = [session, { ...session, id: 7, name: 'Marcus Bell' }];
  const end = (id: number) => () => {
    ended.push(id);
    return both.filter((row) => row.id !== id);
  };
  backend(A_SECURITY_CHIEF, { ...PORTALS, 'GET /api/security/sessions': both, 'POST /api/security/sessions/6/end': end(6), 'POST /api/security/sessions/7/end': end(7) });
  open('/portal/security/signed-in');
  await doubleClickOver(await screen.findByRole('button', { name: /^Sign out Priya Raman/ }), screen.getByRole('button', { name: /^Sign out Marcus Bell/ }));
  expect(await screen.findByText('Priya Raman is signed out.')).toBeInTheDocument();
  expect(ended).toEqual([6]);
});

test('a double click decides one change, and not the next one that takes its place', async () => {
  const decided: number[] = [];
  const both = [A_CHANGE, { ...A_CHANGE, id: 8, person: 'Birch Dunmore' }];
  const decide = (id: number) => () => {
    decided.push(id);
    return myPage(both.filter((row) => row.id !== id));
  };
  backend(THE_CEO, { ...PORTALS, 'GET /api/people/me': myPage(both), 'POST /api/people/changes/7/decide': decide(7), 'POST /api/people/changes/8/decide': decide(8) });
  open('/portal/executive/me');
  await doubleClickOver(await screen.findByRole('button', { name: /^Approve: .* Dana Brooks$/ }), screen.getByRole('button', { name: /^Approve: .* Birch Dunmore$/ }));
  expect(await screen.findByText(/^Approved: .* Dana Brooks\.$/)).toBeInTheDocument();
  expect(decided).toEqual([7]);
});

test('a double click on "Stop selling" stops it, and does not start it again', async () => {
  const sent: boolean[] = [];
  backend(TESS, {
    ...PORTALS,
    'GET /api/product/price-guide': { pieces: PIECES },
    'POST /api/product/price-guide/5': (body: unknown) => {
      const { sold } = body as { sold: boolean };
      sent.push(sold);
      return { pieces: PIECES.map((piece) => (piece.id === 5 ? { ...piece, sold } : piece)) };
    },
  });
  open('/portal/product/price-guide');
  await userEvent.setup({ delay: 20 }).dblClick(await screen.findByRole('button', { name: 'Stop selling Hub' }));
  expect(await screen.findByText('We no longer sell: Hub.')).toBeInTheDocument();
  expect(sent).toEqual([false]);
});

test('a double click on "Called, no answer" saves one call, also when the first is saved at once', async () => {
  let calls = 0;
  backend(PRIYA, {
    ...PORTALS,
    'GET /api/customers/5/record': record({ actions: ['no-answer'] }),
    'POST /api/sales/requests/1/no-answer': () => {
      calls += 1;
      return record({ actions: ['no-answer'], seen: { statusId: 9, calls: 3 } });
    },
  });
  open('/portal/sales/customers/5');
  await userEvent.setup({ delay: 20 }).dblClick(await screen.findByRole('button', { name: 'Called, no answer' }));
  expect(await screen.findByText(/^Saved the call\./)).toBeInTheDocument();
  expect(calls).toBe(1);
});

// ------------------------------------------------------------------ the menu

test('a click in the menu keeps the focus on the link, and does not ask for the portal again', async () => {
  const pretend = backend(SAM, { ...PORTALS });
  open('/portal/service');
  const menu = await screen.findByRole('navigation', { name: 'The service department: pages' });
  const link = within(menu).getAllByRole('link')[1];
  await userEvent.click(link);
  await waitFor(() => expect(link).toHaveAttribute('aria-current', 'page'));
  expect(link).toBeInTheDocument();
  expect(link).toHaveFocus();
  expect(pretend.mock.calls.filter(([address]) => String(address) === '/api/portals/service')).toHaveLength(1);
});

// ------------------------------------------------------------------ from one ticket to the next

const WITH_ANOTHER = { ...SAMS, beside: { ...SAMS.beside!, otherTickets: [{ ticketId: 5, firstWords: 'A plug clicks.', status: 'New', opened: '2027-02-11T15:00:00Z' }] } };
const THE_OTHER = ticket({ ticketId: 5, messages: [{ ...SHE_WROTE, id: 9, text: 'A plug clicks.' }] });

test('the next ticket opens without the note of the one before it', async () => {
  backend(SAM, { ...PORTALS, 'GET /api/service/tickets/4': { ...WITH_ANOTHER, actions: ['take'] }, 'POST /api/service/tickets/4/take': WITH_ANOTHER, 'GET /api/service/tickets/5': THE_OTHER });
  open('/portal/service/tickets/4');
  await userEvent.click(await screen.findByRole('button', { name: 'Take this ticket' }));
  expect(await screen.findByText('You have this ticket now.')).toBeInTheDocument();
  await userEvent.click(screen.getByRole('link', { name: 'A plug clicks.' }));
  expect(await screen.findByText('Take this ticket to answer it.')).toBeInTheDocument();
  expect(screen.queryByText('You have this ticket now.')).not.toBeInTheDocument();
});

test('an answer that comes after the reader went to the next ticket does not replace that ticket', async () => {
  let finish: (value: Response) => void = () => {};
  backend(SAM, {
    ...PORTALS,
    'GET /api/service/tickets/4': { ...WITH_ANOTHER, actions: ['take'] },
    'POST /api/service/tickets/4/take': () => new Promise<Response>((resolve) => (finish = resolve)),
    'GET /api/service/tickets/5': THE_OTHER,
  });
  open('/portal/service/tickets/4');
  await userEvent.click(await screen.findByRole('button', { name: 'Take this ticket' }));
  await userEvent.click(screen.getByRole('link', { name: 'A plug clicks.' }));
  await waitFor(() => expect(screen.getByRole('list', { name: 'Messages' })).toHaveTextContent('A plug clicks.'));
  finish(answer(200, WITH_ANOTHER));
  await new Promise((resolve) => setTimeout(resolve, 50));
  expect(screen.getByRole('list', { name: 'Messages' })).toHaveTextContent('A plug clicks.');
  expect(screen.queryByText('You have this ticket now.')).not.toBeInTheDocument();
});

// ------------------------------------------------------------------ what someone typed

test('saving a call keeps the answer someone is writing to the same ticket', async () => {
  const call = { id: 1, requestId: 1, at: '2027-02-10T15:00:00Z', by: 'Sam Carter', answered: false, about: null };
  backend(SAM, { ...PORTALS, 'GET /api/service/tickets/4': SAMS, 'POST /api/service/tickets/4/call': { ...SAMS, calls: [call], seen: { statusId: 1, changes: 2 } } });
  const user = userEvent.setup();
  open('/portal/service/tickets/4');
  await user.type(await screen.findByRole('textbox', { name: /Your answer/ }), 'Hi Maya. Try this first.');
  const form = screen.getByRole('form', { name: 'Save a call' });
  await user.click(within(form).getByRole('radio', { name: 'No answer' }));
  await user.click(within(form).getByRole('button', { name: 'Save the call' }));
  expect(await screen.findByRole('list', { name: 'Calls about this ticket' })).toBeInTheDocument();
  expect(screen.getByRole('textbox', { name: /Your answer/ })).toHaveValue('Hi Maya. Try this first.');
  // The call itself is saved, so its form is empty again.
  expect(within(screen.getByRole('form', { name: 'Save a call' })).getByRole('radio', { name: 'No answer' })).not.toBeChecked();
});

test('saving a call keeps the plan for the fix that someone is filling in', async () => {
  const start = job({ status: 'Something to fix', today: false, actions: ['call', 'plan-fix'], testing: onRecord({ rounds: [TUESDAY], fixes: [fix()] }), seen: { statusId: 14, changes: 3 } });
  backend(DANA, { ...PORTALS, 'GET /api/operations/jobs/1': start, 'POST /api/operations/jobs/1/call': { ...start, seen: { statusId: 14, changes: 4 } } });
  const user = userEvent.setup();
  open('/portal/operations/jobs/1');
  await user.type(within(await screen.findByRole('form', { name: 'Plan the fix' })).getByLabelText('Day'), '2027-01-28');
  const form = screen.getByRole('form', { name: 'Save a call' });
  await user.click(within(form).getByRole('radio', { name: 'No answer' }));
  await user.click(within(form).getByRole('button', { name: 'Save the call' }));
  expect(await screen.findByText('The call is saved on the record.')).toBeInTheDocument();
  expect(within(screen.getByRole('form', { name: 'Plan the fix' })).getByLabelText('Day')).toHaveValue('2027-01-28');
});

// ------------------------------------------------------------------ what a number field accepts

function record(request: Record<string, unknown>) {
  const status = { id: 9, status: 'Photos received', since: '2027-01-15T15:00:00Z', whoHasIt: 'Priya Raman, Sales specialist', waitingFor: 'Sales and Marketing', reason: null, lastedSeconds: 3600 };
  return {
    customer: { id: 5, firstName: 'Maya', lastName: 'Okafor', phone: '717-555-0101', email: 'maya.okafor@example.com' },
    homes: [{ id: 1, address: '12 Orchard Road', zipCode: '17011', ownsOrRents: 'Owns', kind: 'House' }],
    requests: [
      {
        id: 1, homeId: 1, picked: 'I want to automate my home', arrived: '2027-01-13T00:42:00Z', heardFrom: null, status: 'Photos received', whoHasIt: 'Priya Raman, Sales specialist',
        waitingFor: 'Sales and Marketing', statuses: [status], callAt: null, callWords: null, toDo: null, late: false, answered: null, calls: [], requirements: null, actions: [],
        seen: { statusId: 9, calls: 2 }, homeCheck: MAYAS_CHECK, visit: null, quotes: [], quoteDraft: null, priceQuestions: [], customerQuestion: null, ...request,
      },
    ],
    notes: [], emails: [], timeline: [],
  };
}

test('a quote is not sent while a number in it is not a number', async () => {
  const sent = vi.fn(() => record({}));
  const draft = { pieces: PIECES, suggested: MAYAS_SUGGESTED, electrician: '', visitCreditCents: 0, checkAboveCents: 500000 };
  backend(PRIYA, { ...PORTALS, 'GET /api/customers/5/record': record({ actions: ['quote'], quoteDraft: draft }), 'POST /api/sales/requests/1/quote': sent });
  const user = userEvent.setup();
  open('/portal/sales/customers/5');
  await user.click(await screen.findByRole('button', { name: 'Write the quote' }));
  const form = screen.getByRole('form', { name: 'The quote for Maya' });
  const hubs = within(form).getByLabelText('Hub: how many');
  await user.clear(hubs);
  await user.type(hubs, 'one');
  await user.click(within(form).getByRole('button', { name: /^Send this price/ }));
  expect(within(form).getByRole('alert')).toHaveTextContent('"Hub": type how many as a whole number, or 0.');
  expect(sent).not.toHaveBeenCalled();
});

test('outlets for an electrician are not saved while a number is not a number', async () => {
  const sent = vi.fn(() => record({}));
  backend(PRIYA, { ...PORTALS, 'GET /api/customers/5/record': record({ actions: ['electrician'] }), 'POST /api/sales/requests/1/electrician': sent });
  const user = userEvent.setup();
  open('/portal/sales/customers/5');
  await user.click(await screen.findByRole('button', { name: 'Mark outlets for an electrician' }));
  const form = screen.getByRole('form', { name: 'Outlets for an electrician first' });
  await user.type(within(form).getByLabelText('Kitchen: outlets for an electrician'), 'two');
  await user.click(within(form).getByRole('button', { name: 'Save the outlets for an electrician' }));
  expect(within(form).getByRole('alert')).toHaveTextContent('Kitchen: type how many outlets as a whole number, or leave it empty.');
  expect(sent).not.toHaveBeenCalled();
});

// ------------------------------------------------------------------ the note and the error beside the work

test('"nobody is home" says that it is recorded', async () => {
  const before = job({ status: 'Ready to install', actions: ['start', 'nobody-home'] });
  backend(DANA, { ...PORTALS, 'GET /api/operations/jobs/1': before, 'POST /api/operations/jobs/1/nobody-home': { ...before, actions: [] } });
  const user = userEvent.setup();
  open('/portal/operations/jobs/1');
  const form = await screen.findByRole('form', { name: 'Nobody is home' });
  await user.click(within(form).getByRole('checkbox', { name: 'I called Maya, and nobody answered' }));
  await user.click(within(form).getByRole('checkbox', { name: 'I waited 15 minutes at the door' }));
  await user.click(within(form).getByRole('button', { name: 'Record that nobody was home' }));
  expect(await screen.findByText('Recorded. We emailed Maya, who picks a new day on their own page.')).toBeInTheDocument();
});

const OPEN_DAY = { day: '2027-01-19', installations: 2, installationsTaken: 1, visits: 2, morningBooked: 1, afternoonBooked: 0 };
const OUTLETS = { columns: [{ behaviour: 'Always on', rule: 'We never cut the power', machines: [{ id: 1, name: 'Fridge' }] }] };
const STEPS = { steps: [{ id: 1, position: 1, whatToDo: 'Go from room to room.', whatToPhotograph: null }] };
const NO = answer(400, { message: 'The backend says no.' });

test.each<[string, Session, string, Record<string, unknown>, string, string]>([
  ['an open day', LUIS, '/portal/operations/open-days', { 'GET /api/operations/open-days': [OPEN_DAY], 'POST /api/operations/open-days/2027-01-19': NO }, 'Change Tuesday, January 19', 'Save the day'],
  ['the price guide', TESS, '/portal/product/price-guide', { 'GET /api/product/price-guide': { pieces: PIECES }, 'POST /api/product/price-guide/5': NO }, 'Change Hub', 'Save'],
  ['the outlet guide', TESS, '/portal/product/outlet-guide', { 'GET /api/product/outlet-guide': OUTLETS, 'POST /api/product/outlet-guide/1': NO }, 'Change Fridge', 'Save'],
  ['the home-check guide', SERVICES_SPECIALIST, '/portal/product/home-check-guide', { 'GET /api/home-check-guide': STEPS, 'POST /api/product/home-check-guide/1': NO }, 'Change step 1', 'Save the step'],
])('"Cancel" takes the error away with the form it was about: %s', async (_what, who, path, routes, change, save) => {
  backend(who, { ...PORTALS, ...routes });
  const user = userEvent.setup();
  open(path);
  await user.click(await screen.findByRole('button', { name: change }));
  const form = screen.getByRole('form', { name: change });
  await user.click(within(form).getByRole('button', { name: save }));
  expect(await screen.findByRole('alert')).toHaveTextContent('The backend says no.');
  await user.click(within(form).getByRole('button', { name: /^Cancel/ }));
  expect(screen.queryByRole('alert')).not.toBeInTheDocument();
});

test('a day away that is refused is not shown beside the note of the one before it', async () => {
  const both = { ...AWAY, away: [AWAY_DAY, { ...AWAY_DAY, id: 10, day: '2027-01-27' }] };
  backend(LUIS, { ...PORTALS, 'GET /api/operations/calendar': { today: '2027-01-25', days: [] }, 'GET /api/people/days-away': both, 'DELETE /api/people/days-away/9': { ...both, away: [both.away[1]] }, 'DELETE /api/people/days-away/10': NO });
  const user = userEvent.setup();
  open('/portal/operations/calendar');
  await user.click(await screen.findByRole('button', { name: /on Tuesday, January 26$/ }));
  expect(await screen.findByText('Dana Brooks is not away on Tuesday, January 26 any more.')).toBeInTheDocument();
  await user.click(screen.getByRole('button', { name: /on Wednesday, January 27$/ }));
  expect(await screen.findByRole('alert')).toHaveTextContent('The backend says no.');
  expect(screen.queryByText('Dana Brooks is not away on Tuesday, January 26 any more.')).not.toBeInTheDocument();
});

test('a decision that is refused on "My page" is not shown beside the note of the one before it', async () => {
  const other = { ...A_CHANGE, id: 8, person: 'Birch Dunmore' };
  backend(THE_CEO, { ...PORTALS, 'GET /api/people/me': myPage([A_CHANGE, other]), 'POST /api/people/changes/7/decide': myPage([other]), 'POST /api/people/changes/8/decide': NO });
  const user = userEvent.setup();
  open('/portal/executive/me');
  await user.click(await screen.findByRole('button', { name: /^Approve: .* Dana Brooks$/ }));
  expect(await screen.findByText(/^Approved: .* Dana Brooks\.$/)).toBeInTheDocument();
  await user.click(screen.getByRole('button', { name: /^Approve: .* Birch Dunmore$/ }));
  expect(await screen.findByRole('alert')).toHaveTextContent('The backend says no.');
  expect(screen.queryByText(/^Approved: /)).not.toBeInTheDocument();
});

test('a goal that is refused is not shown beside "The goal is set."', async () => {
  let tries = 0;
  backend(THE_CEO, { ...PORTALS, 'GET /api/executive/results': RESULTS, 'POST /api/executive/goals': () => (++tries === 1 ? RESULTS : NO) });
  const user = userEvent.setup();
  open('/portal/executive');
  await openTab('Goals');
  const setOne = async () => {
    const form = screen.getByRole('form', { name: 'Set a goal' });
    for (const [label, value] of [['Where we stand today, each week', '85'], ['The goal, each week', '110'], ['By when?', '2027-12-31']]) {
      await user.clear(within(form).getByLabelText(label));
      await user.type(within(form).getByLabelText(label), value);
    }
    await user.click(within(form).getByRole('button', { name: 'Set the goal' }));
  };
  await setOne();
  expect(await screen.findByText('The goal is set.')).toBeInTheDocument();
  await setOne();
  expect(await screen.findByRole('alert')).toHaveTextContent('The backend says no.');
  expect(screen.queryByText('The goal is set.')).not.toBeInTheDocument();
});

// ------------------------------------------------------------------ the keyboard

test('"The week before" keeps the focus while the next week loads, so it can be pressed again', async () => {
  backend(THE_CEO, { ...PORTALS, 'GET /api/executive/results': RESULTS, 'GET /api/executive/results?week=2027-02-22': { ...RESULTS, week: RESULTS.weekBefore } });
  const user = userEvent.setup();
  open('/portal/executive');
  await user.click(await screen.findByRole('button', { name: 'The week before' }));
  expect(await screen.findByText(/February 22, 2027/, { selector: 'p strong' })).toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'The week before' })).toHaveFocus();
});

test('"The week before" pressed twice goes two weeks back, also while the first one still loads', async () => {
  const twoBack = vi.fn(() => ({ ...RESULTS, week: RESULTS.weekBefore }));
  backend(THE_CEO, {
    ...PORTALS,
    'GET /api/executive/results': RESULTS,
    'GET /api/executive/results?week=2027-02-22': () => new Promise(() => {}),
    'GET /api/executive/results?week=2027-02-15': twoBack,
  });
  const user = userEvent.setup();
  open('/portal/executive');
  await user.click(await screen.findByRole('button', { name: 'The week before' }));
  expect(screen.getByText(/February 22, 2027/, { selector: 'p strong' })).toBeInTheDocument();
  await user.click(screen.getByRole('button', { name: 'The week before' }));
  await waitFor(() => expect(twoBack).toHaveBeenCalledTimes(1));
});

test('the pages of the history keep the focus on "Next" while the next lines load', async () => {
  const lines = Array.from({ length: 50 }, (_, index) => ({ ...REFUSED_LINE, id: 200 - index }));
  backend(A_SECURITY_CHIEF, { ...PORTALS, 'GET /api/security/history': { lines, page: 1, pages: 3, found: 120 }, 'GET /api/security/history?page=2': { lines, page: 2, pages: 3, found: 120 } });
  const user = userEvent.setup();
  open('/portal/security/history');
  await user.click(await screen.findByRole('button', { name: 'Page 2' }));
  await user.click(screen.getByRole('button', { name: 'Next' }));
  expect(await screen.findByText('120 lines, the newest first. Page 3 of 5.')).toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Next' })).toHaveFocus();
});

test('Tab stays inside a photo that is open', async () => {
  backend(SAM, { ...PORTALS, 'GET /api/customers/5/record': record({}) });
  const user = userEvent.setup();
  open('/portal/service/customers/5');
  await openTab('Request');
  await user.click(screen.getByRole('button', { name: 'Enlarge: Outlet, Kitchen: kitchen-outlet.png' }));
  const close = within(screen.getByRole('dialog')).getByRole('button', { name: 'Close' });
  await user.tab();
  expect(close).toHaveFocus();
  await user.tab({ shift: true });
  expect(close).toHaveFocus();
});
