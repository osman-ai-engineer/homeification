import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import type { DemoAccount } from '../shared/api';
import { answer, backend, NOBODY, open, pretendBrowser, PRIYA } from '../shared/test-backend';
import { groupsOf } from './SignInPage';

// "Follow Maya's journey": one button for each demo account, under the department it works in.

function account(key: string, label: string, opens: string, departmentKey: string | null, department: string | null): DemoAccount {
  return { key, label, opens, department, departmentKey };
}

// The thirteen accounts, in the order the backend sends them: the customer, then the journey.
const ACCOUNTS: DemoAccount[] = [
  account('maya', 'Maya, a customer', 'Her quote, agreement, test list and tickets', null, null),
  account('sales-specialist', 'Sales specialist', 'New requests, calls, requirements and quotes', 'sales', 'Sales and Marketing'),
  account('sales-manager', 'Sales manager', 'Quotes to check, and what is late', 'sales', 'Sales and Marketing'),
  account('project-specialist', 'Project specialist', 'New projects, the team and the day', 'projects', 'Project Management'),
  account('supply-chain-specialist', 'Supply chain specialist', 'Orders, and what has arrived', 'operations', 'Operations'),
  account('installation-specialist', 'Installation specialist', 'My jobs, room by room', 'operations', 'Operations'),
  account('installation-manager', 'Installation manager', 'The calendar and the open days', 'operations', 'Operations'),
  account('accounting-associate', 'Accounting associate', 'Payments, refunds and supplier bills', 'finance', 'Finance'),
  account('customer-support-specialist', 'Customer support specialist', 'Tickets, and small refunds', 'service', 'Customer Service'),
  account('customer-support-manager', 'Customer support manager', 'Refunds to decide', 'service', 'Customer Service'),
  account('customer-experience-specialist', 'Customer experience specialist', 'Help articles, and what customers say', 'service', 'Customer Service'),
  account('chief-executive-officer', 'Chief executive officer', "The week's results and the goals", 'executive', 'Executive Leadership'),
  account('admin', 'Cyber security specialist', "Accounts, who may do what, the history, and the demo's clock", 'security', 'Security'),
];

const SALES = { key: 'sales', name: 'Sales and Marketing', ledBy: 'A chief', teams: [] };
const ROUTES = { 'GET /api/portals/sales': SALES, 'GET /api/sales/requests': [] };

beforeEach(pretendBrowser);
afterEach(() => vi.unstubAllGlobals());

const groups = () => screen.getAllByRole('region').filter((region) => region.classList.contains('try-group'));
const buttonsOf = (group: HTMLElement) => within(group).getAllByRole('button').map((button) => button.querySelector('strong')?.textContent);

test('the page has thirteen buttons, each under its department, in the order of the journey', async () => {
  backend(NOBODY, { ...ROUTES, 'GET /api/demo-accounts': ACCOUNTS });
  open('/sign-in');
  expect(await screen.findByText('Try the site as…')).toBeInTheDocument();
  expect(groups().flatMap((group) => within(group).getAllByRole('button'))).toHaveLength(13);

  // Each group is a part of the page named by its heading, so a screen reader can jump from department to department.
  expect(groups().map((group) => within(group).getByRole('heading', { level: 2 }).textContent)).toEqual([
    'The customer',
    'Sales and Marketing',
    'Project Management',
    'Operations',
    'Finance',
    'Customer Service',
    'Executive Leadership',
    'Security',
  ]);
  expect(buttonsOf(screen.getByRole('region', { name: 'The customer' }))).toEqual(['Maya, a customer']);
  expect(buttonsOf(screen.getByRole('region', { name: 'Sales and Marketing' }))).toEqual(['Sales specialist', 'Sales manager']);
  expect(buttonsOf(screen.getByRole('region', { name: 'Project Management' }))).toEqual(['Project specialist']);
  expect(buttonsOf(screen.getByRole('region', { name: 'Operations' }))).toEqual(['Supply chain specialist', 'Installation specialist', 'Installation manager']);
  expect(buttonsOf(screen.getByRole('region', { name: 'Finance' }))).toEqual(['Accounting associate']);
  expect(buttonsOf(screen.getByRole('region', { name: 'Customer Service' }))).toEqual([
    'Customer support specialist',
    'Customer support manager',
    'Customer experience specialist',
  ]);
  expect(buttonsOf(screen.getByRole('region', { name: 'Executive Leadership' }))).toEqual(['Chief executive officer']);
  expect(buttonsOf(screen.getByRole('region', { name: 'Security' }))).toEqual(['Cyber security specialist']);
});

