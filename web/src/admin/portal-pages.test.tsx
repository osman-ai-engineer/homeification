import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import { A_DEVELOPER, AMARA, answer, backend, foldOf, INES, open, openFold, openTab, pretendBrowser, PRIYA, SAM } from '../shared/test-backend';

function portal(key: string, name: string) {
  return { key, name, ledBy: 'A chief', teams: [{ name: 'A team', roles: ['Sales specialist', 'Customer support specialist'] }] };
}

const PORTALS = {
  'GET /api/portals/sales': portal('sales', 'Sales and Marketing'),
  'GET /api/portals/service': portal('service', 'Customer Service'),
  'GET /api/portals/technology': portal('technology', 'Technology'),
  'GET /api/portals/security': portal('security', 'Security'),
  'GET /api/portals/finance': portal('finance', 'Finance'),
};

const MAYAS_ROW = {
  requestId: 1,
  customerId: 5,
  customer: 'Maya Okafor',
  status: 'New',
  picked: 'I want to automate my home',
  zipCode: '17011',
  phone: '717-555-0101',
  email: 'maya.okafor@example.com',
  arrived: '2027-01-13T00:42:00Z',
  waitingFor: 'Sales and Marketing',
  waitingSince: '2027-01-13T00:42:00Z',
  whoHasIt: 'Nobody yet',
  toDo: 'First call',
  late: false,
};

const MAYAS_RECORD = {
  customer: { id: 5, firstName: 'Maya', lastName: 'Okafor', phone: '717-555-0101', email: 'maya.okafor@example.com' },
  homes: [{ id: 1, address: null, zipCode: '17011', ownsOrRents: null, kind: null }],
  requests: [
    {
      id: 1,
      homeId: 1,
      picked: 'I want to automate my home',
      arrived: '2027-01-13T00:42:00Z',
      heardFrom: null,
      status: 'New',
      whoHasIt: 'Nobody yet',
      waitingFor: 'Sales and Marketing',
      statuses: [
        { id: 1, status: 'New', since: '2027-01-13T00:42:00Z', whoHasIt: 'Nobody yet', waitingFor: 'Sales and Marketing', reason: null, lastedSeconds: 52200 },
      ],
      callAt: null,
      callWords: null,
      toDo: 'First call',
      late: false,
      answered: null,
      calls: [],
      requirements: null,
      actions: [],
      seen: { statusId: 1, calls: 0 },
    },
  ],
  notes: [{ id: 1, note: 'Sent their details again, Tue, 7:44 pm.', writtenBy: 'The website', writtenAt: '2027-01-13T00:44:00Z' }],
  emails: [],
  timeline: [
    { at: '2027-01-13T00:42:00Z', what: 'Asked for help: I want to automate my home', who: 'Maya Okafor' },
    { at: '2027-01-13T00:42:00Z', what: 'Status: New. Waiting for Sales and Marketing', who: 'Nobody yet' },
    { at: '2027-01-13T00:44:00Z', what: 'Sent their details again, Tue, 7:44 pm.', who: 'The website' },
  ],
};

const TUESDAY = { now: '2027-01-13T00:42:00Z', today: '2027-01-12', workingDay: true, startedAs: 'brand-new', nextInstallationDay: null };
const WEDNESDAY = { now: '2027-01-14T00:42:00Z', today: '2027-01-13', workingDay: true, startedAs: 'brand-new', nextInstallationDay: null };

beforeEach(pretendBrowser);
afterEach(() => vi.unstubAllGlobals());

// ------------------------------------------------------------------ Sales and Marketing

test('a sales specialist sees the customers waiting, with the columns of the journey', async () => {
  backend(PRIYA, { ...PORTALS, 'GET /api/sales/requests': [MAYAS_ROW] });
  open('/portal/sales');
  expect(await screen.findByRole('heading', { level: 1, name: 'Sales and Marketing' })).toBeInTheDocument();
  expect(screen.getByRole('heading', { level: 2, name: 'Customers waiting' })).toBeInTheDocument();

  const table = await screen.findByRole('table', { name: 'Customers waiting for Sales and Marketing' });
  expect(within(table).getAllByRole('columnheader').map((th) => th.textContent)).toEqual([
    'Customer', 'Status', 'Picked', 'Zip code', 'Phone', 'Email', 'Arrived', 'Waiting for', 'Who has it', 'What to do',
  ]);
  const row = within(table).getByRole('row', { name: /Maya Okafor/ });
  expect(row).toHaveTextContent('New');
  expect(row).toHaveTextContent('I want to automate my home');
  expect(row).toHaveTextContent('17011');
  expect(row).toHaveTextContent('717-555-0101');
  expect(row).toHaveTextContent('maya.okafor@example.com');
  expect(row).toHaveTextContent('Tue, Jan 12, 7:42 pm');
  expect(row).toHaveTextContent('Sales and Marketing');
  expect(within(row).getByRole('link', { name: 'Maya Okafor' })).toHaveAttribute('href', '/portal/sales/customers/5');

  // The department, its teams and its roles stay below the working page.
  expect(screen.getByRole('heading', { name: 'The department' })).toBeInTheDocument();
  expect(screen.getByText('Your role')).toBeInTheDocument();
  // The outlet guide is the second page of a sales specialist's menu.
  const menu = screen.getByRole('navigation', { name: 'Sales and Marketing: pages' });
  expect(within(menu).getAllByRole('link').map((a) => a.textContent)).toEqual(['Customers waiting', 'Outlet guide', 'Price guide']);
});

