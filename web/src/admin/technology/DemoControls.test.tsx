import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import { answer, backend, INES, open, pretendBrowser } from '../../shared/test-backend';

// The demo controls: the company's clock goes to the next working day, or in one click to the next installation day,
// to the end of the free help, or to the end of the warranty.

const PORTALS = { 'GET /api/portals/security': { key: 'security', name: 'Security', ledBy: 'A chief', teams: [] } };

const FRIDAY = { now: '2027-01-15T14:00:00Z', today: '2027-01-15', workingDay: true, startedAs: 'ordered', nextInstallationDay: '2027-01-19' };
const INSTALLATION_DAY = { now: '2027-01-19T14:00:00Z', today: '2027-01-19', workingDay: true, startedAs: 'ordered', nextInstallationDay: null };

beforeEach(pretendBrowser);
afterEach(() => vi.unstubAllGlobals());

test('the button names the installation day, and one click moves the clock there', async () => {
  const sent: unknown[] = [];
  let finish: (value: unknown) => void = () => {};
  backend(INES, {
    ...PORTALS,
    'GET /api/technology/clock': FRIDAY,
    'POST /api/technology/clock/installation-day': (body: unknown) => {
      sent.push(body);
      return new Promise((resolve) => (finish = resolve));
    },
  });
  const user = userEvent.setup();
  open('/portal/security/demo');
  const button = await screen.findByRole('button', { name: 'Move to the installation day: Tuesday, January 19' });
  expect(screen.getByRole('button', { name: 'Move to the next working day' })).toBeInTheDocument();
  expect(screen.queryByText('No installation is planned after today.')).not.toBeInTheDocument();

  // No question is asked first, and a double click sends the day once.
  await user.dblClick(button);
  await waitFor(() => expect(button).toBeDisabled());
  expect(sent).toEqual([{ day: '2027-01-19' }]);
  expect(screen.queryByRole('group', { name: 'Start the demo over?' })).not.toBeInTheDocument();

  finish(INSTALLATION_DAY);
  expect(await screen.findByText('The company moved to the installation day. It is now Tuesday, January 19, 2027, 9:00 am.')).toHaveAttribute('role', 'status');
  // The clock is there now, so the button is gone and the page says why.
  expect(screen.queryByRole('button', { name: /Move to the installation day/ })).not.toBeInTheDocument();
  expect(screen.getByText('No installation is planned after today.')).toBeInTheDocument();
});

test('with no installation planned there is no button, only a line that says why', async () => {
  backend(INES, { ...PORTALS, 'GET /api/technology/clock': { ...FRIDAY, nextInstallationDay: null } });
  open('/portal/security/demo');
  expect(await screen.findByText('No installation is planned after today.')).toBeInTheDocument();
  expect(screen.queryByRole('button', { name: /installation day/ })).not.toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Move to the next working day' })).toBeEnabled();
});

test('after the next working day the button names the day that is next then', async () => {
  backend(INES, {
    ...PORTALS,
    'GET /api/technology/clock': FRIDAY,
    'POST /api/technology/clock/next-working-day': { ...INSTALLATION_DAY, nextInstallationDay: '2027-01-26' },
  });
  const user = userEvent.setup();
  open('/portal/security/demo');
  await user.click(await screen.findByRole('button', { name: 'Move to the next working day' }));
  expect(await screen.findByRole('button', { name: 'Move to the installation day: Tuesday, January 26' })).toBeEnabled();
});