test('every button starts with its role, and none starts with "Try as"', async () => {
  backend(NOBODY, { ...ROUTES, 'GET /api/demo-accounts': ACCOUNTS });
  open('/sign-in');
  await screen.findByText('Try the site as…');
  const buttons = groups().flatMap((group) => within(group).getAllByRole('button'));
  buttons.forEach((button, index) => {
    // What a screen reader says is what the eye reads: the role first, then what it opens.
    expect(button).toHaveAccessibleName(`${ACCOUNTS[index].label} ${ACCOUNTS[index].opens}`);
    expect(button.textContent).not.toMatch(/^try as/i);
    expect(button.firstElementChild?.tagName).toBe('STRONG');
  });
  expect(screen.queryByRole('button', { name: /^try as/i })).not.toBeInTheDocument();
  expect(screen.getByRole('button', { name: /^Supply chain specialist/ })).toHaveTextContent('Orders, and what has arrived');
  expect(screen.getByRole('button', { name: /^Maya, a customer/ })).toBeInTheDocument();
  // The picture of a group is for the eye only.
  for (const group of groups()) expect(group.querySelector('svg')).toHaveAttribute('aria-hidden', 'true');
});

test('without the admin button there are twelve buttons, and no Security group', async () => {
  backend(NOBODY, { ...ROUTES, 'GET /api/demo-accounts': ACCOUNTS.filter((each) => each.key !== 'admin') });
  open('/sign-in');
  await screen.findByText('Try the site as…');
  expect(groups().flatMap((group) => within(group).getAllByRole('button'))).toHaveLength(12);
  expect(screen.queryByRole('heading', { name: 'Security' })).not.toBeInTheDocument();
  expect(screen.queryByRole('button', { name: /Cyber security specialist/ })).not.toBeInTheDocument();
  // Signing in with a password is still there.
  expect(within(screen.getByRole('region', { name: 'Sign in with a password' })).getByRole('button', { name: 'Sign in' })).toBeInTheDocument();
});

test('a click sends that account, says "Signing in…", and opens the portal', async () => {
  const pretend = backend(NOBODY, { ...ROUTES, 'GET /api/demo-accounts': ACCOUNTS });
  // The demo sign-in answers only when the test says so, so the page can be looked at in between.
  let finish: () => void = () => {};
  const sent: unknown[] = [];
  vi.stubGlobal('fetch', async (input: RequestInfo | URL, init?: RequestInit) => {
    if (String(input) === '/api/session/demo') {
      sent.push(JSON.parse(String(init?.body)));
      await new Promise<void>((resolve) => (finish = resolve));
    }
    return pretend(input, init);
  });
  const user = userEvent.setup();
  open('/sign-in');
  const button = await screen.findByRole('button', { name: /^Supply chain specialist/ });
  await user.click(button);

  await waitFor(() => expect(button).toHaveTextContent('Supply chain specialist Signing in…'));
  // While one signs in, no other button can be pressed.
  for (const each of groups().flatMap((group) => within(group).getAllByRole('button'))) expect(each).toBeDisabled();
  expect(screen.getByRole('button', { name: /^Sales manager/ })).toHaveTextContent('Quotes to check, and what is late');
  expect(sent).toEqual([{ key: 'supply-chain-specialist' }]);

  finish();
  expect(await screen.findByRole('heading', { level: 1, name: 'Sales and Marketing' })).toBeInTheDocument();
  expect(screen.getAllByText(PRIYA.name as string).length).toBeGreaterThan(0);
});

test('the page says when the accounts cannot be loaded, and still offers the password', async () => {
  backend(NOBODY, { ...ROUTES, 'GET /api/demo-accounts': answer(500, { message: 'Something went wrong. Please try again.' }) });
  open('/sign-in');
  expect(await screen.findByRole('alert')).toHaveTextContent('Something went wrong. Please try again.');
  expect(screen.queryByText('Try the site as…')).not.toBeInTheDocument();
  expect(screen.getByLabelText('Password')).toBeInTheDocument();
});

test('the groups follow the order the accounts arrive in, and a department the page has no picture for still gets its group', () => {
  expect(groupsOf(ACCOUNTS).map((group) => [group.key, group.accounts.length])).toEqual([
    ['customer', 1],
    ['sales', 2],
    ['projects', 1],
    ['operations', 3],
    ['finance', 1],
    ['service', 3],
    ['executive', 1],
    ['security', 1],
  ]);
  const technology = account('developer', 'Development specialist', 'The demo controls', 'technology', 'Technology');
  expect(groupsOf([technology, ACCOUNTS[0]]).map((group) => group.name)).toEqual(['Technology', 'The customer']);
  expect(groupsOf([])).toEqual([]);
});
