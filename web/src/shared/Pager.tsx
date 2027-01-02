import { useEffect, useRef, useState, type ReactNode, type RefObject } from 'react';

/** How many rows of a long list are shown at a time. */
export const PAGE_SIZE = 20;

/** The page numbers to show: all of them when there are few, and otherwise the ends and the ones around `page`. */
export function pageNumbers(page: number, pages: number): (number | 'gap')[] {
  if (pages <= 7) return Array.from({ length: pages }, (_, index) => index + 1);
  const near = [1, page - 1, page, page + 1, pages].filter((n) => n >= 1 && n <= pages);
  const numbers: (number | 'gap')[] = [];
  for (const n of [...new Set(near)].sort((a, b) => a - b)) {
    const last = numbers[numbers.length - 1];
    if (typeof last === 'number' && n - last === 2) numbers.push(last + 1);
    else if (typeof last === 'number' && n - last > 2) numbers.push('gap');
    numbers.push(n);
  }
  return numbers;
}

/**
 * Cuts a list that is already loaded into pages. Whenever one of `startOver` changes, such as the
 * words of a search, the first page shows again. `top` goes on the list, so a new page starts at its top.
 */
export function usePages<T>(rows: T[], startOver: unknown[] = [], size = PAGE_SIZE) {
  const [asked, setAsked] = useState(1);
  const top = useRef<HTMLDivElement>(null);
  useEffect(() => setAsked(1), startOver);
  const pages = Math.max(1, Math.ceil(rows.length / size));
  // A list that got shorter, because a row left it, never shows a page that is no longer there.
  const page = Math.min(asked, pages);
  return { shown: rows.slice((page - 1) * size, page * size), page, total: rows.length, size, top, onPage: setAsked };
}

/**
 * "Showing 1 to 20 of 100", with Previous, Next and the page numbers. With one page it only says
 * nothing: the list is whole. `label` names the list for a screen reader, such as "Pages of who is who".
 */
export function Pager({
  label,
  page,
  total,
  size = PAGE_SIZE,
  top,
  onPage,
}: {
  label: string;
  page: number;
  total: number;
  size?: number;
  top?: RefObject<HTMLElement | null>;
  onPage: (page: number) => void;
}) {
  const pages = Math.max(1, Math.ceil(total / size));
  if (pages <= 1) return null;
  const from = (page - 1) * size + 1;
  const to = Math.min(total, page * size);

  function go(next: number) {
    onPage(next);
    // The new page starts at the top of the list, not where the last one ended.
    const list = top?.current;
    if (list && typeof list.scrollIntoView === 'function' && list.getBoundingClientRect().top < 0) list.scrollIntoView({ block: 'start' });
  }

  return (
    <nav className="pager" aria-label={label}>
      <p className="pager-showing" role="status">
        Showing {from.toLocaleString('en-US')} to {to.toLocaleString('en-US')} of {total.toLocaleString('en-US')}
      </p>
      <ul className="pager-pages">
        <li>
          <button type="button" className="pager-button" disabled={page <= 1} onClick={() => go(page - 1)}>
            Previous
          </button>
        </li>
        {pageNumbers(page, pages).map((n, index) =>
          n === 'gap' ? (
            <li key={`gap-${index}`} className="pager-gap" aria-hidden="true">
              …
            </li>
          ) : (
            <li key={n} className="pager-number">
              <button
                type="button"
                className="pager-button"
                aria-label={`Page ${n}`}
                aria-current={n === page ? 'page' : undefined}
                onClick={() => go(n)}
              >
                {n}
              </button>
            </li>
          ),
        )}
        <li>
          <button type="button" className="pager-button" disabled={page >= pages} onClick={() => go(page + 1)}>
            Next
          </button>
        </li>
      </ul>
    </nav>
  );
}

/**
 * A list in pages: `children` draws the rows of the page that is open, and the pager stands under
 * them. `startOver` is what the list was searched with: when it changes, the first page shows again.
 */
export function Paged<T>({
  rows,
  label,
  startOver = [],
  size = PAGE_SIZE,
  children,
}: {
  rows: T[];
  label: string;
  startOver?: unknown[];
  size?: number;
  children: (shown: T[], first: number) => ReactNode;
}) {
  const pages = usePages(rows, startOver, size);
  return (
    <>
      <div ref={pages.top}>{children(pages.shown, (pages.page - 1) * size)}</div>
      <Pager label={label} page={pages.page} total={pages.total} size={size} top={pages.top} onPage={pages.onPage} />
    </>
  );
}
