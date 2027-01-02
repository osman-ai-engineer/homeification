import { useState, type FormEvent, type Ref } from 'react';
import { api, type OutletGuide as Guide, type Session } from '../../shared/api';
import { Answer, useLoaded } from '../../shared/useLoaded';
import { useFocusSwap } from '../../shared/useFocusSwap';
import { useWork } from '../../shared/useWork';
import { isSecondClick } from '../secondClick';

export const EDIT_GUIDE = 'product.outlet-guide.edit';

/** The guide as the customer's journey draws it: three columns, each ending with the one rule we follow. */
export function GuideColumns({ guide }: { guide: Guide }) {
  return (
    <div className="guide">
      {guide.columns.map((column) => (
        <div className="guide-column" key={column.behaviour}>
          <h4>{column.behaviour}</h4>
          <ul className="plain-list">
            {column.machines.map((machine) => (
              <li key={machine.id}>{machine.name}</li>
            ))}
            {column.machines.length === 0 && <li className="by-line">Nothing yet</li>}
          </ul>
          <p className="guide-rule">{column.rule}</p>
        </div>
      ))}
    </div>
  );
}

/** The guide beside the first call, so every customer gets the same advice. */
export function GuideBesideTheCall() {
  const [guide, again] = useLoaded(() => api.outletGuide());
  return (
    <aside className="beside" aria-labelledby="guide-beside">
      <h4 id="guide-beside" className="beside-title">
        The outlet guide
      </h4>
      <p className="quiet">Product and Services keeps it up to date. Use it for "Which plugs go off by themselves?"</p>
      <Answer loaded={guide} again={again} loading="Loading the outlet guide…">
        {(g) => <GuideColumns guide={g} />}
      </Answer>
    </aside>
  );
}

/**
 * The outlet guide's own page. Sales and Marketing reads it. The Product and Services roles that
 * keep it up to date also add, change and take out machines here.
 */
export function OutletGuidePage({ session }: { session: Session }) {
  const [guide, again, show] = useLoaded(() => api.outletGuide());
  const mayEdit = session.permissions.includes(EDIT_GUIDE);
  const [changing, setChanging] = useState<number | null>(null);
  const [done, setDone] = useState<string | null>(null);
  const { busy, error, setError, run } = useWork();
  const { opened, opener } = useFocusSwap(changing);

  async function act(work: () => Promise<Guide>, said: string): Promise<boolean> {
    setDone(null);
    return run(async () => {
      show(await work());
      setDone(said);
      setChanging(null);
    });
  }

  return (
    <section className="card" aria-labelledby="outlet-guide">
      <h2 id="outlet-guide">The outlet guide</h2>
      <p className="quiet">
        What a smart plug may do with each kind of machine. Every sales specialist uses this guide on the first call,
        so every customer gets the same advice. Product and Services keeps it up to date.
      </p>
      <Answer loaded={guide} again={again} loading="Loading the outlet guide…">
        {(g) => (
          <>
            <GuideColumns guide={g} />
            <p role="status" className={done ? 'done-note' : undefined}>
              {done}
            </p>
            {error && (
              <p className="form-error" role="alert">
                {error}
              </p>
            )}
            {!mayEdit && (
              <p className="quiet">
                Only the tangible products manager and specialists, and the chief product officer, change the guide.
              </p>
            )}
            {mayEdit && (
              <>
                <h3 className="work-title">Keep it up to date</h3>
                <div className="table-wrap">
                  <table className="stack">
                    <thead>
                      <tr>
                        <th scope="col">Machine</th>
                        <th scope="col">What it does</th>
                        <th scope="col">Change</th>
                      </tr>
                    </thead>
                    <tbody>
                      {g.columns.flatMap((column) =>
                        column.machines.map((machine) =>
                          changing === machine.id ? (
                            <tr key={machine.id}>
                              <td colSpan={3}>
                                <MachineForm
                                  ref={opened}
                                  title={`Change ${machine.name}`}
                                  columns={g.columns.map((c) => c.behaviour)}
                                  name={machine.name}
                                  behaviour={column.behaviour}
                                  busy={busy}
                                  save="Save"
                                  onSave={(name, behaviour) =>
                                    act(() => api.changeMachine(machine.id, name, behaviour), `Saved: ${name.trim()}.`)
                                  }
                                  onCancel={() => {
                                    setChanging(null);
                                    setError(null);
                                  }}
                                />
                              </td>
                            </tr>
                          ) : (
                            <tr key={machine.id}>
                              <th scope="row">{machine.name}</th>
                              <td data-label="What it does">{column.behaviour}</td>
                              <td data-label="Change">
                                <span className="row-buttons">
                                  <button
                                    type="button"
                                    className="button button-light button-small"
                                    disabled={busy}
                                    ref={opener(machine.id)}
                                    aria-label={`Change ${machine.name}`}
                                    onClick={() => {
                                      setChanging(machine.id);
                                      setDone(null);
                                      setError(null);
                                    }}
                                  >
                                    Change
                                  </button>
                                  <button
                                    type="button"
                                    className="button button-light button-small"
                                    disabled={busy}
                                    aria-label={`Take ${machine.name} out`}
                                    onClick={(event) => {
                                      if (!isSecondClick(event)) void act(() => api.removeMachine(machine.id), `Taken out of the guide: ${machine.name}.`);
                                    }}
                                  >
                                    Take out
                                  </button>
                                </span>
                              </td>
                            </tr>
                          ),
                        ),
                      )}
                    </tbody>
                  </table>
                </div>
                <MachineForm
                  key={g.columns.reduce((n, c) => n + c.machines.length, 0)}
                  title="Add a kind of machine"
                  columns={g.columns.map((c) => c.behaviour)}
                  name=""
                  behaviour=""
                  busy={busy}
                  save="Add to the guide"
                  onSave={(name, behaviour) => act(() => api.addMachine(name, behaviour), `Added to the guide: ${name.trim()}.`)}
                />
              </>
            )}
          </>
        )}
      </Answer>
    </section>
  );
}

function MachineForm({
  title,
  columns,
  name: startName,
  behaviour: startBehaviour,
  busy,
  save,
  onSave,
  onCancel,
  ref,
}: {
  title: string;
  columns: string[];
  name: string;
  behaviour: string;
  busy: boolean;
  save: string;
  onSave: (name: string, behaviour: string) => Promise<boolean>;
  onCancel?: () => void;
  ref?: Ref<HTMLFormElement>;
}) {
  const [name, setName] = useState(startName);
  const [behaviour, setBehaviour] = useState(startBehaviour);

  function submit(event: FormEvent) {
    event.preventDefault();
    void onSave(name, behaviour);
  }

  return (
    <form ref={ref} className="plain-form work-form" onSubmit={submit} noValidate aria-label={title}>
      <h4>{title}</h4>
      <div className="form-row">
        <label>
          Kind of machine
          <input type="text" value={name} maxLength={60} onChange={(e) => setName(e.target.value)} />
        </label>
        <label>
          What it does
          <select value={behaviour} onChange={(e) => setBehaviour(e.target.value)}>
            <option value="">Choose one</option>
            {columns.map((column) => (
              <option key={column} value={column}>
                {column}
              </option>
            ))}
          </select>
        </label>
      </div>
      <div className="actions">
        <button type="submit" className="button button-small" disabled={busy}>
          {save}
        </button>
        {onCancel && (
          <button type="button" className="button button-light button-small" disabled={busy} onClick={onCancel}>
            Cancel
          </button>
        )}
      </div>
    </form>
  );
}
