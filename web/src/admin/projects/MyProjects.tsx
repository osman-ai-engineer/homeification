import { Link } from 'react-router-dom';
import { api, type ProjectListed } from '../../shared/api';
import { Paged } from '../../shared/Pager';
import { Answer, useLoaded } from '../../shared/useLoaded';
import { weekday } from '../../shared/words';

/**
 * The projects that are running, with what is due on each. The reader's own are first. A project
 * specialist who is away is covered: another one, or the project manager, opens the project and takes it over.
 */
export function MyProjects({ portalKey }: { portalKey: string }) {
  const [projects, again] = useLoaded(() => api.projects());

  return (
    <section className="card" aria-labelledby="my-projects">
      <div className="card-top">
        <h2 id="my-projects">My projects</h2>
        <button type="button" className="button button-light button-small" onClick={again}>
          Look again
        </button>
      </div>
      <p className="quiet">
        A project runs from "Signed and paid" until the customer has signed their test list. Then you close it. Each row says what is due now. Open a project for its
        plan, its people, and its risks and problems.
      </p>
      <Answer loaded={projects} again={again} loading="Loading the projects…">
        {(rows) => {
          const toClose = rows.filter((row) => row.yours && row.status === 'Finished');
          const mine = rows.filter((row) => row.yours && row.status !== 'Finished');
          const others = rows.filter((row) => !row.yours);
          return (
            <>
              {toClose.length > 0 && (
                <>
                  <h3 className="work-title">Projects to close</h3>
                  <p className="quiet">The customer signed their list, and the home is finished. Open the project, and close it.</p>
                  <ProjectTable rows={toClose} portalKey={portalKey} label="Projects to close" />
                </>
              )}
              <h3 className="work-title">Projects you run</h3>
              {mine.length === 0 && toClose.length === 0 ? (
                <p className="empty">You run no project right now. Take one from "New projects".</p>
              ) : mine.length === 0 ? (
                <p className="empty">Every project you run is finished.</p>
              ) : (
                <ProjectTable rows={mine} portalKey={portalKey} label="Projects you run" />
              )}
              {others.length > 0 && (
                <>
                  <h3 className="work-title">Projects of your colleagues</h3>
                  <ProjectTable rows={others} portalKey={portalKey} label="Projects of your colleagues" />
                </>
              )}
            </>
          );
        }}
      </Answer>
    </section>
  );
}

function ProjectTable({ rows, portalKey, label }: { rows: ProjectListed[]; portalKey: string; label: string }) {
  return (
    <Paged rows={rows} label={`Pages of ${label.toLowerCase()}`}>
      {(shown) => (
        <div className="table-wrap">
          <table className="stack" aria-label={label}>
            <thead>
              <tr>
                <th scope="col">Customer</th>
                <th scope="col">Status</th>
                <th scope="col">What is due</th>
                <th scope="col">Installation day</th>
                <th scope="col">Waiting for</th>
                <th scope="col">Who runs it</th>
              </tr>
            </thead>
            <tbody>
              {shown.map((project) => (
                <tr key={project.requestId}>
                  <th scope="row">
                    <Link to={`/portal/${portalKey}/projects/${project.requestId}`}>{project.customer}</Link>
                  </th>
                  <td data-label="Status">{project.status}</td>
                  <td data-label="What is due">
                    <span>
                      {project.due ?? 'Nothing'} {project.late && <span className="tag tag-late">Late</span>}
                    </span>
                  </td>
                  <td data-label="Installation day">{project.day ? weekday(project.day) : 'No day'}</td>
                  <td data-label="Waiting for">{project.waitingFor ?? 'Nobody'}</td>
                  <td data-label="Who runs it">{project.runBy}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </Paged>
  );
}
