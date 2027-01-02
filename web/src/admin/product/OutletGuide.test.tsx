import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import { answer, backend, open, pretendBrowser, PRIYA, TESS } from '../../shared/test-backend';

const PORTALS = {
  'GET /api/portals/sales': { key: 'sales', name: 'Sales and Marketing', ledBy: 'A chief', teams: [] },
  'GET /api/portals/product': { key: 'product', name: 'Product and Services', ledBy: 'A chief', teams: [] },
};

function guide(extra: { id: number; name: string }[] = [], alwaysOn = ['Fridge and freezer', 'Wi-Fi router and the hub', 'Medical equipment']) {
  return {
    columns: [
      { behaviour: 'Always on', rule: 'We never cut the power', machines: alwaysOn.map((name, index) => ({ id: index + 1, name })) },
      {
        behaviour: 'Switches itself off',
        rule: 'The machine does it, so we leave the power on',
        machines: [{ id: 4, name: 'Washer' }, { id: 5, name: 'Dryer' }, { id: 6, name: 'Dishwasher' }],
      },
      {
        behaviour: 'Can go off by itself',
        rule: 'We set it up with the customer',
        machines: [{ id: 7, name: 'TV' }, { id: 8, name: 'Lamps' }, { id: 9, name: 'Iron' }, ...extra],
      },
    ],
  };
}

beforeEach(pretendBrowser);
afterEach(() => vi.unstubAllGlobals());

test('a sales specialist reads the outlet guide as the journey draws it, and cannot change it', async () => {
  backend(PRIYA, { ...PORTALS, 'GET /api/product/outlet-guide': guide() });
  open('/portal/sales/outlet-guide');
  expect(await screen.findByRole('heading', { level: 2, name: 'The outlet guide' })).toBeInTheDocument();
  expect((await screen.findAllByRole('heading', { level: 4 })).map((h) => h.textContent)).toEqual([
    'Always on',
    'Switches itself off',
    'Can go off by itself',
  ]);
  const alwaysOn = screen.getByRole('heading', { name: 'Always on' }).parentElement!;
  expect(within(alwaysOn).getAllByRole('listitem').map((li) => li.textContent)).toEqual([
    'Fridge and freezer',
    'Wi-Fi router and the hub',
    'Medical equipment',
  ]);
  expect(alwaysOn).toHaveTextContent('We never cut the power');
  expect(screen.getByText('The machine does it, so we leave the power on')).toBeInTheDocument();
  expect(screen.getByText('We set it up with the customer')).toBeInTheDocument();

  expect(screen.getByText(/Only the tangible products manager and specialists/)).toBeInTheDocument();
  expect(screen.queryByRole('button', { name: /Change|Take|Add/ })).not.toBeInTheDocument();
});

test('the guide says when it cannot be loaded, and when it belongs to another role', async () => {
  backend(PRIYA, { ...PORTALS, 'GET /api/product/outlet-guide': answer(500, {}) });
  const failed = open('/portal/sales/outlet-guide');
  expect(await screen.findByRole('alert')).toHaveTextContent('Something went wrong. Please try again.');
  failed.unmount();
  backend(PRIYA, { ...PORTALS, 'GET /api/product/outlet-guide': answer(403, { message: "Your role can't do this." }) });
  open('/portal/sales/outlet-guide');
  expect(await screen.findByRole('alert')).toHaveTextContent('This belongs to another role.');
});

test('a tangible products specialist adds a machine to the guide', async () => {
  let sent: unknown;
  backend(TESS, {
    ...PORTALS,
    'GET /api/product/outlet-guide': guide(),
    'POST /api/product/outlet-guide': (body: unknown) => {
      sent = body;
      return guide([{ id: 10, name: 'Space heater' }]);
    },
  });
  const user = userEvent.setup();
  open('/portal/product');
  expect(await screen.findByRole('heading', { level: 1, name: 'Product and Services' })).toBeInTheDocument();
  const form = await screen.findByRole('form', { name: 'Add a kind of machine' });
  await user.type(within(form).getByLabelText('Kind of machine'), 'Space heater');
  await user.selectOptions(within(form).getByLabelText('What it does'), 'Can go off by itself');
  await user.click(within(form).getByRole('button', { name: 'Add to the guide' }));

  expect(await screen.findByText('Added to the guide: Space heater.')).toBeInTheDocument();
  expect(sent).toEqual({ name: 'Space heater', behaviour: 'Can go off by itself' });
  expect(screen.getByRole('row', { name: /Space heater/ })).toHaveTextContent('Can go off by itself');
  // The form is empty again for the next machine.
  expect(within(screen.getByRole('form', { name: 'Add a kind of machine' })).getByLabelText('Kind of machine')).toHaveValue('');
});

test('a machine is changed, or taken out, and a refusal is shown', async () => {
  const sent: unknown[] = [];
  backend(TESS, {
    ...PORTALS,
    'GET /api/product/outlet-guide': guide(),
    'POST /api/product/outlet-guide/9': (body: unknown) => {
      sent.push(body);
      const typed = body as { name: string };
      return typed.name === 'Lamps'
        ? answer(400, { message: '"Lamps" is in the guide already.' })
        : guide([], ['Fridge and freezer', 'Wi-Fi router and the hub', 'Medical equipment', 'Clothes iron']);
    },
    'DELETE /api/product/outlet-guide/7': () => {
      sent.push('taken out');
      return guide();
    },
  });
  const user = userEvent.setup();
  open('/portal/product/outlet-guide');
  await user.click(await screen.findByRole('button', { name: 'Change Iron' }));
  const form = screen.getByRole('form', { name: 'Change Iron' });
  const name = within(form).getByLabelText('Kind of machine');
  expect(name).toHaveValue('Iron');
  expect(within(form).getByLabelText('What it does')).toHaveValue('Can go off by itself');

  await user.clear(name);
  await user.type(name, 'Lamps');
  await user.click(within(form).getByRole('button', { name: 'Save' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('"Lamps" is in the guide already.');
  expect(screen.getByRole('form', { name: 'Change Iron' })).toBeInTheDocument();

  await user.clear(name);
  await user.type(name, 'Clothes iron');
  await user.selectOptions(within(form).getByLabelText('What it does'), 'Always on');
  await user.click(within(form).getByRole('button', { name: 'Save' }));
  expect(await screen.findByText('Saved: Clothes iron.')).toBeInTheDocument();
  expect(sent[1]).toEqual({ name: 'Clothes iron', behaviour: 'Always on' });
  expect(screen.queryByRole('form', { name: 'Change Iron' })).not.toBeInTheDocument();

  await user.click(screen.getByRole('button', { name: 'Take TV out' }));
  expect(await screen.findByText('Taken out of the guide: TV.')).toBeInTheDocument();
  expect(sent[2]).toBe('taken out');

  await user.click(screen.getByRole('button', { name: 'Change Washer' }));
  await user.click(within(screen.getByRole('form', { name: 'Change Washer' })).getByRole('button', { name: 'Cancel' }));
  expect(screen.queryByRole('form', { name: 'Change Washer' })).not.toBeInTheDocument();
});
