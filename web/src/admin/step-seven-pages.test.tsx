import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import type { HandedCustomer, JobRow, LastPaymentRow, ProjectListed } from '../shared/api';
import { BIRCH_COMES, DANA_COMES, job, piece, project } from '../shared/step-six-fixtures';
import { DONE, fix, LINES, onRecord, OPEN, PAID, PLANNED, SIGNED, THURSDAY, TUESDAY } from '../shared/step-seven-fixtures';
import { A_FINANCE_READER, AMARA, answer, backend, DANA, ELENA, foldOf, open, openFold, openTab, panel, pretendBrowser, SAM } from '../shared/test-backend';

// Step 7 of the journey in the admin portal: the jobs while a customer tests, the fix, Finance's
// last payments, the project to close, Customer Service's customers, and the record.

function portal(key: string, name: string) {
  return { [`GET /api/portals/${key}`]: { key, name, ledBy: null, teams: [] } };
}
const OPERATIONS = portal('operations', 'Operations');
const FINANCE = { ...portal('finance', 'Finance'), 'GET /api/finance/payments': [] as unknown, 'GET /api/finance/refunds': [] as unknown };
const PROJECTS = portal('projects', 'Project Management');
const SERVICE = { ...portal('service', 'Customer Service'), 'GET /api/service/questions': [] as unknown };

const SENSOR = piece({ id: 2, roomId: 8, room: 'Kitchen', pieceKey: 'sensor', piece: 'Sensors that turn off the lights', howMany: 1, controls: 'The lights' });
const HOME = [
  { id: 7, name: 'Living room', outside: false, suggested: [], installed: [piece()] },
  { id: 8, name: 'Kitchen', outside: false, suggested: [], installed: [SENSOR] },
];

function testingJob(status: string, more: Parameters<typeof job>[0] = {}) {
  return job({ status, today: false, rooms: HOME, actions: [], whyNotFinish: null, seen: { statusId: 14, changes: 3 }, ...more });
}

beforeEach(pretendBrowser);
afterEach(() => vi.unstubAllGlobals());

const JOB_ROW: JobRow = { requestId: 1, customerId: 5, customer: 'Maya Okafor', address: '123 Example Street, 17011', phone: '717-555-0142', day: '2027-01-26', status: 'Something to fix', yourRole: 'Installation specialist', yours: true, today: false, team: [DANA_COMES, BIRCH_COMES], toDo: 'Call Maya, and plan the fix', late: false };

test('"My jobs" puts a list with a No first, then today, then the customers who are testing', async () => {
  backend(DANA, {
    ...OPERATIONS,
    'GET /api/operations/jobs': [
      { ...JOB_ROW, requestId: 3, customer: 'Ana Silva', status: 'Ready to install', today: true, toDo: null },
      { ...JOB_ROW, requestId: 2, customer: 'Jordan Lee', status: 'Testing', toDo: 'Call Jordan, and offer to go through the list together', late: true },
      JOB_ROW,
    ],
  });
  open('/portal/operations/jobs');
  const toFix = await screen.findByRole('list', { name: 'Something to fix' });
  expect(toFix).toHaveTextContent('Maya Okafor Something to fixCall Maya, and plan the fix Installed on Tuesday, January 26');
  expect(within(toFix).getByRole('link', { name: 'Open the job at Maya Okafor' })).toHaveAttribute('href', '/portal/operations/jobs/1');
  expect(screen.getByRole('list', { name: 'Jobs today' })).toHaveTextContent('Ana Silva');
  expect(screen.getByRole('list', { name: 'Customers who are testing' })).toHaveTextContent('Jordan Lee TestingCall Jordan, and offer to go through the list together Late');
  expect(screen.getAllByRole('heading', { level: 3 }).map((h) => h.textContent)).toEqual(['Something to fix', 'Today', 'Customers who are testing', 'Next']);
  expect(screen.getByText('No job is planned for you after today.')).toBeInTheDocument();
});

