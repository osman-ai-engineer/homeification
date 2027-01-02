import { Link } from 'react-router-dom';
import { api, type JobRow } from '../../shared/api';
import { Answer, useLoaded } from '../../shared/useLoaded';
import { weekday } from '../../shared/words';

const AFTER_INSTALLING = ['Testing', 'Something to fix', 'Finished'];

/**
 * "My jobs": the installations the reader is on, today's first. After the installation, a job stays
 * here while the customer tests: a list with a No, a fix to plan and a fix for today come first.
 * Made for a phone, in a customer's home.
 */
export function JobsPage({ portalKey }: { portalKey: string }) {
  const [jobs, again] = useLoaded(() => api.jobs());

  return (
    <section className="card" aria-labelledby="jobs">
      <div className="card-top">
        <h2 id="jobs">My jobs</h2>
        <button type="button" className="button button-light button-small" onClick={again}>
          Look again
        </button>
      </div>
      <p className="quiet">
        The installations you are on. The installation specialist runs the job and marks each smart device. The other team
        member reads along. After the installation, the job stays here until the customer has signed their list.
      </p>
      <Answer loaded={jobs} again={again} loading="Loading your jobs…">
        {(rows) => {
          // A finished home is on this list only while a ticket's problem is open: Customer Service handed it over.
          const after = (row: JobRow) => AFTER_INSTALLING.includes(row.status);
          const toFix = rows.filter((row) => row.status === 'Something to fix' || row.status === 'Finished');
          const testing = rows.filter((row) => row.status === 'Testing');
          const today = rows.filter((row) => row.today && !after(row));
          const next = rows.filter((row) => !row.today && !after(row));
          return (
            <>
              {toFix.length > 0 && (
                <>
                  <h3 className="work-title">Something to fix</h3>
                  <p className="quiet">
                    A customer answered No on their list, or Customer Service handed over a problem from a ticket. Call them,
                    plan a time, and go back. A fix costs the customer nothing.
                  </p>
                  <JobList rows={toFix} portalKey={portalKey} label="Something to fix" />
                </>
              )}
              <h3 className="work-title">Today</h3>
              {today.length === 0 ? <p className="empty">You have no job today.</p> : <JobList rows={today} portalKey={portalKey} label="Jobs today" />}
              {testing.length > 0 && (
                <>
                  <h3 className="work-title">Customers who are testing</h3>
                  <JobList rows={testing} portalKey={portalKey} label="Customers who are testing" />
                </>
              )}
              <h3 className="work-title">Next</h3>
              {next.length === 0 ? <p className="empty">No job is planned for you after today.</p> : <JobList rows={next} portalKey={portalKey} label="Next jobs" />}
            </>
          );
        }}
      </Answer>
    </section>
  );
}

function JobList({ rows, portalKey, label }: { rows: JobRow[]; portalKey: string; label: string }) {
  return (
    <ul className="job-list" aria-label={label}>
      {rows.map((job) => {
        const after = AFTER_INSTALLING.includes(job.status);
        return (
          <li key={job.requestId} className="aside-card">
            <h4>
              {job.customer} <span className="tag tag-quiet">{job.status}</span>
            </h4>
            {job.toDo && (
              <p>
                <strong>{job.toDo}</strong> {job.late && <span className="tag tag-late">Late</span>}
              </p>
            )}
            <p>
              {after ? `Installed on ${weekday(job.day)}` : `${weekday(job.day)}, between 9 and 9:30 am`}
              <br />
              <span className="long-words">{job.address ?? 'No address yet'}</span>
            </p>
            <p className="quiet">
              You are the {job.yourRole.toLowerCase()}. The team: {job.team.map((person) => person.name).join(' and ')}.
            </p>
            <div className="actions">
              <Link className="button button-small" to={`/portal/${portalKey}/jobs/${job.requestId}`} aria-label={`Open the job at ${job.customer}`}>
                Open the job
              </Link>
            </div>
          </li>
        );
      })}
    </ul>
  );
}
