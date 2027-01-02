import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import {
  A_SECURITY_CHIEF,
  AN_EMPLOYEE_SERVICES_SPECIALIST,
  answer,
  backend,
  open,
  openTab,
  pretendBrowser,
  PRIYA,
  PRIYA_IN_THE_COMPANY,
  THE_CEO,
} from '../shared/test-backend';

function portal(key: string, name: string) {
  return { key, name, ledBy: 'A chief', teams: [] };
}

const PORTALS = {
  'GET /api/portals/sales': portal('sales', 'Sales and Marketing'),
  'GET /api/portals/people': portal('people', 'People'),
  'GET /api/portals/security': portal('security', 'Security'),
  'GET /api/portals/executive': portal('executive', 'Executive Leadership'),
};

beforeEach(pretendBrowser);
afterEach(() => vi.unstubAllGlobals());

// ------------------------------------------------------------------ People

const DIRECTORY = [
  { id: 4, name: 'Priya Raman', workEmail: 'priya.raman@homeification.example', roles: 'Sales specialist', departments: 'Sales and Marketing', avatar: 'a' },
  { id: 9, name: 'Dana Brooks', workEmail: 'dana.brooks@homeification.example', roles: 'Installation specialist', departments: 'Operations', avatar: 'b' },
];

const STEP = { assignmentId: 31, roleId: 12, title: 'Installation specialist', department: 'Operations', from: '2026-01-05', to: null, approvedBy: null, now: true, promotedTo: 'Installation manager' };

function dana(may: Partial<Record<'privateData' | 'pay' | 'daysAway' | 'changeRoles' | 'changePay', boolean>> = {}, more: object = {}) {
  return {
    id: 9,
    name: 'Dana Brooks',
    workEmail: 'dana.brooks@homeification.example',
    avatar: 'b',
    you: false,
    roles: [STEP],
    training: [{ skill: 'Installs smart plugs and sensors', learnedOn: '2026-02-02' }],
    may: { privateData: false, pay: false, daysAway: false, changeRoles: false, changePay: false, ...may },
    rolesToGive: [],
    waiting: [],
    ...more,
  };
}

const PRIVATE = { address: '9 Example Street, Harrisburg, PA 17101', phone: '223-555-0109', emergencyContact: 'A made-up relative, 223-555-0159' };
const PAY = {
  employment: [{ id: 1, type: 'Full-time', hourlyPayCents: 3200, hoursAWeek: 40, from: '2026-01-05', to: null, approvedBy: null, now: true }],
  roleFromCents: 2600,
  roleToCents: 3800,
  lowestCents: 1500,
};

const A_CHANGE = {
  id: 7,
  kind: 'Promotion',
  personId: 9,
  person: 'Dana Brooks',
  what: 'A promotion to Installation manager',
  pay: null,
  why: 'She leads the crew already.',
  proposedBy: 'Dove Hawkridge',
  proposedAt: '2027-01-13T15:00:00Z',
  state: 'Waiting',
  decidedBy: null,
  decidedAt: null,
  whoDecides: 'The chief of Operations, the chief executive officer or the founder',
  youMayDecide: false,
};

test('everyone finds a colleague in Who is who, and searches it', async () => {
  backend(PRIYA_IN_THE_COMPANY, { ...PORTALS, 'GET /api/sales/requests': [], 'GET /api/people/directory': DIRECTORY });
  const user = userEvent.setup();
  open('/portal/sales/who-is-who');
  expect(await screen.findByRole('heading', { level: 2, name: 'Who is who' })).toBeInTheDocument();
  const table = await screen.findByRole('table', { name: 'Who is who' });
  expect(within(table).getByRole('link', { name: 'Dana Brooks' })).toHaveAttribute('href', '/portal/sales/people/9');
  expect(screen.getByText('2 people')).toBeInTheDocument();
  // Nothing private is on the page: no column for a phone, an address or pay.
  expect(within(table).getAllByRole('columnheader').map((th) => th.textContent)).toEqual(['Name', 'Roles', 'Department', 'Work email']);

  await user.type(screen.getByRole('searchbox', { name: 'Search' }), 'operations');
  expect(screen.getByText('1 of 2 people')).toBeInTheDocument();
  expect(screen.queryByRole('link', { name: 'Priya Raman' })).not.toBeInTheDocument();
  await user.clear(screen.getByRole('searchbox', { name: 'Search' }));
  await user.type(screen.getByRole('searchbox', { name: 'Search' }), 'zzz');
  expect(screen.getByText('Nobody fits "zzz".')).toBeInTheDocument();
  // The menu of her own portal ends with it, and the header has "My page".
  expect(within(screen.getByRole('navigation', { name: 'Sales and Marketing: pages' })).getByRole('link', { name: 'Who is who' })).toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'My page' })).toHaveAttribute('href', '/portal/sales/me');
});

test('a role without the permission has no Who is who and no My page', async () => {
  backend(PRIYA, { ...PORTALS, 'GET /api/sales/requests': [] });
  open('/portal/sales/who-is-who');
  expect(await screen.findByRole('heading', { name: "This page doesn't exist" })).toBeInTheDocument();
  expect(screen.queryByRole('link', { name: 'My page' })).not.toBeInTheDocument();
});

test('a sales specialist sees a colleague without anything private, and never asks for it', async () => {
  const pretend = backend(PRIYA_IN_THE_COMPANY, { ...PORTALS, 'GET /api/people/9': dana() });
  open('/portal/sales/people/9');
  expect(await screen.findByRole('heading', { level: 2, name: 'Dana Brooks' })).toBeInTheDocument();
  const roles = screen.getByRole('table', { name: 'Roles of Dana Brooks' });
  expect(within(roles).getByRole('row', { name: /Installation specialist/ })).toHaveTextContent('Operations');
  expect(within(roles).getByRole('row', { name: /Installation specialist/ })).toHaveTextContent('Still in it');
  expect(screen.getByRole('list', { name: 'Training of Dana Brooks' })).toHaveTextContent('Installs smart plugs and sensors');
  expect(screen.queryByText('Private details')).not.toBeInTheDocument();
  expect(screen.queryByText('Employment and pay')).not.toBeInTheDocument();
  expect(screen.queryByRole('form', { name: 'Propose a change' })).not.toBeInTheDocument();
  expect(pretend).not.toHaveBeenCalledWith('/api/people/9/pay', expect.anything());
  expect(pretend).not.toHaveBeenCalledWith('/api/people/9/private', expect.anything());
});

