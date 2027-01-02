import type { ReactNode } from 'react';

/**
 * One line that opens on click: a step that is finished, or a part that is read only now and then.
 * The line says the title and its key fact ("Signed on Tue, Jan 12 · first payment $1,500"), so
 * most readers never need to open it. `level` is the heading the title is, in the page's order.
 */
export function Fold({
  title,
  fact,
  level = 4,
  open = false,
  children,
}: {
  title: ReactNode;
  fact?: ReactNode;
  level?: 2 | 3 | 4 | 5;
  open?: boolean;
  children: ReactNode;
}) {
  const Heading = `h${level}` as 'h2' | 'h3' | 'h4' | 'h5';
  return (
    <details className="fold" open={open || undefined}>
      <summary>
        <Heading className="fold-title">{title}</Heading>
        {fact && <span className="fold-fact">{fact}</span>}
      </summary>
      <div className="fold-body">{children}</div>
    </details>
  );
}
