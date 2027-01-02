import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { useRef, useState } from 'react';
import { expect, test } from 'vitest';
import { useFocusSwap, useFocusWhenLost } from './useFocusSwap';

// The keyboard's place, when a button makes way for the form it opens, and comes back.

function Rows({ start = null, heading = true }: { start?: string | null; heading?: boolean }) {
  const [changing, setChanging] = useState<string | null>(start);
  const [busy, setBusy] = useState(false);
  const { opened, opener } = useFocusSwap(changing);

  // As a save does: the form closes one moment before the buttons can be pressed again.
  async function save() {
    setBusy(true);
    await Promise.resolve();
    setChanging(null);
    await new Promise((resolve) => setTimeout(resolve, 100));
    setBusy(false);
  }
  return (
    <>
      {['Hub', 'Bulb'].map((row) =>
        changing === row ? (
          <form key={row} ref={opened} aria-label={`The form of ${row}`} onSubmit={(event) => event.preventDefault()}>
            {heading && <h4>Change {row}</h4>}
            <button type="button" disabled={busy} onClick={save}>
              Save
            </button>
            <button type="button" onClick={() => setChanging(null)}>
              Cancel
            </button>
          </form>
        ) : (
          <button key={row} type="button" ref={opener(row)} disabled={busy} onClick={() => setChanging(row)}>
            {row}
          </button>
        ),
      )}
      <input aria-label="Search" />
    </>
  );
}

test('the focus goes to the heading of the form that opened, and back to its own button on Cancel', async () => {
  const user = userEvent.setup();
  render(<Rows />);
  await user.click(screen.getByRole('button', { name: 'Bulb' }));
  expect(screen.getByRole('heading', { name: 'Change Bulb' })).toHaveFocus();
  await user.click(screen.getByRole('button', { name: 'Cancel' }));
  expect(screen.getByRole('button', { name: 'Bulb' })).toHaveFocus();
});

test('without a heading the focus goes to the form itself', async () => {
  render(<Rows heading={false} />);
  await userEvent.click(screen.getByRole('button', { name: 'Hub' }));
  expect(screen.getByRole('form', { name: 'The form of Hub' })).toHaveFocus();
});

test('after a save the button gets the focus as soon as it can be pressed again', async () => {
  const user = userEvent.setup();
  render(<Rows />);
  await user.click(screen.getByRole('button', { name: 'Hub' }));
  await user.click(screen.getByRole('button', { name: 'Save' }));
  const button = await screen.findByRole('button', { name: 'Hub' });
  expect(button).toBeDisabled();
  await expect.poll(() => document.activeElement).toBe(button);
});

test('someone who went on to something else keeps their place', async () => {
  const user = userEvent.setup();
  render(<Rows />);
  await user.click(screen.getByRole('button', { name: 'Hub' }));
  await user.click(screen.getByRole('button', { name: 'Save' }));
  await user.click(screen.getByRole('textbox', { name: 'Search' }));
  await expect.poll(() => screen.getByRole<HTMLButtonElement>('button', { name: 'Hub' }).disabled).toBe(false);
  expect(screen.getByRole('textbox', { name: 'Search' })).toHaveFocus();
});

test('a form that is open when the page opens does not take the focus', () => {
  render(<Rows start="Hub" />);
  expect(document.body).toHaveFocus();
});

function TakeOut() {
  const [note, setNote] = useState<string | null>(null);
  const line = useRef<HTMLParagraphElement>(null);
  useFocusWhenLost(note, line);
  return (
    <>
      {note === null && (
        <button type="button" onClick={() => setNote('It is taken out.')}>
          Take out
        </button>
      )}
      <button type="button" onClick={() => setNote('Nothing is taken out.')}>
        Keep
      </button>
      <p ref={line}>{note}</p>
    </>
  );
}

test('when the button that was pressed is gone, the focus goes to the note', async () => {
  render(<TakeOut />);
  await userEvent.click(screen.getByRole('button', { name: 'Take out' }));
  expect(screen.getByText('It is taken out.')).toHaveFocus();
});

test('when the button that was pressed is still there, it keeps the focus', async () => {
  render(<TakeOut />);
  await userEvent.click(screen.getByRole('button', { name: 'Keep' }));
  expect(screen.getByRole('button', { name: 'Keep' })).toHaveFocus();
});