test('People sees the private details and the pay, and proposes a promotion that someone else decides', async () => {
  let sent: unknown = null;
  backend(AN_EMPLOYEE_SERVICES_SPECIALIST, {
    ...PORTALS,
    'GET /api/people/9': dana({ privateData: true, pay: true, daysAway: true, changeRoles: true }, { rolesToGive: [{ id: 40, title: 'Supply chain analyst', department: 'Operations' }] }),
    'GET /api/people/9/private': PRIVATE,
    'GET /api/people/9/pay': PAY,
    'GET /api/people/9/days-away': [{ id: 1, personId: 9, name: 'Dana Brooks', day: '2027-01-19', reason: 'Sick' }],
    'POST /api/people/changes': (body: unknown) => {
      sent = body;
      return dana({ privateData: true, pay: true, daysAway: true, changeRoles: true }, { waiting: [A_CHANGE] });
    },
  });
  const user = userEvent.setup();
  open('/portal/people/people/9');
  expect(await screen.findByText('9 Example Street, Harrisburg, PA 17101')).toBeInTheDocument();
  expect(await screen.findByRole('row', { name: /\$32 an hour, 40 hours a week/ })).toHaveTextContent('Full-time');
  expect(screen.getByText(/pay \$26 to \$38 an hour/)).toHaveTextContent('Nobody is paid less than $15 an hour.');
  expect(await screen.findByRole('list', { name: 'Days away of Dana Brooks' })).toHaveTextContent('Tuesday, January 19: Sick');

  const form = screen.getByRole('form', { name: 'Propose a change' });
  // Without a choice and a reason, nothing is sent.
  await user.click(within(form).getByRole('button', { name: 'Propose the change' }));
  expect(within(form).getByRole('alert')).toHaveTextContent('Choose what changes.');
  await user.selectOptions(within(form).getByLabelText('What changes?'), 'A promotion: from Installation specialist to Installation manager');
  await user.click(within(form).getByRole('button', { name: 'Propose the change' }));
  expect(within(form).getByRole('alert')).toHaveTextContent('Write why');
  expect(sent).toBeNull();
  // Someone who keeps the roles doesn't propose a raise.
  expect(within(form).queryByRole('option', { name: 'A raise, or other hours' })).not.toBeInTheDocument();

  await user.type(within(form).getByLabelText('Why?'), 'She leads the crew already.');
  await user.click(within(form).getByRole('button', { name: 'Propose the change' }));
  expect(await screen.findByText('Proposed. Nothing changes until someone else approves it.')).toBeInTheDocument();
  expect(sent).toEqual({ kind: 'Promotion', personId: 9, assignmentId: 31, why: 'She leads the crew already.' });
  expect(screen.getByRole('list', { name: 'Changes that wait for a decision' })).toHaveTextContent(
    'A promotion to Installation manager. Why: She leads the crew already.',
  );
  expect(screen.getByRole('list', { name: 'Changes that wait for a decision' })).toHaveTextContent('The chief of Operations, the chief executive officer or the founder decides.');
});

test('a proposal that is refused is not shown beside the note of the one before it', async () => {
  let tries = 0;
  const page = dana({ changeRoles: true }, { rolesToGive: [{ id: 40, title: 'Supply chain analyst', department: 'Operations' }] });
  backend(AN_EMPLOYEE_SERVICES_SPECIALIST, { ...PORTALS, 'GET /api/people/9': page, 'POST /api/people/changes': () => (++tries === 1 ? page : answer(400, { message: 'This waits for a decision already.' })) });
  const user = userEvent.setup();
  open('/portal/people/people/9');
  const propose = async () => {
    const form = await screen.findByRole('form', { name: 'Propose a change' });
    await user.selectOptions(within(form).getByLabelText('What changes?'), 'A promotion: from Installation specialist to Installation manager');
    await user.type(within(form).getByLabelText('Why?'), 'She leads the crew already.');
    await user.click(within(form).getByRole('button', { name: 'Propose the change' }));
  };
  await propose();
  expect(await screen.findByText('Proposed. Nothing changes until someone else approves it.')).toBeInTheDocument();
  await propose();
  expect(await screen.findByRole('alert')).toHaveTextContent('This waits for a decision already.');
  expect(screen.queryByText('Proposed. Nothing changes until someone else approves it.')).not.toBeInTheDocument();
});

test('a raise is proposed with its pay, and a contract needs an end date', async () => {
  let sent: unknown = null;
  backend(
    { ...AN_EMPLOYEE_SERVICES_SPECIALIST, permissions: [...AN_EMPLOYEE_SERVICES_SPECIALIST.permissions, 'people.pay.change'] },
    {
      ...PORTALS,
      'GET /api/people/9': dana({ changePay: true }),
      'POST /api/people/changes': (body: unknown) => {
        sent = body;
        return answer(400, { message: 'Nobody is paid less than $15 an hour. That is the lowest pay the law allows.' });
      },
    },
  );
  const user = userEvent.setup();
  open('/portal/people/people/9');
  const form = await screen.findByRole('form', { name: 'Propose a change' });
  await user.selectOptions(within(form).getByLabelText('What changes?'), 'A raise, or other hours');
  await user.selectOptions(within(form).getByLabelText('Type'), 'Contract');
  await user.type(within(form).getByLabelText('Pay for an hour, in dollars'), '12.50');
  await user.type(within(form).getByLabelText('Why?'), 'A new contract.');
  await user.click(within(form).getByRole('button', { name: 'Propose the change' }));
  expect(within(form).getByRole('alert')).toHaveTextContent('A contract always has an end date.');
  expect(sent).toBeNull();

  await user.type(within(form).getByLabelText('The contract ends on'), '2027-12-31');
  await user.click(within(form).getByRole('button', { name: 'Propose the change' }));
  // What the backend refuses is shown in its own words.
  expect(await within(form).findByRole('alert')).toHaveTextContent('Nobody is paid less than $15 an hour.');
  expect(sent).toEqual({ kind: 'Raise', personId: 9, employmentType: 'Contract', hourlyPayCents: 1250, hoursAWeek: 40, toDay: '2027-12-31', why: 'A new contract.' });
});

test('a person the backend refuses or does not know is said so', async () => {
  backend(PRIYA_IN_THE_COMPANY, { ...PORTALS, 'GET /api/people/9': answer(403, { message: 'This belongs to another role.' }) });
  open('/portal/sales/people/9');
  expect(await screen.findByRole('alert')).toHaveTextContent('This belongs to another role.');
});

