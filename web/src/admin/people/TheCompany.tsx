import { Link } from 'react-router-dom';
import { api, type CompanySeat } from '../../shared/api';
import { Answer, useLoaded } from '../../shared/useLoaded';

/**
 * "The company": every department with its teams and roles, and who fills each role today.
 * A role nobody fills is shown as open.
 */
export function TheCompany({ portalKey }: { portalKey: string }) {
  const [company, again] = useLoaded(() => api.company());

  return (
    <section className="card" aria-labelledby="the-company">
      <h2 id="the-company">The company</h2>
      <Answer loaded={company} again={again} loading="Loading the company…">
        {(c) => (
          <>
            <p className="quiet">
              {c.people} people work at Homeification today, in {c.departments.length} departments. Each role shows who fills it. A role
              nobody fills is open.
            </p>
            {c.departments.map((department) => (
              <section key={department.key} className="company-department" aria-labelledby={`department-${department.key}`}>
                <h3 id={`department-${department.key}`} className="work-title">
                  {department.name}{' '}
                  <span className="by">
                    {department.people} {department.people === 1 ? 'person' : 'people'}
                  </span>
                </h3>
                <Seats seats={department.leaders} portalKey={portalKey} label={`Who leads ${department.name}`} />
                {department.teams.map((team) => (
                  <div key={team.name} className="company-team">
                    <h4>{team.name}</h4>
                    <Seats seats={team.roles} portalKey={portalKey} label={`${department.name}, ${team.name}`} />
                  </div>
                ))}
              </section>
            ))}
          </>
        )}
      </Answer>
    </section>
  );
}

function Seats({ seats, portalKey, label }: { seats: CompanySeat[]; portalKey: string; label: string }) {
  if (seats.length === 0) return null;
  return (
    <ul className="plain-list seats" aria-label={label}>
      {seats.map((seat) => (
        <li key={seat.title}>
          <span className="seat-title">{seat.title}</span>
          {seat.people.length === 0 ? (
            <span className="tag tag-quiet">Open</span>
          ) : (
            <span className="seat-people">
              {seat.people.map((person, index) => (
                <span key={person.id}>
                  {index > 0 && ', '}
                  <Link to={`/portal/${portalKey}/people/${person.id}`}>{person.name}</Link>
                </span>
              ))}
            </span>
          )}
        </li>
      ))}
    </ul>
  );
}
