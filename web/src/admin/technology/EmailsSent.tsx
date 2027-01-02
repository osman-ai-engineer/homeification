import type { ReactNode } from 'react';
import { Link } from 'react-router-dom';
import { api, type Email } from '../../shared/api';
import { Answer, useLoaded } from '../../shared/useLoaded';
import { Avatar } from '../../shared/Avatar';
import { Fold } from '../../shared/Fold';
import { Pager, usePages } from '../../shared/Pager';
import { when } from '../../shared/words';

/**
 * One email as it was sent, as one line of a list: its subject and when it was sent. It opens on
 * click. A private link is shown only where the reader is meant to follow it. `children` are what
 * the email came with, such as the links to an agreement and a receipt. `to` also says who it went to.
 */
export function EmailRow({
  email,
  level = 3,
  open = false,
  to = false,
  children,
}: {
  email: Email;
  level?: 3 | 4;
  open?: boolean;
  to?: boolean;
  children?: ReactNode;
}) {
  return (
    <Fold level={level} title={email.subject} fact={to ? `To ${email.address} · ${when(email.sentAt)}` : when(email.sentAt)} open={open}>
      <p className="email-when">
        To {email.address}, {when(email.sentAt)}
      </p>
      <p className="long-words">{email.body}</p>
      {email.picture && (
        <p className="email-picture">
          <Avatar avatar={email.picture.avatar} name={email.picture.name} />
          <span className="quiet">{email.picture.name}. A drawing, not a photo.</span>
        </p>
      )}
      {email.link && (
        <p className="email-link">
          <Link to={email.link}>
            {email.link.startsWith('/choose-password')
              ? 'Choose your password'
              : email.link.startsWith('/contact/question')
                ? "Open your question's page"
                : 'Open your page'}
          </Link>
        </p>
      )}
      {children}
    </Fold>
  );
}

/**
 * The test inbox: every email Homeification "sent", newest first. Nothing ever leaves the computer,
 * so this page stands in for the customers' mailboxes.
 */
export function EmailsSent() {
  const [emails, again] = useLoaded(() => api.emailsSent());

  return (
    <section className="card" aria-labelledby="emails-sent">
      <div className="card-top">
        <h2 id="emails-sent">Emails sent</h2>
        <button type="button" className="button button-light button-small" onClick={again}>
          Look again
        </button>
      </div>
      <p className="quiet">
        Homeification is a demo, so no email ever leaves this computer. Every email is kept here instead, newest
        first: click one to read it. A customer without a button on the sign-in page follows the private link from here.
      </p>
      <Answer loaded={emails} again={again} loading="Loading the emails…">
        {(list) =>
          list.length === 0 ? (
            <p className="empty">No email has been sent yet.</p>
          ) : (
            <Emails list={list} />
          )
        }
      </Answer>
    </section>
  );
}

function Emails({ list }: { list: Email[] }) {
  const pages = usePages(list);
  return (
    <>
      <div className="folds" ref={pages.top}>
        {pages.shown.map((email, index) => (
          <EmailRow key={email.id} email={email} to open={pages.page === 1 && index === 0} />
        ))}
      </div>
      <Pager label="Pages of the emails" {...pages} />
    </>
  );
}