test('the list says when nobody is waiting, and looks again when asked', async () => {
  let rows: unknown[] = [];
  backend(PRIYA, { ...PORTALS, 'GET /api/sales/requests': () => rows });
  const user = userEvent.setup();
  open('/portal/sales');
  expect(await screen.findByText('Nobody is waiting for Sales and Marketing right now.')).toBeInTheDocument();
  rows = [MAYAS_ROW];
  await user.click(screen.getByRole('button', { name: 'Look again' }));
  expect(await screen.findByRole('link', { name: 'Maya Okafor' })).toBeInTheDocument();
});

test('the list says when it cannot be loaded, and when it belongs to another role', async () => {
  backend(PRIYA, { ...PORTALS, 'GET /api/sales/requests': answer(500, {}) });
  const failed = open('/portal/sales');
  expect(await screen.findByRole('alert')).toHaveTextContent('Something went wrong. Please try again.');
  expect(screen.getByRole('button', { name: 'Try again' })).toBeInTheDocument();
  failed.unmount();

  backend(PRIYA, { ...PORTALS, 'GET /api/sales/requests': answer(403, { message: "Your role can't do this." }) });
  open('/portal/sales');
  expect(await screen.findByRole('alert')).toHaveTextContent('This belongs to another role.');
});

test("a row opens the customer's record, in the order it happened", async () => {
  backend(PRIYA, { ...PORTALS, 'GET /api/sales/requests': [MAYAS_ROW], 'GET /api/customers/5/record': MAYAS_RECORD });
  const user = userEvent.setup();
  open('/portal/sales');
  await user.click(await screen.findByRole('link', { name: 'Maya Okafor' }));

  expect(await screen.findByRole('heading', { level: 2, name: 'Maya Okafor' })).toBeInTheDocument();
  expect(screen.getByText('717-555-0101')).toBeInTheDocument();
  expect(screen.getByText(/Zip code 17011/)).toBeInTheDocument();
  expect(screen.getByText(/Street address: Not asked yet/)).toBeInTheDocument();
  expect(screen.getByRole('heading', { name: 'Request 1: I want to automate my home' })).toBeInTheDocument();

  // The record opens on the overview. The statuses and what happened, in order, are under "History".
  expect(screen.getByRole('tab', { name: 'Overview' })).toHaveAttribute('aria-selected', 'true');
  await openTab('History');
  const statuses = screen.getByRole('table', { name: 'Every status' });
  expect(within(statuses).getAllByRole('columnheader').map((th) => th.textContent)).toEqual([
    'Status', 'Since', 'Who has it', 'Waiting for', 'How long',
  ]);
  const status = within(statuses).getByRole('row', { name: /New/ });
  expect(status).toHaveTextContent('Tue, Jan 12, 7:42 pm');
  expect(status).toHaveTextContent('Nobody yet');
  expect(status).toHaveTextContent('Sales and Marketing');
  expect(status).toHaveTextContent('14 hours 30 minutes, so far');

  const timeline = screen.getByRole('heading', { name: 'In the order it happened' }).parentElement!;
  expect(within(timeline).getAllByRole('listitem').map((li) => li.textContent)).toEqual([
    'Tue, Jan 12, 7:42 pmAsked for help: I want to automate my home Maya Okafor',
    'Tue, Jan 12, 7:42 pmStatus: New. Waiting for Sales and Marketing Nobody yet',
    'Tue, Jan 12, 7:44 pmSent their details again, Tue, 7:44 pm. The website',
  ]);

  await user.click(screen.getByRole('link', { name: 'Back to the list' }));
  expect(await screen.findByRole('heading', { level: 2, name: 'Customers waiting' })).toBeInTheDocument();
});

