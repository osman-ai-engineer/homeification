import { useState } from 'react';
import { api, type RoleAccess } from '../../shared/api';
import { Paged } from '../../shared/Pager';
import { Answer, useLoaded } from '../../shared/useLoaded';

/**
 * "Who may do what": every role with what it may see and do. Read only: what a role may do changes
 * with a change to the database, which is reviewed like any other change.
 */
export function WhoMayDoWhat() {
  const [roles, again] = useLoaded(() => api.roleAccess());
  const [search, setSearch] = useState('');

  return (
    <section className="card" aria-labelledby="who-may-do-what">
      <h2 id="who-may-do-what">Who may do what</h2>
      <p className="quiet">
        Each role, and each thing it may see or do. The backend checks these on every request. Search for a role, a department or a
        permission, such as "refund".
      </p>
      <label className="search-row find">
        Search
        <input type="search" value={search} maxLength={100} onChange={(e) => setSearch(e.target.value)} />
      </label>
      <Answer loaded={roles} again={again} loading="Loading the roles…">
        {(list) => <Found list={list} search={search} />}
      </Answer>
    </section>
  );
}

function Found({ list, search }: { list: RoleAccess[]; search: string }) {
  const words = search.trim().toLowerCase();
  // A role is found by its own name, or by a permission. Found by a permission, only the ones that fit are shown.
  const found = list
    .map((role) => {
      if (words === '') return { role, permissions: role.permissions };
      const byName = `${role.title} ${role.department} ${role.team ?? ''}`.toLowerCase().includes(words);
      const fitting = role.permissions.filter((p) => p.toLowerCase().includes(words));
      return byName ? { role, permissions: role.permissions } : fitting.length > 0 ? { role, permissions: fitting } : null;
    })
    .filter((each) => each !== null);
  return (
    <>
      <p role="status" className="search-status">
        {found.length === list.length ? `${list.length} roles` : `${found.length} of ${list.length} roles`}
      </p>
      {found.length === 0 ? (
        <p className="empty">No role fits "{search.trim()}".</p>
      ) : (
        <Paged rows={found} label="Pages of who may do what" startOver={[words]}>
          {(shown) => (
            <div className="table-wrap">
              <table className="stack" aria-label="Who may do what">
                <thead>
                  <tr>
                    <th scope="col">Role</th>
                    <th scope="col">Department</th>
                    <th scope="col">May see or do</th>
                  </tr>
                </thead>
                <tbody>
                  {shown.map(({ role, permissions }) => (
                    <tr key={role.title}>
                      <th scope="row">{role.title}</th>
                      <td data-label="Department">
                        {role.department}
                        {role.team ? `, ${role.team}` : ''}
                      </td>
                      <td data-label="May see or do">
                        {permissions.length === 0 ? (
                          <span className="small-note">Nothing yet</span>
                        ) : (
                          <ul className="permission-list">
                            {permissions.map((p) => (
                              <li key={p}>
                                <code>{p}</code>
                              </li>
                            ))}
                          </ul>
                        )}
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
