import { useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../../shared/api';
import { Paged } from '../../shared/Pager';
import { Answer, useLoaded } from '../../shared/useLoaded';

/**
 * "Who is who": everyone who works here, with their roles, department and work email. This is what
 * everyone in the company may see about a person. Nothing private is on this page.
 */
export function WhoIsWho({ portalKey }: { portalKey: string }) {
  const [people, again] = useLoaded(() => api.whoIsWho());
  const [search, setSearch] = useState('');

  return (
    <section className="card" aria-labelledby="who-is-who">
      <h2 id="who-is-who">Who is who</h2>
      <p className="quiet">Everyone who works at Homeification. Search for a name, a role or a department.</p>
      <label className="search-row find">
        Search
        <input type="search" value={search} maxLength={100} onChange={(e) => setSearch(e.target.value)} />
      </label>
      <Answer loaded={people} again={again} loading="Loading the people…">
        {(list) => <Found list={list} search={search} portalKey={portalKey} />}
      </Answer>
    </section>
  );
}

function Found({ list, search, portalKey }: { list: Awaited<ReturnType<typeof api.whoIsWho>>; search: string; portalKey: string }) {
  const words = search.trim().toLowerCase();
  const found = useMemo(
    () =>
      words === ''
        ? list
        : list.filter((p) => `${p.name} ${p.roles ?? ''} ${p.departments ?? ''} ${p.workEmail}`.toLowerCase().includes(words)),
    [list, words],
  );
  return (
    <>
      <p role="status" className="search-status">
        {found.length === list.length ? `${list.length} people` : `${found.length} of ${list.length} people`}
      </p>
      {found.length === 0 ? (
        <p className="empty">Nobody fits "{search.trim()}".</p>
      ) : (
        <Paged rows={found} label="Pages of who is who" startOver={[words]}>
          {(shown) => (
            <div className="table-wrap">
              <table className="stack" aria-label="Who is who">
                <thead>
                  <tr>
                    <th scope="col">Name</th>
                    <th scope="col">Roles</th>
                    <th scope="col">Department</th>
                    <th scope="col">Work email</th>
                  </tr>
                </thead>
                <tbody>
                  {shown.map((p) => (
                    <tr key={p.id}>
                      <th scope="row">
                        <Link to={`/portal/${portalKey}/people/${p.id}`}>{p.name}</Link>
                      </th>
                      <td data-label="Roles">{p.roles ?? 'No role today'}</td>
                      <td data-label="Department">{p.departments ?? ''}</td>
                      <td data-label="Work email" className="whole-email">
                        {p.workEmail}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </Paged>
      )}
    </>
  );
}