test('another department reads the same record from its own portal', async () => {
  backend(AMARA, { ...PORTALS, 'GET /api/customers/5/record': MAYAS_RECORD });
  open('/portal/finance/customers/5');
  expect(await screen.findByRole('heading', { level: 2, name: 'Maya Okafor' })).toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'Back to the list' })).toHaveAttribute('href', '/portal/finance');
});

test('a record that does not exist, or may not be read, says so', async () => {
  backend(PRIYA, {
    ...PORTALS,
    'GET /api/customers/99/record': answer(404, { message: 'There is no customer with this number.' }),
    'GET /api/customers/5/record': answer(403, { message: "Your role can't do this." }),
  });
  const missing = open('/portal/sales/customers/99');
  expect(await screen.findByRole('alert')).toHaveTextContent('There is no customer with this number.');
  missing.unmount();
  open('/portal/sales/customers/5');
  expect(await screen.findByRole('alert')).toHaveTextContent('This belongs to another role.');
});

test('a working page that does not exist says so', async () => {
  backend(PRIYA, { ...PORTALS, 'GET /api/sales/requests': [] });
  open('/portal/sales/quotes');
  expect(await screen.findByRole('heading', { name: "This page doesn't exist" })).toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'Go to Sales and Marketing' })).toHaveAttribute('href', '/portal/sales');
});

// ------------------------------------------------------------------ Customer Service

test('Customer Service sees the questions from the contact form, and the chatbot counts on a second page', async () => {
  backend(SAM, {
    ...PORTALS,
    'GET /api/service/questions': [
      { ticketId: 1, name: 'Jordan Lee', email: 'jordan.lee@example.com', text: 'Do you install door locks?', arrived: '2027-01-13T00:42:00Z', status: 'New', whoHasIt: 'Nobody yet', waitingFor: 'Customer Service' },
    ],
    'GET /api/service/chats': [
      { weekStarts: '2027-01-11', opened: 3, leftDetails: 1, leftWithoutDetails: 2, outsideArea: 1 },
      { weekStarts: '2027-01-04', opened: 0, leftDetails: 0, leftWithoutDetails: 0, outsideArea: 0 },
    ],
  });
  const user = userEvent.setup();
  open('/portal/service/questions');
  expect(await screen.findByRole('heading', { level: 2, name: 'Questions from the contact form' })).toBeInTheDocument();
  const question = await screen.findByRole('row', { name: /Jordan Lee/ });
  expect(question).toHaveTextContent('Do you install door locks?');
  expect(question).toHaveTextContent('Tue, Jan 12, 7:42 pm');
  expect(question).toHaveTextContent('Customer Service');
  expect(within(question).getByRole('link', { name: 'Open the question of Jordan Lee, number 1' })).toHaveAttribute('href', '/portal/service/tickets/1');

  const menu = screen.getByRole('navigation', { name: 'Customer Service: pages' });
  expect(within(menu).getAllByRole('link').map((a) => a.textContent)).toEqual([
    'Tickets',
    'Questions',
    'Chatbot',
    'Customers',
    'Packages',
    'What customers say',
    'What we learned',
  ]);
  await user.click(within(menu).getByRole('link', { name: 'Chatbot' }));

  expect(await screen.findByRole('heading', { level: 2, name: 'The chatbot, this week and last week' })).toBeInTheDocument();
  const week = await screen.findByRole('row', { name: /January 11, 2027/ });
  expect(within(week).getAllByRole('cell').map((td) => td.textContent)).toEqual(['3', '1', '2', '1']);
  expect(screen.getByRole('heading', { name: 'The department' })).toBeInTheDocument();
});

test('the questions page says when there are none', async () => {
  backend(SAM, { ...PORTALS, 'GET /api/service/questions': [] });
  open('/portal/service/questions');
  expect(await screen.findByText('No questions are waiting.')).toBeInTheDocument();
});

// ------------------------------------------------------------------ Technology and Security

test('Technology sees the company clock and moves to the next working day', async () => {
  backend(A_DEVELOPER, {
    ...PORTALS,
    'GET /api/technology/clock': TUESDAY,
    'POST /api/technology/clock/next-working-day': WEDNESDAY,
  });
  const user = userEvent.setup();
  open('/portal/technology');
  expect(await screen.findByRole('heading', { level: 2, name: 'Demo controls' })).toBeInTheDocument();
  expect(await screen.findByText('Tuesday, January 12, 2027, 7:42 pm')).toBeInTheDocument();
  expect(screen.getByText(/A working day\./)).toBeInTheDocument();

  await user.click(screen.getByRole('button', { name: 'Move to the next working day' }));
  expect(await screen.findByText('The company moved on. It is now Wednesday, January 13, 2027, 7:42 pm.')).toBeInTheDocument();
  expect(screen.getByText('Wednesday, January 13, 2027, 7:42 pm')).toBeInTheDocument();
});

