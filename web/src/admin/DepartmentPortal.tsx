import { Fragment, useEffect, useRef } from 'react';
import { Link, NavLink } from 'react-router-dom';
import { Fold } from '../shared/Fold';
import type { Portal, Session } from '../shared/api';
import { CustomerRecord } from './CustomerRecord';
import { DETAIL_PAGES, MY_PAGE, PERSON_PAGE, WORKING_PAGES } from './pages';
import { READ_RECORD } from './permissions';

/**
 * A department's part of the admin portal: its working pages, with a small menu when there are
 * several, and below them the department with its teams and roles.
 * `rest` is the address after /portal/<department>/.
 */
export function DepartmentPortal({ session, portal, rest }: { session: Session; portal: Portal; rest: string }) {
  const base = `/portal/${portal.key}`;
  const pages = (WORKING_PAGES[portal.key] ?? []).filter((page) => session.permissions.includes(page.permission));
  const path = rest.replace(/\/+$/, '');

  const record = /^customers\/(\d+)$/.exec(path);
  const page = path === '' ? pages[0] : pages.find((p) => p.path === path);
  // A page about one thing, such as one project or one job: its number is in the address.
  const detail = [...(DETAIL_PAGES[portal.key] ?? []), PERSON_PAGE, MY_PAGE]
    .filter((d) => session.permissions.includes(d.permission))
    .map((d) => ({ page: d, found: d.address.exec(path) }))
    .find((d) => d.found !== null);
  const known =
    path === '' || page !== undefined || detail !== undefined || (record !== null && session.permissions.includes(READ_RECORD));

  // On a phone the menu is one line that moves sideways: the page that is open is brought into sight.
  const menu = useRef<HTMLElement>(null);
  useEffect(() => {
    const open = menu.current?.querySelector('a.active');
    if (open && typeof open.scrollIntoView === 'function') open.scrollIntoView({ block: 'nearest', inline: 'nearest' });
  }, [path]);

  return (
    <>
      {/* The yellow button in the top bar shows the department. This title is for screen readers. */}
      <h1 className="visually-hidden">{portal.name}</h1>

      {pages.length > 1 && (
        <nav className="sub-nav" ref={menu} aria-label={`${portal.name}: pages`}>
          {pages.map((p, index) => (
            <NavLink key={p.path} to={index === 0 ? base : `${base}/${p.path}`} end>
              {p.label}
            </NavLink>
          ))}
        </nav>
      )}

      {!known && (
        <section className="notice" role="alert">
          <h2>This page doesn't exist</h2>
          <p>The address may be mistyped, or the page may belong to another role.</p>
          <Link className="button" to={base}>
            Go to {portal.name}
          </Link>
        </section>
      )}

      {/* Each address starts fresh: nothing typed or said about one ticket is ever shown on the next. */}
      <Fragment key={path}>
        {known && record && <CustomerRecord customerId={record[1]} back={base} portalKey={portal.key} />}
        {known && !record && detail && detail.page.render(detail.found![1], portal.key, session)}
        {known && !record && !detail && page?.render(portal.key, session)}
      </Fragment>

      {!record && !detail && <Department session={session} portal={portal} building={pages.length === 0} />}
    </>
  );
}

/** The department itself: who leads it, its teams, and their roles. */
function Department({ session, portal, building }: { session: Session; portal: Portal; building: boolean }) {
  const mine = new Set(session.roles.filter((r) => r.departmentKey === portal.key).map((r) => r.title));
  return (
    <section className="card card-fold" aria-label="The department">
      <Fold
        level={2}
        title="The department"
        fact={[portal.ledBy && `Led by ${portal.ledBy}`, portal.teams.length > 0 && `${portal.teams.length} ${portal.teams.length === 1 ? 'team' : 'teams'}`, mine.size > 0 && `your role: ${[...mine].join(', ')}`].filter(Boolean).join(' · ')}
        open={building}
      >
      {portal.ledBy && (
        <p>
          Led by: <strong>{portal.ledBy}</strong>
        </p>
      )}
      {portal.teams.length > 0 && (
        <div className="teams">
          {portal.teams.map((team) => (
            <div className="team" key={team.name}>
              <h3>{team.name}</h3>
              <ul className="plain-list">
                {team.roles.map((title) => (
                  <li key={title} className={mine.has(title) ? 'my-role' : undefined}>
                    {title}
                    {mine.has(title) && <span className="tag">Your role</span>}
                  </li>
                ))}
              </ul>
            </div>
          ))}
        </div>
      )}
      {building && (
        <p className="quiet">This department's working pages are being built, one step of the customer's journey at a time.</p>
      )}
      </Fold>
    </section>
  );
}
