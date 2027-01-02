import { act, fireEvent, render, screen } from '@testing-library/react';
import { NightStory } from './NightStory';

let frames: Map<number, FrameRequestCallback>;
let clock: number;

/** Lets the story play for some seconds, sixteen thousandths at a time, as a browser does. */
function play(seconds: number) {
  act(() => {
    for (const until = clock + seconds * 1000; clock < until; clock += 16) {
      const now = [...frames.values()];
      frames.clear();
      now.forEach((frame) => frame(clock));
    }
  });
}

function browser(lessMotion: boolean) {
  frames = new Map();
  clock = 0;
  let id = 0;
  vi.stubGlobal('matchMedia', () => ({ matches: lessMotion }));
  vi.stubGlobal('requestAnimationFrame', (frame: FrameRequestCallback) => (frames.set(++id, frame), id));
  vi.stubGlobal('cancelAnimationFrame', (which: number) => frames.delete(which));
}
afterEach(() => vi.unstubAllGlobals());

const bar = () => screen.getByRole('slider', { name: 'Move through the story' });
const move = (to: number) => fireEvent.change(bar(), { target: { value: String(to) } });
const at = () => Number((bar() as HTMLInputElement).value);

test('it plays by itself, and the button pauses it and goes on', () => {
  browser(false);
  render(<NightStory inView />);
  expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent('We make your home smart, starting with the home you have.');
  play(5);
  expect(screen.getByText('Maya puts the kids to bed.')).toBeInTheDocument();

  fireEvent.click(screen.getByRole('button', { name: 'Pause' }));
  const stopped = at();
  play(3);
  expect(at()).toBe(stopped);

  fireEvent.click(screen.getByRole('button', { name: 'Play' }));
  play(3);
  expect(at()).toBeGreaterThan(stopped + 2);
});

test('a click on the house pauses it, and at the end starts it again', () => {
  browser(false);
  const { container } = render(<NightStory inView />);
  const house = container.querySelector('.night-screen')!;
  play(5);
  fireEvent.click(house);
  expect(screen.getByRole('button', { name: 'Play' })).toBeInTheDocument();
  fireEvent.click(house);

  move(60.5);
  play(2);
  expect(screen.getByText('Your home, looking after itself.')).toBeInTheDocument();
  expect(screen.queryByRole('button')).not.toBeInTheDocument();
  fireEvent.click(house);
  play(1);
  expect(at()).toBeLessThan(2);
});

test('the numbers show once, and what stays on is named', () => {
  browser(false);
  const { container } = render(<NightStory inView />);
  const words = () => container.querySelector('.night-copy')!.textContent;
  move(20);
  expect(words()).not.toMatch(/\d/);
  move(27);
  expect(words()).toContain('12 lights4 devices4 stair trips');
  move(44);
  expect(words()).not.toMatch(/\d/);
  move(51);
  expect(words()).toContain('Fridge. Wi-Fi. The kids’ lamps.');
  expect(bar()).toHaveAttribute('aria-valuetext', 'What matters stays on.');
});

test('it waits while it is off the screen', () => {
  browser(false);
  const page = render(<NightStory inView />);
  play(5);
  const left = at();
  page.rerender(<NightStory inView={false} />);
  play(5);
  expect(at()).toBe(left);
  page.rerender(<NightStory inView />);
  play(2);
  expect(at()).toBeGreaterThan(left + 1);
});

test('with less motion it shows the finished picture, and moves only when asked', () => {
  browser(true);
  render(<NightStory inView />);
  expect(screen.getByText('Your home, looking after itself.')).toBeInTheDocument();
  move(27);
  play(3);
  expect(at()).toBe(27);
  expect(screen.getByRole('button', { name: 'Play' })).toBeInTheDocument();
});
