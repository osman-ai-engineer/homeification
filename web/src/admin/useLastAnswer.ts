import { useState } from 'react';
import type { Loaded } from '../shared/useLoaded';

/**
 * The newest answer that arrived, also while the next one is loading. A button that asks for another
 * week or another page is drawn from it, so the button stays on the page and keeps the focus.
 */
export function useLastAnswer<T>(loaded: Loaded<T>): T | null {
  const [last, setLast] = useState<{ data: T } | null>(null);
  if (loaded.state === 'ready' && loaded.data !== last?.data) setLast({ data: loaded.data });
  return last === null ? null : last.data;
}
