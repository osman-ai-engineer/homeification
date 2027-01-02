import { useCallback, useEffect, useRef, useState, type ReactNode } from 'react';
import { ApiError } from './api';

/** What a page knows about something it asked the backend for. */
export type Loaded<T> =
  | { state: 'loading' }
  | { state: 'ready'; data: T }
  | { state: 'refused' }
  | { state: 'missing'; message: string }
  | { state: 'error'; message: string };

export function messageOf(error: unknown): string {
  return error instanceof ApiError ? error.message : 'Something went wrong. Please try again.';
}

/** Asks the backend once, and again whenever `again` is called or one of `inputs` changes. */
export function useLoaded<T>(ask: () => Promise<T>, inputs: unknown[] = []): [Loaded<T>, () => void, (data: T) => void] {
  const [loaded, setLoaded] = useState<Loaded<T>>({ state: 'loading' });
  const [turn, setTurn] = useState(0);
  // Each question and each `replace` gets a number. An answer that a newer one overtook is dropped.
  const newest = useRef(0);

  useEffect(() => {
    const mine = ++newest.current;
    setLoaded({ state: 'loading' });
    ask()
      .then((data) => mine === newest.current && setLoaded({ state: 'ready', data }))
      .catch((e) => {
        if (mine !== newest.current) return;
        if (e instanceof ApiError && e.status === 403) setLoaded({ state: 'refused' });
        else if (e instanceof ApiError && e.status === 404) setLoaded({ state: 'missing', message: e.message });
        else setLoaded({ state: 'error', message: messageOf(e) });
      });
    return () => {
      newest.current++;
    };
    // The caller says what the question depends on.
  }, [turn, ...inputs]);

  const again = useCallback(() => setTurn((n) => n + 1), []);
  const replace = useCallback((data: T) => {
    newest.current++;
    setLoaded({ state: 'ready', data });
  }, []);
  return [loaded, again, replace];
}

/**
 * The states every page has besides its own: loading, an error with a way to try again,
 * and a refusal. `children` draws the page once the answer is there.
 */
export function Answer<T>({
  loaded,
  again,
  loading = 'Loading…',
  children,
}: {
  loaded: Loaded<T>;
  again: () => void;
  loading?: string;
  children: (data: T) => ReactNode;
}) {
  if (loaded.state === 'loading') {
    return (
      <p className="waiting" role="status">
        {loading}
      </p>
    );
  }
  if (loaded.state === 'refused') {
    return (
      <p className="form-error" role="alert">
        This belongs to another role. Each role opens only its own pages.
      </p>
    );
  }
  if (loaded.state === 'missing') {
    return (
      <p className="form-error" role="alert">
        {loaded.message}
      </p>
    );
  }
  if (loaded.state === 'error') {
    return (
      <div className="form-error" role="alert">
        <p>{loaded.message}</p>
        <button type="button" className="button button-small" onClick={again}>
          Try again
        </button>
      </div>
    );
  }
  return <>{children(loaded.data)}</>;
}
