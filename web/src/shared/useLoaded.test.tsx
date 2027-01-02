import { act, renderHook, waitFor } from '@testing-library/react';
import { expect, test } from 'vitest';
import { useLoaded } from './useLoaded';

// Two answers about the same thing can arrive in the wrong order. The page shows the newest.

test('what a change answered stays, when the first question is answered later', async () => {
  let arrive: (value: string) => void = () => {};
  const { result } = renderHook(() => useLoaded(() => new Promise<string>((resolve) => (arrive = resolve))));
  act(() => result.current[2]('after the change'));
  await act(async () => arrive('before the change'));
  expect(result.current[0]).toEqual({ state: 'ready', data: 'after the change' });
});

test('asking again after a change shows the new answer', async () => {
  const answers = ['first', 'third'];
  const { result } = renderHook(() => useLoaded(() => Promise.resolve(answers.shift())));
  await waitFor(() => expect(result.current[0]).toEqual({ state: 'ready', data: 'first' }));
  act(() => result.current[2]('second'));
  act(() => result.current[1]());
  await waitFor(() => expect(result.current[0]).toEqual({ state: 'ready', data: 'third' }));
});
