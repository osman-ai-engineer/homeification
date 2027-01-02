import { useState, type FormEvent } from 'react';
import type { Conversation, TicketMessage, TicketSeen } from './api';
import { DemoWarning } from './Logo';
import { useWork } from './useWork';
import { clock, weekday, when } from './words';

/** A ticket's messages, oldest first. `you` names whoever asked: "You" on their own page, their name on ours. */
export function Messages({ messages, you }: { messages: TicketMessage[]; you?: string }) {
  if (messages.length === 0) return <p className="empty">No messages yet.</p>;
  return (
    <ol className="messages" aria-label="Messages">
      {messages.map((message) => (
        <li key={message.id} className={message.ours ? 'message message-ours' : 'message'}>
          <p className="by-line">
            <strong>{message.ours ? message.by : (you ?? message.by)}</strong>
            {message.ours && message.role ? `, ${message.role}` : ''} · {when(message.at)}
          </p>
          <p>{message.text}</p>
        </li>
      ))}
    </ol>
  );
}

/** What the status means for whoever asked, in a sentence. */
function meaning(conversation: Conversation): string {
  if (conversation.status === 'New') return 'A team member will answer you on the next working day.';
  if (conversation.status === 'Answered') return 'We answered. Did it solve it? Only you can say so.';
  if (conversation.status === 'Solved') return `You said this is solved on ${when(conversation.since)}. If it comes back, write to us here.`;
  return conversation.reason === 'no answer'
    ? "We didn't hear back from you, so we closed this. Write to us here, and it opens again."
    : 'This is closed. Write to us here, and it opens again.';
}

/**
 * A ticket as whoever asked sees it: its status, the messages, and the form to write back or to say
 * "This solved it". Only whoever asked says it is solved. `write` and `solved` send to the backend
 * and answer with the ticket as it is afterwards.
 */
export function ConversationView({
  conversation,
  write,
  solved,
  onChanged,
  fill,
}: {
  conversation: Conversation;
  write: (seen: TicketSeen, text: string) => Promise<Conversation>;
  solved: (seen: TicketSeen, text: string) => Promise<Conversation>;
  onChanged: (conversation: Conversation) => void;
  /** Words a demo button fills in, such as Maya's "It works. Thank you." */
  fill?: string;
}) {
  const [text, setText] = useState('');
  const [wrong, setWrong] = useState<string | null>(null);
  const { busy, error, run } = useWork();
  const closed = conversation.status === 'Closed';

  function send(event: FormEvent) {
    event.preventDefault();
    if (text.trim() === '') return setWrong('Please write your message.');
    setWrong(null);
    void run(async () => {
      onChanged(await write(conversation.seen, text.trim()));
      setText('');
    });
  }

  function itIsSolved() {
    setWrong(null);
    void run(async () => {
      onChanged(await solved(conversation.seen, text.trim()));
      setText('');
    });
  }

  return (
    <>
      <dl className="facts">
        <div>
          <dt>Status</dt>
          <dd>
            <span className={closed || conversation.status === 'Solved' ? 'tag tag-quiet' : 'tag'}>
              {closed && conversation.reason ? `Closed: ${conversation.reason}` : conversation.status}
            </span>
          </dd>
        </div>
        <div>
          <dt>You asked on</dt>
          <dd>{when(conversation.opened)}</dd>
        </div>
        <div>
          <dt>About</dt>
          <dd>{conversation.kind === 'Not happy' ? 'Your answer to "Are you happy with your home?"' : conversation.kind}</dd>
        </div>
      </dl>
      <p className="for-you">{meaning(conversation)}</p>

      {conversation.says && (
        <p role="status" className="done-note">
          {conversation.says}
        </p>
      )}

      <Messages messages={conversation.messages} you="You" />

      {conversation.visits.map((visit, index) => (
        <div className="aside-card" key={index}>
          <h3>{visit.doneAt ? 'We came to fix it' : visit.day ? 'We are coming to fix it' : 'An installation specialist will call you'}</h3>
          <p className="long-words">{visit.why}</p>
          {visit.day && !visit.doneAt && (
            <p>
              <strong>
                {weekday(visit.day)}
                {visit.time ? `, ${/^\d{1,2}:\d{2}$/.test(visit.time) ? clock(visit.time) : visit.time}` : ''}
              </strong>
              {visit.whoGoes ? `. ${visit.whoGoes} comes.` : ''}
            </p>
          )}
          {!visit.day && !visit.doneAt && <p>They call you to find a time that suits you.</p>}
          {visit.doneAt && (
            <p className="long-words">
              {when(visit.doneAt)}: {visit.whatWeDid}
            </p>
          )}
        </div>
      ))}

      <form className="plain-form work-form" noValidate onSubmit={send} aria-label={conversation.writeLabel}>
        <label>
          {conversation.writeLabel}
          <span className="hint">
            {conversation.canSolve
              ? 'In your own words. If it works now, you can say so with "This solved it".'
              : 'In your own words.'}
          </span>
          <textarea rows={4} maxLength={4000} value={text} disabled={busy} onChange={(e) => setText(e.target.value)} />
        </label>
        <DemoWarning />
        {(wrong ?? error) && (
          <p className="form-error" role="alert">
            {wrong ?? error}
          </p>
        )}
        <div className="actions">
          {conversation.canSolve && (
            <button type="button" className="button" disabled={busy} onClick={itIsSolved}>
              {busy ? 'One moment…' : 'This solved it'}
            </button>
          )}
          <button type="submit" className={conversation.canSolve ? 'button button-light' : 'button'} disabled={busy}>
            {busy ? 'Sending…' : conversation.canSolve ? "It didn't solve it: send my message" : 'Send my message'}
          </button>
          {fill && conversation.canSolve && (
            <button type="button" className="button button-light" disabled={busy} onClick={() => setText(fill)}>
              Load sample data
            </button>
          )}
        </div>
      </form>
    </>
  );
}