test('"Testing": the installation specialist saves a call, and enters the answers with the customer on the phone', async () => {
  const start = testingJob('Testing', { actions: ['call', 'answers'], testing: onRecord(), toDo: 'Call Maya, and offer to go through the list together' });
  const called = vi.fn(() => ({ ...start, seen: { statusId: 14, changes: 3 } }));
  const entered = vi.fn(() => testingJob('Something to fix', { actions: ['call', 'plan-fix', 'do-fix'], testing: onRecord({ rounds: [{ ...TUESDAY, enteredBy: 'Dana Brooks' }], fixes: [fix()] }), toDo: 'Call Maya, and plan the fix' }));
  backend(DANA, { ...OPERATIONS, 'GET /api/operations/jobs/1': start, 'POST /api/operations/jobs/1/call': called, 'POST /api/operations/jobs/1/answers': entered });
  open('/portal/operations/jobs/1');
  const user = userEvent.setup();
  expect(await screen.findByRole('heading', { level: 3, name: 'Maya is testing' })).toBeInTheDocument();
  expect(screen.getByText('Call Maya, and offer to go through the list together')).toBeInTheDocument();
  expect(screen.getByText("Maya has this list of things to try, and hasn't sent it yet:")).toBeInTheDocument();
  expect(screen.getByText(/Maya signs and pays on their own page, and only when every answer is Yes\./)).toBeInTheDocument();

  const call = screen.getByRole('form', { name: 'Save a call' });
  await user.click(within(call).getByRole('button', { name: 'Save the call' }));
  expect(within(call).getByRole('alert')).toHaveTextContent("Choose: Maya answered, or didn't.");
  await user.click(within(call).getByRole('radio', { name: 'Yes' }));
  await user.click(within(call).getByRole('button', { name: 'Save the call' }));
  expect(within(call).getByRole('alert')).toHaveTextContent('Write what Maya said.');
  await user.type(within(call).getByRole('textbox', { name: 'What Maya said' }), 'She had no time yet.');
  await user.dblClick(within(call).getByRole('button', { name: 'Save the call' }));
  await waitFor(() => expect(called).toHaveBeenCalledTimes(1));
  expect(called).toHaveBeenCalledWith({ seen: { statusId: 14, changes: 3 }, answered: true, about: 'She had no time yet.' });
  expect(await screen.findByRole('status')).toHaveTextContent('The call is saved on the record.');

  await user.click(screen.getByText('Go through the list with Maya on the phone'));
  const together = screen.getByRole('form', { name: 'The list, with the customer on the phone' });
  expect(together).toHaveTextContent('Type what Maya says, never what you think.');
  await user.click(within(together).getByRole('button', { name: "Save Maya's answers" }));
  expect(within(together).getByRole('alert')).toHaveTextContent('Choose Yes or No for every line.');
  const groups = within(together).getAllByRole('group');
  await user.click(within(groups[0]).getByRole('radio', { name: 'Yes, it works' }));
  await user.click(within(groups[1]).getByRole('radio', { name: "No, it doesn't" }));
  await user.type(within(groups[1]).getByRole('textbox'), "Not in one of the kids' rooms.");
  await user.click(within(groups[2]).getByRole('radio', { name: 'Yes, it works' }));
  await user.click(within(together).getByRole('button', { name: "Save Maya's answers" }));
  await waitFor(() => expect(entered).toHaveBeenCalledWith({ seen: { statusId: 14, changes: 3 }, answers: TUESDAY.answers }));
  expect(await screen.findByRole('heading', { level: 3, name: 'Something to fix' })).toBeInTheDocument();
  expect(screen.getByText('Tue, Jan 26, 10:00 pm: Dana Brooks entered the answers with the customer on the phone.')).toBeInTheDocument();
});

