import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { useState } from 'react';
import { expect, test } from 'vitest';
import { Paged, PAGE_SIZE, pageNumbers } from './Pager';

// A long list in pages of 20: what shows, the buttons, and the first page again after a search.

const PEOPLE = Array.from({ length: 100 }, (_, index) => `Person ${index + 1}`);

function List({ rows = PEOPLE, size }: { rows?: string[]; size?: number }) {
  const [search, setSearch] = useState('');
  const words = search.trim().toLowerCase();
  const found = rows.filter((row) => row.toLowerCase().includes(words));
  return (
    <>
      <label>
        Search
        <input type="search" value={search} onChange={(event) => setSearch(event.target.value)} />
      </label>
      <Paged rows={found} label="Pages of who is who" startOver={[words]} size={size}>
        {(shown, first) => (
          <ol aria-label="People" start={first + 1}>
            {shown.map((row) => (
              <li key={row}>{row}</li>
            ))}
          </ol>
        )}
      </Paged>
    </>
  );
}

const shown = () => within(screen.getByRole('list', { name: 'People' })).getAllByRole('listitem').map((li) => li.textContent);
const pager = () => screen.getByRole('navigation', { name: 'Pages of who is who' });
const says = () => within(pager()).getByRole('status').textContent;

test('a list of 100 shows 20 rows, and says which', () => {
  render(<List />);
  expect(PAGE_SIZE).toBe(20);
  expect(shown()).toHaveLength(20);
  expect(shown()[0]).toBe('Person 1');
  expect(shown()[19]).toBe('Person 20');
  expect(says()).toBe('Showing 1 to 20 of 100');
  expect(within(pager()).getByRole('button', { name: 'Previous' })).toBeDisabled();
  expect(within(pager()).getByRole('button', { name: 'Next' })).toBeEnabled();
  // Five pages, each with a name a screen reader can say. The open one is marked.
  expect(within(pager()).getAllByRole('button', { name: /^Page \d+$/ }).map((button) => button.textContent)).toEqual(['1', '2', '3', '4', '5']);
  expect(within(pager()).getByRole('button', { name: 'Page 1' })).toHaveAttribute('aria-current', 'page');
  expect(within(pager()).getByRole('button', { name: 'Page 2' })).not.toHaveAttribute('aria-current');
});

test('Next, Previous and a page number turn the pages', async () => {
  const user = userEvent.setup();
  render(<List />);
  await user.click(within(pager()).getByRole('button', { name: 'Next' }));
  expect(says()).toBe('Showing 21 to 40 of 100');
  expect(shown()[0]).toBe('Person 21');
  expect(screen.getByRole('list', { name: 'People' })).toHaveAttribute('start', '21');
  expect(within(pager()).getByRole('button', { name: 'Page 2' })).toHaveAttribute('aria-current', 'page');
  expect(within(pager()).getByRole('button', { name: 'Previous' })).toBeEnabled();

  await user.click(within(pager()).getByRole('button', { name: 'Page 5' }));
  expect(says()).toBe('Showing 81 to 100 of 100');
  expect(shown()[19]).toBe('Person 100');
  expect(within(pager()).getByRole('button', { name: 'Next' })).toBeDisabled();

  await user.click(within(pager()).getByRole('button', { name: 'Previous' }));
  expect(says()).toBe('Showing 61 to 80 of 100');
});

test('the last page shows what is left', async () => {
  const user = userEvent.setup();
  render(<List rows={PEOPLE.slice(0, 45)} />);
  await user.click(within(pager()).getByRole('button', { name: 'Page 3' }));
  expect(says()).toBe('Showing 41 to 45 of 45');
  expect(shown()).toEqual(['Person 41', 'Person 42', 'Person 43', 'Person 44', 'Person 45']);
});

test('a search starts again at the first page', async () => {
  const user = userEvent.setup();
  render(<List />);
  await user.click(within(pager()).getByRole('button', { name: 'Page 4' }));
  expect(says()).toBe('Showing 61 to 80 of 100');

  // "Person 1", "Person 10" to "Person 19", and "Person 100": twelve, so one page and no pager.
  await user.type(screen.getByRole('searchbox', { name: 'Search' }), 'person 1');
  expect(shown()).toHaveLength(12);
  expect(shown()[0]).toBe('Person 1');
  expect(screen.queryByRole('navigation', { name: 'Pages of who is who' })).not.toBeInTheDocument();

  await user.clear(screen.getByRole('searchbox', { name: 'Search' }));
  expect(says()).toBe('Showing 1 to 20 of 100');
});

test('a list that fits on one page has no pager', () => {
  render(<List rows={PEOPLE.slice(0, 20)} />);
  expect(shown()).toHaveLength(20);
  expect(screen.queryByRole('navigation')).not.toBeInTheDocument();
});

test('a page can be another size', () => {
  render(<List size={25} />);
  expect(shown()).toHaveLength(25);
  expect(says()).toBe('Showing 1 to 25 of 100');
});

test('many pages show the ends and the pages around the open one', () => {
  expect(pageNumbers(1, 1)).toEqual([1]);
  expect(pageNumbers(3, 7)).toEqual([1, 2, 3, 4, 5, 6, 7]);
  expect(pageNumbers(1, 20)).toEqual([1, 2, 'gap', 20]);
  expect(pageNumbers(10, 20)).toEqual([1, 'gap', 9, 10, 11, 'gap', 20]);
  // One missing page is shown as itself, not as a gap.
  expect(pageNumbers(3, 20)).toEqual([1, 2, 3, 4, 'gap', 20]);
  expect(pageNumbers(20, 20)).toEqual([1, 'gap', 19, 20]);
});