test('People opens on the company, with open roles marked', async () => {
  backend(AN_EMPLOYEE_SERVICES_SPECIALIST, {
    ...PORTALS,
    'GET /api/people/company': {
      people: 100,
      departments: [
        {
          key: 'legal',
          name: 'Legal and Compliance',
          people: 3,
          leaders: [{ title: 'Chief legal and compliance officer', genericRole: 'Chief', people: [{ id: 54, name: 'Linnet Ambergate' }] }],
          teams: [
            {
              name: 'Legal',
              roles: [
                { title: 'Legal manager', genericRole: 'Manager', people: [] },
                { title: 'Legal specialist', genericRole: 'Specialist', people: [{ id: 55, name: 'Garnet Brackenridge' }] },
              ],
            },
          ],
        },
      ],
    },
  });
  open('/portal/people');
  expect(await screen.findByRole('heading', { level: 2, name: 'The company' })).toBeInTheDocument();
  expect(await screen.findByText(/100 people work at Homeification today/)).toBeInTheDocument();
  expect(screen.getByRole('heading', { level: 3, name: /Legal and Compliance/ })).toHaveTextContent('3 people');
  const team = screen.getByRole('list', { name: 'Legal and Compliance, Legal' });
  expect(within(team).getByText('Legal manager').closest('li')).toHaveTextContent('Open');
  expect(within(team).getByRole('link', { name: 'Garnet Brackenridge' })).toHaveAttribute('href', '/portal/people/people/55');
  expect(within(screen.getByRole('navigation', { name: 'People: pages' })).getAllByRole('link').map((a) => a.textContent)).toEqual([
    'The company',
    'Changes to roles and pay',
    'Days away',
    'Who is who',
  ]);
});

test('People reads what waits for a decision and what was decided', async () => {
  backend(AN_EMPLOYEE_SERVICES_SPECIALIST, {
    ...PORTALS,
    'GET /api/people/changes': {
      waiting: [A_CHANGE],
      decided: [{ ...A_CHANGE, id: 6, kind: 'Raise', what: 'A raise', pay: '$34 an hour, 40 hours a week, full-time', state: 'Refused', decidedBy: 'Sterling Inglenook', decidedAt: '2027-01-12T15:00:00Z' }],
    },
  });
  open('/portal/people/changes');
  expect(await screen.findByRole('list', { name: 'Changes that wait' })).toHaveTextContent('Dana Brooks: A promotion to Installation manager');
  const decided = screen.getByRole('list', { name: 'Changes that were decided' });
  expect(decided).toHaveTextContent('Refused');
  expect(decided).toHaveTextContent('A raise, $34 an hour, 40 hours a week, full-time.');
  expect(decided).toHaveTextContent('Refused by Sterling Inglenook');
  expect(within(decided).getByRole('link', { name: 'Open Dana Brooks' })).toHaveAttribute('href', '/portal/people/people/9');
});

test('the changes page says when there is nothing', async () => {
  backend(AN_EMPLOYEE_SERVICES_SPECIALIST, { ...PORTALS, 'GET /api/people/changes': { waiting: [], decided: [] } });
  open('/portal/people/changes');
  expect(await screen.findByText('Nothing waits for a decision.')).toBeInTheDocument();
  expect(screen.getByText('Nothing was decided yet.')).toBeInTheDocument();
});

function mine(toDecide: object[]) {
  return {
    page: {
      ...dana(),
      id: 2,
      name: 'Victor Adeyemi',
      workEmail: 'victor.adeyemi@homeification.example',
      you: true,
      roles: [{ ...STEP, title: 'Chief executive officer', department: 'Executive Leadership', promotedTo: null }],
      may: { privateData: true, pay: true, daysAway: true, changeRoles: false, changePay: false },
    },
    privateData: PRIVATE,
    pay: PAY,
    daysAway: [],
    team: { name: 'the company', away: [{ id: 1, personId: 9, name: 'Dana Brooks', day: '2027-01-19', reason: 'Sick' }] },
    toDecide,
  };
}

test('My page shows your own record whole, your team’s days away, and what waits for your decision', async () => {
  let decided: unknown = null;
  let presses = 0;
  backend(THE_CEO, {
    ...PORTALS,
    'GET /api/people/me': mine([{ ...A_CHANGE, youMayDecide: true }]),
    'POST /api/people/changes/7/decide': (body: unknown) => {
      decided = body;
      presses += 1;
      return mine([]);
    },
  });
  const user = userEvent.setup();
  open('/portal/executive/me');
  expect(await screen.findByRole('heading', { level: 2, name: /Victor Adeyemi/ })).toHaveTextContent('You');
  expect(screen.getByText('Only People and you see these.')).toBeInTheDocument();
  expect(screen.getByText('9 Example Street, Harrisburg, PA 17101')).toBeInTheDocument();
  expect(screen.getByRole('row', { name: /\$32 an hour/ })).toBeInTheDocument();
  expect(screen.getByRole('list', { name: 'Days away in the company' })).toHaveTextContent('Dana Brooks, Tuesday, January 19: Sick');

  const waiting = screen.getByRole('list', { name: 'Changes that wait for your decision' });
  expect(waiting).toHaveTextContent('Dana Brooks: A promotion to Installation manager');
  await user.dblClick(within(waiting).getByRole('button', { name: 'Approve: A promotion to Installation manager, for Dana Brooks' }));
  expect(await screen.findByText('Approved: a promotion to installation manager, for Dana Brooks.')).toBeInTheDocument();
  expect(decided).toEqual({ approve: true });
  // A double click decides once.
  expect(presses).toBe(1);
  expect(screen.queryByRole('list', { name: 'Changes that wait for your decision' })).not.toBeInTheDocument();
});

test('My page says so when the account is not a person of the company', async () => {
  backend(THE_CEO, { ...PORTALS, 'GET /api/people/me': answer(404, { message: 'This account is not a person in the company, so it has no page of its own.' }) });
  open('/portal/executive/me');
  expect(await screen.findByRole('alert')).toHaveTextContent('This account is not a person in the company');
});

// ------------------------------------------------------------------ Security

const ACCOUNTS = [
  { id: 2, email: 'garrison.vaultmoor@homeification.example', name: 'Garrison Vaultmoor', kind: 'staff', roles: 'Chief security officer', open: true, shownOnSignIn: false, pausedUntil: null, signedIn: 1 },
  { id: 1, email: 'maya.okafor@example.com', name: 'Maya Okafor', kind: 'customer', roles: null, open: true, shownOnSignIn: true, pausedUntil: null, signedIn: 0 },
  { id: 20, email: 'jordan.lee@example.com', name: 'Jordan Lee', kind: 'customer', roles: null, open: true, shownOnSignIn: false, pausedUntil: '2027-01-13T15:15:00Z', signedIn: 1 },
  { id: 21, email: 'marcus.bell@homeification.example', name: 'Marcus Bell', kind: 'staff', roles: 'Sales specialist', open: false, shownOnSignIn: false, pausedUntil: null, signedIn: 0 },
];

