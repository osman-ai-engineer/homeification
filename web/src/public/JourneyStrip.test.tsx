import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import type { DemoAccount, JourneyNow } from '../shared/api';
import { answer, backend, NOBODY, open, pretendBrowser } from '../shared/test-backend';

// "Where the journey is now", on top of the "Follow Maya's journey" page.

const account = (key: string, label: string, departmentKey: string | null, department: string | null): DemoAccount => ({
  key, label, opens: 'What it opens', department, departmentKey,
});
const ACCOUNTS = [
  account('maya', 'Maya, a customer', null, null),
  account('project-specialist', 'Project specialist', 'projects', 'Project Management'),
  account('admin', 'Cyber security specialist', 'security', 'Security'),
];
const SIGNED: JourneyNow = {
  step: 6, status: 'Signed and paid', waits: "A project specialist takes Maya's project.", action: 'role', next: 'project-specialist',
};
const CLOCK: JourneyNow = {
  step: 6, status: 'Ready to install', waits: 'The installation is on Tuesday, January 26. Today is Thursday, January 21.', action: 'clock', next: 'admin',
};

beforeEach(pretendBrowser);
afterEach(() => vi.unstubAllGlobals());

async function look(now: JourneyNow, accounts = ACCOUNTS) {
  const pretend = backend(NOBODY, {
    'GET /api/demo-accounts': accounts,
    'GET /api/demo-journey': now,
    'POST /api/session/demo': answer(400, { message: 'Stop here.' }),
  });
  open('/sign-in');
  return { pretend, strip: await screen.findByRole('region', { name: 'Where the journey is now' }) };
}

test('it shows the ten steps with the current one marked, and what happens next', async () => {
  const { strip } = await look(SIGNED);
  const steps = within(strip).getAllByRole('listitem');
  expect(steps).toHaveLength(10);
  expect(steps.filter((step) => step.getAttribute('aria-current') === 'step').map((step) => step.textContent)).toEqual(['6 Installation']);
  expect(strip).toHaveTextContent('Step 6, Installation: Signed and paid');
  expect(strip).toHaveTextContent("A project specialist takes Maya's project.");
});

test('one button signs in as whoever acts next, and that role is marked below', async () => {
  const { pretend, strip } = await look(SIGNED);
  expect(screen.getByRole('button', { name: /^Project specialist .* Next$/ })).toBeInTheDocument();
  expect(screen.queryByRole('button', { name: /^Maya, a customer .* Next$/ })).not.toBeInTheDocument();
  await userEvent.setup().click(within(strip).getByRole('button', { name: 'Next: Project specialist' }));
  expect(pretend).toHaveBeenCalledWith('/api/session/demo', expect.objectContaining({ body: JSON.stringify({ key: 'project-specialist' }) }));
});

test('when a day has to come first, the button is for the clock, and there is none without that account', async () => {
  const { strip } = await look(CLOCK);
  expect(within(strip).getByRole('button', { name: 'Next: Move the clock' })).toBeInTheDocument();
  document.body.innerHTML = '';
  const without = await look(CLOCK, ACCOUNTS.slice(0, 2));
  expect(without.strip).toHaveTextContent('The installation is on Tuesday, January 26.');
  expect(within(without.strip).queryByRole('button')).not.toBeInTheDocument();
});

test('before anyone asks, it leads to the chatbot', async () => {
  const { strip } = await look({ step: 0, status: 'Nobody has asked for anything yet', waits: 'Maya asks the chatbot.', action: 'ask', next: null });
  expect(within(strip).getByRole('link', { name: 'Next: Ask the chatbot, as Maya' })).toHaveAttribute('href', '/#ask');
});

test('without the journey, the page still has its buttons', async () => {
  backend(NOBODY, { 'GET /api/demo-accounts': ACCOUNTS, 'GET /api/demo-journey': answer(500, {}) });
  open('/sign-in');
  expect(await screen.findByRole('button', { name: /^Project specialist/ })).toBeInTheDocument();
  expect(screen.queryByRole('region', { name: 'Where the journey is now' })).not.toBeInTheDocument();
});
