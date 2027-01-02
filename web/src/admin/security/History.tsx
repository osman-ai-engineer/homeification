import { useRef, useState, type FormEvent } from 'react';
import { api, type HistoryFilters } from '../../shared/api';
import { Pager } from '../../shared/Pager';
import { Answer, useLoaded } from '../../shared/useLoaded';
import { whenExactly } from '../../shared/words';
import { useLastAnswer } from '../useLastAnswer';

/** The backend sends 50 lines at a time. The page shows them in two halves, so it stays short. */
const LINES_A_PAGE = 25;

const EVERYTHING: HistoryFilters = { who: '', role: '', what: '', day: '', refused: false, page: 1 };

/**
 * The history: every change, with who made it and in which role, the newest first. Read only: a
 * line is never changed or deleted. Something that was tried and refused is marked.
 */
export function History() {
  const [typed, setTyped] = useState<HistoryFilters>(EVERYTHING);
  const [asked, setAsked] = useState<HistoryFilters>(EVERYTHING);
  const [history, again] = useLoaded(() => api.history(asked), [asked]);
  const last = useLastAnswer(history);
  const top = useRef<HTMLParagraphElement>(null);
  // Which half of the 50 lines the backend sent is shown: the first, or the second.
  const [second, setSecond] = useState(false);

  // The page the reader asked for, counted in halves. It is known before its lines are here.
  const page = (asked.page - 1) * 2 + (second ? 2 : 1);

  function search(event: FormEvent) {
    event.preventDefault();
    setAsked({ ...typed, page: 1 });
    setSecond(false);
  }

  function set<K extends keyof HistoryFilters>(key: K, value: HistoryFilters[K]) {
    setTyped((before) => ({ ...before, [key]: value }));
  }

  return (
    <section className="card" aria-labelledby="history">
      <h2 id="history">History</h2>
      <p className="quiet">
        Who did what, and in which role. Nothing here can be changed. The time is the computer's own time, shown as the office clock
        shows it.
      </p>
      <form className="plain-form" onSubmit={search} aria-label="Filter the history">
        <div className="form-row">
          <label>
            Person
            <input type="search" value={typed.who} maxLength={100} onChange={(e) => set('who', e.target.value)} />
          </label>
          <label>
            Role
            <input type="search" value={typed.role} maxLength={100} onChange={(e) => set('role', e.target.value)} />
          </label>
          <label>
            What they did
            <input type="search" value={typed.what} maxLength={100} onChange={(e) => set('what', e.target.value)} />
          </label>
          <label>
            Day
            <input type="date" value={typed.day} onChange={(e) => set('day', e.target.value)} />
          </label>
        </div>
        <label className="choice">
          <input type="checkbox" checked={typed.refused} onChange={(e) => set('refused', e.target.checked)} />
          Only what was refused
        </label>
        <div className="actions">
          <button type="submit" className="button">
            Show
          </button>
          <button
            type="button"
            className="button button-light"
            onClick={() => {
              setTyped(EVERYTHING);
              setAsked(EVERYTHING);
              setSecond(false);
            }}
          >
            Show everything
          </button>
        </div>
      </form>
      <Answer loaded={history} again={again} loading="Loading the history…">
        {(h) => (
          <>
            <p role="status" className="search-status" ref={top}>
              {h.found === 0 ? 'No line fits.' : `${h.found.toLocaleString('en-US')} ${h.found === 1 ? 'line' : 'lines'}, the newest first. Page ${page} of ${Math.ceil(h.found / LINES_A_PAGE)}.`}
            </p>
            {h.lines.length > 0 && (
              <div className="table-wrap">
                <table className="stack compact" aria-label="History">
                  <thead>
                    <tr>
                      <th scope="col">When</th>
                      <th scope="col">Who</th>
                      <th scope="col">Role</th>
                      <th scope="col">What</th>
                      <th scope="col">About</th>
                    </tr>
                  </thead>
                  <tbody>
                    {h.lines.slice(second ? LINES_A_PAGE : 0, second ? undefined : LINES_A_PAGE).map((line) => (
                      <tr key={line.id} className={line.refused ? 'refused-line' : undefined}>
                        <th scope="row">{whenExactly(line.at)}</th>
                        <td data-label="Who">{line.who}</td>
                        <td data-label="Role">{line.role ?? ''}</td>
                        <td data-label="What" className="long-words">
                          <span>
                            {line.refused && <span className="tag tag-late">Refused</span>} {line.what}
                          </span>
                        </td>
                        <td data-label="About" className="long-words">
                          {line.record ?? ''}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </>
        )}
      </Answer>
      {last && (
        <Pager
          label="Pages of the history"
          page={page}
          total={last.found}
          size={LINES_A_PAGE}
          top={top}
          onPage={(next) => {
            setSecond(next % 2 === 0);
            if (Math.ceil(next / 2) !== asked.page) setAsked({ ...asked, page: Math.ceil(next / 2) });
          }}
        />
      )}
    </section>
  );
}