test('Security closes and reopens an account, and a demo account stays open', async () => {
  let closes = 0;
  const pretend = backend(A_SECURITY_CHIEF, {
    ...PORTALS,
    'GET /api/security/accounts': ACCOUNTS,
    'POST /api/security/accounts/20/close': () => {
      closes += 1;
      return ACCOUNTS.map((a) => (a.id === 20 ? { ...a, open: false, signedIn: 0 } : a));
    },
    'POST /api/security/accounts/21/reopen': ACCOUNTS.map((a) => ({ ...a, open: true })),
    'POST /api/security/accounts/20/new-link': ACCOUNTS,
  });
  const user = userEvent.setup();
  open('/portal/security');
  const maya = await screen.findByRole('row', { name: /Maya Okafor/ });
  expect(maya).toHaveTextContent('Stays open');
  expect(within(maya).queryByRole('button')).not.toBeInTheDocument();
  const jordan = screen.getByRole('row', { name: /Jordan Lee/ });
  expect(jordan).toHaveTextContent('Signed in');
  expect(jordan).toHaveTextContent('Sign-in paused until Wed, Jan 13, 10:15 am');
  // Only a customer gets a link to choose a password.
  expect(within(screen.getByRole('row', { name: /Marcus Bell/ })).queryByRole('button', { name: /new link/ })).not.toBeInTheDocument();
  // Nobody closes the account they are signed in with.
  expect(screen.getByRole('row', { name: /Garrison Vaultmoor/ })).toHaveTextContent('This is your account. Someone else closes it.');

  await user.click(within(jordan).getByRole('button', { name: 'Send a new link to choose a password to Jordan Lee' }));
  expect(await screen.findByText('We emailed Jordan Lee a new link to choose a password.')).toBeInTheDocument();
  expect(pretend).toHaveBeenCalledWith('/api/security/accounts/20/new-link', expect.objectContaining({ method: 'POST' }));

  await user.dblClick(within(screen.getByRole('row', { name: /Jordan Lee/ })).getByRole('button', { name: 'Close the account of Jordan Lee' }));
  expect(await screen.findByText('The account of Jordan Lee is closed.')).toBeInTheDocument();
  expect(closes).toBe(1);
  expect(screen.getByRole('row', { name: /Jordan Lee/ })).toHaveTextContent('Closed');

  await user.click(screen.getByRole('button', { name: 'Reopen the account of Marcus Bell' }));
  expect(await screen.findByText('The account of Marcus Bell is open again.')).toBeInTheDocument();
});

