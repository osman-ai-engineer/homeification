import { act, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import { answer, backend, NOBODY, open, pretendBrowser, PRIYA } from './shared/test-backend';

const DEMOS = [
  { key: 'maya', label: 'Maya, a customer', opens: 'Her quote, agreement, test list and tickets', department: null, departmentKey: null },
  { key: 'sales-specialist', label: 'Sales specialist', opens: 'New requests, calls, requirements and quotes', department: 'Sales and Marketing', departmentKey: 'sales' },
];

const SALES = {
  key: 'sales',
  name: 'Sales and Marketing',
  ledBy: 'Chief sales and marketing officer',
  teams: [{ name: 'Sales', roles: ['Sales manager', 'Sales specialist'] }],
};

const ROUTES = {
  'GET /api/demo-accounts': DEMOS,
  'GET /api/portals/sales': SALES,
  'GET /api/portals/finance': new Response(JSON.stringify({ message: 'This page belongs to another role.' }), { status: 403 }),
  'GET /api/sales/requests': [],
};

beforeEach(pretendBrowser);
afterEach(() => vi.unstubAllGlobals());

test("the home page opens and offers to follow Maya's journey", async () => {
  backend(NOBODY, ROUTES);
  open('/');
  expect(await screen.findByRole('heading', { level: 1 })).toBeInTheDocument();
  expect(screen.getAllByRole('link', { name: /follow maya's journey/i }).length).toBeGreaterThan(0);
  expect(screen.getAllByText(/fictional company/i).length).toBeGreaterThan(0);
});

test('the sign-in page shows the demo accounts and the demo warning', async () => {
  backend(NOBODY, ROUTES);
  open('/sign-in');
  expect(await screen.findByRole('button', { name: /^Maya, a customer/ })).toBeInTheDocument();
  expect(screen.getByRole('button', { name: /^Sales specialist/ })).toBeInTheDocument();
  expect(screen.getByText('Try the site as…')).toBeInTheDocument();
  expect(screen.getByRole('note')).toHaveTextContent(/this is a demo/i);
});

test('a role\'s button signs you in and opens that role\'s portal', async () => {
  backend(NOBODY, ROUTES);
  open('/sign-in');
  await userEvent.click(await screen.findByRole('button', { name: /^Sales specialist/ }));
  expect(await screen.findByRole('heading', { level: 1, name: 'Sales and Marketing' })).toBeInTheDocument();
  expect(screen.getAllByText(/priya raman/i).length).toBeGreaterThan(0);
});

test('a wrong password shows the reason and stays on the page', async () => {
  backend(NOBODY, ROUTES);
  open('/sign-in');
  await userEvent.type(await screen.findByLabelText(/email address/i), 'someone@homeification.example');
  await userEvent.type(screen.getByLabelText('Password'), 'wrong');
  await userEvent.click(screen.getByRole('button', { name: 'Sign in' }));
  expect(await screen.findByRole('alert')).toHaveTextContent(/don't match/i);
});

test('a page of another department says it belongs to another role', async () => {
  backend(PRIYA, ROUTES);
  open('/portal/finance');
  expect(await screen.findByRole('heading', { name: /belongs to another role/i })).toBeInTheDocument();
});

test('a portal sends someone who is not signed in to the sign-in page', async () => {
  backend(NOBODY, ROUTES);
  open('/portal/sales');
  expect(await screen.findByRole('heading', { name: /follow maya's journey/i })).toBeInTheDocument();
});

test('when the sign-in has ended elsewhere, the portal leads to the sign-in page once and stays there', async () => {
  const fetched = backend(PRIYA, {
    ...ROUTES,
    'GET /api/portals/sales': () => new Response(JSON.stringify({ message: 'Please sign in first.' }), { status: 401 }),
  });
  open('/portal/sales');
  expect(await screen.findByRole('button', { name: /^Sales specialist/ })).toBeInTheDocument();
  await new Promise((resolve) => setTimeout(resolve, 200));
  expect(screen.getByRole('heading', { name: "Follow Maya's journey" })).toBeInTheDocument();
  expect(fetched.mock.calls.filter(([path]) => String(path) === '/api/portals/sales')).toHaveLength(1);
});

test('"Sign out" ends the session and opens the sign-in page', async () => {
  const fetched = backend(PRIYA, ROUTES);
  open('/portal/sales');
  await userEvent.click(await screen.findByRole('button', { name: 'Sign out' }));
  expect(await screen.findByRole('heading', { name: /follow maya's journey/i })).toBeInTheDocument();
  expect(fetched.mock.calls.filter(([, init]) => init?.method === 'DELETE')).toHaveLength(1);
});

test('when the backend does not sign you out, the page says so and never pretends', async () => {
  const fetched = backend(PRIYA, {
    ...ROUTES,
    'DELETE /api/session': () => new Response(JSON.stringify({ message: "Your role can't do this." }), { status: 403 }),
  });
  open('/portal/sales');
  await userEvent.click(await screen.findByRole('button', { name: 'Sign out' }));
  expect(await screen.findByRole('alert')).toHaveTextContent("We couldn't sign you out. You are still signed in. Please try again.");
  // It tried twice, and the portal is still open.
  expect(fetched.mock.calls.filter(([, init]) => init?.method === 'DELETE')).toHaveLength(2);
  expect(screen.getByRole('heading', { level: 1, name: 'Sales and Marketing' })).toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Sign out' })).toBeEnabled();
});

test('an address that does not exist says so', async () => {
  backend(NOBODY, ROUTES);
  open('/no-such-page');
  expect(await screen.findByRole('heading', { level: 1 })).toHaveTextContent(/find|exist|no such/i);
});

test('a sign-in that runs out while a portal is open leads to the sign-in page, not to an error that never ends', async () => {
  backend(PRIYA, { ...ROUTES, 'GET /api/sales/requests': answer(401, { message: 'Sign in first.' }) });
  open('/portal/sales');
  expect(await screen.findByRole('heading', { name: "Follow Maya's journey" })).toBeInTheDocument();
});

test('a late first answer about who is signed in does not undo a sign-in', async () => {
  const pretend = backend(NOBODY, ROUTES);
  let arrive: (value: Response) => void = () => {};
  vi.stubGlobal('fetch', (input: RequestInfo | URL, init?: RequestInit) =>
    String(input) === '/api/session' && (init?.method ?? 'GET') === 'GET' ? new Promise((resolve) => (arrive = resolve)) : pretend(input, init),
  );
  open('/sign-in');
  await userEvent.click(await screen.findByRole('button', { name: /^Sales specialist/ }));
  expect(await screen.findByRole('heading', { level: 1, name: 'Sales and Marketing' })).toBeInTheDocument();
  await act(async () => arrive(answer(200, NOBODY)));
  expect(screen.getByRole('heading', { level: 1, name: 'Sales and Marketing' })).toBeInTheDocument();
});

test('a link to another page opens it at the top', async () => {
  const scrolled = vi.spyOn(window, 'scrollTo').mockImplementation(() => {});
  backend(NOBODY, ROUTES);
  open('/pricing');
  const foot = await screen.findByRole('navigation', { name: 'More about Homeification' });
  expect(scrolled).not.toHaveBeenCalled();
  await userEvent.click(within(foot).getByRole('link', { name: 'Contact' }));
  await waitFor(() => expect(scrolled).toHaveBeenCalledWith({ top: 0, behavior: 'instant' }));
  scrolled.mockRestore();
});

test('a page that breaks while it is drawn says so, and the other pages still open', async () => {
  const quiet = vi.spyOn(console, 'error').mockImplementation(() => {});
  // A list with an account that is missing is an answer the page doesn't expect.
  backend(NOBODY, { ...ROUTES, 'GET /api/demo-accounts': [null] });
  open('/sign-in');
  expect(await screen.findByRole('alert')).toHaveTextContent('Something went wrong');
  await userEvent.click(screen.getByRole('link', { name: 'Homeification, home page' }));
  expect(await screen.findByRole('navigation', { name: 'More about Homeification' })).toBeInTheDocument();
  quiet.mockRestore();
});

test.each([
  ['/sign-in', "Follow Maya's journey | Homeification"],
  ['/choose-password', 'Choose your password | Homeification'],
  ['/no-such-page', "This page doesn't exist | Homeification"],
  ['/portal/sales', 'Sales and Marketing | Homeification'],
])('%s names itself in the browser tab', async (path, title) => {
  backend(path.startsWith('/portal') ? PRIYA : NOBODY, ROUTES);
  open(path);
  await waitFor(() => expect(document.title).toBe(title));
});
