import { useCallback, useEffect, useRef, type RefObject } from 'react';

type Key = string | number | boolean | null;

/** Nothing has the focus: what had it is gone from the page. */
function focusIsLost(): boolean {
  return document.activeElement === null || document.activeElement === document.body;
}

/** A heading, a note or a group can't take the focus by itself. It can once it has this tabindex, and Tab still skips it. */
function focusOn(target: HTMLElement, options?: FocusOptions) {
  target.tabIndex = -1;
  target.focus(options);
}

/**
 * Keeps the keyboard's place when a button makes way for the form it opens. The focus goes to the
 * heading of what opened (or to all of it, when it has no heading), and back to the button once it
 * is closed or saved. `open` says what is open now: true, or which row. It is false or null when
 * nothing is. Give `opened` to what opens, and `opener` to the button, with its row when it has one.
 * The focus never moves while it is somewhere else, and not when the page opens.
 */
export function useFocusSwap<T extends HTMLElement = HTMLFormElement>(open: Key) {
  const opened = useRef<T>(null);
  const openers = useRef(new Map<Key, HTMLButtonElement>());
  const before = useRef(open);
  const goBackTo = useRef<Key>(null);

  // After every render: the button can't take the focus until the work that closed the form has ended.
  useEffect(() => {
    if (before.current !== open) {
      const isOpen = open !== null && open !== false;
      goBackTo.current = isOpen ? null : before.current;
      before.current = open;
      if (isOpen && opened.current && focusIsLost()) {
        focusOn(opened.current.querySelector<HTMLElement>('h2, h3, h4') ?? opened.current);
      }
    }
    if (goBackTo.current === null) return;
    const button = openers.current.get(goBackTo.current);
    if (!button || !focusIsLost()) goBackTo.current = null;
    else if (!button.disabled) {
      button.focus();
      goBackTo.current = null;
    }
  });

  const opener = useCallback(
    (key: Key = true) =>
      (button: HTMLButtonElement | null) => {
        if (button) openers.current.set(key, button);
        else openers.current.delete(key);
      },
    [],
  );
  return { opened, opener };
}

/**
 * For work that takes its own button away: when `news` changes and nothing has the focus any more,
 * the focus goes to `target`, such as the note that says the work is done. The page doesn't scroll.
 */
export function useFocusWhenLost(news: string | boolean | null, target: RefObject<HTMLElement | null>) {
  const before = useRef(news);
  useEffect(() => {
    if (before.current === news) return;
    before.current = news;
    if (news && target.current && focusIsLost()) focusOn(target.current, { preventScroll: true });
  }, [news, target]);
}