test('starting the demo over asks first', async () => {
  const pretend = backend(INES, {
    ...PORTALS,
    'GET /api/security/accounts': [],
    'GET /api/technology/clock': WEDNESDAY,
    'POST /api/technology/demo/start-over': TUESDAY,
  });
  const user = userEvent.setup();
  open('/portal/security/demo');
  await user.click(await screen.findByRole('button', { name: 'Start the demo over' }));
  expect(screen.getByRole('group', { name: 'Start the demo over?' })).toHaveTextContent(/empties everything customers created/);

  await user.click(screen.getByRole('button', { name: 'No, keep everything' }));
  expect(screen.queryByRole('group', { name: 'Start the demo over?' })).not.toBeInTheDocument();
  expect(pretend).not.toHaveBeenCalledWith('/api/technology/demo/start-over', expect.anything());

  await user.click(screen.getByRole('button', { name: 'Start the demo over' }));
  await user.click(screen.getByRole('button', { name: 'Yes, start over' }));
  expect(await screen.findByText(/The demo started over. It is Tuesday, January 12, 2027, 7:42 pm, and Maya is the first customer\./)).toBeInTheDocument();
  expect(pretend).toHaveBeenCalledWith('/api/technology/demo/start-over', expect.objectContaining({ method: 'POST' }));
});

test('the demo controls say when something goes wrong', async () => {
  backend(A_DEVELOPER, {
    ...PORTALS,
    'GET /api/technology/clock': TUESDAY,
    'POST /api/technology/clock/next-working-day': answer(403, { message: "Your role can't do this." }),
  });
  const user = userEvent.setup();
  open('/portal/technology');
  await user.click(await screen.findByRole('button', { name: 'Move to the next working day' }));
  expect(await screen.findByRole('alert')).toHaveTextContent("Your role can't do this.");
});

test('the admin sees the accounts first, and the demo controls in the menu', async () => {
  backend(INES, {
    ...PORTALS,
    'GET /api/security/accounts': [
      { id: 1, email: 'maya.okafor@example.com', name: 'Maya Okafor', kind: 'customer', roles: null, open: true, shownOnSignIn: true },
    ],
    'GET /api/technology/clock': TUESDAY,
  });
  open('/portal/security');
  expect(await screen.findByRole('heading', { level: 2, name: 'Accounts' })).toBeInTheDocument();
  expect(await screen.findByRole('row', { name: /Maya Okafor/ })).toHaveTextContent('Customer');
  const menu = screen.getByRole('navigation', { name: 'Security: pages' });
  expect(within(menu).getAllByRole('link').map((a) => a.getAttribute('href'))).toEqual([
    '/portal/security',
    '/portal/security/demo',
    '/portal/security/emails',
  ]);
});

test('a department without working pages yet says they are being built', async () => {
  // Someone in Finance who may not see the payments has no working page there yet.
  backend({ ...AMARA, permissions: ['portal.finance', 'customers.record.read'] }, PORTALS);
  open('/portal/finance');
  expect(await screen.findByText(/working pages are being built/)).toBeInTheDocument();
});

// ------------------------------------------------------------------ the small top of every portal page

test('a portal page has a small top: the department is the heading, and "The department" is one closed line', async () => {
  backend(PRIYA, { ...PORTALS, 'GET /api/sales/requests': [MAYAS_ROW] });
  open('/portal/sales');
  expect(await screen.findByRole('heading', { level: 1, name: 'Sales and Marketing' })).toBeInTheDocument();
  expect(screen.queryByText(/You're signed in as/)).not.toBeInTheDocument();
  expect(screen.queryByText('Admin portal')).not.toBeInTheDocument();
  // The work comes first.
  const work = await screen.findByRole('table', { name: 'Customers waiting for Sales and Marketing' });
  const department = screen.getByRole('region', { name: 'The department' });
  expect(work.compareDocumentPosition(department) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();

  // Who leads the department, its teams and the reader's own role are in the line, and the rest opens on a click.
  const line = foldOf('The department');
  expect(line).not.toHaveAttribute('open');
  expect(line.querySelector('summary')).toHaveTextContent('The departmentLed by A chief · 1 team · your role: Sales specialist');
  expect(within(line).getByText('Your role')).not.toBeVisible();
  await openFold('The department');
  expect(within(line).getByText('Your role')).toBeVisible();
  expect(within(line).getByText('Customer support specialist')).toBeVisible();
});
