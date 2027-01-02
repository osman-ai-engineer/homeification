import type { RequestRecord } from '../shared/api';
import { Rounds } from '../customer/TestingPart';
import { Fold } from '../shared/Fold';
import { when } from '../shared/words';
import { FixList, SignedAndPaid } from './operations/TestingJob';

/**
 * Step 7 on the customer's record: the test list round by round, the fixes, the signed list and
 * the last payment. Every department that works for the customer reads the same.
 */
export function TestingPart({ request, name }: { request: RequestRecord; name: string }) {
  const testing = request.testing;
  if (!testing) return null;
  const open = testing.fixes.filter((fix) => fix.doneAt === null).length;
  return (
    <>
      <Fold
        title="The test list"
        fact={
          testing.rounds.length === 0
            ? `${name} hasn't sent it yet`
            : `${testing.rounds.length} ${testing.rounds.length === 1 ? 'round' : 'rounds'} · the last on ${when(testing.rounds[testing.rounds.length - 1].answeredAt)}`
        }
        open={!testing.signed}
      >
        {testing.rounds.length === 0 ? (
          <p>{name} has the list of things to try, and hasn't sent it yet.</p>
        ) : (
          <Rounds lines={testing.lines} rounds={testing.rounds} label="The test list, round by round" />
        )}
      </Fold>
      {testing.fixes.length > 0 && (
        <Fold title="Fixes" fact={`${testing.fixes.length}${open > 0 ? ` · ${open} not done yet` : ' · all done'}`} open={open > 0}>
          <FixList fixes={testing.fixes} />
        </Fold>
      )}
      {testing.signed ? (
        <Fold title="The signed list and the last payment" fact={`Signed on ${when(testing.signed.signedAt)}`} open>
          <SignedAndPaid testing={testing} name={name} />
        </Fold>
      ) : (
        <p className="quiet">{name} signs and pays only when every answer is Yes. Nobody asks for the last payment before.</p>
      )}
    </>
  );
}
