import { api } from '../../shared/api';
import { Paged } from '../../shared/Pager';
import { Answer, useLoaded } from '../../shared/useLoaded';
import { when } from '../../shared/words';

/**
 * The runs of the tests, newest first: which tests, of which version, when, and how many passed
 * and failed. A run adds its own line when it is over. Nothing here can be changed.
 */
export function TestResults() {
  const [results, again] = useLoaded(() => api.testResults());

  return (
    <section className="card" aria-labelledby="test-results">
      <div className="card-top">
        <h2 id="test-results">Test results</h2>
        <button type="button" className="button button-light button-small" onClick={again}>
          Look again
        </button>
      </div>
      <p className="quiet">
        Every step of the customer's journey and every "what if" is tested automatically before a new version goes
        live. Each run of the tests adds a line here when it is over. A line is never changed.
      </p>
      <Answer loaded={results} again={again} loading="Loading the test results…">
        {(list) =>
          list.length === 0 ? (
            <p className="empty">No run of the tests is written down yet.</p>
          ) : (
            <Paged rows={list} label="Pages of the test results">
              {(shown) => (
                <div className="table-wrap">
                  <table className="stack" aria-label="Test results">
                    <thead>
                      <tr>
                        <th scope="col">When</th>
                        <th scope="col">Which tests</th>
                        <th scope="col">Version</th>
                        <th scope="col">Passed</th>
                        <th scope="col">Failed</th>
                        <th scope="col">Result</th>
                      </tr>
                    </thead>
                    <tbody>
                      {shown.map((run) => (
                        <tr key={run.id}>
                          <th scope="row">{when(run.ranAt)}</th>
                          <td data-label="Which tests">{WHICH[run.suite] ?? run.suite}</td>
                          <td data-label="Version">{run.version}</td>
                          <td data-label="Passed">{run.passed}</td>
                          <td data-label="Failed">{run.failed}</td>
                          <td data-label="Result">
                            {run.failed === 0 ? (
                              <span className="tag tag-good">All passed</span>
                            ) : (
                              <span className="tag tag-bad">{run.failed} failed</span>
                            )}
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </Paged>
          )
        }
      </Answer>
    </section>
  );
}

const WHICH: Record<string, string> = {
  Backend: 'The backend, against a real database',
  Pages: "The website's pages",
  Browser: 'The whole thing, in a real browser',
};
