import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, useLocation } from 'react-router-dom';
import { expect, test } from 'vitest';
import { Tabs, type Tab } from './Tabs';

// The parts of a long page, one at a time: roles, keys, and the chosen part kept in the address.

const PARTS: Tab[] = [
  { key: 'home', label: 'Your home', content: () => <p>The request is here.</p> },
  { key: 'help', label: 'Help', content: () => <label>Your question <input type="text" /></label> },
  { key: 'emails', label: 'Emails', content: () => <p>The emails are here.</p> },
];

function Address() {
  const { pathname, search } = useLocation();
  return <output aria-label="The address">{pathname + search}</output>;
}

function page(address: string, tabs: Tab[] = PARTS) {
  return render(
    <MemoryRouter initialEntries={[address]}>
      <Tabs label="The parts of your page" tabs={tabs} />
      <Address />
    </MemoryRouter>,
  );
}

const address = () => screen.getByRole('status', { name: 'The address' }).textContent;
const tab = (name: string) => screen.getByRole('tab', { name });

test('the tabs are a tablist, and only the chosen part shows', () => {
  page('/portal/customer');
  expect(screen.getByRole('tablist', { name: 'The parts of your page' })).toBeInTheDocument();
  expect(screen.getAllByRole('tab').map((each) => each.textContent)).toEqual(['Your home', 'Help', 'Emails']);
  expect(tab('Your home')).toHaveAttribute('aria-selected', 'true');
  expect(tab('Help')).toHaveAttribute('aria-selected', 'false');

  // One part is open. It is named by its tab, and its tab says which part it controls.
  const open = screen.getByRole('tabpanel');
  expect(open).toHaveAccessibleName('Your home');
  expect(open).toHaveTextContent('The request is here.');
  expect(tab('Your home')).toHaveAttribute('aria-controls', open.id);
  expect(screen.getAllByRole('tabpanel', { hidden: true })).toHaveLength(3);
  expect(screen.queryByText('The emails are here.')).not.toBeInTheDocument();
});

test('a click opens a part, and keeps it in the address; the first part leaves the address clean', async () => {
  const user = userEvent.setup();
  page('/portal/customer');
  await user.click(tab('Help'));
  expect(screen.getByRole('tabpanel')).toHaveAccessibleName('Help');
  expect(tab('Help')).toHaveAttribute('aria-selected', 'true');
  expect(address()).toBe('/portal/customer?tab=help');
  expect(screen.getByText('The request is here.')).not.toBeVisible();

  await user.click(tab('Your home'));
  expect(address()).toBe('/portal/customer');
  expect(screen.getByText('The request is here.')).toBeVisible();
});

test('the address opens the part it names, keeps what else it says, and an unknown part opens the first', async () => {
  const asked = page('/portal/customer?tab=emails');
  expect(tab('Emails')).toHaveAttribute('aria-selected', 'true');
  expect(screen.getByRole('tabpanel')).toHaveTextContent('The emails are here.');
  // A part that was never opened is not drawn yet.
  expect(screen.queryByText('The request is here.')).not.toBeInTheDocument();
  asked.unmount();

  const unknown = page('/portal/customer?tab=nothing');
  expect(tab('Your home')).toHaveAttribute('aria-selected', 'true');
  expect(screen.getByRole('tabpanel')).toHaveTextContent('The request is here.');
  unknown.unmount();

  page('/portal/customer?week=2027-03-01');
  await userEvent.click(tab('Help'));
  expect(address()).toBe('/portal/customer?week=2027-03-01&tab=help');
});

test('the arrow keys, Home and End move between the parts, and the focus goes with them', async () => {
  const user = userEvent.setup();
  page('/portal/customer');
  // Only the chosen tab is in the Tab order. The others are reached with the arrow keys.
  expect(tab('Your home')).toHaveAttribute('tabindex', '0');
  expect(tab('Help')).toHaveAttribute('tabindex', '-1');
  await user.tab();
  expect(tab('Your home')).toHaveFocus();

  await user.keyboard('{ArrowRight}');
  expect(tab('Help')).toHaveFocus();
  expect(tab('Help')).toHaveAttribute('aria-selected', 'true');
  expect(tab('Help')).toHaveAttribute('tabindex', '0');
  expect(address()).toBe('/portal/customer?tab=help');

  await user.keyboard('{End}');
  expect(tab('Emails')).toHaveFocus();
  expect(screen.getByRole('tabpanel')).toHaveTextContent('The emails are here.');
  // From the last, the right arrow goes round to the first.
  await user.keyboard('{ArrowRight}');
  expect(tab('Your home')).toHaveFocus();
  expect(address()).toBe('/portal/customer');
  await user.keyboard('{ArrowLeft}');
  expect(tab('Emails')).toHaveFocus();
  await user.keyboard('{Home}');
  expect(tab('Your home')).toHaveFocus();
  expect(tab('Your home')).toHaveAttribute('aria-selected', 'true');

  // The Tab key leaves the row for the open part.
  await user.tab();
  expect(screen.getByRole('tabpanel')).toHaveFocus();
});

test('what was typed in a part is still there after a look at another part', async () => {
  const user = userEvent.setup();
  page('/portal/customer?tab=help');
  await user.type(screen.getByRole('textbox', { name: 'Your question' }), 'A plug clicks.');
  await user.click(tab('Emails'));
  await user.click(tab('Help'));
  expect(screen.getByRole('textbox', { name: 'Your question' })).toHaveValue('A plug clicks.');
});

test('a part that is not offered has no tab, and no parts draw nothing', () => {
  const two = page('/portal/customer?tab=help', [PARTS[0], PARTS[2]]);
  expect(screen.getAllByRole('tab').map((each) => each.textContent)).toEqual(['Your home', 'Emails']);
  expect(tab('Your home')).toHaveAttribute('aria-selected', 'true');
  two.unmount();

  page('/portal/customer', []);
  expect(screen.queryByRole('tablist')).not.toBeInTheDocument();
});
