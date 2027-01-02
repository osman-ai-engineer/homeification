import { useRef, useState, type Ref } from 'react';
import { Link } from 'react-router-dom';
import { api, type VisitRow } from '../../shared/api';
import { HomeCheckForm } from '../../shared/HomeCheckForm';
import { Paged } from '../../shared/Pager';
import { Answer, useLoaded } from '../../shared/useLoaded';
import { useFocusSwap, useFocusWhenLost } from '../../shared/useFocusSwap';
import { useWork } from '../../shared/useWork';
import { weekday } from '../../shared/words';

/**
 * The paid home checks. The installation manager chooses who goes; the person who went enters the
 * counts and the photos on the customer's behalf, and gives the request back to Sales and Marketing.
 */
export function VisitsPage({ portalKey }: { portalKey: string }) {
  const [visits, again, show] = useLoaded(() => api.visits());
  const [entering, setEntering] = useState<number | null>(null);
  const [done, setDone] = useState<string | null>(null);
  const { opened, opener } = useFocusSwap<HTMLDivElement>(entering);
  const note = useRef<HTMLParagraphElement>(null);
  useFocusWhenLost(done, note);

  return (
    <section className="card" aria-labelledby="visits">
      <div className="card-top">
        <h2 id="visits">Visits</h2>
        <button type="button" className="button button-light button-small" onClick={again}>
          Look again
        </button>
      </div>
      <p className="quiet">
        A customer who finds the check too much work pays $199, and we check their home for them. The installation
        manager chooses who goes. On the day, the person who went enters the counts and the photos here.
      </p>
      <p role="status" className={done ? 'done-note' : undefined} ref={note}>
        {done}
      </p>
      <Answer loaded={visits} again={again} loading="Loading the visits…">
        {(rows) => {
          const booked = rows.filter((row) => row.state === 'Booked');
          const finished = rows.filter((row) => row.state === 'Done');
          return (
            <>
              <h3 className="work-title">Booked</h3>
              {booked.length === 0 ? (
                <p className="empty">No visit is booked right now.</p>
              ) : (
                <VisitTable
                  rows={booked}
                  portalKey={portalKey}
                  label="Booked visits"
                  entering={entering}
                  enterButton={opener}
                  onEnter={(id) => {
                    setEntering(id);
                    setDone(null);
                  }}
                  onTry={() => setDone(null)}
                  onChanged={(after, said) => {
                    show(after);
                    setDone(said);
                  }}
                />
              )}
              {entering !== null && booked.some((row) => row.id === entering) && (
                <VisitEntry
                  key={entering}
                  ref={opened}
                  visitId={entering}
                  onCancel={() => setEntering(null)}
                  onDone={(after) => {
                    show(after);
                    setEntering(null);
                    setDone('The check is done. The request is with Sales and Marketing now, as "Photos received".');
                  }}
                />
              )}
              {finished.length > 0 && (
                <>
                  <h3 className="work-title">Done</h3>
                  <VisitTable rows={finished} portalKey={portalKey} label="Visits that are done" entering={null} />
                </>
              )}
            </>
          );
        }}
      </Answer>
    </section>
  );
}