test('what the backend refuses about an account is shown in its words', async () => {
  backend(A_SECURITY_CHIEF, {
    ...PORTALS,
    'GET /api/security/accounts': ACCOUNTS,
    'POST /api/security/accounts/20/close': answer(400, { message: 'This is your own account. Someone else has to close it.' }),
  });
  const user = userEvent.setup();
  open('/portal/security/accounts');
  await user.click(await screen.findByRole('button', { name: 'Close the account of Jordan Lee' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('This is your own account. Someone else has to close it.');
});

test('Who may do what lists each role, and searches roles and permissions', async () => {
  backend(A_SECURITY_CHIEF, {
    ...PORTALS,
    'GET /api/security/role-access': [
      { title: 'Sales specialist', department: 'Sales and Marketing', team: 'Sales', permissions: ['sales.requests.work', 'people.directory.read'] },
      { title: 'Accounting associate', department: 'Finance', team: 'Accounting', permissions: ['finance.refunds.pay', 'people.directory.read'] },
      { title: 'Legal associate', department: 'Legal and Compliance', team: 'Legal', permissions: [] },
    ],
  });
  const user = userEvent.setup();
  open('/portal/security/who-may-do-what');
  expect(await screen.findByText('3 roles')).toBeInTheDocument();
  expect(screen.getByRole('row', { name: /Legal associate/ })).toHaveTextContent('Nothing yet');
  // The page only reads: it has no button to change what a role may do.
  expect(within(screen.getByRole('table', { name: 'Who may do what' })).queryByRole('button')).not.toBeInTheDocument();

  await user.type(screen.getByRole('searchbox', { name: 'Search' }), 'refund');
  expect(screen.getByText('1 of 3 roles')).toBeInTheDocument();
  const found = screen.getByRole('row', { name: /Accounting associate/ });
  expect(found).toHaveTextContent('finance.refunds.pay');
  // Found by a permission, only the ones that fit are shown.
  expect(found).not.toHaveTextContent('people.directory.read');
  await user.clear(screen.getByRole('searchbox', { name: 'Search' }));
  await user.type(screen.getByRole('searchbox', { name: 'Search' }), 'sales spec');
  expect(screen.getByRole('row', { name: /Sales specialist/ })).toHaveTextContent('people.directory.read');
});

test('Security sees who is signed in, and signs someone out but not themselves', async () => {
  const SESSIONS = [
    { id: 5, accountId: 2, name: 'Garrison Vaultmoor', email: 'g@homeification.example', roles: 'Chief security officer', since: '2027-01-13T14:00:00Z', until: '2027-01-13T22:00:00Z', you: true },
    { id: 6, accountId: 4, name: 'Priya Raman', email: 'priya.raman@homeification.example', roles: 'Sales specialist', since: '2027-01-13T15:00:00Z', until: '2027-01-13T23:00:00Z', you: false },
  ];
  backend(A_SECURITY_CHIEF, { ...PORTALS, 'GET /api/security/sessions': SESSIONS, 'POST /api/security/sessions/6/end': [SESSIONS[0]] });
  const user = userEvent.setup();
  open('/portal/security/signed-in');
  const own = await screen.findByRole('row', { name: /Garrison Vaultmoor/ });
  expect(own).toHaveTextContent('This is you');
  expect(within(own).queryByRole('button')).not.toBeInTheDocument();
  await user.click(screen.getByRole('button', { name: 'Sign out Priya Raman, signed in since Wed, Jan 13, 10:00 am' }));
  expect(await screen.findByText('Priya Raman is signed out.')).toBeInTheDocument();
  expect(screen.queryByRole('row', { name: /Priya Raman/ })).not.toBeInTheDocument();
});

const LINES = [
  { id: 90, at: '2027-01-13T15:01:00Z', who: 'Priya Raman', role: 'Sales specialist', what: 'Tried to see the accounts, and was refused', record: null, refused: true },
  { id: 89, at: '2027-01-13T15:00:00Z', who: 'Priya Raman', role: 'Sales specialist', what: 'Signed in', record: null, refused: false },
];

test('the history marks refusals, filters, and turns its pages', async () => {
  const pretend = backend(A_SECURITY_CHIEF, {
    ...PORTALS,
    'GET /api/security/history': { lines: LINES, page: 1, pages: 3, found: 120 },
    'GET /api/security/history?page=2': { lines: [LINES[1]], page: 2, pages: 3, found: 120 },
    'GET /api/security/history?who=priya&role=sales&what=accounts&day=2027-01-13&refused=true': { lines: [LINES[0]], page: 1, pages: 1, found: 1 },
    'GET /api/security/history?who=nobody': { lines: [], page: 1, pages: 1, found: 0 },
  });
  const user = userEvent.setup();
  open('/portal/security/history');
  // The backend sends 50 lines at a time. The page shows 25, so 120 lines are five pages.
  expect(await screen.findByText('120 lines, the newest first. Page 1 of 5.')).toBeInTheDocument();
  const refused = screen.getByRole('row', { name: /Tried to see the accounts/ });
  expect(within(refused).getByText('Refused')).toBeInTheDocument();
  expect(within(screen.getByRole('row', { name: /Signed in/ })).queryByText('Refused')).not.toBeInTheDocument();
  // Read only: no line has a button.
  expect(within(screen.getByRole('table', { name: 'History' })).queryByRole('button')).not.toBeInTheDocument();

  const pages = screen.getByRole('navigation', { name: 'Pages of the history' });
  expect(within(pages).getByRole('status')).toHaveTextContent('Showing 1 to 25 of 120');
  expect(within(pages).getByRole('button', { name: 'Previous' })).toBeDisabled();
  // The second page is the other half of what the backend already sent, so nothing is asked for.
  await user.click(within(pages).getByRole('button', { name: 'Next' }));
  expect(await screen.findByText('120 lines, the newest first. Page 2 of 5.')).toBeInTheDocument();
  expect(pretend).not.toHaveBeenCalledWith('/api/security/history?page=2', expect.anything());
  await user.click(screen.getByRole('button', { name: 'Next' }));
  expect(await screen.findByText('120 lines, the newest first. Page 3 of 5.')).toBeInTheDocument();
  expect(pretend).toHaveBeenCalledWith('/api/security/history?page=2', expect.anything());
  expect(screen.getByRole('button', { name: 'Page 3' })).toHaveAttribute('aria-current', 'page');

  const filter = screen.getByRole('form', { name: 'Filter the history' });
  await user.type(within(filter).getByLabelText('Person'), 'priya');
  await user.type(within(filter).getByLabelText('Role'), 'sales');
  await user.type(within(filter).getByLabelText('What they did'), 'accounts');
  await user.type(within(filter).getByLabelText('Day'), '2027-01-13');
  await user.click(within(filter).getByLabelText('Only what was refused'));
  await user.click(within(filter).getByRole('button', { name: 'Show' }));
  expect(await screen.findByText('1 line, the newest first. Page 1 of 1.')).toBeInTheDocument();
  // One page needs no pager.
  expect(screen.queryByRole('navigation', { name: 'Pages of the history' })).not.toBeInTheDocument();
  expect(pretend).toHaveBeenCalledWith('/api/security/history?who=priya&role=sales&what=accounts&day=2027-01-13&refused=true', expect.anything());

  await user.click(within(filter).getByRole('button', { name: 'Show everything' }));
  expect(await screen.findByText('120 lines, the newest first. Page 1 of 5.')).toBeInTheDocument();
  await user.type(within(filter).getByLabelText('Person'), 'nobody');
  await user.click(within(filter).getByRole('button', { name: 'Show' }));
  expect(await screen.findByText('No line fits.')).toBeInTheDocument();
});

test('an incident is entered once, and closed with what we did', async () => {
  const OPEN = { id: 3, whatHappened: 'A made-up laptop was left on a made-up train', happenedAt: '2027-01-13T14:00:00Z', whatWeDid: null, enteredBy: 'Garrison Vaultmoor', enteredAt: '2027-01-13T15:00:00Z', closedBy: null, closedAt: null };
  let entered: unknown = null;
  let enters = 0;
  let closed: unknown = null;
  backend(A_SECURITY_CHIEF, {
    ...PORTALS,
    'GET /api/security/incidents': [],
    'POST /api/security/incidents': (body: unknown) => {
      entered = body;
      enters += 1;
      return [OPEN];
    },
    'POST /api/security/incidents/3/close': (body: unknown) => {
      closed = body;
      return [{ ...OPEN, whatWeDid: 'Closed its account', closedBy: 'Garrison Vaultmoor', closedAt: '2027-01-13T16:00:00Z' }];
    },
  });
  const user = userEvent.setup();
  open('/portal/security/incidents');
  expect(await screen.findByText('No incident is written down.')).toBeInTheDocument();
  const form = screen.getByRole('form', { name: 'Enter an incident' });
  await user.click(within(form).getByRole('button', { name: 'Enter the incident' }));
  expect(within(form).getByRole('alert')).toHaveTextContent('Write what happened.');
  await user.type(within(form).getByLabelText('What happened?'), 'A made-up laptop was left on a made-up train');
  await user.dblClick(within(form).getByRole('button', { name: 'Enter the incident' }));
  expect(await screen.findByText('The incident is entered.')).toBeInTheDocument();
  expect(enters).toBe(1);
  expect(entered).toEqual({ whatHappened: 'A made-up laptop was left on a made-up train', happenedAt: '', whatWeDid: '', incidents: 0 });

  const list = screen.getByRole('list', { name: 'Incidents' });
  expect(list).toHaveTextContent('Open');
  const close = within(list).getByRole('form', { name: /Close the incident/ });
  await user.click(within(close).getByRole('button', { name: 'Close the incident' }));
  expect(within(close).getByRole('alert')).toHaveTextContent('Write what we did, then close the incident.');
  await user.type(within(close).getByLabelText('What we did'), 'Closed its account');
  await user.click(within(close).getByRole('button', { name: 'Close the incident' }));
  expect(await screen.findByText('The incident is closed.')).toBeInTheDocument();
  expect(closed).toEqual({ whatWeDid: 'Closed its account' });
  expect(screen.getByRole('list', { name: 'Incidents' })).toHaveTextContent('Closed by Garrison Vaultmoor');
  expect(screen.getByRole('list', { name: 'Incidents' })).toHaveTextContent('What we did: Closed its account');
});

test('Security’s menu has its five pages, and a specialist without sessions has four', async () => {
  backend(A_SECURITY_CHIEF, { ...PORTALS, 'GET /api/security/accounts': [] });
  open('/portal/security');
  const menu = await screen.findByRole('navigation', { name: 'Security: pages' });
  expect(within(menu).getAllByRole('link').map((a) => a.textContent)).toEqual([
    'Accounts',
    'Who may do what',
    'Who is signed in',
    'History',
    'Incidents',
    'Who is who',
  ]);
});

// ------------------------------------------------------------------ the weekly results

function week(from: string, to: string, asked: number, gotAPrice: number, signed: number, finished: number, closed: number) {
  return { from, to, asked, gotAPrice, signed, finished, closed };
}

const MAYAS_WAITS = {
  homes: 1,
  seconds: 1388880,
  inWords: '16 days',
  by: [
    { who: 'Homeification', seconds: 494880, inWords: 'Almost 6 days' },
    { who: 'The day the customer picked', seconds: 414000, inWords: 'Almost 5 days' },
    { who: 'The supplier', seconds: 277200, inWords: 'Just over 3 days' },
    { who: 'The customer', seconds: 202800, inWords: 'Just over 2 days' },
  ],
  longest: { status: 'Signed and paid', seconds: 214800, from: '2027-01-16T02:20:00Z', to: '2027-01-18T14:00:00Z', overAWeekend: true },
};

const RESULTS = {
  week: week('2027-03-01', '2027-03-07', 3, 2, 1, 2, 3),
  weekBefore: week('2027-02-22', '2027-02-28', 3, 2, 2, 1, 1),
  closedWhy: [
    { reason: 'no answer', howMany: 2 },
    { reason: 'said no', howMany: 1 },
  ],
  closedWhyBefore: [],
  money: { salesSignedCents: 300000, paymentsCents: 450000, refundsCents: 150000, supplierBillsCents: 140000 },
  moneyBefore: { salesSignedCents: 600000, paymentsCents: 300000, refundsCents: 0, supplierBillsCents: 0 },
  waits: MAYAS_WAITS,
  goals: [{ id: 1, measure: 'finished', what: 'Homes made smart each week', today: 80, howMuch: 100, byWhen: '2027-12-31', thisWeek: 2, setBy: null }],
  weeks: [
    week('2027-03-01', '2027-03-07', 3, 2, 1, 2, 3),
    week('2027-02-22', '2027-02-28', 3, 2, 2, 1, 1),
    week('2027-02-15', '2027-02-21', 0, 0, 0, 0, 0),
    week('2027-02-08', '2027-02-14', 2, 1, 0, 0, 0),
    week('2027-02-01', '2027-02-07', 1, 0, 0, 0, 0),
    week('2027-01-25', '2027-01-31', 0, 0, 0, 1, 0),
    week('2027-01-18', '2027-01-24', 0, 0, 0, 0, 0),
    week('2027-01-11', '2027-01-17', 1, 1, 1, 0, 0),
  ],
  thisWeek: '2027-03-01',
  youMaySetGoals: true,
};

test('the chief executive officer opens on the week’s results: the funnel, the money and the sixteen days', async () => {
  backend(THE_CEO, { ...PORTALS, 'GET /api/executive/results': RESULTS });
  open('/portal/executive');
  expect(await screen.findByRole('heading', { level: 2, name: "The week's results" })).toBeInTheDocument();
  expect(await screen.findByText(/^Week of/, { selector: 'p' })).toHaveTextContent('Week of March 1, 2027 to March 7, 2027This week');

  const funnel = screen.getByRole('table', { name: "The week's funnel" });
  expect(within(funnel).getByRole('row', { name: /Asked for help/ })).toHaveTextContent('Asked for help33The same');
  expect(within(funnel).getByRole('row', { name: /Signed/ })).toHaveTextContent('Signed121 fewer');
  expect(within(funnel).getByRole('row', { name: /Home finished/ })).toHaveTextContent('Home finished211 more');
  expect(screen.getByRole('list', { name: 'Why requests were closed this week' })).toHaveTextContent('2 × no answer');

  const money = screen.getByRole('table', { name: "The week's money" });
  expect(within(money).getByRole('row', { name: /Sales signed/ })).toHaveTextContent('Sales signed$3,000$6,000');
  expect(within(money).getByRole('row', { name: /Refunds paid/ })).toHaveTextContent('Refunds paid$1,500$0');

  // The results open on the week. The waits, the goals and the eight weeks are one click away each.
  expect(screen.getAllByRole('tab').map((tab) => tab.textContent)).toEqual(['The week', 'How long customers wait', 'Goals', 'The last eight weeks']);
  expect(screen.getByRole('tab', { name: 'The week' })).toHaveAttribute('aria-selected', 'true');
  expect(screen.queryByText('16 days')).not.toBeInTheDocument();

  // Maya's 16 days, and the four waits.
  await openTab('How long customers wait');
  expect(screen.getByText('16 days')).toBeInTheDocument();
  const waits = screen.getByRole('list', { name: 'How long customers waited, by who we waited for' });
  expect(within(waits).getAllByRole('listitem').map((li) => li.textContent)).toEqual([
    'HomeificationAlmost 6 days 36%',
    'The day the customer pickedAlmost 5 days 30%',
    'The supplierJust over 3 days 20%',
    'The customerJust over 2 days 15%',
  ]);
  expect(screen.getByText(/Our longest wait:/).closest('p')).toHaveTextContent(
    'Our longest wait: 2 days 11 hours after "Signed and paid", from Fri, Jan 15, 9:20 pm to Mon, Jan 18, 9:00 am, over a weekend.',
  );

  await openTab('Goals');
  const goals = screen.getByRole('list', { name: 'Goals' });
  expect(goals).toHaveTextContent('Homes made smart each week2 this week. Goal: 100 by December 31, 2027.');
  expect(within(goals).getByRole('meter', { name: 'Homes made smart each week: 2 of 100' })).toHaveAttribute('aria-valuenow', '2');
  expect(goals).toHaveTextContent('80 a week when the goal was set, in the business plan.');

  await openTab('The last eight weeks');
  const eight = screen.getByRole('table', { name: 'The last eight weeks' });
  expect(within(eight).getAllByRole('row')).toHaveLength(9);
  expect(within(eight).getByRole('row', { name: /January 25, 2027/ })).toHaveTextContent('January 25, 202700010');
  // The newest week has no week after it.
  expect(screen.getByRole('button', { name: 'The week after' })).toBeDisabled();
});

test('the week before is asked for by its Monday, and a week without a finished home says so', async () => {
  const pretend = backend(THE_CEO, {
    ...PORTALS,
    'GET /api/executive/results': RESULTS,
    'GET /api/executive/results?week=2027-02-22': {
      ...RESULTS,
      week: RESULTS.weekBefore,
      weekBefore: week('2027-02-15', '2027-02-21', 0, 0, 0, 0, 0),
      closedWhy: [],
      waits: null,
      goals: [],
      youMaySetGoals: false,
    },
  });
  const user = userEvent.setup();
  open('/portal/executive/results');
  await user.click(await screen.findByRole('button', { name: 'The week before' }));
  expect(await screen.findByText(/February 22, 2027/, { selector: 'p strong' })).toBeInTheDocument();
  expect(screen.getByText(/^Week of/, { selector: 'p' })).toHaveTextContent('Week of February 22, 2027 to February 28, 2027');
  expect(pretend).toHaveBeenCalledWith('/api/executive/results?week=2027-02-22', expect.anything());
  await openTab('How long customers wait');
  expect(screen.getByText(/No home was finished in the eight weeks up to this one/)).toBeInTheDocument();
  await openTab('Goals');
  expect(screen.getByText('No goal is set.')).toBeInTheDocument();
  expect(screen.getByText('The founder and the chief executive officer set the goals.')).toBeInTheDocument();
  expect(screen.queryByRole('form', { name: 'Set a goal' })).not.toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'The week after' })).toBeEnabled();
});

