import { Link } from 'react-router-dom';
import { api, type SignedAgreement } from '../shared/api';
import { AgreementText } from '../shared/AgreementText';
import { Answer, useLoaded } from '../shared/useLoaded';
import { dollars, when, whenInFull } from '../shared/words';

/** The signature under an agreement: the picture the customer drew, the name they typed, or both. */
export function SignatureLine({
  agreement,
  yours,
}: {
  agreement: Pick<SignedAgreement, 'customer' | 'signedName' | 'signatureImage' | 'signedAt'>;
  yours: boolean;
}) {
  return (
    <div className="signed-by">
      {agreement.signatureImage && (
        <img
          className="signature-image"
          src={agreement.signatureImage}
          alt={yours ? 'Your drawn signature' : `The signature ${agreement.customer} drew`}
        />
      )}
      {agreement.signedName && <p className="typed-signature-line">{agreement.signedName}</p>}
      <p className="quiet">
        Signed by {agreement.customer} on {whenInFull(agreement.signedAt)}
        {agreement.signedName && !agreement.signatureImage && ', by typing their name'}.
      </p>
    </div>
  );
}

/** The customer's own signed agreement, word for word as they signed it, to read and to print. */
export function AgreementPage({ requestId }: { requestId: string }) {
  const [agreement, again] = useLoaded(() => api.myAgreement(requestId), [requestId]);
  return (
    <>
      <p className="back-link no-print">
        <Link to="/portal/customer">Back to your page</Link>
      </p>
      <p className="eyebrow">Your home</p>
      <h1>Your agreement</h1>
      <Answer loaded={agreement} again={again} loading="Looking for your agreement…">
        {(signed) => (
          <>
            <p className="lede">
              This is the agreement exactly as you signed it. It is never changed, also when our terms change later.
            </p>
            <div className="actions no-print">
              <button type="button" className="button" onClick={() => window.print()}>
                Print this page
              </button>
              <Link className="button button-light" to={`/portal/customer/receipt/${signed.requestId}`}>
                Open your receipt
              </Link>
            </div>
            <section className="card paper" aria-label="The agreement you signed">
              <AgreementText text={signed.text} level={3} />
              <SignatureLine agreement={signed} yours />
            </section>
          </>
        )}
      </Answer>
    </>
  );
}

/** The customer's receipt: every payment that worked, and every refund we paid. */
export function ReceiptPage({ requestId }: { requestId: string }) {
  const [receipt, again] = useLoaded(() => api.myReceipt(requestId), [requestId]);
  return (
    <>
      <p className="back-link no-print">
        <Link to="/portal/customer">Back to your page</Link>
      </p>
      <p className="eyebrow">Your home</p>
      <h1>Your receipt</h1>
      <Answer loaded={receipt} again={again} loading="Looking for your receipt…">
        {(r) => {
          const paid = r.paid.reduce((sum, line) => sum + line.amountCents, 0);
          const back = r.paidBack.reduce((sum, line) => sum + line.amountCents, 0);
          return (
            <>
              <p className="lede">What you paid Homeification, and what we paid back.</p>
              <div className="actions no-print">
                <button type="button" className="button" onClick={() => window.print()}>
                  Print this page
                </button>
                <Link className="button button-light" to={`/portal/customer/agreement/${r.requestId}`}>
                  Open your agreement
                </Link>
              </div>
              <section className="card paper" aria-label="Your receipt">
                <p>
                  <strong>Homeification</strong>
                  <br />
                  Receipt for {r.customer}, request {r.requestId}
                </p>
                <div className="table-wrap">
                  <table className="stack price-table" aria-label="What you paid">
                    <thead>
                      <tr>
                        <th scope="col">What you paid for</th>
                        <th scope="col">When</th>
                        <th scope="col">Amount</th>
                      </tr>
                    </thead>
                    <tbody>
                      {r.paid.map((line, index) => (
                        <tr key={`paid-${index}`}>
                          <th scope="row">{line.what}</th>
                          <td data-label="When">{when(line.at)}</td>
                          <td data-label="Amount">{dollars(line.amountCents)}</td>
                        </tr>
                      ))}
                      {r.paidBack.map((line, index) => (
                        <tr key={`back-${index}`}>
                          <th scope="row">{line.what}: we paid this back to you</th>
                          <td data-label="When">{when(line.at)}</td>
                          <td data-label="Amount">{dollars(-line.amountCents)}</td>
                        </tr>
                      ))}
                    </tbody>
                    <tfoot>
                      <tr>
                        <th scope="row" colSpan={2}>
                          {back > 0 ? 'You paid, after what we paid back' : 'You paid'}
                        </th>
                        <td data-label="Total">{dollars(paid - back)}</td>
                      </tr>
                    </tfoot>
                  </table>
                </div>
                <p className="demo-warning" role="note">
                  <strong>Every payment here is pretend.</strong> Homeification is a fictional company, made for
                  teaching. No money moved, and this is not a real receipt.
                </p>
              </section>
            </>
          );
        }}
      </Answer>
    </>
  );
}