test('what the backend refuses about the installation day is shown, and the clock stays', async () => {
  backend(INES, {
    ...PORTALS,
    'GET /api/technology/clock': FRIDAY,
    'POST /api/technology/clock/installation-day': answer(400, { message: 'The next installation day has changed. Please look at the clock again.' }),
  });
  const user = userEvent.setup();
  open('/portal/security/demo');
  await user.click(await screen.findByRole('button', { name: 'Move to the installation day: Tuesday, January 19' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('The next installation day has changed. Please look at the clock again.');
  expect(screen.getByText('Friday, January 15, 2027, 9:00 am')).toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Move to the installation day: Tuesday, January 19' })).toBeEnabled();
});

// Maya's home is finished: her free help ends on Saturday, February 27, and her warranty on January 28, 2028.
const FINISHED = { now: '2027-02-16T04:13:00Z', today: '2027-02-15', workingDay: true, startedAs: 'finished', nextInstallationDay: null, afterFreeHelp: '2027-03-01', afterWarranty: '2028-01-31' };
const MARCH_1 = { ...FINISHED, now: '2027-03-02T04:13:00Z', today: '2027-03-01', afterFreeHelp: null };
const JANUARY_31 = { ...MARCH_1, now: '2028-02-01T04:13:00Z', today: '2028-01-31', afterWarranty: null };

test('one click moves the clock to the end of the free help, and the page says so while it moves', async () => {
  const sent: unknown[] = [];
  let finish: (value: unknown) => void = () => {};
  backend(INES, {
    ...PORTALS,
    'GET /api/technology/clock': FINISHED,
    'POST /api/technology/clock/end-of-free-help': (body: unknown) => {
      sent.push(body);
      return new Promise((resolve) => (finish = resolve));
    },
  });
  const user = userEvent.setup();
  open('/portal/security/demo');
  const button = await screen.findByRole('button', { name: 'Move to the end of the free help: Monday, March 1' });
  expect(screen.getByRole('button', { name: 'Move to the end of the warranty: Monday, January 31, 2028' })).toBeEnabled();

  await user.dblClick(button);
  await waitFor(() => expect(button).toBeDisabled());
  expect(sent).toEqual([{ day: '2027-03-01' }]);
  expect(screen.getByRole('status')).toHaveTextContent('The company is moving there, one working day at a time. A whole year takes a little while.');

  finish(MARCH_1);
  expect(await screen.findByText('The company moved to the end of the free help. It is now Monday, March 1, 2027, 11:13 pm.')).toHaveAttribute('role', 'status');
  // The free help is over, so only the warranty's button is left.
  expect(screen.queryByRole('button', { name: /end of the free help/ })).not.toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Move to the end of the warranty: Monday, January 31, 2028' })).toBeEnabled();
});

test('one click moves the clock to the end of the warranty, and then no button names a day', async () => {
  const sent: unknown[] = [];
  backend(INES, {
    ...PORTALS,
    'GET /api/technology/clock': MARCH_1,
    'POST /api/technology/clock/end-of-warranty': (body: unknown) => {
      sent.push(body);
      return JANUARY_31;
    },
  });
  const user = userEvent.setup();
  open('/portal/security/demo');
  await user.click(await screen.findByRole('button', { name: 'Move to the end of the warranty: Monday, January 31, 2028' }));
  expect(await screen.findByText('The company moved to the end of the warranty. It is now Monday, January 31, 2028, 11:13 pm.')).toHaveAttribute('role', 'status');
  expect(sent).toEqual([{ day: '2028-01-31' }]);
  expect(screen.queryByRole('button', { name: /end of the/ })).not.toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Move to the next working day' })).toBeEnabled();
});

test('what the backend refuses about the end of the warranty is shown, and the clock stays', async () => {
  backend(INES, {
    ...PORTALS,
    'GET /api/technology/clock': FINISHED,
    'POST /api/technology/clock/end-of-warranty': answer(400, { message: 'The day the warranty ends next has changed. Please look at the clock again.' }),
  });
  const user = userEvent.setup();
  open('/portal/security/demo');
  await user.click(await screen.findByRole('button', { name: 'Move to the end of the warranty: Monday, January 31, 2028' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('The day the warranty ends next has changed. Please look at the clock again.');
  expect(screen.getByText('Monday, February 15, 2027, 11:13 pm')).toBeInTheDocument();
  expect(screen.getByRole('status')).toBeEmptyDOMElement();
});