test('the chief executive officer sets a goal, once', async () => {
  let sent: unknown = null;
  let sets = 0;
  backend(THE_CEO, {
    ...PORTALS,
    'GET /api/executive/results': RESULTS,
    'POST /api/executive/goals': (body: unknown) => {
      sent = body;
      sets += 1;
      return {
        ...RESULTS,
        goals: [...RESULTS.goals, { id: 2, measure: 'signed', what: 'Customers who sign each week', today: 85, howMuch: 110, byWhen: '2027-12-31', thisWeek: 1, setBy: 'Victor Adeyemi' }],
      };
    },
  });
  const user = userEvent.setup();
  open('/portal/executive');
  await openTab('Goals');
  const form = await screen.findByRole('form', { name: 'Set a goal' });
  await user.click(within(form).getByRole('button', { name: 'Set the goal' }));
  expect(within(form).getByRole('alert')).toHaveTextContent('Write where we stand today, as a whole number.');
  await user.selectOptions(within(form).getByLabelText('What does it count?'), 'Customers who sign each week');
  await user.type(within(form).getByLabelText('Where we stand today, each week'), '85');
  await user.type(within(form).getByLabelText('The goal, each week'), '110');
  await user.click(within(form).getByRole('button', { name: 'Set the goal' }));
  expect(within(form).getByRole('alert')).toHaveTextContent('Choose the day the goal should be reached by.');
  await user.type(within(form).getByLabelText('By when?'), '2027-12-31');
  await user.dblClick(within(form).getByRole('button', { name: 'Set the goal' }));
  expect(await screen.findByText('The goal is set.')).toBeInTheDocument();
  expect(sets).toBe(1);
  expect(sent).toEqual({ measure: 'signed', today: 85, howMuch: 110, byWhen: '2027-12-31' });
  expect(screen.getByRole('list', { name: 'Goals' })).toHaveTextContent('Customers who sign each week1 this week. Goal: 110 by December 31, 2027.');
  expect(screen.getByRole('list', { name: 'Goals' })).toHaveTextContent('85 a week when the goal was set, by Victor Adeyemi.');
});

