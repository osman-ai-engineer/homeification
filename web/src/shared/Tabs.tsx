import { useId, useRef, type KeyboardEvent, type ReactNode } from 'react';
import { useSearchParams } from 'react-router-dom';

/** One part of a page. `count` is a small number beside the name, such as how many emails. */
export type Tab = { key: string; label: string; count?: number; content: () => ReactNode };

/**
 * The parts of a long page, one visible at a time. The chosen part is kept in the address
 * (`?tab=help`), so loading the page again, or a link, opens the same part. The arrow keys, Home and
 * End move between the parts. A part is drawn the first time it is opened and then kept, so what
 * someone typed in it is still there when they come back.
 */
export function Tabs({ label, tabs, param = 'tab' }: { label: string; tabs: Tab[]; param?: string }) {
  const id = useId();
  const [search, setSearch] = useSearchParams();
  const asked = search.get(param);
  const chosen = tabs.find((tab) => tab.key === asked) ?? tabs[0];
  const drawn = useRef(new Set<string>()).current;
  const buttons = useRef<Record<string, HTMLButtonElement | null>>({});
  if (chosen === undefined) return null;
  drawn.add(chosen.key);

  function open(tab: Tab, focus = false) {
    setSearch(
      (before) => {
        const next = new URLSearchParams(before);
        if (tab.key === tabs[0].key) next.delete(param);
        else next.set(param, tab.key);
        return next;
      },
      { replace: true, preventScrollReset: true },
    );
    if (focus) buttons.current[tab.key]?.focus();
  }

  function onKey(event: KeyboardEvent) {
    const at = tabs.indexOf(chosen);
    const to =
      event.key === 'ArrowRight' ? (at + 1) % tabs.length
      : event.key === 'ArrowLeft' ? (at - 1 + tabs.length) % tabs.length
      : event.key === 'Home' ? 0
      : event.key === 'End' ? tabs.length - 1
      : -1;
    if (to < 0) return;
    event.preventDefault();
    open(tabs[to], true);
  }

  return (
    <div className="tabs">
      <div className="tab-row" role="tablist" aria-label={label} onKeyDown={onKey}>
        {tabs.map((tab) => (
          <button
            key={tab.key}
            type="button"
            role="tab"
            id={`${id}-tab-${tab.key}`}
            ref={(element) => {
              buttons.current[tab.key] = element;
            }}
            aria-selected={tab === chosen}
            aria-controls={`${id}-panel-${tab.key}`}
            tabIndex={tab === chosen ? 0 : -1}
            onClick={() => open(tab)}
          >
            {tab.label}
            {tab.count !== undefined && <span className="tab-count">{tab.count}</span>}
          </button>
        ))}
      </div>
      {tabs.map((tab) => (
        <div
          key={tab.key}
          role="tabpanel"
          id={`${id}-panel-${tab.key}`}
          aria-labelledby={`${id}-tab-${tab.key}`}
          className="tab-panel"
          hidden={tab !== chosen}
          tabIndex={tab === chosen ? 0 : undefined}
        >
          {drawn.has(tab.key) && tab.content()}
        </div>
      ))}
    </div>
  );
}
