import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import type { DaysAwayPage, InstallationCalendar, InstallationToSchedule, JobRow, OrderRow, ProjectListed, SupplierBill } from '../shared/api';
import { onRecord } from '../shared/step-seven-fixtures';
import {
  ALL_HERE,
  BIRCH_COMES,
  CREW,
  DANA_COMES,
  ELENA_ON_IT,
  extra,
  job,
  MAYAS_ORDER,
  piece,
  project,
} from '../shared/step-six-fixtures';
import {
  A_CHIEF_OF_OPERATIONS,
  A_FINANCE_READER,
  A_PEOPLE_SPECIALIST,
  A_PROJECT_ASSOCIATE,
  AMARA,
  answer,
  backend,
  foldOf,
  DANA,
  ELENA,
  LUIS,
  OMAR,
  open,
  openFold,
  openTab,
  pretendBrowser,
  PRIYA,
} from '../shared/test-backend';

// Step 6 of the journey in the staff portals: Project Management's projects, Supply Chain's orders,
// Finance's supplier bills, the installation manager's calendar, days away, and the Job page.

function portal(key: string, name: string) {
  return { [`GET /api/portals/${key}`]: { key, name, ledBy: 'A chief', teams: [] } };
}
const PROJECTS = portal('projects', 'Project Management');
const OPERATIONS = portal('operations', 'Operations');
const FINANCE = { ...portal('finance', 'Finance'), 'GET /api/finance/payments': [] as unknown, 'GET /api/finance/refunds': [] as unknown };
const PEOPLE = portal('people', 'People');

beforeEach(pretendBrowser);
afterEach(() => vi.unstubAllGlobals());

// ------------------------------------------------------------------ Project Management

const NEW_ONE = { requestId: 1, customerId: 5, customer: 'Maya Okafor', address: '123 Example Street', zipCode: '17011', since: '2027-01-16T02:20:00Z', day: '2027-01-26', totalCents: 300000, paidCents: 150000 };

test('a project specialist takes a new project, and lands on its page', async () => {
  const sent = vi.fn(() => project());
  backend(ELENA, { ...PROJECTS, 'GET /api/projects/new': [NEW_ONE], 'POST /api/projects/1/take': sent, 'GET /api/projects/1': project() });
  open('/portal/projects');
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Take the project of Maya Okafor' }));

  expect(sent).toHaveBeenCalledTimes(1);
  expect(await screen.findByRole('heading', { level: 2, name: 'Maya Okafor' })).toBeInTheDocument();
  expect(screen.getByText('Order smart devices', { selector: 'dd' })).toBeInTheDocument();
});

test('who may not run projects sees no button, and a refusal is said in its own words', async () => {
  backend(A_PROJECT_ASSOCIATE, { ...PROJECTS, 'GET /api/projects/new': [NEW_ONE] });
  const reader = open('/portal/projects');
  expect(await screen.findByText('A project specialist takes it')).toBeInTheDocument();
  expect(screen.queryByRole('button', { name: /Take the project/ })).not.toBeInTheDocument();
  reader.unmount();

  backend(ELENA, {
    ...PROJECTS,
    'GET /api/projects/new': [NEW_ONE],
    'POST /api/projects/1/take': answer(400, { message: 'Hana Sato took this project already.' }),
  });
  open('/portal/projects');
  await userEvent.setup().click(await screen.findByRole('button', { name: 'Take the project of Maya Okafor' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('Hana Sato took this project already.');
});

const LISTED: ProjectListed = { requestId: 1, customerId: 5, customer: 'Maya Okafor', address: '123 Example Street', status: 'Ordered', waitingFor: 'The supplier', day: '2027-01-26', runBy: 'Elena Petrova', yours: true, due: 'Wait for the smart devices to arrive', late: false };

test('"My projects" lists the reader\'s own projects first, with what is due', async () => {
  backend(ELENA, {
    ...PROJECTS,
    'GET /api/projects': [LISTED, { ...LISTED, requestId: 2, customerId: 6, customer: 'Jordan Lee', yours: false, runBy: 'Hana Sato', due: 'The order is late: tell the customer', late: true }],
  });
  open('/portal/projects/my-projects');
  const mine = within(await screen.findByRole('table', { name: 'Projects you run' })).getAllByRole('row');
  expect(mine[1]).toHaveTextContent('Maya OkaforOrderedWait for the smart devices to arrive Tuesday, January 26The supplierElena Petrova');
  expect(within(mine[1]).getByRole('link', { name: 'Maya Okafor' })).toHaveAttribute('href', '/portal/projects/projects/1');
  const others = within(screen.getByRole('table', { name: 'Projects of your colleagues' })).getAllByRole('row');
  expect(others[1]).toHaveTextContent('The order is late: tell the customer Late');
  expect(others[1]).toHaveTextContent('Hana Sato');
});

test('"My projects" says when it is empty, and when it belongs to another role', async () => {
  backend(ELENA, { ...PROJECTS, 'GET /api/projects': [] });
  const empty = open('/portal/projects/my-projects');
  expect(await screen.findByText('You run no project right now. Take one from "New projects".')).toBeInTheDocument();
  empty.unmount();

  backend(ELENA, { ...PROJECTS, 'GET /api/projects': answer(403, {}) });
  open('/portal/projects/my-projects');
  expect(await screen.findByRole('alert')).toHaveTextContent('This belongs to another role.');
});

test('the project page shows the plan, the people and the order, and orders the smart devices once', async () => {
  const asked = vi.fn(() =>
    project({ actions: ['issues'], due: 'Wait for Supply Chain to place the order', orderAskedAt: '2027-01-18T13:45:00Z' }),
  );
  backend(ELENA, { ...PROJECTS, 'GET /api/projects/1': project(), 'POST /api/projects/1/ask-for-order': asked });
  open('/portal/projects/projects/1');

  const plan = within(await screen.findByRole('table', { name: 'The plan' })).getAllByRole('row');
  expect(plan.map((row) => row.textContent)).toEqual([
    'StepWhere it isDone',
    'The orderNot asked for yetNot yet',
    'The arrivalNothing is ordered yetNot yet',
    'The teamNot chosen yetNot yet',
    'The dayTuesday, January 26Not yet',
    'The email to the customerGoes out the working day before, once the team is chosen',
  ].map((text, index) => (index === 5 ? text + 'Not yet' : text)));
  expect(screen.getByRole('img', { name: 'A drawing of Elena Petrova' })).toBeInTheDocument();
  expect(screen.getByText('No risk and no problem is written down.')).toBeInTheDocument();
  expect(screen.getByText('Nothing is ordered yet.')).toBeInTheDocument();
  expect(screen.getByRole('link', { name: "Open Maya's record" })).toHaveAttribute('href', '/portal/projects/customers/5');

  const user = userEvent.setup();
  await user.dblClick(screen.getByRole('button', { name: 'Order smart devices' }));
  expect(await screen.findByRole('status')).toHaveTextContent('The order went to Supply Chain. It is on their "Orders" page now.');
  expect(asked).toHaveBeenCalledTimes(1);
  expect(screen.queryByRole('button', { name: 'Order smart devices' })).not.toBeInTheDocument();
});

test('once the smart devices arrived the project specialist schedules the installation, once, and chooses no team', async () => {
  const arrived = { status: 'Smart devices arrived', waitingFor: 'Project Management', due: 'Schedule the installation' };
  const scheduled = vi.fn(() =>
    project({ ...arrived, waitingFor: 'Operations', actions: ['issues'], due: 'Wait for the installation manager to choose the team', teamAskedAt: '2027-01-21T19:00:00Z' }),
  );
  backend(ELENA, {
    ...PROJECTS,
    'GET /api/projects/1': project({ ...arrived, actions: ['issues', 'schedule-installation'] }),
    'POST /api/projects/1/schedule-installation': scheduled,
  });
  open('/portal/projects/projects/1');
  expect(await screen.findByText(/Once the smart devices have arrived, schedule the installation: the installation manager then chooses the team\./)).toBeInTheDocument();
  expect(screen.queryByRole('form', { name: 'The team for Maya Okafor' })).not.toBeInTheDocument();
  expect(screen.queryByRole('button', { name: 'Order smart devices' })).not.toBeInTheDocument();

  const user = userEvent.setup();
  await user.dblClick(screen.getByRole('button', { name: 'Schedule the installation' }));
  expect(await screen.findByRole('status')).toHaveTextContent(
    'The installation went to the installation manager, who chooses the team. It is on their "Installations to schedule" page now.',
  );
  expect(scheduled).toHaveBeenCalledTimes(1);
  expect(screen.queryByRole('button', { name: 'Schedule the installation' })).not.toBeInTheDocument();
  expect(screen.getByText(/The installation manager has it since Thu, Jan 21, 2:00 pm, and chooses the team\./)).toBeInTheDocument();
  expect(screen.getByText('Wait for the installation manager to choose the team', { selector: 'dd' })).toBeInTheDocument();
});

test('the project specialist sees the team the installation manager chose', async () => {
  backend(ELENA, { ...PROJECTS, 'GET /api/projects/1': project({ status: 'Ready to install', actions: ['issues'], people: [ELENA_ON_IT, DANA_COMES, BIRCH_COMES] }) });
  open('/portal/projects/projects/1');
  expect(await screen.findByRole('img', { name: 'A drawing of Dana Brooks' })).toBeInTheDocument();
  expect(screen.getByRole('img', { name: 'A drawing of Birch Dunmore' })).toBeInTheDocument();
  expect(screen.queryByRole('form', { name: 'The team for Maya Okafor' })).not.toBeInTheDocument();
  expect(screen.queryByRole('button', { name: /team/i })).not.toBeInTheDocument();
});

// ------------------------------------------------------------------ installations to schedule

function waiting(more: Partial<InstallationToSchedule> = {}): InstallationToSchedule {
  return {
    day: '2027-01-26',
    askedAt: '2027-01-21T19:00:00Z',
    askedBy: 'Elena Petrova',
    late: false,
    installation: calendar({ status: 'Smart devices arrived', team: [], needsSomeone: true }).days[1].installations[0],
    ...more,
  };
}

test('the installation manager sees who is free and how full their week is, and chooses the team', async () => {
  let isChosen = false;
  const chosen = vi.fn(() => {
    isChosen = true;
    return calendar();
  });
  backend(LUIS, {
    ...OPERATIONS,
    'GET /api/operations/installations/to-schedule': () => (isChosen ? [] : [waiting()]),
    'POST /api/operations/installations/1/team': chosen,
  });
  open('/portal/operations/to-schedule');
  expect(await screen.findByRole('heading', { level: 2, name: 'Installations to schedule' })).toBeInTheDocument();
  expect(await screen.findByRole('heading', { level: 3, name: 'Maya Okafor, Tuesday, January 26' })).toBeInTheDocument();
  expect(screen.getByText(/Elena Petrova, the project specialist, scheduled it on Thu, Jan 21, 2:00 pm\./)).toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'Maya Okafor' })).toHaveAttribute('href', '/portal/operations/customers/5');
  expect(screen.queryByText('Late')).not.toBeInTheDocument();
  const form = screen.getByRole('form', { name: 'The team for Maya Okafor' });
  expect(form).toHaveTextContent('2 of 4 people are free that day.');
  const specialist = within(form).getByRole('combobox', { name: 'Installation specialist' });
  // Only installation specialists run an installation. Alder is away.
  expect(within(specialist).getAllByRole('option').map((option) => option.textContent)).toEqual([
    'Choose…',
    'Dana Brooks, North crew (leads it) · no other home that week',
    'Alder Ashdown, North crew. Away: Sick',
  ]);
  expect(within(specialist).getByRole('option', { name: /Alder Ashdown/ })).toBeDisabled();
  const installer = within(form).getByRole('combobox', { name: 'One more installer' });
  expect(within(installer).getByRole('option', { name: 'Cedar Fairweather, North crew. In another home that day' })).toBeDisabled();

  const user = userEvent.setup();
  await user.click(within(form).getByRole('button', { name: 'Choose this team' }));
  expect(within(form).getByRole('alert')).toHaveTextContent('Choose an installation specialist, and one more installer.');
  expect(chosen).not.toHaveBeenCalled();

  await user.selectOptions(specialist, 'Dana Brooks, North crew (leads it) · no other home that week');
  // Dana is not offered twice.
  expect(within(installer).queryByRole('option', { name: /Dana Brooks/ })).not.toBeInTheDocument();
  await user.selectOptions(installer, 'Birch Dunmore, North crew · no other home that week');
  await user.click(within(form).getByRole('button', { name: 'Choose this team' }));

  await waitFor(() => expect(chosen).toHaveBeenCalledWith({ installationSpecialistId: 6, installerId: 18 }));
  expect(await screen.findByRole('status')).toHaveTextContent(
    'The team for Maya Okafor on Tuesday, January 26 is chosen. The request is "Ready to install".',
  );
  expect(await screen.findByText('No installation waits for its team.')).toBeInTheDocument();
});

