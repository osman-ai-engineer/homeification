import { Link } from 'react-router-dom';
import type { RequestRecord } from '../shared/api';
import { Fold } from '../shared/Fold';
import { ExtrasList, OrderLines, PiecesByRoom } from '../shared/InstallationViews';
import { dollars, when, weekday } from '../shared/words';

/**
 * Step 6 on the customer's record: the project, the order, the team, each installed smart device by room,
 * and the extras, each as one line that opens. Every department that works for the customer reads
 * the same. `open` is true while the project is the step the request is at.
 */
export function ProjectPart({ request, name, portalKey, open }: { request: RequestRecord; name: string; portalKey: string; open: boolean }) {
  const project = request.project;
  if (!project) return null;
  const installers = project.people.filter((person) => person.role !== 'Project specialist');
  const pieces = project.pieces.filter((piece) => piece.removedAt === null);

  return (
    <>
      <Fold
        title="The project, the order and the team"
        fact={[`${project.runBy} runs it`, project.closedAt ? `closed on ${when(project.closedAt)}` : project.due].filter(Boolean).join(' · ')}
        open={open}
      >
        <dl className="facts">
          <div>
            <dt>Project</dt>
            <dd>
              {project.runBy} runs it, since {when(project.startedAt)}.
              {project.closedAt && ` Closed on ${when(project.closedAt)}.`}
              {portalKey === 'projects' && (
                <>
                  <br />
                  <Link to={`/portal/projects/projects/${project.requestId}`}>Open the project</Link>
                </>
              )}
            </dd>
          </div>
          {project.due && (
            <div>
              <dt>What is due</dt>
              <dd>
                {project.due}
                {project.late && <span className="tag tag-late">Late</span>}
              </dd>
            </div>
          )}
          <div>
            <dt>Order</dt>
            <dd>
              {!project.order
                ? project.orderAskedAt
                  ? `Supply Chain was asked on ${when(project.orderAskedAt)}.`
                  : 'Not asked for yet.'
                : `Placed on ${when(project.order.orderedAt)} by ${project.order.placedBy}. ${
                    project.order.arrivedAt ? `Everything arrived on ${when(project.order.arrivedAt)}.` : 'Not everything has arrived yet.'
                  }`}
              {project.order && project.order.billCents !== null && (
                <>
                  <br />
                  Supplier's bill: {dollars(project.order.billCents)},{' '}
                  {project.order.billPaidAt ? `paid on ${when(project.order.billPaidAt)}` : 'waits for Finance'}.
                </>
              )}
            </dd>
          </div>
          <div>
            <dt>Team</dt>
            <dd>
              {installers.length === 0
                ? 'Not chosen yet.'
                : installers.map((person) => `${person.name} (${person.role.toLowerCase()})`).join(', ')}
              {project.day && installers.length > 0 && `, on ${weekday(project.day)}`}
              {project.coming?.sentAt && (
                <>
                  <br />
                  {name} was told who is coming on {when(project.coming.sentAt)}.
                </>
              )}
            </dd>
          </div>
        </dl>
        {project.mayMove && (
          <p className="rule-line">
            {name} picks a new day on their own page, for free. {project.moveWhy}.
          </p>
        )}
        {project.issues.length > 0 && (
          <ul className="plain-list" aria-label="Risks and problems of this request">
            {project.issues.map((issue) => (
              <li key={issue.id} className="long-words">
                <strong>
                  {issue.kind}, {issue.state.toLowerCase()}:
                </strong>{' '}
                {issue.what} {issue.whatWeDo} <span className="by">{issue.addedBy}</span>
              </li>
            ))}
          </ul>
        )}
      </Fold>
      {project.order && (
        <Fold
          title="The order"
          fact={`${project.order.lines.reduce((sum, line) => sum + line.howMany, 0)} smart devices · ${project.order.arrivedAt ? `everything arrived on ${when(project.order.arrivedAt)}` : 'not everything has arrived yet'}`}
        >
          <OrderLines lines={project.order.lines} label="The order of this request" />
        </Fold>
      )}
      {project.extras.length > 0 && (
        <Fold title="Extras, and smart devices taken out" fact={`${project.extras.length}`} open={project.extras.some((extra) => extra.kind === 'Added' && extra.answer === null)}>
          <ExtrasList extras={project.extras} name={name} />
        </Fold>
      )}
      {project.pieces.length > 0 && (
        <Fold title="Installed smart devices, room by room" fact={`${pieces.reduce((sum, piece) => sum + piece.howMany, 0)} smart devices`}>
          <PiecesByRoom pieces={project.pieces} label="Installed smart devices, room by room" />
        </Fold>
      )}
      {(project.pieces.length > 0 || project.extras.length > 0) && (
        <p className="quiet">The last payment, after testing: {dollars(project.lastPaymentCents)}.</p>
      )}
    </>
  );
}
