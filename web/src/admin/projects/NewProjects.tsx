import { Link, useNavigate } from 'react-router-dom';
import { api, type NewProject, type Session } from '../../shared/api';
import { Paged } from '../../shared/Pager';
import { Answer, useLoaded } from '../../shared/useLoaded';
import { useWork } from '../../shared/useWork';
import { dollars, when, weekday } from '../../shared/words';

const RUN = 'projects.run';

/**
 * Project Management's first page: the requests that are signed and paid. From that moment the
 * department has the request, until a project specialist takes it and runs it to the last test.
 */
export function NewProjects({ portalKey, session }: { portalKey: string; session: Session }) {
  const [projects, again] = useLoaded(() => api.newProjects());
  const { busy, error, run } = useWork();
  const navigate = useNavigate();
  const mayTake = session.permissions.includes(RUN);

  function take(project: NewProject) {
    void run(async () => {
      await api.projectAction(project.requestId, 'take');
      navigate(`/portal/${portalKey}/projects/${project.requestId}`);
    });
  }

  return (
    <section className="card" aria-labelledby="new-projects">
      <div className="card-top">
        <h2 id="new-projects">New projects</h2>
        <button type="button" className="button button-light button-small" onClick={again}>
          Look again
        </button>
      </div>
      <p className="quiet">
        These customers signed their agreement, paid the first half and picked a day. Project Management has their
        request now. The longest wait is first. A project specialist takes a project, and runs it to the last test.
      </p>
      {error && (
        <p className="form-error" role="alert">
          {error} <button type="button" className="button button-light button-small" onClick={again}>Look again</button>
        </p>
      )}
      <Answer loaded={projects} again={again} loading="Loading the new projects…">
        {(rows) =>
          rows.length === 0 ? (
            <p className="empty">No new project is waiting.</p>
          ) : (
            <Paged rows={rows} label="Pages of the new projects">
              {(shown) => (
                <div className="table-wrap">
                  <table className="stack" aria-label="New projects">
                    <thead>
                      <tr>
                        <th scope="col">Customer</th>
                        <th scope="col">Signed and paid</th>
                        <th scope="col">Installation day</th>
                        <th scope="col">Home</th>
                        <th scope="col">Price</th>
                        <th scope="col">Paid so far</th>
                        <th scope="col">Take</th>
                      </tr>
                    </thead>
                    <tbody>
                      {shown.map((project) => (
                        <tr key={project.requestId}>
                          <th scope="row">
                            <Link to={`/portal/${portalKey}/customers/${project.customerId}`}>{project.customer}</Link>
                          </th>
                          <td data-label="Signed and paid" className="no-wrap">
                            {when(project.since)}
                          </td>
                          <td data-label="Installation day">{weekday(project.day)}</td>
                          <td data-label="Home" className="long-words">
                            {project.address ?? `Zip code ${project.zipCode}`}
                          </td>
                          <td data-label="Price">{dollars(project.totalCents)}</td>
                          <td data-label="Paid so far">{dollars(project.paidCents)}</td>
                          <td data-label="Take">
                            {mayTake ? (
                              <button
                                type="button"
                                className="button button-small"
                                disabled={busy}
                                aria-label={`Take the project of ${project.customer}`}
                                onClick={() => take(project)}
                              >
                                Take this project
                              </button>
                            ) : (
                              'A project specialist takes it'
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
