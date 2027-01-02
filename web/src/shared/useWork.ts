import { useCallback, useEffect, useRef, useState } from 'react';
import { messageOf } from './useLoaded';

/**
 * One piece of work a button starts. A second click while the first is still on its way does
 * nothing, and what the backend refuses is kept as `error`, in its own words.
 */
export function useWork() {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const working = useRef(false);

  const run = useCallback(async (work: () => Promise<void>): Promise<boolean> => {
    if (working.current) return false;
    working.current = true;
    setBusy(true);
    setError(null);
    try {
      await work();
      return true;
    } catch (e) {
      setError(messageOf(e));
      return false;
    } finally {
      working.current = false;
      setBusy(false);
    }
  }, []);

  return { busy, error, setError, run };
}

/**
 * A rest of three seconds for a button that turns into the next payment as soon as one is paid, so
 * the second click of a double click doesn't pay that one too.
 */
export function useRest(): [resting: boolean, startResting: () => void] {
  const [resting, setResting] = useState(false);
  const timer = useRef<ReturnType<typeof setTimeout> | undefined>(undefined);
  useEffect(() => () => clearTimeout(timer.current), []);
  const startResting = useCallback(() => {
    setResting(true);
    clearTimeout(timer.current);
    timer.current = setTimeout(() => setResting(false), 3000);
  }, []);
  return [resting, startResting];
}