test('"Something to fix": the fix is planned with a day, a time and who goes', async () => {
  const start = testingJob('Something to fix', { actions: ['call', 'plan-fix', 'do-fix'], testing: onRecord({ rounds: [TUESDAY], fixes: [fix()] }), toDo: 'Plan the fix' });
  const planned = vi.fn(() => ({ ...start, testing: onRecord({ rounds: [TUESDAY], fixes: [PLANNED] }), toDo: 'Go back on Thursday, January 28, at 5:30 pm', seen: { statusId: 14, changes: 4 } }));
  backend(DANA, { ...OPERATIONS, 'GET /api/operations/jobs/1': start, 'POST /api/operations/jobs/1/plan-fix': planned });
  open('/portal/operations/jobs/1');
  const user = userEvent.setup();
  const form = await screen.findByRole('form', { name: 'Plan the fix' });
  const rows = within(screen.getByRole('table', { name: 'The test list, round by round' })).getAllByRole('row');
  expect(rows[2]).toHaveTextContent('Lights off when nobody is in the roomLeave each room, and wait ten minutesNo: "Not in one of the kids\' rooms."');
  expect(screen.getByRole('list', { name: 'Fixes' })).toHaveTextContent("To fix: Lights off when nobody is in the room: Not in one of the kids' rooms. No time planned yet");
  // Nothing is done before it is planned.
  expect(screen.queryByRole('form', { name: 'What we did' })).not.toBeInTheDocument();
  expect(screen.queryByText('Go through the list with Maya on the phone')).not.toBeInTheDocument();

  await user.click(within(form).getByRole('button', { name: 'Plan the fix' }));
  expect(within(form).getByRole('alert')).toHaveTextContent('Choose the day you go back.');
  await user.type(within(form).getByLabelText('Day'), '2027-01-28');
  await user.click(within(form).getByRole('button', { name: 'Plan the fix' }));
  expect(within(form).getByRole('alert')).toHaveTextContent('Type the time you go back, such as 5:30 pm.');
  await user.type(within(form).getByLabelText('Time'), '17:30');
  await user.click(within(form).getByRole('button', { name: 'Plan the fix' }));
  expect(within(form).getByRole('alert')).toHaveTextContent("Choose who goes: someone of this job's team.");
  await user.selectOptions(within(form).getByRole('combobox', { name: 'Who goes' }), 'Dana Brooks');
  await user.dblClick(within(form).getByRole('button', { name: 'Plan the fix' }));
  await waitFor(() => expect(planned).toHaveBeenCalledTimes(1));
  expect(planned).toHaveBeenCalledWith({ seen: { statusId: 14, changes: 3 }, fixId: 1, day: '2027-01-28', time: '17:30', whoGoesId: 6 });
  expect(await screen.findByRole('status')).toHaveTextContent('The fix is planned. We emailed Maya the day and the time.');
  expect(screen.getByRole('list', { name: 'Fixes' })).toHaveTextContent('Dana Brooks goes back on Thursday, January 28, at 5:30 pm.');
  expect(screen.getByRole('form', { name: 'What we did' })).toBeInTheDocument();
  // The same plan again is nothing to save, and nothing to email.
  await user.click(screen.getByRole('button', { name: 'Change the plan' }));
  expect(planned).toHaveBeenCalledTimes(1);
});

