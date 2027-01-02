import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import { A_DEVELOPER, backend, foldOf, INES, open, openFold, pretendBrowser } from '../../shared/test-backend';

const PORTALS = {
  'GET /api/portals/technology': { key: 'technology', name: 'Technology', ledBy: 'A chief', teams: [] },
  'GET /api/portals/security': { key: 'security', name: 'Security', ledBy: 'A chief', teams: [] },
};

const TUESDAY = { now: '2027-01-13T00:42:00Z', today: '2027-01-12', workingDay: true, startedAs: 'brand-new', nextInstallationDay: null };
const THURSDAY = { now: '2027-01-14T17:45:00Z', today: '2027-01-14', workingDay: true, startedAs: 'waiting-for-photos', nextInstallationDay: null };

const STATES = [
  { key: 'brand-new', step: 0, name: 'No customers yet', day: 'Jan 12' },
  { key: 'photos-received', step: 4, name: 'Her photos arrived', day: 'Jan 15' },
  { key: 'waiting-for-photos', step: 4, name: 'She has the link to check her home', day: 'Jan 14' },
];

beforeEach(pretendBrowser);
afterEach(() => vi.unstubAllGlobals());

test('Technology reads the emails sent, newest first, with the private link to follow', async () => {
  backend(A_DEVELOPER, {
    ...PORTALS,
    'GET /api/technology/clock': TUESDAY,
    'GET /api/technology/emails': [
      { id: 2, requestId: 2, kind: 'check-guide', address: 'jordan.lee@example.com', subject: 'Check your home yourself', body: 'Here is your private link. First, choose a password for your own page.', link: '/choose-password#a-token', sentAt: '2027-01-14T17:45:00Z' },
      { id: 1, requestId: 1, kind: 'missed-call', address: 'maya.okafor@example.com', subject: 'We tried to call you. When is a good time?', body: 'We called you today about your home.', link: '/portal/customer', sentAt: '2027-01-13T15:15:00Z' },
    ],
  });
  const user = userEvent.setup();
  open('/portal/technology');
  const menu = await screen.findByRole('navigation', { name: 'Technology: pages' });
  expect(within(menu).getAllByRole('link').map((a) => a.textContent)).toEqual(['Demo controls', 'Emails sent']);
  await user.click(within(menu).getByRole('link', { name: 'Emails sent' }));

  expect(await screen.findByRole('heading', { level: 2, name: 'Emails sent' })).toBeInTheDocument();
  expect(screen.getByText(/no email ever leaves this computer/)).toBeInTheDocument();
  // Each email is one line with its subject, who it went to and when. The newest is open, the others open on click.
  await screen.findByRole('heading', { level: 3, name: 'Check your home yourself' });
  const emails = [...document.querySelectorAll<HTMLDetailsElement>('.folds details')];
  expect(emails).toHaveLength(2);
  expect(emails[0]).toBe(foldOf('Check your home yourself'));
  expect(emails[0]).toHaveAttribute('open');
  expect(emails[0].querySelector('summary')).toHaveTextContent('Check your home yourselfTo jordan.lee@example.com · Thu, Jan 14, 12:45 pm');
  expect(emails[0]).toHaveTextContent('To jordan.lee@example.com, Thu, Jan 14, 12:45 pm');
  expect(within(emails[0]).getByRole('link', { name: 'Choose your password' })).toHaveAttribute('href', '/choose-password#a-token');
  expect(emails[1]).toBe(foldOf('We tried to call you. When is a good time?'));
  expect(emails[1]).not.toHaveAttribute('open');
  expect(within(emails[1]).getByText('We called you today about your home.')).not.toBeVisible();
  await openFold('We tried to call you. When is a good time?');
  expect(within(emails[1]).getByText('We called you today about your home.')).toBeVisible();
  expect(within(emails[1]).getByRole('link', { name: 'Open your page' })).toHaveAttribute('href', '/portal/customer');
});

test('the admin reads the emails too, and the page says when there are none', async () => {
  backend(INES, { ...PORTALS, 'GET /api/technology/emails': [] });
  open('/portal/security/emails');
  expect(await screen.findByText('No email has been sent yet.')).toBeInTheDocument();
});

test('the demo controls list the states, and start over at the one that is chosen', async () => {
  let sent: unknown;
  backend(INES, {
    ...PORTALS,
    'GET /api/technology/clock': TUESDAY,
    'GET /api/technology/demo/states': STATES,
    'POST /api/technology/demo/start-over': (body: unknown) => {
      sent = body;
      return THURSDAY;
    },
  });
  const user = userEvent.setup();
  open('/portal/security/demo');
  await user.click(await screen.findByRole('button', { name: 'Start the demo over' }));

  const choices = await screen.findAllByRole('radio');
  expect(choices).toHaveLength(3);
  expect(screen.getByRole('radio', { name: 'No customers yet (Jan 12)' })).toBeChecked();
  // The points are grouped by the steps of the strip.
  const thePrice = screen.getByRole('group', { name: '4 The price' });
  expect(within(thePrice).getAllByRole('radio')).toHaveLength(2);
  await user.click(within(thePrice).getByRole('radio', { name: 'She has the link to check her home (Jan 14)' }));
  await user.click(screen.getByRole('button', { name: 'Yes, start over' }));

  expect(
    await screen.findByText(
      'The demo started over. It is Thursday, January 14, 2027, 12:45 pm. 4 The price: She has the link to check her home.',
    ),
  ).toBeInTheDocument();
  expect(sent).toEqual({ state: 'waiting-for-photos' });
});

test('many emails come 20 to a page: the newest is open on the first page, and the pager turns to the rest', async () => {
  // 45 emails, the newest first, as the backend sends them.
  const many = Array.from({ length: 45 }, (_, index) => ({
    id: 45 - index,
    requestId: 1,
    kind: 'missed-call',
    address: 'maya.okafor@example.com',
    subject: `Email ${45 - index}`,
    body: `The words of email ${45 - index}.`,
    link: null,
    sentAt: '2027-01-13T15:15:00Z',
  }));
  backend(INES, { ...PORTALS, 'GET /api/technology/emails': many });
  const user = userEvent.setup();
  open('/portal/security/emails');
  await screen.findByRole('heading', { level: 3, name: 'Email 45' });
  const lines = () => [...document.querySelectorAll<HTMLDetailsElement>('.folds details')];
  expect(lines()).toHaveLength(20);
  expect(lines().filter((line) => line.open)).toEqual([foldOf('Email 45')]);
  expect(screen.queryByRole('heading', { name: 'Email 25' })).not.toBeInTheDocument();

  const pages = screen.getByRole('navigation', { name: 'Pages of the emails' });
  expect(within(pages).getByRole('status')).toHaveTextContent('Showing 1 to 20 of 45');
  await user.click(within(pages).getByRole('button', { name: 'Page 3' }));
  expect(within(pages).getByRole('status')).toHaveTextContent('Showing 41 to 45 of 45');
  expect(lines().map((line) => line.querySelector('h3')?.textContent)).toEqual(['Email 5', 'Email 4', 'Email 3', 'Email 2', 'Email 1']);
  // Only the newest email of all is open by itself. The others open on a click.
  expect(lines().filter((line) => line.open)).toEqual([]);
  await openFold('Email 1');
  expect(screen.getByText('The words of email 1.')).toBeVisible();
});