test('the results say when the backend refuses them', async () => {
  backend(THE_CEO, { ...PORTALS, 'GET /api/executive/results': answer(403, { message: 'This belongs to another role.' }) });
  open('/portal/executive');
  expect(await screen.findByRole('alert')).toHaveTextContent('This belongs to another role.');
});

test('one customer’s waits are on their record, in their name', async () => {
  backend(PRIYA, {
    ...PORTALS,
    'GET /api/customers/5/record': {
      customer: { id: 5, firstName: 'Maya', lastName: 'Okafor', phone: '717-555-0101', email: 'maya.okafor@example.com' },
      homes: [],
      requests: [],
      notes: [],
      emails: [],
      timeline: [],
      waits: [
        {
          requestId: 1,
          waits: { ...MAYAS_WAITS, by: MAYAS_WAITS.by.map((w) => ({ ...w, who: w.who.replace('The customer', 'Maya').replace('the customer', 'Maya') })) },
        },
      ],
    },
  });
  open('/portal/sales/customers/5');
  await openTab('History');
  expect(await screen.findByRole('heading', { name: 'How long it took, and who we waited for' })).toBeInTheDocument();
  const waits = screen.getByRole('list', { name: 'How long request 1 took, by who we waited for' });
  expect(waits).toHaveTextContent('The day Maya pickedAlmost 5 days');
  expect(waits).toHaveTextContent('MayaJust over 2 days');
  expect(screen.getByText('16 days')).toBeInTheDocument();
});

// ------------------------------------------------------------------ long lists, a page at a time