test('an installation without a team two working days before is late, and the list says when it belongs to another role', async () => {
  backend(LUIS, { ...OPERATIONS, 'GET /api/operations/installations/to-schedule': [
    waiting({ late: true, installation: { ...waiting().installation, team: [BIRCH_COMES] } }),
  ] });
  const late = open('/portal/operations/to-schedule');
  expect(await screen.findByRole('heading', { level: 3, name: /Maya Okafor, Tuesday, January 26/ })).toHaveTextContent('Late');
  expect(screen.getByText(/Still on it: Birch Dunmore \(installer\)\./)).toBeInTheDocument();
  expect(screen.getByText('The installation is two working days away or less. If nobody is free, tell Maya from the calendar.')).toBeInTheDocument();
  late.unmount();

  backend(LUIS, { ...OPERATIONS, 'GET /api/operations/installations/to-schedule': [
    waiting({ late: true, askedAt: null, askedBy: null, installation: { ...waiting().installation, youMayChoose: false } }),
  ] });
  const notScheduled = open('/portal/operations/to-schedule');
  expect(await screen.findByText('The project specialist has not scheduled it yet. Its team is chosen after that.')).toBeInTheDocument();
  expect(screen.queryByRole('form', { name: 'The team for Maya Okafor' })).not.toBeInTheDocument();
  notScheduled.unmount();

  backend(LUIS, { ...OPERATIONS, 'GET /api/operations/installations/to-schedule': answer(403, {}) });
  open('/portal/operations/to-schedule');
  expect(await screen.findByRole('alert')).toHaveTextContent('This belongs to another role.');
});

