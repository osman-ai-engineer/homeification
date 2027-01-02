import type { RequestRecord } from '../shared/api';
import { AgreementText } from '../shared/AgreementText';
import { Fold } from '../shared/Fold';
import { SignatureLine } from '../customer/AgreementPage';
import { dollars, when, weekday } from '../shared/words';
import { RefundOutcome } from './service/RefundsToDecide';

/** Whether step 5 has left anything on a request: a day, an agreement, a payment or a refund. */
export function hasSigning(request: RequestRecord): boolean {
  return Boolean(request.installation || request.agreement);
}

/**
 * Step 5 on the customer's record: the day and the signed agreement. The agreement's own words are
 * never spread over the record: one line opens them. Every department that works for the customer
 * reads the same.
 */
export function SignedPart({ request, name }: { request: RequestRecord; name: string }) {
  const { installation, agreement } = request;
  if (!installation && !agreement) return null;

  return (
    <>
      <dl className="facts">
        {installation && (
          <div>
            <dt>Installation day</dt>
            <dd>
              {weekday(installation.day)} <span className={installation.state === 'Booked' ? 'tag' : 'tag tag-late'}>{installation.state}</span>
              {installation.state === 'Kept until the payment works' && installation.heldUntil && (
                <>
                  <br />
                  We keep it until {when(installation.heldUntil)}.
                </>
              )}
              {installation.state === 'Given back' && installation.freedAt && (
                <>
                  <br />
                  Given back on {when(installation.freedAt)}.
                </>
              )}
              {installation.state === 'Booked' && (
                <>
                  <br />
                  {installation.mayMove ? `${name} may pick a new day for free.` : 'The day is fixed.'}
                </>
              )}
            </dd>
          </div>
        )}
        <div>
          <dt>Agreement</dt>
          <dd>{agreement ? `Signed on ${when(agreement.signedAt)}, with version ${agreement.termsVersion} of our terms` : 'Not signed'}</dd>
        </div>
      </dl>

      {agreement && (
        <Fold level={5} title={`Read the agreement ${name} signed`} fact="It is never changed, also when our terms change later">
          <div className="agreement-box" tabIndex={0} role="region" aria-label={`The agreement ${name} signed`}>
            <AgreementText text={agreement.text} />
          </div>
          <SignatureLine agreement={agreement} yours={false} />
        </Fold>
      )}
    </>
  );
}

/** What was paid for a request and what went back, in a few words: for the line that opens the payments. */
export function moneyInWords(request: RequestRecord): string {
  const paid = (request.payments ?? []).filter((payment) => payment.worked).reduce((sum, payment) => sum + payment.amountCents, 0);
  const failed = (request.payments ?? []).filter((payment) => !payment.worked).length;
  const refunds = (request.refunds ?? []).length;
  return [
    `${dollars(paid)} paid`,
    failed > 0 && `${failed} ${failed === 1 ? 'payment' : 'payments'} failed`,
    refunds > 0 && `${refunds} ${refunds === 1 ? 'refund' : 'refunds'}`,
  ]
    .filter(Boolean)
    .join(' · ');
}

/** Every payment of a request, and what happened to a refund. */
export function PaymentsPart({ request }: { request: RequestRecord }) {
  const payments = request.payments ?? [];
  const refunds = request.refunds ?? [];
  return (
    <>
      {payments.length === 0 && refunds.length === 0 && <p className="quiet">Nothing has been paid for this request yet.</p>}
      {payments.length > 0 && (
        <div className="table-wrap">
          <table className="stack" aria-label="Payments of this request">
            <thead>
              <tr>
                <th scope="col">When</th>
                <th scope="col">What it was for</th>
                <th scope="col">Amount</th>
                <th scope="col">Did it work?</th>
              </tr>
            </thead>
            <tbody>
              {payments.map((payment) => (
                <tr key={payment.id}>
                  <th scope="row" className="no-wrap">
                    {when(payment.paidAt)}
                  </th>
                  <td data-label="What it was for">{payment.whatFor}</td>
                  <td data-label="Amount">{dollars(payment.amountCents)}</td>
                  <td data-label="Did it work?">
                    {payment.worked ? <span className="tag">Paid</span> : <span className="tag tag-late">Failed</span>}
                  </td>
                </tr>
              ))}
            </tbody>
            {payments.filter((payment) => payment.worked).length > 1 && (
              <tfoot>
                <tr>
                  <th scope="row" colSpan={2}>
                    Paid in all
                  </th>
                  <td data-label="Paid in all" colSpan={2}>
                    {dollars(payments.filter((payment) => payment.worked).reduce((sum, payment) => sum + payment.amountCents, 0))}
                  </td>
                </tr>
              </tfoot>
            )}
          </table>
        </div>
      )}

      {refunds.length > 0 && (
        <ul className="plain-list" aria-label="Refunds of this request">
          {refunds.map((refund) => (
            <li key={refund.id}>
              <strong>Refund.</strong> <span className="long-words">{refund.why}</span> <RefundOutcome refund={refund} />
            </li>
          ))}
        </ul>
      )}
    </>
  );
}
