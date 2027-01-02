import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import { answer, backend, NOBODY, open, pretendBrowser } from '../shared/test-backend';
import type { Session } from '../shared/api';

const JORDAN: Session = {
  signedIn: true,
  kind: 'customer',
  name: 'Jordan Lee',
  email: 'jordan.lee@example.com',
  roles: [],
  portals: [{ key: 'customer', name: 'Your home' }],
  permissions: ['portal.customer'],
};

const NO_LONGER = "This link doesn't work anymore. A link works once, and only for 7 days. Ask for a new one below.";

beforeEach(pretendBrowser);
afterEach(() => vi.unstubAllGlobals());

test('a customer chooses a password with the private link, and lands on their own page', async () => {
  const sent: unknown[] = [];
  backend(NOBODY, {
    'POST /api/account-links/check': (body: unknown) => {
      sent.push(body);
      return { valid: true };
    },
    'POST /api/account-links/use': (body: unknown) => {
      sent.push(body);
      return JORDAN;
    },
    'GET /api/portals/customer': { key: 'customer', name: 'Your home', ledBy: null, teams: [] },
    'GET /api/my/requests': [],
  });
  const user = userEvent.setup();
  open('/choose-password#the-token');

  expect(await screen.findByRole('heading', { level: 1, name: 'Choose your password' })).toBeInTheDocument();
  expect(await screen.findByRole('heading', { level: 2, name: 'A password for your own page' })).toBeInTheDocument();
  expect(screen.getByRole('note')).toHaveTextContent("Please don't enter real personal details.");
  expect(screen.getByText(/Homeification is a fictional company/)).toBeInTheDocument();
  expect(sent[0]).toEqual({ token: 'the-token' });

  await user.type(screen.getByLabelText('Password'), 'a-long-phrase-for-2027');
  await user.type(screen.getByLabelText('The same password again'), 'a-long-phrase-for-2027');
  await user.click(screen.getByRole('button', { name: 'Save my password' }));

  expect(await screen.findByRole('heading', { level: 1, name: 'Welcome, Jordan' })).toBeInTheDocument();
  expect(sent[1]).toEqual({ token: 'the-token', password: 'a-long-phrase-for-2027' });
});

test('two different passwords are not sent, and a weak one is refused in plain words', async () => {
  let uses = 0;
  backend(NOBODY, {
    'POST /api/account-links/check': { valid: true },
    'POST /api/account-links/use': () => {
      uses++;
      return answer(400, { message: 'Please choose a password with at least 12 characters.' });
    },
  });
  const user = userEvent.setup();
  open('/choose-password#the-token');
  await user.type(await screen.findByLabelText('Password'), 'a-long-phrase-for-2027');
  await user.type(screen.getByLabelText('The same password again'), 'a-long-phrase-for-2028');
  await user.click(screen.getByRole('button', { name: 'Save my password' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('The two passwords are not the same. Please type them again.');
  expect(uses).toBe(0);

  await user.clear(screen.getByLabelText('Password'));
  await user.type(screen.getByLabelText('Password'), 'short1');
  await user.clear(screen.getByLabelText('The same password again'));
  await user.type(screen.getByLabelText('The same password again'), 'short1');
  await user.click(screen.getByRole('button', { name: 'Save my password' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('Please choose a password with at least 12 characters.');
  expect(uses).toBe(1);
  // The link still works, so the form stays.
  expect(screen.getByRole('button', { name: 'Save my password' })).toBeInTheDocument();
});

test('a link that is used, too old or wrong offers a new one, and says the same for every address', async () => {
  let asked: unknown;
  backend(NOBODY, {
    'POST /api/account-links/check': { valid: false },
    'POST /api/account-links/again': (body: unknown) => {
      asked = body;
      return { says: "If we have a page for this email address, we've sent a new link to it. It works once, and for 7 days." };
    },
  });
  const user = userEvent.setup();
  open('/choose-password#an-old-token');
  expect(await screen.findByRole('alert')).toHaveTextContent(NO_LONGER);
  expect(screen.queryByLabelText('Password')).not.toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'Sign in' })).toHaveAttribute('href', '/sign-in');

  await user.type(screen.getByLabelText('Email address'), 'jordan.lee@example.com');
  await user.click(screen.getByRole('button', { name: 'Send me a new link' }));
  expect(await screen.findByText(/If we have a page for this email address, we've sent a new link to it\./)).toBeInTheDocument();
  expect(asked).toEqual({ email: 'jordan.lee@example.com' });
});

test('a link that stops working while the password is typed says so', async () => {
  backend(NOBODY, {
    'POST /api/account-links/check': { valid: true },
    'POST /api/account-links/use': answer(400, { message: NO_LONGER }),
  });
  const user = userEvent.setup();
  open('/choose-password#the-token');
  await user.type(await screen.findByLabelText('Password'), 'a-long-phrase-for-2027');
  await user.type(screen.getByLabelText('The same password again'), 'a-long-phrase-for-2027');
  await user.click(screen.getByRole('button', { name: 'Save my password' }));
  expect(await screen.findByRole('heading', { name: 'Send me a new link' })).toBeInTheDocument();
  expect(screen.getByRole('alert')).toHaveTextContent(NO_LONGER);
});

test('the page without a link asks nothing of the backend', async () => {
  const pretend = backend(NOBODY, {});
  open('/choose-password');
  expect(await screen.findByRole('heading', { name: 'Send me a new link' })).toBeInTheDocument();
  expect(pretend).not.toHaveBeenCalledWith('/api/account-links/check', expect.anything());
});

test('asking for too many links is refused in plain words', async () => {
  backend(NOBODY, {
    'POST /api/account-links/again': answer(429, { message: 'That is a lot of tries. Please wait a few minutes.' }),
  });
  const user = userEvent.setup();
  open('/choose-password');
  await user.type(await screen.findByLabelText('Email address'), 'jordan.lee@example.com');
  await user.click(screen.getByRole('button', { name: 'Send me a new link' }));
  expect(await screen.findByText('That is a lot of tries. Please wait a few minutes.')).toBeInTheDocument();
});
