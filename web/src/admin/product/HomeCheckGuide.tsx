import { useState, type FormEvent, type Ref } from 'react';
import { Link } from 'react-router-dom';
import { api, type HomeCheckGuide, type HomeCheckStep, type Session } from '../../shared/api';
import { Answer, useLoaded } from '../../shared/useLoaded';
import { useFocusSwap } from '../../shared/useFocusSwap';
import { useWork } from '../../shared/useWork';
import { isSecondClick } from '../secondClick';

export const EDIT_HOME_CHECK_GUIDE = 'product.home-check-guide.edit';

/**
 * "Check your home yourself", as Product and Services keeps it. Everyone in the department reads
 * it here; the roles that design the home check also change its steps.
 */
export function HomeCheckGuidePage({ session }: { session: Session }) {
  const [guide, again, show] = useLoaded(() => api.homeCheckGuide());
  const mayEdit = session.permissions.includes(EDIT_HOME_CHECK_GUIDE);
  const [changing, setChanging] = useState<number | null>(null);
  const [done, setDone] = useState<string | null>(null);
  const { busy, error, setError, run } = useWork();
  const { opened, opener } = useFocusSwap(changing);

  async function act(work: () => Promise<HomeCheckGuide>, said: string): Promise<boolean> {
    setDone(null);
    return run(async () => {
      show(await work());
      setDone(said);
      setChanging(null);
    });
  }

  return (
    <section className="card" aria-labelledby="home-check-guide">
      <h2 id="home-check-guide">Check your home yourself</h2>
      <p className="quiet">
        The guide a customer follows for the free first check. Anyone can read it{' '}
        <Link to="/check-your-home">on the website</Link>. The Services team keeps it up to date.
      </p>
      <Answer loaded={guide} again={again} loading="Loading the guide…">
        {(g) => (
          <>
            {g.steps.length === 0 ? (
              <p className="empty">The guide has no steps yet.</p>
            ) : (
              <ol className="check-steps" aria-label="The steps of the check">
                {g.steps.map((step) => (
                  <li key={step.id}>
                    {step.whatToDo}
                    {step.whatToPhotograph && <span className="by-line"> What to photograph: {step.whatToPhotograph}</span>}
                  </li>
                ))}
              </ol>
            )}
            <p role="status" className={done ? 'done-note' : undefined}>
              {done}
            </p>
            {error && (
              <p className="form-error" role="alert">
                {error}
              </p>
            )}
            {!mayEdit && (
              <p className="quiet">Only the services manager and specialists, and the chief product officer, change the guide.</p>
            )}
            {mayEdit && (
              <>
                <h3 className="work-title">Keep it up to date</h3>
                {g.steps.map((step) =>
                  changing === step.id ? (
                    <StepForm
                      key={step.id}
                      ref={opened}
                      title={`Change step ${step.position}`}
                      step={step}
                      steps={g.steps.length}
                      busy={busy}
                      save="Save the step"
                      onSave={(what, photo, position) =>
                        act(() => api.changeHomeCheckStep(step.id, what, photo, position), `Saved step ${position}.`)
                      }
                      onCancel={() => {
                        setChanging(null);
                        setError(null);
                      }}
                    />
                  ) : (
                    <div className="row-line" key={step.id}>
                      <span className="long-words">
                        {step.position}. {step.whatToDo}
                      </span>
                      <span className="row-buttons">
                        <button
                          type="button"
                          className="button button-light button-small"
                          disabled={busy}
                          ref={opener(step.id)}
                          aria-label={`Change step ${step.position}`}
                          onClick={() => {
                            setChanging(step.id);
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
                          aria-label={`Take step ${step.position} out`}
                          onClick={(event) => {
                            if (!isSecondClick(event)) void act(() => api.removeHomeCheckStep(step.id), `Taken out of the guide: step ${step.position}.`);
                          }}
                        >
                          Take out
                        </button>
                      </span>
                    </div>
                  ),
                )}
                <StepForm
                  key={`new-${g.steps.length}`}
                  title="Add a step"
                  steps={g.steps.length}
                  busy={busy}
                  save="Add to the guide"
                  onSave={(what, photo) => act(() => api.addHomeCheckStep(what, photo), 'Added to the guide, as the last step.')}
                />
              </>
            )}
          </>
        )}
      </Answer>
    </section>
  );
}

function StepForm({
  title,
  step,
  steps,
  busy,
  save,
  onSave,
  onCancel,
  ref,
}: {
  title: string;
  step?: HomeCheckStep;
  steps: number;
  busy: boolean;
  save: string;
  onSave: (whatToDo: string, whatToPhotograph: string, position: number) => Promise<boolean>;
  onCancel?: () => void;
  ref?: Ref<HTMLFormElement>;
}) {
  const [what, setWhat] = useState(step?.whatToDo ?? '');
  const [photo, setPhoto] = useState(step?.whatToPhotograph ?? '');
  const [position, setPosition] = useState(String(step?.position ?? steps + 1));

  function submit(event: FormEvent) {
    event.preventDefault();
    void onSave(what, photo, Number(position));
  }

  return (
    <form ref={ref} className="plain-form work-form" onSubmit={submit} noValidate aria-label={title}>
      <h4>{title}</h4>
      <label>
        What the customer does
        <textarea rows={2} value={what} maxLength={300} onChange={(e) => setWhat(e.target.value)} />
      </label>
      <div className="form-row">
        <label>
          What to photograph
          <span className="hint">Only for a step with photos. You may leave it empty.</span>
          <input type="text" value={photo} maxLength={300} onChange={(e) => setPhoto(e.target.value)} />
        </label>
        {step && (
          <label>
            Its place in the order
            <select value={position} onChange={(e) => setPosition(e.target.value)}>
              {Array.from({ length: steps }, (_, index) => (
                <option key={index + 1} value={index + 1}>
                  Step {index + 1}
                </option>
              ))}
            </select>
          </label>
        )}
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