test('"The order is late": the project specialist says what is missing, and the customer is told', async () => {
  const told = vi.fn(() => project({ status: 'Ordered', mayMove: true, moveWhy: 'The order is late: the 12 sensors', actions: ['issues'] }));
  backend(ELENA, {
    ...PROJECTS,
    'GET /api/projects/1': project({ status: 'Ordered', actions: ['order-late', 'issues'], order: { id: 1, orderedAt: '2027-01-18T14:00:00Z', placedBy: 'Omar Haddad', arrivedAt: null, lines: MAYAS_ORDER, billCents: 140000, billPaidAt: null } }),
    'POST /api/projects/1/order-late': told,
  });
  open('/portal/projects/projects/1');
  expect(await screen.findByText(/The supplier's bill of \$1,400 waits for Finance\./)).toBeInTheDocument();
  expect(within(screen.getByRole('table', { name: 'The order, for each smart device' })).getAllByRole('row')[5]).toHaveTextContent('Switch covers with a button120 12 to come');

  const user = userEvent.setup();
  await user.click(screen.getByRole('button', { name: 'The order is late, or a smart device is missing' }));
  const form = screen.getByRole('form', { name: 'The order is late' });
  await user.click(within(form).getByRole('button', { name: 'Tell Maya' }));
  expect(within(form).getByRole('alert')).toHaveTextContent('Write what is late or missing. Maya reads it.');
  await user.type(within(form).getByRole('textbox', { name: /What is late or missing\?/ }), 'the 12 sensors');
  await user.click(within(form).getByRole('button', { name: 'Tell Maya' }));

  await waitFor(() => expect(told).toHaveBeenCalledWith({ what: 'the 12 sensors' }));
  expect(await screen.findByText('Maya picks a new day on their own page, for free. The order is late: the 12 sensors.')).toBeInTheDocument();
});

test('risks and problems are written down, shown as open or solved, and solved once', async () => {
  const issue = { id: 3, kind: 'Risk' as const, what: 'The garage is far from the hub', whatWeDo: 'Dana checks the signal first', state: 'Open' as const, addedBy: 'Elena Petrova', addedAt: '2027-01-19T15:00:00Z', solvedBy: null, solvedAt: null };
  const added = vi.fn(() => project({ issues: [issue] }));
  const solved = vi.fn(() => project({ issues: [{ ...issue, state: 'Solved' as const, solvedBy: 'Elena Petrova', solvedAt: '2027-01-20T15:00:00Z' }] }));
  backend(ELENA, { ...PROJECTS, 'GET /api/projects/1': project(), 'POST /api/projects/1/issues': added, 'POST /api/projects/1/issues/3/solve': solved });
  open('/portal/projects/projects/1');
  const form = await screen.findByRole('form', { name: 'A new risk or problem' });
  const user = userEvent.setup();
  await user.click(within(form).getByRole('button', { name: 'Write it down' }));
  expect(within(form).getByRole('alert')).toHaveTextContent('Write what the risk is.');
  await user.type(within(form).getByRole('textbox', { name: 'What is it?' }), 'The garage is far from the hub');
  await user.click(within(form).getByRole('button', { name: 'Write it down' }));
  expect(within(form).getByRole('alert')).toHaveTextContent('Write what we do about it.');
  await user.type(within(form).getByRole('textbox', { name: 'What do we do about it?' }), 'Dana checks the signal first');
  await user.click(within(form).getByRole('button', { name: 'Write it down' }));

  await waitFor(() => expect(added).toHaveBeenCalledWith({ kind: 'Risk', what: 'The garage is far from the hub', whatWeDo: 'Dana checks the signal first' }));
  const row = within(await screen.findByRole('table', { name: 'Risks and problems' })).getAllByRole('row')[1];
  expect(row).toHaveTextContent('The garage is far from the hub Elena PetrovaRiskDana checks the signal firstOpen');
  await user.click(within(row).getByRole('button', { name: 'Mark as solved: The garage is far from the hub' }));
  await waitFor(() => expect(solved).toHaveBeenCalledTimes(1));
  expect(within(screen.getByRole('table', { name: 'Risks and problems' })).getAllByRole('row')[1]).toHaveTextContent('Solved Elena Petrova');
});

test('a colleague reads a project and takes it over; a closed one, or one that does not exist, says so', async () => {
  const taken = vi.fn(() => project({ runBy: 'Hana Sato', yours: true }));
  backend(ELENA, {
    ...PROJECTS,
    'GET /api/projects/1': project({ yours: false, actions: ['take-over'] }),
    'POST /api/projects/1/take-over': taken,
    'GET /api/projects/2': project({ closedAt: '2027-01-20T15:00:00Z', due: null, actions: [], yours: false, status: 'Closed' }),
    'GET /api/projects/9': answer(404, { message: 'There is no project with this number.' }),
  });
  const first = open('/portal/projects/projects/1');
  expect(await screen.findByRole('button', { name: 'Take this project over' })).toBeInTheDocument();
  expect(screen.queryByRole('form')).not.toBeInTheDocument();
  await userEvent.setup().click(screen.getByRole('button', { name: 'Take this project over' }));
  expect(await screen.findByRole('status')).toHaveTextContent("You run this project now. Elena Petrova doesn't any more.");
  first.unmount();

  const closed = open('/portal/projects/projects/2');
  expect(await screen.findByRole('heading', { level: 2 })).toHaveTextContent('Maya OkaforClosed');
  expect(screen.queryByRole('button', { name: /Take|Ask/ })).not.toBeInTheDocument();
  closed.unmount();

  open('/portal/projects/projects/9');
  expect(await screen.findByRole('alert')).toHaveTextContent('There is no project with this number.');
});

test('the project page is not there for a role without it', async () => {
  backend(PRIYA, portal('sales', 'Sales and Marketing'));
  open('/portal/sales/projects/1');
  expect(await screen.findByRole('heading', { name: "This page doesn't exist" })).toBeInTheDocument();
});

// ------------------------------------------------------------------ Supply Chain: orders

function order(more: Partial<OrderRow> = {}): OrderRow {
  return {
    requestId: 1,
    customerId: 5,
    customer: 'Maya Okafor',
    day: '2027-01-26',
    state: 'To place',
    askedAt: '2027-01-18T13:45:00Z',
    askedBy: 'Elena Petrova',
    orderId: null,
    orderedAt: null,
    arrivedAt: null,
    lines: MAYAS_ORDER.map((line) => ({ ...line, id: null })),
    billCents: null,
    billPaidAt: null,
    seen: { statusId: 9, calls: 2 },
    youMayWork: true,
    ...more,
  };
}
const ON_ITS_WAY = order({ state: 'Waiting for the supplier', orderId: 4, orderedAt: '2027-01-18T14:00:00Z', lines: MAYAS_ORDER, billCents: 140000 });

test('Supply Chain places an order from the quote, with a switch cover for each sensor room', async () => {
  const placed = vi.fn(() => [ON_ITS_WAY]);
  backend(OMAR, { ...OPERATIONS, 'GET /api/operations/orders': [order()], 'POST /api/operations/orders/1/place': placed });
  open('/portal/operations');
  expect(await screen.findByRole('heading', { level: 2, name: 'Orders' })).toBeInTheDocument();
  const rows = within(await screen.findByRole('table', { name: 'The order for Maya Okafor' })).getAllByRole('row');
  expect(rows.slice(1).map((row) => row.textContent)).toEqual([
    'Smart plugs, inside20',
    'Smart plugs, outside (weatherproof)2',
    'Smart bulbs40',
    'Sensors that turn off the lights12',
    'Switch covers with a button12',
    'Hub1',
  ]);
  expect(screen.getByText(/Elena Petrova asked for it Mon, Jan 18, 8:45 am\./)).toBeInTheDocument();
  expect(screen.getByText('No order is on its way.')).toBeInTheDocument();

  const form = screen.getByRole('form', { name: 'Place the order for Maya Okafor' });
  const user = userEvent.setup();
  await user.click(within(form).getByRole('button', { name: 'Place the order' }));
  expect(within(form).getByRole('alert')).toHaveTextContent("Type the supplier's bill in dollars, such as 1400.");
  // For Maya's order, one button types the demo's own amount. Any other amount can be typed over it.
  await user.click(within(form).getByRole('button', { name: 'Load sample data' }));
  const bill = within(form).getByRole('textbox', { name: /The supplier's bill, in dollars/ });
  expect(bill).toHaveValue('1400');
  expect(within(form).queryByRole('alert')).not.toBeInTheDocument();
  await user.clear(bill);
  await user.type(bill, '1,400');
  await user.dblClick(within(form).getByRole('button', { name: 'Place the order' }));

  await waitFor(() => expect(placed).toHaveBeenCalledTimes(1));
  expect(placed).toHaveBeenCalledWith({ seen: { statusId: 9, calls: 2 }, billCents: 140000 });
  expect(await screen.findByRole('status')).toHaveTextContent('The order for Maya Okafor is placed. The request is "Ordered", and the bill of $1,400 is with Finance.');
  expect(screen.getByText('No order waits to be placed.')).toBeInTheDocument();
});

test('Supply Chain ticks off what arrived, and nothing is ready while a smart device is missing', async () => {
  const lines = MAYAS_ORDER.map((line) => ({ ...line, arrived: line.pieceKey === 'hub' ? 0 : line.howMany }));
  const saved = vi.fn((sent: unknown) => {
    const all = (sent as { lines: { arrived: number }[] }).lines.every((line, index) => line.arrived === MAYAS_ORDER[index].howMany);
    return [all ? { ...ON_ITS_WAY, state: 'Arrived', arrivedAt: '2027-01-21T19:00:00Z', lines: ALL_HERE } : { ...ON_ITS_WAY, lines }];
  });
  backend(OMAR, { ...OPERATIONS, 'GET /api/operations/orders': [ON_ITS_WAY], 'POST /api/operations/orders/4/arrived': saved });
  open('/portal/operations/orders');
  const form = await screen.findByRole('form', { name: 'What arrived for Maya Okafor' });
  expect(screen.getByText(/The bill of \$1,400 waits for Finance\./)).toBeInTheDocument();
  const user = userEvent.setup();
  const hub = within(form).getByRole('textbox', { name: 'How many of "Hub" arrived, of 1' });
  await user.clear(hub);
  await user.type(hub, '2');
  await user.click(within(form).getByRole('button', { name: 'Save what arrived' }));
  expect(within(form).getByRole('alert')).toHaveTextContent('"Hub": type how many arrived, from 0 to 1.');
  expect(saved).not.toHaveBeenCalled();

  // Everything but the hub: the order keeps waiting.
  await user.click(within(form).getByRole('button', { name: 'Load sample data' }));
  await user.clear(hub);
  await user.type(hub, '0');
  await user.click(within(form).getByRole('button', { name: 'Save what arrived' }));
  expect(await screen.findByRole('status')).toHaveTextContent('Saved. The order for Maya Okafor still waits for smart devices.');
  expect(saved).toHaveBeenLastCalledWith({ lines: [20, 2, 40, 12, 12, 0].map((arrived, index) => ({ lineId: index + 1, arrived })) });
  expect(screen.getByText('No order has arrived yet.')).toBeInTheDocument();
});

test('when everything arrived the order moves to "Arrived"; a reader ticks nothing off', async () => {
  backend(OMAR, {
    ...OPERATIONS,
    'GET /api/operations/orders': [ON_ITS_WAY],
    'POST /api/operations/orders/4/arrived': [{ ...ON_ITS_WAY, state: 'Arrived', arrivedAt: '2027-01-21T19:00:00Z', lines: ALL_HERE }],
  });
  const worker = open('/portal/operations/orders');
  const form = await screen.findByRole('form', { name: 'What arrived for Maya Okafor' });
  const user = userEvent.setup();
  await user.click(within(form).getByRole('button', { name: 'Load sample data' }));
  await user.click(within(form).getByRole('button', { name: 'Save what arrived' }));
  expect(await screen.findByRole('status')).toHaveTextContent('Everything for Maya Okafor has arrived. The request is "Smart devices arrived", and the customer got an email. The project specialist schedules the installation next.');
  expect(within(screen.getByRole('table', { name: 'Orders that arrived' })).getAllByRole('row')[1]).toHaveTextContent(
    'Maya OkaforMon, Jan 18, 9:00 amThu, Jan 21, 2:00 pmTuesday, January 2687',
  );
  worker.unmount();

  backend(A_CHIEF_OF_OPERATIONS, {
    ...OPERATIONS,
    'GET /api/operations/visits': [],
    'GET /api/operations/orders': [order({ youMayWork: false }), { ...ON_ITS_WAY, requestId: 2, customer: 'Jordan Lee', youMayWork: false }],
  });
  open('/portal/operations/orders');
  expect(await screen.findByText('A supply chain role places the order.')).toBeInTheDocument();
  expect(screen.queryByRole('form')).not.toBeInTheDocument();
  expect(screen.getByRole('table', { name: 'What arrived for Jordan Lee' })).toBeInTheDocument();
});

test('the orders page says when it is empty, and when the backend refuses an order', async () => {
  backend(OMAR, { ...OPERATIONS, 'GET /api/operations/orders': [] });
  const empty = open('/portal/operations/orders');
  expect(await screen.findByText('No order waits to be placed.')).toBeInTheDocument();
  expect(screen.getByText('No order is on its way.')).toBeInTheDocument();
  expect(screen.getByText('No order has arrived yet.')).toBeInTheDocument();
  empty.unmount();

  backend(OMAR, {
    ...OPERATIONS,
    'GET /api/operations/orders': [order()],
    'POST /api/operations/orders/1/place': answer(400, { message: 'This request has changed since you opened it. Look at it again.' }),
  });
  open('/portal/operations/orders');
  const form = await screen.findByRole('form', { name: 'Place the order for Maya Okafor' });
  const user = userEvent.setup();
  await user.type(within(form).getByRole('textbox', { name: /The supplier's bill/ }), '1400');
  await user.click(within(form).getByRole('button', { name: 'Place the order' }));
  expect(await within(form).findByRole('alert')).toHaveTextContent('This request has changed since you opened it. Look at it again.');
});

// ------------------------------------------------------------------ Finance: supplier bills

const BILL: SupplierBill = { id: 2, orderId: 4, requestId: 1, customerId: 5, customer: 'Maya Okafor', amountCents: 140000, createdAt: '2027-01-18T14:00:00Z', paidAt: null, paidBy: null, youMayPay: true };

test('an accounting role marks a supplier bill as paid, once', async () => {
  const paid = vi.fn(() => [{ ...BILL, paidAt: '2027-01-18T16:00:00Z', paidBy: 'Amara Nwosu' }]);
  backend(AMARA, { ...FINANCE, 'GET /api/finance/supplier-bills': [BILL], 'POST /api/finance/supplier-bills/2/pay': paid });
  open('/portal/finance/supplier-bills');
  const row = within(await screen.findByRole('table', { name: 'Supplier bills to pay' })).getAllByRole('row')[1];
  expect(row).toHaveTextContent('Maya Okafor$1,400Mon, Jan 18, 9:00 am');
  expect(screen.getByRole('note')).toHaveTextContent('This is a pretend payment. No money moves, and the supplier is made up.');
  expect(screen.getByText('No supplier bill has been paid yet.')).toBeInTheDocument();

  await userEvent.setup().dblClick(within(row).getByRole('button', { name: "Pay the supplier $1,400 for Maya Okafor's order" }));
  expect(await screen.findByRole('status')).toHaveTextContent("You paid the supplier $1,400 for Maya Okafor's order.");
  expect(paid).toHaveBeenCalledTimes(1);
  expect(within(screen.getByRole('table', { name: 'Supplier bills paid' })).getAllByRole('row')[1]).toHaveTextContent('Mon, Jan 18, 11:00 amMaya Okafor$1,400Amara Nwosu');
  expect(screen.getByText('No supplier bill waits to be paid.')).toBeInTheDocument();
});

test('who may not pay reads the bills, and a bill paid twice says so', async () => {
  backend(A_FINANCE_READER, { ...FINANCE, 'GET /api/finance/supplier-bills': [{ ...BILL, youMayPay: false }] });
  const reader = open('/portal/finance/supplier-bills');
  expect(await screen.findByText('An accounting role pays it')).toBeInTheDocument();
  expect(screen.queryByRole('button', { name: /Pay the supplier/ })).not.toBeInTheDocument();
  reader.unmount();

  backend(AMARA, {
    ...FINANCE,
    'GET /api/finance/supplier-bills': [BILL],
    'POST /api/finance/supplier-bills/2/pay': answer(400, { message: 'This bill is paid already.' }),
  });
  open('/portal/finance/supplier-bills');
  await userEvent.setup().click(await screen.findByRole('button', { name: /Pay the supplier/ }));
  expect(await screen.findByRole('alert')).toHaveTextContent('This bill is paid already.');
});

// ------------------------------------------------------------------ the calendar, and days away

const AWAY: DaysAwayPage = { away: [], people: [{ id: 6, name: 'Dana Brooks', crew: 'North crew' }, { id: 15, name: 'Alder Ashdown', crew: 'North crew' }], youMayEnter: true };

function calendar(installation: Partial<InstallationCalendar['days'][0]['installations'][0]> = {}): InstallationCalendar {
  return {
    today: '2027-01-25',
    days: [
      { day: '2027-01-25', installations: [], visits: [], away: [] },
      {
        day: '2027-01-26',
        installations: [
          {
            requestId: 1,
            customerId: 5,
            customer: 'Maya Okafor',
            address: '123 Example Street, 17011',
            status: 'Ready to install',
            team: [DANA_COMES, BIRCH_COMES],
            needsSomeone: false,
            mayMove: false,
            moveWhy: null,
            youMayChoose: true,
            youMayTellTheCustomer: false,
            candidates: CREW,
            ...installation,
          },
        ],
        visits: [{ id: 3, customerId: 6, customer: 'Sam Rivera', part: 'Morning', whoGoes: null }],
        away: [{ id: 1, personId: 15, name: 'Alder Ashdown', day: '2027-01-26', reason: 'Sick' }],
      },
    ],
  };
}

test("the calendar shows each day's installations and visits, who goes, and who is away", async () => {
  backend(LUIS, { ...OPERATIONS, 'GET /api/operations/calendar': calendar(), 'GET /api/people/days-away': AWAY });
  open('/portal/operations/calendar');
  const monday = await screen.findByRole('region', { name: 'Monday, January 25' });
  expect(monday).toHaveTextContent('Monday, January 25TodayNothing is planned.');
  const tuesday = screen.getByRole('region', { name: 'Tuesday, January 26' });
  expect(tuesday).toHaveTextContent('Installation: Maya OkaforReady to install');
  expect(tuesday).toHaveTextContent('Who goes: Dana Brooks (installation specialist), Birch Dunmore (installer)');
  expect(tuesday).toHaveTextContent('Visit, morning: Sam Rivera. Nobody is chosen yet.');
  expect(tuesday).toHaveTextContent('Away: Alder Ashdown (Sick)');
  expect(within(tuesday).getByRole('link', { name: 'Maya Okafor' })).toHaveAttribute('href', '/portal/operations/customers/5');
  expect(within(tuesday).queryByRole('button', { name: 'Nobody is free' })).not.toBeInTheDocument();
});

test('when the installer is sick the installation manager sends someone else', async () => {
  const sent = vi.fn(() => calendar({ team: [{ ...DANA_COMES, id: 15, name: 'Alder Ashdown' }, BIRCH_COMES] }));
  backend(LUIS, {
    ...OPERATIONS,
    'GET /api/operations/calendar': calendar({ team: [BIRCH_COMES], needsSomeone: true, youMayTellTheCustomer: true, candidates: CREW.map((c) => ({ ...c, free: c.id !== 6, whyNot: c.id === 6 ? 'Away: Sick' : null })) }),
    'GET /api/people/days-away': AWAY,
    'POST /api/operations/installations/1/team': sent,
  });
  open('/portal/operations/calendar');
  const tuesday = await screen.findByRole('region', { name: 'Tuesday, January 26' });
  expect(tuesday).toHaveTextContent('Needs someone');
  const user = userEvent.setup();
  await user.click(within(tuesday).getByRole('button', { name: 'Send someone to Maya' }));
  const form = within(tuesday).getByRole('form', { name: 'The team for Maya Okafor' });
  const specialists = within(form).getByRole('combobox', { name: 'Installation specialist' });
  expect(within(specialists).getByRole('option', { name: 'Dana Brooks, North crew (leads it). Away: Sick' })).toBeDisabled();
  await user.selectOptions(within(form).getByRole('combobox', { name: 'Installation specialist' }), 'Alder Ashdown, North crew · 1 other home that week');
  // Birch stays: he was on the team already.
  expect(within(form).getByRole('combobox', { name: 'One more installer' })).toHaveValue('18');
  await user.click(within(form).getByRole('button', { name: 'Choose this team' }));

  await waitFor(() => expect(sent).toHaveBeenCalledWith({ installationSpecialistId: 15, installerId: 18 }));
  expect(await screen.findByText('The team for Maya Okafor on Tuesday, January 26 is chosen.')).toBeInTheDocument();
  expect(screen.getByRole('region', { name: 'Tuesday, January 26' })).toHaveTextContent('Who goes: Alder Ashdown (installation specialist)');
});

test('when nobody is free the customer is told: a new day for free, or their money back', async () => {
  const told = vi.fn(() => calendar({ team: [], needsSomeone: true, mayMove: true, moveWhy: 'Nobody of our installation team is free on Tuesday, January 26', youMayChoose: false }));
  backend(LUIS, {
    ...OPERATIONS,
    'GET /api/operations/calendar': calendar({ team: [BIRCH_COMES], needsSomeone: true, youMayTellTheCustomer: true }),
    'GET /api/people/days-away': AWAY,
    'POST /api/operations/installations/1/cannot-come': told,
  });
  open('/portal/operations/calendar');
  const user = userEvent.setup();
  await user.click(await screen.findByRole('button', { name: 'Nobody is free' }));
  const sure = screen.getByRole('group', { name: 'Nobody is free for Maya Okafor' });
  expect(sure).toHaveTextContent('They pick a new day for free on their own page. If no day suits them, they can cancel and get back everything they paid.');
  expect(told).not.toHaveBeenCalled();
  await user.click(within(sure).getByRole('button', { name: 'Yes, tell Maya' }));

  await waitFor(() => expect(told).toHaveBeenCalledTimes(1));
  expect(await screen.findByText('We emailed Maya: a new day for free, or their money back.')).toBeInTheDocument();
  expect(screen.getByText('Maya picks a new day on their own page. Nobody of our installation team is free on Tuesday, January 26.')).toBeInTheDocument();
  expect(screen.queryByRole('button', { name: /Send someone|Nobody is free/ })).not.toBeInTheDocument();
});

test('an installation specialist reads the calendar, and plans nothing on it', async () => {
  backend(DANA, { ...OPERATIONS, 'GET /api/operations/calendar': calendar({ youMayChoose: false }) });
  open('/portal/operations/calendar');
  expect(await screen.findByRole('region', { name: 'Tuesday, January 26' })).toHaveTextContent('Who goes: Dana Brooks');
  expect(screen.queryByRole('button', { name: /who goes|Send someone/ })).not.toBeInTheDocument();
  expect(screen.queryByRole('heading', { name: 'Days away' })).not.toBeInTheDocument();
});

test('a day away is entered in three fields, and taken back when it was a mistake', async () => {
  const entered = vi.fn(() => ({ ...AWAY, away: [{ id: 9, personId: 6, name: 'Dana Brooks', day: '2027-01-26', reason: 'Sick' }] }));
  const removed = vi.fn(() => AWAY);
  const pretend = backend(LUIS, {
    ...OPERATIONS,
    'GET /api/operations/calendar': calendar(),
    'GET /api/people/days-away': AWAY,
    'POST /api/people/days-away': entered,
    'DELETE /api/people/days-away/9': removed,
  });
  open('/portal/operations/calendar');
  const form = await screen.findByRole('form', { name: 'Enter a day away' });
  expect(screen.getByText('Nobody is away from today on.')).toBeInTheDocument();
  const user = userEvent.setup();
  await user.click(within(form).getByRole('button', { name: 'Enter the day away' }));
  expect(within(form).getByRole('alert')).toHaveTextContent('Choose who is away.');
  await user.selectOptions(within(form).getByRole('combobox', { name: 'Who is away?' }), 'Dana Brooks, North crew');
  await user.click(within(form).getByRole('button', { name: 'Enter the day away' }));
  expect(within(form).getByRole('alert')).toHaveTextContent('Choose the day.');
  await user.type(within(form).getByLabelText('Which day?'), '2027-01-26');
  await user.click(within(form).getByRole('button', { name: 'Enter the day away' }));
  expect(within(form).getByRole('alert')).toHaveTextContent('Write a reason, such as "Sick".');
  await user.click(within(form).getByRole('button', { name: 'Fill in "Sick"' }));
  const calendarCalls = () => pretend.mock.calls.filter(([path, init]) => String(path) === '/api/operations/calendar' && (init?.method ?? 'GET') === 'GET').length;
  const before = calendarCalls();
  await user.click(within(form).getByRole('button', { name: 'Enter the day away' }));

  await waitFor(() => expect(entered).toHaveBeenCalledWith({ personId: 6, day: '2027-01-26', reason: 'Sick' }));
  expect(await screen.findByText('Dana Brooks is away on Tuesday, January 26.')).toBeInTheDocument();
  // The calendar is asked again: Dana left the installations of that day.
  await waitFor(() => expect(calendarCalls()).toBe(before + 1));
  const row = within(screen.getByRole('table', { name: 'Days away' })).getAllByRole('row')[1];
  expect(row).toHaveTextContent('Dana BrooksTuesday, January 26Sick');
  await user.click(within(row).getByRole('button', { name: 'Take back the day away of Dana Brooks on Tuesday, January 26' }));
  await waitFor(() => expect(removed).toHaveBeenCalledTimes(1));
  expect(await screen.findByText('Dana Brooks is not away on Tuesday, January 26 any more.')).toBeInTheDocument();
});

test("People's own page shows the days away, and a reader enters nothing", async () => {
  backend(A_PEOPLE_SPECIALIST, {
    ...PEOPLE,
    'GET /api/people/days-away': { ...AWAY, youMayEnter: false, away: [{ id: 9, personId: 6, name: 'Dana Brooks', day: '2027-01-26', reason: 'Sick' }] },
  });
  open('/portal/people');
  expect(await screen.findByRole('heading', { level: 2, name: 'Days away' })).toBeInTheDocument();
  expect(within(await screen.findByRole('table', { name: 'Days away' })).getAllByRole('row')[1]).toHaveTextContent('Dana BrooksTuesday, January 26Sick');
  expect(screen.queryByRole('form')).not.toBeInTheDocument();
  expect(screen.getByText('Employee services, and the installation manager for the crews, enter a day away.')).toBeInTheDocument();
});

// ------------------------------------------------------------------ jobs

const JOB_ROW: JobRow = { requestId: 1, customerId: 5, customer: 'Maya Okafor', address: '123 Example Street, 17011', phone: '717-555-0142', day: '2027-01-26', status: 'Ready to install', yourRole: 'Installation specialist', yours: true, today: true, team: [DANA_COMES, BIRCH_COMES] };

test('"My jobs" shows today\'s jobs and the next ones', async () => {
  backend(DANA, {
    ...OPERATIONS,
    'GET /api/operations/jobs': [JOB_ROW, { ...JOB_ROW, requestId: 2, customer: 'Jordan Lee', day: '2027-01-28', today: false }],
  });
  open('/portal/operations/jobs');
  const today = await screen.findByRole('list', { name: 'Jobs today' });
  expect(today).toHaveTextContent('Maya Okafor Ready to installTuesday, January 26, between 9 and 9:30 am123 Example Street, 17011');
  expect(today).toHaveTextContent('You are the installation specialist. The team: Dana Brooks and Birch Dunmore.');
  expect(within(today).getByRole('link', { name: 'Open the job at Maya Okafor' })).toHaveAttribute('href', '/portal/operations/jobs/1');
  expect(screen.getByRole('list', { name: 'Next jobs' })).toHaveTextContent('Jordan Lee');
});

test('"My jobs" says when there is nothing today and nothing next', async () => {
  backend(DANA, { ...OPERATIONS, 'GET /api/operations/jobs': [] });
  open('/portal/operations/jobs');
  expect(await screen.findByText('You have no job today.')).toBeInTheDocument();
  expect(screen.getByText('No job is planned for you after today.')).toBeInTheDocument();
});

test('at the door: the Job page reminds what we never do, and starts the installation once', async () => {
  const started = vi.fn(() => job({ bought: job().bought.map((line) => ({ ...line, installed: 0 })), rooms: job().rooms.map((room) => ({ ...room, installed: [] })), hubRoomId: null, seen: { statusId: 12, changes: 0 } }));
  backend(DANA, {
    ...OPERATIONS,
    'GET /api/operations/jobs/1': job({ status: 'Ready to install', actions: ['start', 'nobody-home'], seen: { statusId: 11, changes: 0 } }),
    'POST /api/operations/jobs/1/start': started,
  });
  open('/portal/operations/jobs/1');
  const never = await screen.findByRole('note', { name: 'What we never do' });
  expect(within(never).getAllByRole('listitem').map((item) => item.textContent)).toEqual([
    'We never do electrical wiring. Smart plugs go into the outlets the home has, and smart bulbs into its light sockets.',
    'We never ask the customer for their password. They type it themselves.',
    'Sensors only notice movement. They are not cameras, and they record nothing.',
  ]);
  expect(screen.getByRole('link', { name: '717-555-0142' })).toHaveAttribute('href', 'tel:717-555-0142');
  expect(screen.getByRole('img', { name: 'A drawing of Birch Dunmore' })).toBeInTheDocument();

  await userEvent.setup().dblClick(screen.getByRole('button', { name: 'We are in the home: start the installation' }));
  await waitFor(() => expect(started).toHaveBeenCalledTimes(1));
  expect(started).toHaveBeenCalledWith({ seen: { statusId: 11, changes: 0 } });
  // The hub comes first: no room can be marked before it.
  expect(await screen.findByRole('form', { name: 'Start with the hub' })).toBeInTheDocument();
  expect(screen.queryByRole('form', { name: /Mark smart devices in/ })).not.toBeInTheDocument();
});

test('nobody is home: the call and the 15-minute wait are both ticked before it is recorded', async () => {
  const recorded = vi.fn(() => job({ status: 'Ready to install', actions: [], seen: { statusId: 11, changes: 1 } }));
  backend(DANA, {
    ...OPERATIONS,
    'GET /api/operations/jobs/1': job({ status: 'Ready to install', actions: ['start', 'nobody-home'], seen: { statusId: 11, changes: 0 } }),
    'POST /api/operations/jobs/1/nobody-home': recorded,
  });
  open('/portal/operations/jobs/1');
  const form = await screen.findByRole('form', { name: 'Nobody is home' });
  const user = userEvent.setup();
  await user.click(within(form).getByRole('checkbox', { name: 'I called Maya, and nobody answered' }));
  await user.click(within(form).getByRole('button', { name: 'Record that nobody was home' }));
  expect(within(form).getByRole('alert')).toHaveTextContent('First call the customer and wait 15 minutes. Then tick both boxes.');
  expect(recorded).not.toHaveBeenCalled();
  await user.click(within(form).getByRole('checkbox', { name: 'I waited 15 minutes at the door' }));
  await user.click(within(form).getByRole('button', { name: 'Record that nobody was home' }));

  await waitFor(() => expect(recorded).toHaveBeenCalledWith({ seen: { statusId: 11, changes: 0 }, called: true, waited: true }));
  expect(screen.queryByRole('button', { name: /start the installation/ })).not.toBeInTheDocument();
});

test('the hub is marked first, in the room it is in', async () => {
  const marked = vi.fn(() => job());
  backend(DANA, {
    ...OPERATIONS,
    'GET /api/operations/jobs/1': job({ bought: job().bought.map((line) => ({ ...line, installed: 0 })), rooms: job().rooms.map((room) => ({ ...room, installed: [] })), hubRoomId: null, seen: { statusId: 12, changes: 0 } }),
    'POST /api/operations/jobs/1/pieces': marked,
  });
  open('/portal/operations/jobs/1');
  const form = await screen.findByRole('form', { name: 'Start with the hub' });
  expect(within(form).getByRole('combobox', { name: 'Which room is the hub in?' })).toHaveValue('7');
  await userEvent.setup().click(within(form).getByRole('button', { name: 'The hub is installed here' }));

  await waitFor(() => expect(marked).toHaveBeenCalledWith({ seen: { statusId: 12, changes: 0 }, roomId: 7, pieces: [{ piece: 'hub', howMany: 1, controls: null }] }));
  expect(await screen.findByRole('status')).toHaveTextContent('The hub is marked. Now go from room to room.');
  expect(foldOf('Living room').querySelector('summary')).toHaveTextContent(/^Living room\s*The hub is here/);
});

test('each smart device is marked in its room with what it controls, and a mark is taken back', async () => {
  const afterKitchen = job({
    bought: [
      { pieceKey: 'plug-inside', piece: 'Smart plugs, inside', howMany: 2, installed: 1 },
      { pieceKey: 'bulb', piece: 'Smart bulbs', howMany: 5, installed: 5 },
      { pieceKey: 'hub', piece: 'Hub', howMany: 1, installed: 1 },
    ],
    rooms: [
      job().rooms[0],
      {
        ...job().rooms[1],
        suggested: [{ pieceKey: 'plug-inside', piece: 'Smart plugs, inside', howMany: 1, controls: 'Radio' }],
        installed: [
          piece({ id: 2, roomId: 8, room: 'Kitchen', pieceKey: 'plug-inside', piece: 'Smart plugs, inside', controls: 'Coffee machine' }),
          piece({ id: 3, roomId: 8, room: 'Kitchen', pieceKey: 'bulb', piece: 'Smart bulbs', howMany: 5, controls: 'The ceiling lights' }),
        ],
      },
    ],
    seen: { statusId: 12, changes: 3 },
  });
  const marked = vi.fn(() => afterKitchen);
  const takenBack = vi.fn(() => job());
  backend(DANA, { ...OPERATIONS, 'GET /api/operations/jobs/1': job(), 'POST /api/operations/jobs/1/pieces': marked, 'POST /api/operations/jobs/1/pieces/2/take-back': takenBack });
  open('/portal/operations/jobs/1');
  const bought = within(await screen.findByRole('table', { name: 'What the customer bought' })).getAllByRole('row');
  expect(bought.slice(1).map((row) => row.textContent)).toEqual(['Smart plugs, inside20 2 to go', 'Smart bulbs50 5 to go', 'Hub11 All']);
  // In any room another smart device can be marked, as long as some are left.
  expect(within(screen.getByRole('form', { name: 'Mark smart devices in the Living room' })).getByText('Another smart device in this room')).toBeInTheDocument();

  const form = screen.getByRole('form', { name: 'Mark smart devices in the Kitchen' });
  const user = userEvent.setup();
  // The radio is not plugged in today, and the lights get a clearer name.
  await user.click(within(form).getAllByRole('checkbox')[1]);
  const lights = within(form).getByRole('textbox', { name: 'What "Smart bulbs" controls in the Kitchen' });
  await user.clear(lights);
  await user.click(within(form).getByRole('button', { name: 'Mark as installed in the Kitchen' }));
  expect(within(form).getByRole('alert')).toHaveTextContent('Write what "Smart bulbs" controls, such as "TV".');
  expect(marked).not.toHaveBeenCalled();
  await user.type(lights, 'The ceiling lights');
  await user.dblClick(within(form).getByRole('button', { name: 'Mark as installed in the Kitchen' }));

  await waitFor(() => expect(marked).toHaveBeenCalledTimes(1));
  expect(marked).toHaveBeenCalledWith({
    seen: { statusId: 12, changes: 1 },
    roomId: 8,
    pieces: [
      { piece: 'plug-inside', howMany: 1, controls: 'Coffee machine' },
      { piece: 'bulb', howMany: 5, controls: 'The ceiling lights' },
    ],
  });
  const installed = await screen.findByRole('list', { name: 'Installed in the Kitchen' });
  expect(installed).toHaveTextContent('1 x Smart plugs, inside: Coffee machine');
  expect(installed).toHaveTextContent('5 x Smart bulbs: The ceiling lights');
  // What is left in the kitchen is offered again, with what the page now knows.
  expect(within(screen.getByRole('form', { name: 'Mark smart devices in the Kitchen' })).getAllByRole('checkbox')).toHaveLength(1);

  await user.click(within(installed).getByRole('button', { name: 'Take back 1 x Smart plugs, inside in the Kitchen: Coffee machine' }));
  await waitFor(() => expect(takenBack).toHaveBeenCalledWith({ seen: { statusId: 12, changes: 3 } }));
  // The hub has no such button: it is moved, not taken back.
  expect(screen.queryByRole('button', { name: /Take back 1 x Hub/ })).not.toBeInTheDocument();
});

test('an extra shows its cost, and is only offered: the customer says yes in writing on their own page', async () => {
  const offered = vi.fn(() => job({ extras: [extra()], whyNotFinish: "The customer hasn't answered the extra yet. They say yes or no on their own page.", seen: { statusId: 12, changes: 2 } }));
  backend(DANA, { ...OPERATIONS, 'GET /api/operations/jobs/1': job(), 'POST /api/operations/jobs/1/extras': offered });
  open('/portal/operations/jobs/1');
  const form = await screen.findByRole('form', { name: 'Offer an extra' });
  const user = userEvent.setup();
  await user.click(screen.getByText('Maya forgot something: offer an extra'));
  await user.click(within(form).getByRole('button', { name: 'Offer this extra' }));
  expect(within(form).getByRole('alert')).toHaveTextContent('Choose a smart device from the price guide.');
  await user.selectOptions(within(form).getByRole('combobox', { name: 'Smart device' }), 'Sensors that turn off the lights, $50 a room');
  const many = within(form).getByRole('textbox', { name: 'How many' });
  await user.clear(many);
  await user.type(many, '2');
  expect(within(form).getByRole('status')).toHaveTextContent('This costs $100: 2 x Sensors that turn off the lights.');
  await user.click(within(form).getByRole('button', { name: 'Offer this extra' }));

  await waitFor(() => expect(offered).toHaveBeenCalledWith({ seen: { statusId: 12, changes: 1 }, pieceId: 4, howMany: 2 }));
  expect(await screen.findByText('Offered. It is added only if Maya says yes in writing on their own page.')).toBeInTheDocument();
  expect(screen.getByRole('list', { name: 'Extras, and smart devices taken out' })).toHaveTextContent(
    "Extra: 1 x Sensors that turn off the lights, $50. Waiting for Maya's yes or no in writing. Nothing is added yet.",
  );
  // The installation can't be finished while the extra is not answered.
  expect(screen.getByRole('button', { name: 'Finish the installation' })).toBeDisabled();
  expect(screen.getByText("The customer hasn't answered the extra yet. They say yes or no on their own page.")).toBeInTheDocument();
});

test('an outlet that is loose or hot is not used: the customer calls a licensed electrician', async () => {
  const saved = vi.fn(() => job({ extras: [extra({ kind: 'Taken out', pieceKey: 'plug-inside', piece: 'Smart plugs, inside', priceCents: 2500, totalCents: 2500, why: 'The outlet for the Coffee machine in the Kitchen is hot.' })], lastPaymentCents: 147500 }));
  backend(DANA, { ...OPERATIONS, 'GET /api/operations/jobs/1': job(), 'POST /api/operations/jobs/1/unsafe-outlet': saved });
  open('/portal/operations/jobs/1');
  const form = await screen.findByRole('form', { name: 'An outlet is loose or hot' });
  expect(form).toHaveTextContent("Don't use the outlet, and don't repair it. We never do electrical wiring.");
  const user = userEvent.setup();
  await user.click(screen.getByText('An outlet is loose or hot', { selector: 'summary' }));
  await user.click(within(form).getByRole('button', { name: "We don't use this outlet" }));
  expect(within(form).getByRole('alert')).toHaveTextContent('Choose the room.');
  await user.selectOptions(within(form).getByRole('combobox', { name: 'Room' }), 'Kitchen');
  await user.type(within(form).getByRole('combobox', { name: 'What was the plug for?' }), 'Coffee machine');
  await user.click(within(form).getByRole('button', { name: "We don't use this outlet" }));
  expect(within(form).getByRole('alert')).toHaveTextContent('Choose what is wrong with the outlet.');
  await user.click(within(form).getByRole('radio', { name: 'It is hot' }));
  await user.click(within(form).getByRole('button', { name: "We don't use this outlet" }));

  await waitFor(() => expect(saved).toHaveBeenCalledWith({ seen: { statusId: 12, changes: 1 }, roomId: 8, controls: 'Coffee machine', what: 'hot' }));
  expect(await screen.findByText('Saved. We emailed Maya to call a licensed electrician. The plug comes off the last payment.')).toBeInTheDocument();
  expect(screen.getByRole('list', { name: 'Extras, and smart devices taken out' })).toHaveTextContent(
    'Taken out: 1 x Smart plugs, inside, $25. The outlet for the Coffee machine in the Kitchen is hot. Not installed. $25 comes off the last payment.',
  );
});

test('a room too far from the hub: the hub is moved, and a note about the job is saved', async () => {
  const moved = vi.fn(() => job({ hubRoomId: 8 }));
  const noted = vi.fn(() => job());
  backend(DANA, { ...OPERATIONS, 'GET /api/operations/jobs/1': job(), 'POST /api/operations/jobs/1/hub-moved': moved, 'POST /api/operations/jobs/1/note': noted });
  open('/portal/operations/jobs/1');
  const form = await screen.findByRole('form', { name: 'The hub was moved' });
  const user = userEvent.setup();
  await user.click(screen.getByText('A room is too far from the hub'));
  await user.click(within(form).getByRole('button', { name: 'The hub was moved' }));
  expect(within(form).getByRole('alert')).toHaveTextContent('Choose the room the hub is in now.');
  // The room the hub is in is not offered.
  expect(within(form).queryByRole('option', { name: 'Living room' })).not.toBeInTheDocument();
  await user.selectOptions(within(form).getByRole('combobox', { name: 'The hub is now in' }), 'Kitchen');
  await user.type(within(form).getByRole('textbox', { name: 'Which room was too far?' }), 'The garage');
  await user.click(within(form).getByRole('button', { name: 'The hub was moved' }));
  await waitFor(() => expect(moved).toHaveBeenCalledWith({ seen: { statusId: 12, changes: 1 }, roomId: 8, why: 'The garage' }));
  expect(await screen.findByText('Saved. A note on the record says the hub was moved.')).toBeInTheDocument();

  const note = screen.getByRole('form', { name: 'A note about this job' });
  await user.click(screen.getByText('Write a note about this job'));
  await user.click(within(note).getByRole('button', { name: 'Save the note' }));
  expect(within(note).getByRole('alert')).toHaveTextContent('Write the note first.');
  await user.type(within(note).getByRole('textbox', { name: /^Note/ }), 'Set up Goodnight.');
  await user.click(within(note).getByRole('button', { name: 'Save the note' }));
  await waitFor(() => expect(noted).toHaveBeenCalledWith({ seen: { statusId: 12, changes: 1 }, text: 'Set up Goodnight.' }));
});

test('the installation is finished only when every smart device is marked, and then shows the list to try', async () => {
  const everything = job({
    bought: job().bought.map((line) => ({ ...line, installed: line.howMany })),
    whyNotFinish: null,
    rooms: [job().rooms[0], { ...job().rooms[1], suggested: [] }],
  });
  const finished = vi.fn(() => ({ ...everything, status: 'Testing', actions: ['call', 'answers'], testing: onRecord(), toDo: 'Wait for Maya to try the list' }));
  backend(DANA, { ...OPERATIONS, 'GET /api/operations/jobs/1': job(), 'GET /api/operations/jobs/2': { ...everything, requestId: 2 }, 'POST /api/operations/jobs/2/finish': finished });
  const notYet = open('/portal/operations/jobs/1');
  expect(await screen.findByText('Not every smart device is marked yet: 2 x Smart plugs, inside, 5 x Smart bulbs.')).toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Finish the installation' })).toBeDisabled();
  notYet.unmount();

  open('/portal/operations/jobs/2');
  expect(await screen.findByText(/Every smart device is marked\. When you finish, Maya gets the list of things to try this evening\./)).toBeInTheDocument();
  expect(screen.getByText('Nothing more belongs in this room.')).toBeInTheDocument();
  expect(screen.getByText('Nothing belongs in this room.')).toBeInTheDocument();
  await userEvent.setup().dblClick(screen.getByRole('button', { name: 'Finish the installation' }));
  await waitFor(() => expect(finished).toHaveBeenCalledTimes(1));
  expect(await screen.findByRole('heading', { level: 3, name: 'Maya is testing' })).toBeInTheDocument();
  expect(screen.getByRole('status')).toHaveTextContent('The installation is finished. Maya has the list of things to try.');
  expect(screen.getByText('Lights off when nobody is in the room. To try it: Leave each room, and wait ten minutes')).toBeInTheDocument();
  expect(screen.queryByRole('button', { name: 'Finish the installation' })).not.toBeInTheDocument();
});

test('the other team member, and another installation specialist, read the job and mark nothing', async () => {
  backend(DANA, {
    ...OPERATIONS,
    'GET /api/operations/jobs/1': job({ yours: false, actions: [] }),
    'GET /api/operations/jobs/7': answer(404, { message: 'There is no job with this number.' }),
    'GET /api/operations/jobs/8': answer(403, {}),
  });
  const reader = open('/portal/operations/jobs/1');
  expect(await screen.findByText('The installation specialist of this job works on it. You can read it.')).toBeInTheDocument();
  expect(screen.getByRole('table', { name: 'Installed smart devices, room by room' })).toHaveTextContent('Living roomHub1Every smart device in the home');
  expect(screen.queryByRole('form')).not.toBeInTheDocument();
  expect(screen.queryByRole('button', { name: /Finish|Mark as installed/ })).not.toBeInTheDocument();
  reader.unmount();

  const missing = open('/portal/operations/jobs/7');
  expect(await screen.findByRole('alert')).toHaveTextContent('There is no job with this number.');
  missing.unmount();

  open('/portal/operations/jobs/8');
  expect(await screen.findByRole('alert')).toHaveTextContent('This belongs to another role.');
});

test('when the job changed under the page, the refusal is shown with a way to look again', async () => {
  let asked = 0;
  backend(DANA, {
    ...OPERATIONS,
    'GET /api/operations/jobs/1': () => {
      asked += 1;
      return job();
    },
    'POST /api/operations/jobs/1/pieces': answer(400, { message: 'This request has changed since you opened it. Look at it again.' }),
  });
  open('/portal/operations/jobs/1');
  const form = await screen.findByRole('form', { name: 'Mark smart devices in the Kitchen' });
  const user = userEvent.setup();
  await user.click(within(form).getByRole('button', { name: 'Mark as installed in the Kitchen' }));
  const alert = await screen.findByRole('alert');
  expect(alert).toHaveTextContent('This request has changed since you opened it. Look at it again.');
  await user.click(within(alert).getByRole('button', { name: 'Look again' }));
  await waitFor(() => expect(asked).toBe(2));
});

// ------------------------------------------------------------------ the customer's record

test("the record shows the project, the order, the team, each smart device by room, and the extras", async () => {
  const record = {
    customer: { id: 5, firstName: 'Maya', lastName: 'Okafor', phone: '717-555-0142', email: 'maya.okafor@example.com' },
    homes: [],
    requests: [
      {
        id: 1, homeId: 1, picked: 'I want to automate my home', arrived: '2027-01-13T00:42:00Z', heardFrom: null, status: 'Testing',
        whoHasIt: 'Dana Brooks, Installation specialist', waitingFor: 'Maya', statuses: [], callAt: null, callWords: null, toDo: null, late: false,
        answered: null, calls: [], requirements: null, actions: [], seen: { statusId: 13, calls: 2 }, homeCheck: null, visit: null, quotes: [],
        quoteDraft: null, priceQuestions: [], customerQuestion: null,
        project: project({
          status: 'Testing',
          due: 'Wait for the customer to test everything',
          people: [ELENA_ON_IT, DANA_COMES, BIRCH_COMES],
          order: { id: 4, orderedAt: '2027-01-18T14:00:00Z', placedBy: 'Omar Haddad', arrivedAt: '2027-01-21T19:00:00Z', lines: ALL_HERE, billCents: 140000, billPaidAt: '2027-01-18T16:00:00Z' },
          pieces: [piece(), piece({ id: 2, roomId: 8, room: 'Kitchen', pieceKey: 'bulb', piece: 'Smart bulbs', howMany: 5, controls: 'The lights' })],
          extras: [extra({ answer: 'Yes', signedName: 'Maya Okafor', answeredAt: '2027-01-26T15:10:00Z' })],
          lastPaymentCents: 155000,
          coming: { text: 'Dana and one more team member will be with you tomorrow, between 9 and 9:30 am.', sendsOn: '2027-01-25', sentAt: '2027-01-25T14:00:00Z' },
          issues: [{ id: 3, kind: 'Risk', what: 'The garage is far from the hub.', whatWeDo: 'Dana checks the signal first.', state: 'Solved', addedBy: 'Elena Petrova', addedAt: '2027-01-19T15:00:00Z', solvedBy: 'Elena Petrova', solvedAt: '2027-01-26T15:00:00Z' }],
          actions: [],
        }),
      },
    ],
    notes: [],
    emails: [{ id: 1, requestId: 1, kind: 'who-is-coming', address: 'maya.okafor@example.com', subject: "We'll be with you tomorrow", body: 'Hi Maya. Dana and one more team member will be with you tomorrow, between 9 and 9:30 am.', link: null, sentAt: '2027-01-25T14:00:00Z', picture: { name: 'Dana Brooks', avatar: '2:3:4' } }],
    timeline: [],
  };
  backend(ELENA, { ...PROJECTS, 'GET /api/customers/5/record': record });
  open('/portal/projects/customers/5');
  await openTab('Installation');
  expect(await screen.findByRole('heading', { level: 4, name: 'The project, the order and the team' })).toBeInTheDocument();
  expect(screen.getByText(/Elena Petrova runs it, since Mon, Jan 18, 8:45 am\./)).toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'Open the project' })).toHaveAttribute('href', '/portal/projects/projects/1');
  expect(screen.getByText(/Placed on Mon, Jan 18, 9:00 am by Omar Haddad\. Everything arrived on Thu, Jan 21, 2:00 pm\./)).toBeInTheDocument();
  expect(screen.getByText(/Supplier's bill: \$1,400, paid on Mon, Jan 18, 11:00 am\./)).toBeInTheDocument();
  expect(screen.getByText(/Dana Brooks \(installation specialist\), Birch Dunmore \(installer\), on Tuesday, January 26/)).toBeInTheDocument();
  expect(screen.getByText(/Maya was told who is coming on Mon, Jan 25, 9:00 am\./)).toBeInTheDocument();
  expect(foldOf('Installed smart devices, room by room')).not.toHaveAttribute('open');
  expect(foldOf('Installed smart devices, room by room')).toHaveTextContent('6 smart devices');
  await openFold('Installed smart devices, room by room');
  expect(within(screen.getByRole('table', { name: 'Installed smart devices, room by room' })).getAllByRole('row').slice(1).map((row) => row.textContent)).toEqual([
    'Living roomHub1Every smart device in the home',
    'KitchenSmart bulbs5The lights',
  ]);
  await openFold('Extras, and smart devices taken out');
  expect(screen.getByRole('list', { name: 'Extras, and smart devices taken out' })).toHaveTextContent(
    'Extra: 1 x Sensors that turn off the lights, $50. Maya said yes in writing on Tue, Jan 26, 10:10 am. Added to the last payment. Dana Brooks Signed: Maya Okafor',
  );
  expect(screen.getByRole('list', { name: 'Risks and problems of this request' })).toHaveTextContent('Risk, solved: The garage is far from the hub. Dana checks the signal first.');
  expect(screen.getByText('The last payment, after testing: $1,550.')).toBeInTheDocument();
  // The email shows whose picture came with it: a drawing.
  await openTab('Emails');
  expect(screen.getByRole('img', { name: 'A drawing of Dana Brooks' })).toBeInTheDocument();
  expect(screen.getByText('Dana Brooks. A drawing, not a photo.')).toBeInTheDocument();
});

test('on the job page only the first room with something to mark is open, and every room says where it stands', async () => {
  const pantry = { id: 9, name: 'Pantry', outside: false, suggested: [], installed: [] };
  const garage = { id: 10, name: 'Attached garage', outside: false, suggested: [{ pieceKey: 'plug-inside', piece: 'Smart plugs, inside', howMany: 1, controls: 'Freezer' }], installed: [] };
  backend(DANA, { ...OPERATIONS, 'GET /api/operations/jobs/1': job({ rooms: [...job().rooms, pantry, garage] }) });
  open('/portal/operations/jobs/1');
  await screen.findByRole('heading', { level: 3, name: 'Kitchen' });

  // The living room has only the hub, which is marked: the kitchen is the first room with work.
  expect(foldOf('Kitchen')).toHaveAttribute('open');
  expect(foldOf('Living room')).not.toHaveAttribute('open');
  expect(foldOf('Pantry')).not.toHaveAttribute('open');
  expect(foldOf('Attached garage')).not.toHaveAttribute('open');
  expect(screen.getByRole('form', { name: 'Mark smart devices in the Kitchen' })).toBeVisible();

  // Each closed room is one line with what is left to do in it.
  expect(foldOf('Living room').querySelector('summary')).toHaveTextContent('Living room The hub is here Done · 1 marked');
  expect(foldOf('Kitchen').querySelector('summary')).toHaveTextContent('Kitchen 3 kinds of smart devices to mark');
  expect(foldOf('Pantry').querySelector('summary')).toHaveTextContent('Pantry Nothing belongs here');
  expect(foldOf('Attached garage').querySelector('summary')).toHaveTextContent('Attached garage 1 kind of smart device to mark');

  // A closed room opens on a click, with its own form.
  await openFold('Attached garage');
  expect(screen.getByRole('form', { name: 'Mark smart devices in the Attached garage' })).toBeVisible();
  await openFold('Living room');
  expect(screen.getByRole('list', { name: 'Installed in the Living room' })).toBeVisible();
});
