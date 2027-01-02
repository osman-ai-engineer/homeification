import { useState, type FormEvent } from 'react';
import { api, type AgreementTermsPage } from '../../shared/api';
import { AgreementText } from '../../shared/AgreementText';
import { Answer, useLoaded } from '../../shared/useLoaded';
import { useFocusSwap } from '../../shared/useFocusSwap';
import { useWork } from '../../shared/useWork';
import { day, when } from '../../shared/words';

/**
 * Legal and Compliance's terms of the customer agreement. Every version is kept, with the day from
 * which it is valid. A version is never changed: the Legal team adds a new one.
 */
export function AgreementTermsView() {
  const [terms, again, show] = useLoaded(() => api.agreementTerms());

  return (
    <section className="card" aria-labelledby="agreement-terms">
      <div className="card-top">
        <h2 id="agreement-terms">The agreement's terms</h2>
        <button type="button" className="button button-light button-small" onClick={again}>
          Look again
        </button>
      </div>
      <p className="quiet">
        These are the terms under every customer agreement, below the lines that say what the customer gets, what it
        costs, when they pay and how they can cancel. A customer signs the version that is valid that day. A signed
        agreement keeps the words it was signed with, so a version is never changed or deleted.
      </p>
      <Answer loaded={terms} again={again} loading="Loading the terms…">
        {(page) => (
          <>
            {page.versions.map((version) => (
              <article className="quote" key={version.id} aria-label={`Version ${version.version}`}>
                <h3>
                  Version {version.version}{' '}
                  {version.current ? (
                    <span className="tag">Customers sign this one today</span>
                  ) : version.validFrom > page.today ? (
                    <span className="tag tag-quiet">Not valid yet</span>
                  ) : (
                    <span className="tag tag-quiet">Replaced</span>
                  )}
                </h3>
                <p className="quiet">
                  Valid from {day(version.validFrom)}.{' '}
                  {version.writtenBy
                    ? `${version.writtenBy} added it on ${when(version.writtenAt)}.`
                    : 'The company started with it.'}
                </p>
                <details open={version.current}>
                  <summary>Read version {version.version}</summary>
                  <AgreementText text={version.text} />
                </details>
              </article>
            ))}
            {page.youMayWrite ? (
              <NewVersion page={page} onAdded={show} />
            ) : (
              <p className="quiet">The Legal team writes the agreement: its manager and its specialist add a new version.</p>
            )}
          </>
        )}
      </Answer>
    </section>
  );
}

function NewVersion({ page, onAdded }: { page: AgreementTermsPage; onAdded: (page: AgreementTermsPage) => void }) {
  const newest = page.versions[0];
  const [text, setText] = useState('');
  const [from, setFrom] = useState('');
  const [sure, setSure] = useState(false);
  const [done, setDone] = useState<string | null>(null);
  const { busy, error, setError, run } = useWork();
  const { opened, opener } = useFocusSwap<HTMLDivElement>(sure);
  const next = (newest?.version ?? 0) + 1;

  function check(event: FormEvent) {
    event.preventDefault();
    setDone(null);
    if (text.trim() === '') return setError('Write the terms.');
    if (from === '') return setError('From which day are these terms valid? Pick a day.');
    setError(null);
    setSure(true);
  }

  return (
    <form className="plain-form work-form" aria-label="Add a new version" noValidate onSubmit={check}>
      <h3 className="work-title">Add version {next}</h3>
      <p>
        Write the whole text, not only what changes. A line in capital letters becomes a heading. Use plain words: a
        customer reads this before signing.
      </p>
      {done && (
        <p role="status" className="done-note">
          {done}
        </p>
      )}
      <label>
        The terms
        <textarea rows={12} value={text} maxLength={20000} disabled={busy || sure} onChange={(e) => setText(e.target.value)} />
      </label>
      {newest && (
        <div className="actions">
          <button type="button" className="button button-light button-small" disabled={busy || sure} onClick={() => setText(newest.text)}>
            Start from version {newest.version}
          </button>
        </div>
      )}
      <label>
        Valid from
        <span className="hint">Today or a later day, and later than version {newest?.version}.</span>
        <input type="date" value={from} min={page.today} disabled={busy || sure} onChange={(e) => setFrom(e.target.value)} />
      </label>
      {error && (
        <p className="form-error" role="alert">
          {error}
        </p>
      )}
      {!sure ? (
        <div className="actions">
          <button type="submit" className="button" ref={opener()}>
            Add version {next}
          </button>
        </div>
      ) : (
        <div ref={opened} className="confirm" role="group" aria-label="Are you sure?">
          <p>
            <strong>Are you sure?</strong> From {day(from)}, every customer who signs gets version {next}. A version
            can't be changed or taken back afterwards: only a newer version replaces it.
          </p>
          <div className="actions">
            <button
              type="button"
              className="button"
              disabled={busy}
              onClick={async () => {
                await run(async () => {
                  onAdded(await api.addAgreementTerms(text, from));
                  setDone(`Version ${next} is added. It is valid from ${day(from)}.`);
                  setText('');
                  setFrom('');
                });
                setSure(false);
              }}
            >
              {busy ? 'Adding…' : `Yes, add version ${next}`}
            </button>
            <button type="button" className="button button-light" disabled={busy} onClick={() => setSure(false)}>
              Go back
            </button>
          </div>
        </div>
      )}
    </form>
  );
}