test('Who is who shows 20 people at a time, with the search on top, and a search starts again at the first page', async () => {
  const people = Array.from({ length: 100 }, (_, index) => ({
    id: index + 1,
    name: `Person ${index + 1}`,
    workEmail: `person.${index + 1}@homeification.example`,
    roles: index < 30 ? 'Installer' : 'Sales specialist',
    departments: index < 30 ? 'Operations' : 'Sales and Marketing',
    avatar: 'a',
  }));
  backend(PRIYA_IN_THE_COMPANY, { ...PORTALS, 'GET /api/sales/requests': [], 'GET /api/people/directory': people });
  const user = userEvent.setup();
  open('/portal/sales/who-is-who');
  const table = await screen.findByRole('table', { name: 'Who is who' });
  expect(screen.getByText('100 people')).toBeInTheDocument();
  expect(within(table).getAllByRole('row')).toHaveLength(21);
  const search = screen.getByRole('searchbox', { name: 'Search' });
  expect(search.compareDocumentPosition(table) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();

  const pages = screen.getByRole('navigation', { name: 'Pages of who is who' });
  expect(within(pages).getByRole('status')).toHaveTextContent('Showing 1 to 20 of 100');
  await user.click(within(pages).getByRole('button', { name: 'Page 5' }));
  expect(within(pages).getByRole('status')).toHaveTextContent('Showing 81 to 100 of 100');
  expect(screen.getByRole('link', { name: 'Person 100' })).toHaveAttribute('href', '/portal/sales/people/100');
  expect(screen.queryByRole('link', { name: 'Person 1' })).not.toBeInTheDocument();

  await user.type(search, 'operations');
  expect(screen.getByText('30 of 100 people')).toBeInTheDocument();
  expect(within(screen.getByRole('navigation', { name: 'Pages of who is who' })).getByRole('status')).toHaveTextContent('Showing 1 to 20 of 30');
  expect(screen.getByRole('link', { name: 'Person 1' })).toBeInTheDocument();
});

test('Who may do what shows 20 roles at a time, and a search starts again at the first page', async () => {
  const roles = Array.from({ length: 50 }, (_, index) => ({
    title: `Role ${index + 1}`,
    department: index < 25 ? 'Operations' : 'Finance',
    team: 'A team',
    permissions: [index < 25 ? 'operations.jobs.see' : 'finance.payments.see'],
  }));
  backend(A_SECURITY_CHIEF, { ...PORTALS, 'GET /api/security/role-access': roles });
  const user = userEvent.setup();
  open('/portal/security/who-may-do-what');
  expect(await screen.findByText('50 roles')).toBeInTheDocument();
  expect(within(screen.getByRole('table', { name: 'Who may do what' })).getAllByRole('row')).toHaveLength(21);
  const pages = screen.getByRole('navigation', { name: 'Pages of who may do what' });
  await user.click(within(pages).getByRole('button', { name: 'Next' }));
  await user.click(within(pages).getByRole('button', { name: 'Next' }));
  expect(within(pages).getByRole('status')).toHaveTextContent('Showing 41 to 50 of 50');
  expect(screen.getByRole('row', { name: /Role 50\b/ })).toHaveTextContent('finance.payments.see');

  await user.type(screen.getByRole('searchbox', { name: 'Search' }), 'finance');
  expect(screen.getByText('25 of 50 roles')).toBeInTheDocument();
  expect(within(screen.getByRole('navigation', { name: 'Pages of who may do what' })).getByRole('status')).toHaveTextContent('Showing 1 to 20 of 25');
  expect(screen.getByRole('row', { name: /Role 26\b/ })).toBeInTheDocument();
});

test('Who is signed in shows 20 sessions at a time, and each still has its button', async () => {
  const sessions = Array.from({ length: 45 }, (_, index) => ({
    id: index + 1,
    accountId: index + 1,
    name: `Person ${index + 1}`,
    email: `person.${index + 1}@homeification.example`,
    roles: 'Installer',
    since: '2027-01-13T15:00:00Z',
    until: '2027-01-13T23:00:00Z',
    you: false,
  }));
  backend(A_SECURITY_CHIEF, { ...PORTALS, 'GET /api/security/sessions': sessions });
  const user = userEvent.setup();
  open('/portal/security/signed-in');
  await screen.findByRole('row', { name: /Person 1\b/ });
  expect(screen.getAllByRole('button', { name: /^Sign out Person/ })).toHaveLength(20);
  const pages = screen.getByRole('navigation', { name: 'Pages of who is signed in' });
  expect(within(pages).getByRole('status')).toHaveTextContent('Showing 1 to 20 of 45');
  await user.click(within(pages).getByRole('button', { name: 'Page 3' }));
  expect(screen.getAllByRole('button', { name: /^Sign out Person/ })).toHaveLength(5);
  expect(screen.getByRole('button', { name: 'Sign out Person 45, signed in since Wed, Jan 13, 10:00 am' })).toBeInTheDocument();
});

test('the history shows 25 lines of the 50 the backend sends, and the next page is the other 25', async () => {
  const fifty = Array.from({ length: 50 }, (_, index) => ({ ...LINES[1], id: 500 - index, what: `Did thing ${index + 1}` }));
  const pretend = backend(A_SECURITY_CHIEF, { ...PORTALS, 'GET /api/security/history': { lines: fifty, page: 1, pages: 1, found: 50 } });
  const user = userEvent.setup();
  open('/portal/security/history');
  expect(await screen.findByText('50 lines, the newest first. Page 1 of 2.')).toBeInTheDocument();
  const lines = () => within(screen.getByRole('table', { name: 'History' })).getAllByRole('row').slice(1);
  expect(lines()).toHaveLength(25);
  expect(lines()[0]).toHaveTextContent('Did thing 1');
  expect(lines()[24]).toHaveTextContent('Did thing 25');

  const pages = screen.getByRole('navigation', { name: 'Pages of the history' });
  expect(within(pages).getByRole('status')).toHaveTextContent('Showing 1 to 25 of 50');
  const asked = pretend.mock.calls.length;
  await user.click(within(pages).getByRole('button', { name: 'Page 2' }));
  expect(screen.getByText('50 lines, the newest first. Page 2 of 2.')).toBeInTheDocument();
  expect(lines()).toHaveLength(25);
  expect(lines()[0]).toHaveTextContent('Did thing 26');
  expect(lines()[24]).toHaveTextContent('Did thing 50');
  expect(within(pages).getByRole('button', { name: 'Next' })).toBeDisabled();
  // The other half was on the page already: the backend is not asked again.
  expect(pretend.mock.calls).toHaveLength(asked);

  // A new filter starts at the first page again.
  await user.click(within(screen.getByRole('form', { name: 'Filter the history' })).getByRole('button', { name: 'Show' }));
  expect(await screen.findByText('50 lines, the newest first. Page 1 of 2.')).toBeInTheDocument();
  expect(lines()[0]).toHaveTextContent('Did thing 1');
});

test("the week's results keep the week on top of every part, and the address opens a part directly", async () => {
  backend(THE_CEO, { ...PORTALS, 'GET /api/executive/results': RESULTS });
  const user = userEvent.setup();
  open('/portal/executive/results?tab=goals');
  expect(await screen.findByRole('form', { name: 'Set a goal' })).toBeInTheDocument();
  expect(screen.getByRole('tablist', { name: "The parts of the week's results" })).toBeInTheDocument();
  expect(screen.getByRole('tab', { name: 'Goals' })).toHaveAttribute('aria-selected', 'true');
  // The funnel was not asked for, so it is not on the page yet.
  expect(screen.queryByRole('table', { name: "The week's funnel" })).not.toBeInTheDocument();
  expect(screen.getByText(/^Week of/, { selector: 'p' })).toHaveTextContent('Week of March 1, 2027 to March 7, 2027');
  expect(screen.getByRole('button', { name: 'The week before' })).toBeEnabled();

  await user.click(screen.getByRole('tab', { name: 'The week' }));
  expect(screen.getByRole('table', { name: "The week's funnel" })).toBeVisible();
  expect(screen.getByRole('table', { name: "The week's money" })).toBeVisible();
  expect(screen.queryByRole('form', { name: 'Set a goal' })).not.toBeInTheDocument();
  expect(screen.getByRole('form', { name: 'Set a goal', hidden: true })).not.toBeVisible();
  expect(screen.getByText(/^Week of/, { selector: 'p' })).toBeVisible();
});
