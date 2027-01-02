import { Link } from 'react-router-dom';
import { api, type PeopleChange } from '../../shared/api';
import { Paged } from '../../shared/Pager';
import { Answer, useLoaded } from '../../shared/useLoaded';
import { ChangeLine } from './PersonView';

/**
 * People's list of changes to roles and pay: what waits for a second person, and what was decided.
 * A change is proposed on a person's page, and decided by a chief on "My page".
 */
export function Changes({ portalKey }: { portalKey: string }) {
  const [changes, again] = useLoaded(() => api.peopleChanges());

  return (
    <section className="card" aria-labelledby="changes">
      <div className="card-top">
        <h2 id="changes">Changes to roles and pay</h2>
        <button type="button" className="button button-light button-small" onClick={again}>
          Look again
        </button>
      </div>
      <p className="quiet">
        A role, a promotion, the end of a role and a raise each need two people: one proposes it on the person's page, and another decides
        it. To propose one, open the person from "The company" or "Who is who".
      </p>
      <Answer loaded={changes} again={again} loading="Loading the changes…">
        {(c) => (
          <>
            <h3 className="work-title">Waiting for a decision</h3>
            {c.waiting.length === 0 ? <p className="empty">Nothing waits for a decision.</p> : <List changes={c.waiting} portalKey={portalKey} label="Changes that wait" />}
            <h3 className="work-title">Decided</h3>
            {c.decided.length === 0 ? <p className="empty">Nothing was decided yet.</p> : <List changes={c.decided} portalKey={portalKey} label="Changes that were decided" />}
          </>
        )}
      </Answer>
    </section>
  );
}

function List({ changes, portalKey, label }: { changes: PeopleChange[]; portalKey: string; label: string }) {
  return (
    <Paged rows={changes} label={`Pages of ${label.toLowerCase()}`}>
      {(shown) => (
        <ul className="plain-list" aria-label={label}>
          {shown.map((change) => (
            <li key={change.id}>
              {change.state !== 'Waiting' && <span className={change.state === 'Approved' ? 'tag' : 'tag tag-late'}>{change.state}</span>}{' '}
              <ChangeLine change={change} withPerson />{' '}
              <Link to={`/portal/${portalKey}/people/${change.personId}`}>Open {change.person}</Link>
            </li>
          ))}
        </ul>
      )}
    </Paged>
  );
}