function VisitTable({
  rows,
  portalKey,
  label,
  entering,
  enterButton,
  onEnter,
  onTry,
  onChanged,
}: {
  rows: VisitRow[];
  portalKey: string;
  label: string;
  entering: number | null;
  enterButton?: (visitId: number) => Ref<HTMLButtonElement>;
  onEnter?: (visitId: number) => void;
  onTry?: () => void;
  onChanged?: (after: VisitRow[], said: string) => void;
}) {
  return (
    <Paged rows={rows} label={`Pages of ${label.toLowerCase()}`}>
      {(shown) => (
        <div className="table-wrap">
          <table className="stack" aria-label={label}>
            <thead>
              <tr>
                <th scope="col">Customer</th>
                <th scope="col">When</th>
                <th scope="col">Address</th>
                <th scope="col">Phone</th>
                <th scope="col">Who goes</th>
              </tr>
            </thead>
            <tbody>
              {shown.map((row) => (
                <tr key={row.id}>
                  <th scope="row">
                    <Link to={`/portal/${portalKey}/customers/${row.customerId}`}>{row.customer}</Link>
                  </th>
                  <td data-label="When">
                    {weekday(row.day)}, {row.part.toLowerCase()}
                  </td>
                  <td data-label="Address">
                    {row.address ?? 'Not given yet'}
                    {!row.address && `, zip code ${row.zipCode}`}
                  </td>
                  <td data-label="Phone" className="no-wrap">
                    {row.phone}
                  </td>
                  <td data-label="Who goes">
                    <span className="who-goes">
                      <span>
                        {row.whoGoes ?? 'Nobody chosen yet'} {row.yours && <span className="tag">You</span>}
                      </span>
                      {onChanged && row.candidates.length > 0 && <WhoGoes row={row} onTry={onTry} onChanged={onChanged} />}
                      {onEnter && row.yours && row.canEnter && entering !== row.id && (
                        <button type="button" className="button button-small" ref={enterButton?.(row.id)} onClick={() => onEnter(row.id)}>
                          Enter the counts and photos{' '}<span className="visually-hidden">for {row.customer}</span>
                        </button>
                      )}
                      {row.yours && !row.canEnter && row.state === 'Booked' && (
                        <span className="by-line">You enter the counts and photos on the day of the visit.</span>
                      )}
                    </span>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </Paged>
  );
}

function WhoGoes({ row, onTry, onChanged }: { row: VisitRow; onTry?: () => void; onChanged: (after: VisitRow[], said: string) => void }) {
  const [person, setPerson] = useState(row.whoGoesId === null ? '' : String(row.whoGoesId));
  const { busy, error, setError, run } = useWork();

  function choose() {
    onTry?.();
    if (person === '') {
      setError('Choose who goes first.');
      return;
    }
    const name = row.candidates.find((each) => String(each.personId) === person)?.name ?? 'They';
    void run(async () => onChanged(await api.chooseWhoGoes(row.id, Number(person)), `${name} goes to ${row.customer}.`));
  }

  return (
    <span className="who-goes-form">
      <select aria-label={`Who goes to ${row.customer}`} value={person} disabled={busy} onChange={(e) => setPerson(e.target.value)}>
        <option value="">Choose who goes</option>
        {row.candidates.map((each) => (
          <option key={each.personId} value={each.personId} disabled={!each.free && each.personId !== row.whoGoesId}>
            {each.name}
            {!each.free && each.personId !== row.whoGoesId ? ' (not free then)' : ''}
          </option>
        ))}
      </select>
      <button type="button" className="button button-light button-small" disabled={busy} onClick={choose}>
        {row.whoGoesId === null ? 'Choose' : 'Change'}{' '}
        <span className="visually-hidden">who goes to {row.customer}</span>
      </button>
      {error && (
        <span className="form-error" role="alert">
          {error}
        </span>
      )}
    </span>
  );
}

/** After the visit: the same list and photos as on the customer's page, filled in by the person who went. */
function VisitEntry({
  visitId,
  onDone,
  onCancel,
  ref,
}: {
  visitId: number;
  onDone: (after: VisitRow[]) => void;
  onCancel: () => void;
  ref: Ref<HTMLDivElement>;
}) {
  const [check, again] = useLoaded(() => api.visitCheck(visitId), [visitId]);

  return (
    <div ref={ref} className="work" role="group" aria-label="The counts and photos of a visit">
      <Answer loaded={check} again={again} loading="Loading the customer's rooms…">
        {(c) => (
          <HomeCheckForm
            homeCheck={c.homeCheck}
            yours={false}
            title={`The check at ${c.visit.customer}'s home`}
            intro={
              <p>
                Go from room to room. Count the outlets and the lights, write down what is plugged into each outlet, and
                take one photo of each kind of wall outlet and light socket. We do no electrical wiring: if an outlet is
                burnt, broken or hot, tell the customer to stop using it.
              </p>
            }
            saveLabel="Save the list for later"
            sendLabel="The check is done: give it to Sales and Marketing"
            onSave={async (rooms) => (await api.saveVisitRooms(visitId, rooms)).homeCheck}
            onUpload={async (kind, roomId, files) => (await api.uploadVisitPhotos(visitId, kind, roomId, files)).homeCheck}
            onRemove={async (photoId) => (await api.removeVisitPhoto(visitId, photoId)).homeCheck}
            onSend={async (rooms) => onDone(await api.finishVisit(visitId, rooms))}
          />
        )}
      </Answer>
      <div className="actions">
        <button type="button" className="button button-light button-small" onClick={onCancel}>
          Close this form
        </button>
      </div>
    </div>
  );
}
