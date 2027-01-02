import { Link } from 'react-router-dom';
import { MAYA } from '../public/maya';
import { api, type Session } from '../shared/api';
import { ConversationView } from '../shared/Conversation';
import { Answer, useLoaded } from '../shared/useLoaded';

/**
 * One ticket of the customer's own: what they wrote, what we answered, and the button "This solved it".
 * The backend answers another customer's ticket exactly like one that doesn't exist.
 */
export function TicketPage({ ticketId, session }: { ticketId: string; session: Session }) {
  const [ticket, again, show] = useLoaded(() => api.myTicket(ticketId), [ticketId]);

  return (
    <>
      <p className="back-link">
        <Link to="/portal/customer">Back to your page</Link>
      </p>
      <p className="eyebrow">Help</p>
      <h1>Your question, and our answers</h1>
      <section className="card" aria-label="Your ticket">
        <Answer loaded={ticket} again={again} loading="Looking for your ticket…">
          {(conversation) => (
            <ConversationView
              conversation={conversation}
              write={(seen, text) => api.writeInMyTicket(conversation.id, seen, text)}
              solved={(seen, text) => api.myTicketIsSolved(conversation.id, seen, text)}
              onChanged={show}
              fill={session.email === MAYA.email ? 'It works. Thank you.' : undefined}
            />
          )}
        </Answer>
      </section>
    </>
  );
}
