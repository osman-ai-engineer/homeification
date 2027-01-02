import { Link } from 'react-router-dom';
import type { CustomerRecord } from '../shared/api';
import { Messages } from '../shared/Conversation';
import { Fold } from '../shared/Fold';
import { day, dollars, when } from '../shared/words';
import { isOpen } from '../shared/openTicket';
import { TicketPapers, TicketStatuses } from './service/TicketPage';

/** Whether steps 8 and 9 have left anything to read: a ticket, or the question we asked. */
export function hasHelp(record: CustomerRecord): boolean {
  const help = record.help;
  return Boolean(help && (help.tickets.length > 0 || help.answers.some((each) => each.happy.asked)));
}

/**
 * Steps 8 and 9 on the customer's record: every ticket with its statuses, messages, calls, visits
 * and refunds, and the answer to "Are you happy with your home?". A ticket that is solved is one
 * line that opens. Every department that works for the customer reads the same. Customer Service
 * opens a ticket from here.
 */
export function HelpOnRecord({ record, portalKey }: { record: CustomerRecord; portalKey: string }) {
  const help = record.help;
  if (!help || !hasHelp(record)) return null;
  const name = record.customer.firstName;
  const asked = help.answers.filter((each) => each.happy.asked);

  return (
    <div className="card">
      <h3>After the home was finished</h3>

      <h4 className="work-title">Are you happy with your home?</h4>
      {asked.length === 0 ? (
        <p className="quiet">We ask on the next working day after the 30 days of free help end.</p>
      ) : (
        <ul className="plain-list" aria-label="Are you happy with your home?">
          {asked.map((each) => (
            <li key={each.requestId} className="long-words">
              Request {each.requestId}:{' '}
              {each.happy.answeredAt ? (
                <>
                  <span className={each.happy.happy ? 'tag' : 'tag tag-late'}>{each.happy.happy ? 'Yes' : 'No'}</span>{' '}
                  {each.happy.words ? `"${each.happy.words}"` : 'Without words.'} <span className="by">{when(each.happy.answeredAt)}</span>
                </>
              ) : (
                <>
                  We asked on {each.happy.askedAt ? when(each.happy.askedAt) : 'the day after the free help ended'}. {name} hasn't
                  answered yet.
                </>
              )}
            </li>
          ))}
        </ul>
      )}

      <h4 className="work-title">Tickets</h4>
      {help.tickets.length === 0 ? (
        <p className="quiet">{name} hasn't opened a ticket.</p>
      ) : (
        help.tickets.map((ticket) => {
          const waiting = isOpen(ticket);
          return (
            <Fold
              key={ticket.ticketId}
              level={5}
              title={`Ticket ${ticket.ticketId}: ${ticket.kind}`}
              fact={
                <>
                  <span className={waiting ? 'tag' : 'tag tag-quiet'}>{ticket.status}</span> opened on {when(ticket.opened)}
                </>
              }
              open={waiting}
            >
              <article aria-label={`Ticket ${ticket.ticketId}`}>
                {portalKey === 'service' && (
                  <p>
                    <Link to={`/portal/service/tickets/${ticket.ticketId}`}>Open ticket {ticket.ticketId}</Link>
                  </p>
                )}
                <TicketStatuses statuses={ticket.statuses} label={`Every status of ticket ${ticket.ticketId}`} />
                <Messages messages={ticket.messages} />
                <TicketPapers ticket={ticket} />
              </article>
            </Fold>
          );
        })
      )}
    </div>
  );
}

/** The support packages a customer took, each with the months paid. */
export function PackagesOnRecord({ record }: { record: CustomerRecord }) {
  const packages = record.help?.packages ?? [];
  const name = record.customer.firstName;
  return (
    <div className="card">
      <h3>Support package</h3>
      {packages.length === 0 ? (
        <p className="quiet">No package. {name} has the help articles and the warranty.</p>
      ) : (
        <ul className="plain-list" aria-label="Support packages">
          {packages.map((each) => (
            <li key={each.id}>
              <strong>{each.name}</strong>, {dollars(each.priceCents)} a month, since {when(each.startedAt)}.{' '}
              {each.endedAt ? (
                <>
                  <span className="tag tag-quiet">Stopped</span> on {when(each.endedAt)}.
                </>
              ) : (
                <>
                  Paid until {day(each.paidUntil)}{' '}
                  {each.paidNow ? <span className="tag">Paid</span> : <span className="tag tag-late">Not paid</span>}
                </>
              )}{' '}
              {each.monthsPaid} {each.monthsPaid === 1 ? 'month' : 'months'} paid.
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
