import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import { A_DEVELOPER, backend, open, pretendBrowser } from '../../shared/test-backend';
import type { Session } from '../../shared/api';

const A_TESTER: Session = { ...A_DEVELOPER, permissions: [...A_DEVELOPER.permissions, 'technology.test-results.read'] };

const ROUTES = {
  'GET /api/portals/technology': { key: 'technology', name: 'Technology', ledBy: 'A chief', teams: [] },
  'GET /api/technology/clock': { now: '2027-01-13T00:42:00Z', today: '2027-01-12', workingDay: true, startedAs: 'brand-new' },
  'GET /api/technology/demo/states': [],
};

beforeEach(pretendBrowser);
afterEach(() => vi.unstubAllGlobals());

test('Technology reads the runs of the tests, newest first, and sees at once which one failed', async () => {
  backend(A_TESTER, {
    ...ROUTES,
    'GET /api/technology/test-results': [
      { id: 3, suite: 'Browser', version: '0.1.0', ranAt: '2027-01-13T15:15:00Z', passed: 36, failed: 1 },
      { id: 2, suite: 'Pages', version: '0.1.0', ranAt: '2027-01-13T15:05:00Z', passed: 298, failed: 0 },
      { id: 1, suite: 'Backend', version: '0.1.0', ranAt: '2027-01-13T15:00:00Z', passed: 490, failed: 0 },
    ],
  });
  open('/portal/technology');
  const menu = await screen.findByRole('navigation', { name: 'Technology: pages' });
  await userEvent.click(within(menu).getByRole('link', { name: 'Test results' }));

  const table = await screen.findByRole('table', { name: 'Test results' });
  const rows = within(table).getAllByRole('row').slice(1);
  expect(rows).toHaveLength(3);
  expect(rows[0]).toHaveTextContent('The whole thing, in a real browser');
  expect(rows[0]).toHaveTextContent('1 failed');
  expect(rows[1]).toHaveTextContent("The website's pages");
  expect(rows[1]).toHaveTextContent('All passed');
  expect(rows[2]).toHaveTextContent('The backend, against a real database');
  expect(within(rows[2]).getByText('490')).toBeInTheDocument();
  // Nothing on the page changes a result.
  expect(within(table).queryByRole('button')).not.toBeInTheDocument();
});

test('before the first run the page says that none is written down', async () => {
  backend(A_TESTER, { ...ROUTES, 'GET /api/technology/test-results': [] });
  open('/portal/technology/test-results');
  expect(await screen.findByText('No run of the tests is written down yet.')).toBeInTheDocument();
});

test('a role without the permission has no "Test results" in its menu', async () => {
  backend(A_DEVELOPER, ROUTES);
  open('/portal/technology');
  const menu = await screen.findByRole('navigation', { name: 'Technology: pages' });
  expect(within(menu).queryByRole('link', { name: 'Test results' })).not.toBeInTheDocument();
});