test('in the home: fixed, a broken smart device replaced for free, or taken out and not charged', async () => {
  const start = testingJob('Something to fix', { actions: ['call', 'plan-fix', 'do-fix'], testing: onRecord({ rounds: [TUESDAY], fixes: [PLANNED] }), toDo: 'Fix today, at 5:30 pm' });
  const done = vi.fn(() => testingJob('Testing', { actions: ['call', 'answers'], testing: onRecord({ rounds: [TUESDAY], fixes: [DONE] }), toDo: 'Wait for Maya to try the list', seen: { statusId: 15, changes: 5 } }));
  const refused = vi.fn(() => answer(409, { message: 'This job has changed since you opened it. Look again.' }));
  backend(DANA, { ...OPERATIONS, 'GET /api/operations/jobs/1': start, 'POST /api/operations/jobs/1/do-fix': done, 'GET /api/operations/jobs/2': { ...start, requestId: 2 }, 'POST /api/operations/jobs/2/do-fix': refused });
  const first = open('/portal/operations/jobs/1');
  const user = userEvent.setup();
  const form = await screen.findByRole('form', { name: 'What we did' });
  await user.click(within(form).getByRole('button', { name: 'Save what we did' }));
  expect(within(form).getByRole('alert')).toHaveTextContent('Write what you did. Maya reads it.');
  await user.type(within(form).getByRole('textbox', { name: /What did you do/ }), 'Put the sensor on another wall, away from the curtain.');
  await user.click(within(form).getByRole('button', { name: 'Save what we did' }));
  expect(within(form).getByRole('alert')).toHaveTextContent('Choose what you did: fixed it, replaced a smart device, or took it out.');
  await user.click(within(form).getByRole('radio', { name: 'We fixed it' }));
  await user.dblClick(within(form).getByRole('button', { name: 'Save what we did' }));
  await waitFor(() => expect(done).toHaveBeenCalledTimes(1));
  expect(done).toHaveBeenCalledWith({ seen: { statusId: 14, changes: 3 }, fixId: 1, whatWeDid: 'Put the sensor on another wall, away from the curtain.', outcome: 'Fixed', pieceId: null, pieceIds: null });
  expect(await screen.findByRole('status')).toHaveTextContent('Saved. It cost Maya nothing.');
  expect(screen.getByRole('heading', { level: 3, name: 'Maya is testing' })).toBeInTheDocument();
  expect(screen.getByRole('list', { name: 'Fixes' })).toHaveTextContent('Fixed, on Thu, Jan 28, 5:30 pm: Put the sensor on another wall, away from the curtain. It cost the customer nothing. Dana Brooks');
  expect(screen.queryByRole('form', { name: 'What we did' })).not.toBeInTheDocument();
  first.unmount();

  open('/portal/operations/jobs/2');
  const second = await screen.findByRole('form', { name: 'What we did' });
  await user.type(within(second).getByRole('textbox', { name: /What did you do/ }), 'The sensor was broken.');
  await user.click(within(second).getByRole('radio', { name: /A smart device was broken/ }));
  await user.click(within(second).getByRole('button', { name: 'Save what we did' }));
  expect(within(second).getByRole('alert')).toHaveTextContent('Choose the smart device you replaced.');
  await user.selectOptions(within(second).getByRole('combobox', { name: 'Which smart device was broken?' }), 'Kitchen: 1 x Sensors that turn off the lights (The lights)');
  await user.click(within(second).getByRole('button', { name: 'Save what we did' }));
  await waitFor(() => expect(refused).toHaveBeenCalledWith({ seen: { statusId: 14, changes: 3 }, fixId: 1, whatWeDid: 'The sensor was broken.', outcome: 'Replaced a smart device', pieceId: 2, pieceIds: null }));
  // What the backend refuses is shown, with a way to look again.
  expect((await screen.findAllByRole('alert'))[0]).toHaveTextContent('This job has changed since you opened it. Look again.');

  await user.click(within(second).getByRole('radio', { name: /We can't make it work/ }));
  await user.click(within(second).getByRole('button', { name: 'Save what we did' }));
  expect(within(second).getByRole('alert')).toHaveTextContent('Tick the smart devices you took out.');
  // The hub is never offered: every other smart device talks to it.
  expect(within(second).getAllByRole('checkbox')).toHaveLength(1);
  await user.click(within(second).getByRole('checkbox', { name: 'Kitchen: 1 x Sensors that turn off the lights (The lights)' }));
  await user.click(within(second).getByRole('button', { name: 'Save what we did' }));
  await waitFor(() => expect(refused).toHaveBeenLastCalledWith({ seen: { statusId: 14, changes: 3 }, fixId: 1, whatWeDid: 'The sensor was broken.', outcome: 'Took it out', pieceId: null, pieceIds: [2] }));
});

test('who is not the installation specialist of the job reads it; a finished job shows the signature and the payment', async () => {
  backend(DANA, {
    ...OPERATIONS,
    'GET /api/operations/jobs/1': testingJob('Something to fix', { yours: false, testing: onRecord({ rounds: [TUESDAY], fixes: [PLANNED] }), toDo: 'Go back on Thursday, January 28, at 5:30 pm' }),
    'GET /api/operations/jobs/2': testingJob('Finished', { testing: onRecord({ lines: [LINES[0], { ...LINES[1], takenOut: true }, LINES[2]], rounds: [TUESDAY, THURSDAY], fixes: [{ ...DONE, outcome: 'Took it out' }], signed: SIGNED, money: OPEN }), toDo: null }),
  });
  const reader = open('/portal/operations/jobs/1');
  expect(await screen.findByText('The installation specialist of this job works on it. You can read it.')).toBeInTheDocument();
  expect(screen.getByRole('list', { name: 'Fixes' })).toHaveTextContent('Dana Brooks goes back on Thursday, January 28, at 5:30 pm.');
  expect(screen.queryByRole('form')).not.toBeInTheDocument();
  reader.unmount();

  open('/portal/operations/jobs/2');
  expect(await screen.findByRole('heading', { level: 3, name: 'Maya signed the list' })).toBeInTheDocument();
  expect(screen.getByText(/Maya signed the list on Thu, Jan 28, 9:30 pm, by typing their name: Maya Okafor\./)).toBeInTheDocument();
  expect(screen.getByText('$1,500: $0 paid, $1,500 open')).toBeInTheDocument();
  expect(screen.getByText('Taken out, not charged')).toBeInTheDocument();
  expect(screen.getByRole('list', { name: 'Fixes' })).toHaveTextContent('Taken out, on Thu, Jan 28, 5:30 pm');
  expect(screen.queryByRole('form')).not.toBeInTheDocument();
});

function lastPayment(more: Partial<LastPaymentRow> = {}): LastPaymentRow {
  return {
    requestId: 1, customerId: 5, customer: 'Maya Okafor', phone: '717-555-0142', signedAt: '2027-01-29T02:30:00Z', daysOpen: 30, money: OPEN, calls: 0,
    lastCallAt: null, toDo: 'Agree with Maya on a way to pay in parts', late: true, mayCall: true, mayAgreeParts: true, ...more,
  };
}

test('Finance sees the payments it is waiting for, saves its call, and agrees on a way to pay in parts', async () => {
  const called = vi.fn(() => [lastPayment({ calls: 1, lastCallAt: '2027-02-27T15:00:00Z' })]);
  const plan = { wholeCents: 150000, agreedBy: 'Amara Nwosu', agreedAt: '2027-02-27T15:10:00Z', parts: [1, 2, 3].map((n) => ({ position: n, dueDay: `2027-0${n + 2}-01`, amountCents: 50000, paidAt: null })) };
  const agreed = vi.fn(() => [lastPayment({ calls: 1, toDo: null, late: false, mayAgreeParts: false, money: { ...OPEN, nextCents: 50000, plan } })]);
  backend(AMARA, {
    ...FINANCE,
    'GET /api/finance/last-payments': [lastPayment(), lastPayment({ requestId: 2, customerId: 6, customer: 'Jordan Lee', money: PAID, toDo: null, late: false, mayCall: false, mayAgreeParts: false })],
    'POST /api/finance/last-payments/1/call': called,
    'POST /api/finance/last-payments/1/parts': agreed,
  });
  open('/portal/finance/payments');
  const user = userEvent.setup();
  const waiting = await screen.findByRole('list', { name: "Payments we're waiting for" });
  expect(waiting).toHaveTextContent('Maya Okafor $1,500 openAgree with Maya on a way to pay in parts Late');
  expect(waiting).toHaveTextContent('Open sinceThu, Jan 28, 9:30 pm, day 30');
  expect(waiting).toHaveTextContent('Our callsNone yet');
  expect(within(waiting).getByRole('link', { name: 'Maya Okafor' })).toHaveAttribute('href', '/portal/finance/customers/5');
  expect(within(screen.getByRole('table', { name: 'Last payments that are paid' })).getAllByRole('row')[1]).toHaveTextContent('Jordan LeeThu, Jan 28, 9:30 pm$1,500$1,500');

  // What is typed about the parts is still there after a call is saved.
  await user.type(screen.getByLabelText('The first part is due on'), '2027-04-01');
  await user.click(screen.getByText('Save a call to Maya'));
  const call = screen.getByRole('form', { name: 'Save a call to Maya' });
  await user.click(within(call).getByRole('button', { name: 'Save the call' }));
  expect(within(call).getByRole('alert')).toHaveTextContent("Choose: Maya answered, or didn't.");
  await user.click(within(call).getByRole('radio', { name: 'No answer' }));
  await user.dblClick(within(call).getByRole('button', { name: 'Save the call' }));
  await waitFor(() => expect(called).toHaveBeenCalledTimes(1));
  expect(called).toHaveBeenCalledWith({ calls: 0, answered: false, about: '' });
  expect(await screen.findByText('1, the last on Sat, Feb 27, 10:00 am')).toBeInTheDocument();
  expect(screen.getByLabelText('The first part is due on')).toHaveValue('2027-04-01');
  await user.clear(screen.getByLabelText('The first part is due on'));

  await user.click(screen.getByText('Agree on a way to pay in parts'));
  const parts = screen.getByRole('form', { name: 'A way to pay in parts for Maya' });
  expect(parts).toHaveTextContent('$1,500 in 3 parts: about $500 each.');
  await user.click(within(parts).getByRole('button', { name: 'Save the way to pay' }));
  expect(within(parts).getByRole('alert')).toHaveTextContent('Choose the day of the first part.');
  await user.clear(within(parts).getByRole('spinbutton', { name: 'How many parts' }));
  await user.type(within(parts).getByRole('spinbutton', { name: 'How many parts' }), '1');
  await user.click(within(parts).getByRole('button', { name: 'Save the way to pay' }));
  expect(within(parts).getByRole('alert')).toHaveTextContent('Choose 2 to 12 parts.');
  await user.clear(within(parts).getByRole('spinbutton', { name: 'How many parts' }));
  await user.type(within(parts).getByRole('spinbutton', { name: 'How many parts' }), '3');
  await user.type(within(parts).getByLabelText('The first part is due on'), '2027-03-01');
  await user.click(within(parts).getByRole('button', { name: 'Save the way to pay' }));
  await waitFor(() => expect(agreed).toHaveBeenCalledWith({ parts: 3, firstDay: '2027-03-01' }));
  expect(within(await screen.findByRole('table', { name: "Maya's parts" })).getAllByRole('row').slice(1).map((row) => row.textContent)).toEqual([
    'Part 1March 1, 2027$500Not yet',
    'Part 2April 1, 2027$500Not yet',
    'Part 3May 1, 2027$500Not yet',
  ]);
  expect(screen.queryByText('Agree on a way to pay in parts')).not.toBeInTheDocument();
});

test('a Finance role that only reads sees the open payments without a form; empty lists and a refusal say so', async () => {
  backend(A_FINANCE_READER, { ...FINANCE, 'GET /api/finance/last-payments': [lastPayment({ daysOpen: 8, toDo: 'Call Maya about the last payment', mayCall: false, mayAgreeParts: false })] });
  const reader = open('/portal/finance/payments');
  expect(await screen.findByText('Call Maya about the last payment')).toBeInTheDocument();
  expect(screen.getByText('The Accounting team calls the customer, and agrees on a way to pay in parts.')).toBeInTheDocument();
  expect(screen.queryByText('Save a call to Maya')).not.toBeInTheDocument();
  expect(screen.getByText('No last payment is paid yet.')).toBeInTheDocument();
  reader.unmount();

  backend(AMARA, FINANCE);
  const empty = open('/portal/finance/payments');
  expect(await screen.findByText('No last payment is open.')).toBeInTheDocument();
  empty.unmount();

  backend(AMARA, { ...FINANCE, 'GET /api/finance/last-payments': [lastPayment({ mayAgreeParts: false })], 'POST /api/finance/last-payments/1/call': answer(409, { message: 'Someone saved a call since you opened this page. Look again.' }) });
  open('/portal/finance/payments');
  const user = userEvent.setup();
  await user.click(await screen.findByText('Save a call to Maya'));
  const call = screen.getByRole('form', { name: 'Save a call to Maya' });
  await user.click(within(call).getByRole('radio', { name: 'Yes' }));
  await user.type(within(call).getByRole('textbox', { name: 'What Maya said' }), 'She pays on Friday.');
  await user.click(within(call).getByRole('button', { name: 'Save the call' }));
  expect(await within(call).findByRole('alert')).toHaveTextContent('Someone saved a call since you opened this page. Look again.');
});

const TO_CLOSE: ProjectListed = { requestId: 1, customerId: 5, customer: 'Maya Okafor', address: '123 Example Street', status: 'Finished', waitingFor: null, day: '2027-01-26', runBy: 'Elena Petrova', yours: true, due: 'Close the project', late: false };

test('a finished project is "to close" on My projects, and the project specialist closes it once', async () => {
  const finished = project({ status: 'Finished', waitingFor: null, due: 'Close the project', actions: ['close', 'issues'] });
  const closed = vi.fn(() => project({ status: 'Finished', waitingFor: null, due: null, actions: [], closedAt: '2027-01-29T14:00:00Z' }));
  backend(ELENA, { ...PROJECTS, 'GET /api/projects': [TO_CLOSE], 'GET /api/projects/1': finished, 'POST /api/projects/1/close': closed });
  const list = open('/portal/projects/my-projects');
  const row = within(await screen.findByRole('table', { name: 'Projects to close' })).getAllByRole('row')[1];
  expect(row).toHaveTextContent('Maya OkaforFinishedClose the project Tuesday, January 26NobodyElena Petrova');
  expect(screen.getByText('Every project you run is finished.')).toBeInTheDocument();
  list.unmount();

  open('/portal/projects/projects/1');
  const button = await screen.findByRole('button', { name: 'Close the project' });
  expect(screen.getByText(/Maya tested everything, signed the list, and the home is finished\./)).toBeInTheDocument();
  await userEvent.setup().dblClick(button);
  await waitFor(() => expect(closed).toHaveBeenCalledTimes(1));
  expect(await screen.findByRole('status')).toHaveTextContent('The project is closed. Maya is with Customer Service now.');
  expect(screen.getByText('This project was closed on Fri, Jan 29, 9:00 am. Nothing more is due.')).toBeInTheDocument();
  expect(screen.queryByRole('button', { name: 'Close the project' })).not.toBeInTheDocument();
});

test('a project that is not finished has no button to close it, and a refusal is said', async () => {
  backend(ELENA, {
    ...PROJECTS,
    'GET /api/projects/1': project({ status: 'Testing', actions: ['issues'] }),
    'GET /api/projects/2': project({ requestId: 2, status: 'Finished', actions: ['close'] }),
    'POST /api/projects/2/close': answer(409, { message: 'This project is closed already.' }),
  });
  const testing = open('/portal/projects/projects/1');
  expect(await screen.findByRole('heading', { level: 2, name: 'Maya Okafor' })).toBeInTheDocument();
  expect(screen.queryByRole('button', { name: 'Close the project' })).not.toBeInTheDocument();
  testing.unmount();

  open('/portal/projects/projects/2');
  await userEvent.setup().click(await screen.findByRole('button', { name: 'Close the project' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('This project is closed already.');
});

const HANDED: HandedCustomer = {
  requestId: 1, customerId: 5, customer: 'Maya Okafor', address: '123 Example Street, 17011', phone: '717-555-0142', email: 'maya.okafor@example.com',
  finishedAt: '2027-01-29T02:30:00Z', freeHelpUntil: '2027-02-27', warrantyUntil: '2028-01-28', freeHelpNow: true, warrantyNow: true, pieces: 87, rooms: 14, openCents: 0,
};

test("Customer Service's \"Customers\" lists the finished homes, with the free help and the warranty", async () => {
  backend(SAM, { ...SERVICE, 'GET /api/service/customers': [HANDED, { ...HANDED, requestId: 2, customerId: 6, customer: 'Jordan Lee', freeHelpNow: false, rooms: 1, openCents: 150000 }] });
  const full = open('/portal/service/customers');
  const rows = within(await screen.findByRole('table', { name: 'Customers' })).getAllByRole('row');
  expect(rows[1]).toHaveTextContent('Maya Okafor123 Example Street, 17011Thu, Jan 28, 9:30 pm87 smart devices in 14 roomsFebruary 27, 2027 Free nowJanuary 28, 2028 Under warrantyPaid');
  expect(within(rows[1]).getByRole('link', { name: 'Maya Okafor' })).toHaveAttribute('href', '/portal/service/customers/5');
  expect(rows[2]).toHaveTextContent('87 smart devices in 1 roomFebruary 27, 2027 Over');
  expect(rows[2]).toHaveTextContent('$1,500 open');
  full.unmount();

  backend(SAM, { ...SERVICE, 'GET /api/service/customers': [] });
  const empty = open('/portal/service/customers');
  expect(await screen.findByText('No home is finished yet.')).toBeInTheDocument();
  empty.unmount();

  backend(SAM, { ...SERVICE, 'GET /api/service/customers': answer(403, {}) });
  const refused = open('/portal/service/customers');
  expect(await screen.findByRole('alert')).toHaveTextContent('This belongs to another role.');
  refused.unmount();

  // Without the permission, the page is not there.
  backend({ ...SAM, permissions: SAM.permissions.filter((p) => p !== 'service.customers.see') }, SERVICE);
  open('/portal/service/customers');
  expect(await screen.findByRole('heading', { name: "This page doesn't exist" })).toBeInTheDocument();
});

test('the record shows the test list round by round, the fix, the signed list and both payments', async () => {
  const payment = { requestId: 1, customerId: 5, customer: 'Maya Okafor', worked: true };
  const record = {
    customer: { id: 5, firstName: 'Maya', lastName: 'Okafor', phone: '717-555-0142', email: 'maya.okafor@example.com' },
    homes: [],
    requests: [
      {
        id: 1, homeId: 1, picked: 'I want to automate my home', arrived: '2027-01-13T00:42:00Z', heardFrom: null, status: 'Finished',
        whoHasIt: 'Customer Service', waitingFor: null, callAt: null, callWords: null, toDo: null, late: false,
        statuses: [
          { id: 13, status: 'Testing', since: '2027-01-26T20:00:00Z', whoHasIt: 'Dana Brooks, Installation specialist', waitingFor: 'Maya', reason: null, lastedSeconds: 25200 },
          { id: 14, status: 'Something to fix', since: '2027-01-27T03:00:00Z', whoHasIt: 'Dana Brooks, Installation specialist', waitingFor: 'Operations', reason: null, lastedSeconds: 156600 },
          { id: 15, status: 'Testing', since: '2027-01-28T22:30:00Z', whoHasIt: 'Dana Brooks, Installation specialist', waitingFor: 'Maya', reason: null, lastedSeconds: 14400 },
          { id: 16, status: 'Finished', since: '2027-01-29T02:30:00Z', whoHasIt: 'Customer Service', waitingFor: null, reason: null, lastedSeconds: null },
        ],
        answered: null, calls: [], requirements: null, actions: [], seen: { statusId: 16, calls: 3 }, homeCheck: null, visit: null, quotes: [],
        quoteDraft: null, priceQuestions: [], customerQuestion: null,
        payments: [
          { ...payment, id: 1, whatFor: 'First payment', amountCents: 150000, paidAt: '2027-01-16T02:20:00Z' },
          { ...payment, id: 2, whatFor: 'Last payment', amountCents: 150000, worked: false, paidAt: '2027-01-29T02:29:00Z' },
          { ...payment, id: 3, whatFor: 'Last payment', amountCents: 150000, paidAt: '2027-01-29T02:30:00Z' },
        ],
        testing: onRecord({ rounds: [TUESDAY, THURSDAY], fixes: [DONE], signed: SIGNED, money: PAID }),
      },
    ],
    notes: [],
    emails: [],
    timeline: [],
  };
  backend(AMARA, { ...FINANCE, 'GET /api/customers/5/record': record });
  open('/portal/finance/customers/5');
  // A finished home: the overview says until when the help and the warranty run, and the steps are closed lines under "Installation".
  expect(await screen.findByText('Help until February 27, 2027, warranty until January 28, 2028')).toBeInTheDocument();
  await openTab('Installation');
  expect(foldOf('The test list')).not.toHaveAttribute('open');
  expect(foldOf('The test list')).toHaveTextContent('2 rounds · the last on Thu, Jan 28, 9:20 pm');
  await openFold('The test list');
  expect(within(screen.getByRole('table', { name: 'The test list, round by round' })).getAllByRole('row').map((row) => row.textContent)).toEqual([
    'What the customer asked forWhat they tryTue, Jan 26, 10:00 pmThu, Jan 28, 9:20 pm',
    'Switch things on and off from her phoneTurn each plug and light on and off in the appYesYes',
    'Lights off when nobody is in the roomLeave each room, and wait ten minutesNo: "Not in one of the kids\' rooms."Yes',
    'The fridge and the Wi-Fi router never go offPress Goodnight, and check themYesYes',
  ]);
  expect(foldOf('Fixes')).toHaveTextContent('1 · all done');
  await openFold('Fixes');
  expect(screen.getByRole('list', { name: 'Fixes' })).toHaveTextContent('Fixed, on Thu, Jan 28, 5:30 pm: Put the sensor on another wall, away from the curtain.');
  expect(foldOf('The signed list and the last payment')).toHaveAttribute('open');
  expect(within(panel()).getByText('January 28, 2028')).toBeVisible();
  expect(within(panel()).getByText('$1,500: $1,500 paid, $0 open')).toBeVisible();
  // Both payments, and what they come to. A payment that failed is shown, and not counted.
  await openTab('Money');
  const payments = within(screen.getByRole('table', { name: 'Payments of this request' })).getAllByRole('row');
  expect(payments).toHaveLength(5);
  expect(payments[4]).toHaveTextContent('Paid in all$3,000');
  // Every status, as in the journey: one closed line under "History" once the home is finished.
  await openTab('History');
  expect(foldOf('Every status')).not.toHaveAttribute('open');
  await openFold('Every status');
  expect(within(screen.getByRole('table', { name: 'Every status' })).getAllByRole('row').slice(1).map((row) => row.textContent)).toEqual([
    'TestingTue, Jan 26, 3:00 pmDana Brooks, Installation specialistMaya7 hours',
    'Something to fixTue, Jan 26, 10:00 pmDana Brooks, Installation specialistOperations1 day 19 hours',
    'TestingThu, Jan 28, 5:30 pmDana Brooks, Installation specialistMaya4 hours',
    'FinishedThu, Jan 28, 9:30 pmCustomer ServiceNobody',
  ]);
});
