import { useState } from 'react';
import { Link } from 'react-router-dom';
import { api, type MyRefund, type MyRequest } from '../shared/api';
import { Fold } from '../shared/Fold';
import { useFocusSwap } from '../shared/useFocusSwap';
import { useWork } from '../shared/useWork';
import { dollars, when, weekday } from '../shared/words';
import { InstallingPart } from './InstallingPart';

/**
 * From "Signed and paid": the customer's day, their agreement and receipt, what happens next, the
 * installation itself, and cancelling while it has not started.
 */
export function InstallationPart({ request, onChanged }: { request: MyRequest; onChanged: (requests: MyRequest[]) => void }) {
  const signed = request.signed;
  if (!signed) return null;
  const cancelled = request.status === 'Closed' && request.reason === 'cancelled';
  // Once the installers have been, signing and the day are a finished step: one line that opens.
  const done = !cancelled && request.testing != null;
  const facts = (
    <>
        <dl className="facts">
          <div>
            <dt>{cancelled ? 'The day was' : 'Your day'}</dt>
            <dd>
              {weekday(signed.day)}
              {!cancelled && request.installing?.mayMove && <span className="tag tag-late">Pick a new day</span>}
            </dd>
          </div>
          <div>
            <dt>You signed on</dt>
            <dd>{when(signed.signedAt)}</dd>
          </div>
          <div>
            <dt>{request.testing?.signed ? 'Your first payment' : 'You paid'}</dt>
            <dd>{signed.paidCents > 0 ? dollars(signed.paidCents) : 'Nothing yet'}</dd>
          </div>
        </dl>
        <div className="actions">
          <Link className="button button-light" to={`/portal/customer/agreement/${request.id}`}>
            Read and print your agreement
          </Link>
          <Link className="button button-light" to={`/portal/customer/receipt/${request.id}`}>
            Open your receipt
          </Link>
        </div>
    </>
  );

  return (
    <>
      {!done && (
        <section className="aside-card" aria-labelledby={`installation-${request.id}`}>
          <h3 id={`installation-${request.id}`}>{cancelled ? 'Your cancelled installation' : 'Your installation'}</h3>
          {facts}
        </section>
      )}

      {cancelled && <Refunds refunds={signed.refunds} />}

      {request.status === 'Signed and paid' && !request.installing?.mayMove && (
        <>
          <section aria-labelledby={`next-${request.id}`}>
            <h3 id={`next-${request.id}`} className="work-title">
              What happens next
            </h3>
            <ol className="check-steps">
              <li>We order your smart devices. You don't need to do anything.</li>
              <li>We tell you here, and by email, when everything has arrived.</li>
              <li>On {weekday(signed.day)}, our installers come to your home. Please make sure an adult is home.</li>
              <li>You test everything yourself. You pay the other half only when it works.</li>
            </ol>
          </section>
        </>
      )}
      {!cancelled && request.installing && <InstallingPart request={request} onChanged={onChanged} />}
      {!cancelled && signed.canCancel && <Cancel request={request} onChanged={onChanged} />}
      {done && (
        <Fold
          level={3}
          title="Your installation"
          fact={`${weekday(signed.day)} · signed on ${when(signed.signedAt)}${signed.paidCents > 0 ? ` · first payment ${dollars(signed.paidCents)}` : ''}`}
        >
          {facts}
        </Fold>
      )}
    </>
  );
}

function Refunds({ refunds }: { refunds: MyRefund[] }) {
  if (refunds.length === 0) {
    return <p className="rule-line">You paid nothing when you signed, so there is nothing to pay back.</p>;
  }
  return (
    <section aria-label="Your refund">
      {refunds.map((refund, index) => (
        <p key={index} role="status" className={refund.state === 'Refused' ? 'rule-line' : 'done-note'}>
          {refund.state === 'Waiting' &&
            'Our customer support manager is deciding what you get back. We email you the decision, with the reason.'}
          {refund.state === 'Refused' && `We can't pay anything back. Our reason: ${refund.decidedWhy ?? ''}`}
          {refund.state === 'Approved' &&
            (refund.paidAt
              ? `We paid back ${dollars(refund.approvedCents ?? 0)} on ${when(refund.paidAt)}.`
              : `You get back ${dollars(refund.approvedCents ?? 0)}. Our Finance team pays it, and we email you when it's done.`)}
          {refund.state === 'Approved' && refund.decidedWhy && ` Our reason: ${refund.decidedWhy}`}
        </p>
      ))}
    </section>
  );
}

/** "Cancel my installation". Before they confirm, the page says honestly what they get back. */
function Cancel({ request, onChanged }: { request: MyRequest; onChanged: (requests: MyRequest[]) => void }) {
  const [sure, setSure] = useState(false);
  const { busy, error, run } = useWork();
  const { opened, opener } = useFocusSwap<HTMLDivElement>(sure);
  const signed = request.signed!;
  const paid = dollars(signed.paidCents);

  if (!sure) {
    return (
      <div className="actions">
        <button type="button" className="button button-light" ref={opener()} onClick={() => setSure(true)}>
          Cancel my installation
        </button>
      </div>
    );
  }
  return (
    <div ref={opened} className="confirm" role="group" aria-label="Cancel my installation">
      <p>
        <strong>Do you want to cancel your installation on {weekday(signed.day)}?</strong>
      </p>
      {signed.paidCents === 0 ? (
        <p>You paid nothing when you signed, so there is nothing to pay back.</p>
      ) : request.installing?.moneyBack ? (
        <p>We couldn't come on the day you picked. So you get back the {paid} you paid when you signed, whenever you cancel.</p>
      ) : signed.fullRefund ? (
        <p>
          You get back the {paid} you paid when you signed. That is true until {weekday(signed.freeUntil)}. After
          that day, our customer support manager decides what you get back.
        </p>
      ) : (
        <p>
          Your installation is less than two working days away. If you cancel now, our customer support manager
          decides what you get back. It may be less than the {paid} you paid, or nothing. We email you the decision,
          with the reason.
        </p>
      )}
      <p>We close your request, and nobody comes to your home. If you change your mind later, you can ask us again.</p>
      {error && (
        <p className="form-error" role="alert">
          {error}
        </p>
      )}
      <div className="actions">
        <button
          type="button"
          className="button button-danger"
          disabled={busy}
          onClick={() => run(async () => onChanged(await api.cancelMyInstallation(request.id, signed.fullRefund)))}
        >
          {busy ? 'Cancelling…' : 'Yes, cancel my installation'}
        </button>
        <button type="button" className="button button-light" disabled={busy} onClick={() => setSure(false)}>
          Keep my installation
        </button>
      </div>
    </div>
  );
}
