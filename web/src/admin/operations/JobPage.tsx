import { useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { Fold } from '../../shared/Fold';
import { api, type JobRoom, type JobView } from '../../shared/api';
import { PersonCard } from '../../shared/Avatar';
import { ExtrasList, PiecesByRoom } from '../../shared/InstallationViews';
import { RequirementsView } from '../../shared/RequirementsView';
import { Answer, useLoaded } from '../../shared/useLoaded';
import { useWork } from '../../shared/useWork';
import { dollars, weekday, when } from '../../shared/words';
import { isSecondClick } from '../secondClick';
import { TestingJob } from './TestingJob';

type Act = (action: string, said: string, more?: Record<string, unknown>) => Promise<boolean>;

/**
 * The Job page of one installation. It is made for a phone: the installation specialist stands in
 * the customer's home, goes through the smart devices line by line, and marks each one as installed.
 */
export function JobPage({ requestId, portalKey }: { requestId: string; portalKey: string }) {
  const [job, again, show] = useLoaded(() => api.job(requestId), [requestId]);
  const [done, setDone] = useState<string | null>(null);
  const { busy, error, run } = useWork();

  return (
    <section aria-label="The job">
      <p className="back-link">
        <Link to={`/portal/${portalKey}/jobs`}>Back to my jobs</Link>
      </p>
      <Answer loaded={job} again={again} loading="Loading the job…">
        {(j) => {
          const first = j.customer.split(' ')[0];
          const can = (action: string) => j.actions.includes(action as never);
          const act: Act = (action, said, more = {}) => {
            setDone(null);
            return run(async () => {
              show(await api.jobAction(j.requestId, action, j.seen, more));
              setDone(said);
            });
          };
          const said = (
            <>
              {done && (
                <p role="status" className="done-note">
                  {done}
                </p>
              )}
              {error && (
                <div className="form-error" role="alert">
                  <p>{error}</p>
                  <button type="button" className="button button-light button-small" onClick={again}>
                    Look again
                  </button>
                </div>
              )}
            </>
          );
          const hub = j.bought.find((line) => line.pieceKey === 'hub');
          const hubFirst = can('pieces') && hub !== undefined && hub.installed === 0;
          return (
            <>
              <div className="card">
                <p className="eyebrow">Job</p>
                <h2>{j.customer}</h2>
                <dl className="facts">
                  <div>
                    <dt>Status</dt>
                    <dd>
                      <span className="tag">{j.status}</span>
                    </dd>
                  </div>
                  <div>
                    <dt>Day</dt>
                    <dd>{j.day ? `${weekday(j.day)}, between 9 and 9:30 am` : 'No day'}</dd>
                  </div>
                  <div>
                    <dt>Home</dt>
                    <dd className="long-words">{j.address ?? 'No address yet'}</dd>
                  </div>
                  <div>
                    <dt>Phone</dt>
                    <dd>
                      <a href={`tel:${j.phone}`}>{j.phone}</a>
                    </dd>
                  </div>
                </dl>
                <div className="people-row">
                  {j.team.map((person) => (
                    <PersonCard key={person.id} person={person} />
                  ))}
                </div>
                {!j.yours && <p className="quiet">The installation specialist of this job works on it. You can read it.</p>}
                {j.yours && j.status === 'Ready to install' && !j.today && j.day && (
                  <p className="quiet">This installation is on {weekday(j.day)}. You start it when you are in the home.</p>
                )}
                {/* Once "Nobody is home" is recorded, none of the cards below is left to say that it worked. */}
                {!can('start') && j.status !== 'Installing' && !j.testing && said}
              </div>

              <div className="safety-note" role="note" aria-label="What we never do">
                <strong>What we never do</strong>
                <ul>
                  {j.never.map((rule) => (
                    <li key={rule}>{rule}</li>
                  ))}
                </ul>
              </div>

              {can('start') && (
                <div className="card">
                  <h3>At the door</h3>
                  {said}
                  <div className="actions">
                    <button
                      type="button"
                      className="button"
                      disabled={busy}
                      onClick={() => act('start', `The installation has started. The status is "Installing".`)}
                    >
                      We are in the home: start the installation
                    </button>
                  </div>
                  <NobodyHome first={first} busy={busy} act={act} />
                </div>
              )}

              {j.status === 'Installing' && (
                <>
                  <div className="card">
                    <h3>The smart devices, line by line</h3>
                    <Bought job={j} />
                    {!can('start') && said}
                    {hubFirst && <HubFirst job={j} busy={busy} act={act} />}
                  </div>

                  {can('pieces') &&
                    !hubFirst &&
                    j.rooms.map((room) => (
                      <Room key={contentOf(room)} room={room} job={j} busy={busy} act={act} open={room.id === j.rooms.find((each) => each.suggested.length > 0)?.id} />
                    ))}
                  {!can('pieces') && j.rooms.some((room) => room.installed.length > 0) && (
                    <div className="card">
                      <h3>Installed so far</h3>
                      <PiecesByRoom pieces={j.rooms.flatMap((room) => room.installed)} label="Installed smart devices, room by room" />
                    </div>
                  )}

                  {can('extra') && (
                    <div className="card">
                      <h3>When something is not as planned</h3>
                      {j.extras.length > 0 && <ExtrasList extras={j.extras} name={first} />}
                      <OfferExtra job={j} first={first} busy={busy} act={act} />
                      <UnsafeOutlet job={j} first={first} busy={busy} act={act} />
                      {j.hubRoomId !== null && <HubMoved job={j} busy={busy} act={act} />}
                      <JobNote busy={busy} act={act} />
                    </div>
                  )}

                  {can('finish') && (
                    <div className="card">
                      <h3>Finish</h3>
                      {j.whyNotFinish ? (
                        <p className="rule-line">{j.whyNotFinish}</p>
                      ) : (
                        <p>
                          Every smart device is marked. When you finish, {first} gets the list of things to try this evening.
                          The last payment will be {dollars(j.lastPaymentCents)}.
                        </p>
                      )}
                      <div className="actions">
                        <button
                          type="button"
                          className="button"
                          disabled={busy || j.whyNotFinish !== null}
                          onClick={() => act('finish', `The installation is finished. ${first} has the list of things to try.`)}
                        >
                          Finish the installation
                        </button>
                      </div>
                    </div>
                  )}
                </>
              )}

              {j.testing && <TestingJob job={j} busy={busy} act={act} said={said} />}

              {j.requirements && (
                <div className="card card-fold">
                  <Fold level={3} title={`${first}'s requirements`} fact={`${first} said yes on ${when(j.requirements.confirmedAt)}`}>
                    <RequirementsView requirements={j.requirements} name={first} />
                  </Fold>
                </div>
              )}
            </>
          );
        }}
      </Answer>
    </section>
  );
}

/** What the customer bought, with how many of each are marked. */
function Bought({ job }: { job: JobView }) {
  return (
    <div className="table-wrap">
      <table className="stack" aria-label="What the customer bought">
        <thead>
          <tr>
            <th scope="col">Smart device</th>
            <th scope="col">Bought</th>
            <th scope="col">Marked as installed</th>
          </tr>
        </thead>
        <tbody>
          {job.bought.map((line) => (
            <tr key={line.pieceKey}>
              <th scope="row">{line.piece}</th>
              <td data-label="Bought">{line.howMany}</td>
              <td data-label="Marked as installed">
                <span>
                  {line.installed}{' '}
                  {line.installed >= line.howMany ? <span className="tag">All</span> : <span className="tag tag-quiet">{line.howMany - line.installed} to go</span>}
                </span>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

function NobodyHome({ first, busy, act }: { first: string; busy: boolean; act: Act }) {
  const [called, setCalled] = useState(false);
  const [waited, setWaited] = useState(false);
  const [wrong, setWrong] = useState<string | null>(null);

  function send(event: FormEvent) {
    event.preventDefault();
    if (!called || !waited) {
      setWrong('First call the customer and wait 15 minutes. Then tick both boxes.');
      return;
    }
    setWrong(null);
    void act('nobody-home', `Recorded. We emailed ${first}, who picks a new day on their own page.`, { called, waited });
  }
  return (
    <form className="plain-form work-form" onSubmit={send} noValidate aria-label="Nobody is home">
      <h4>Nobody is home?</h4>
      <p className="quiet">Call {first}, and wait 15 minutes. Then record both here. {first} picks a new day on their own page.</p>
      <label className="choice">
        <input type="checkbox" checked={called} onChange={(e) => setCalled(e.target.checked)} />I called {first}, and nobody answered
      </label>
      <label className="choice">
        <input type="checkbox" checked={waited} onChange={(e) => setWaited(e.target.checked)} />I waited 15 minutes at the door
      </label>
      {wrong && (
        <p className="form-error" role="alert">
          {wrong}
        </p>
      )}
      <div className="actions">
        <button type="submit" className="button button-light" disabled={busy}>
          Record that nobody was home
        </button>
      </div>
    </form>
  );
}

/** The hub is the first smart device: every other smart device talks to it. */
function HubFirst({ job, busy, act }: { job: JobView; busy: boolean; act: Act }) {
  const inside = job.rooms.filter((room) => !room.outside);
  const [room, setRoom] = useState(String((inside.find((r) => r.name === 'Living room') ?? inside[0] ?? job.rooms[0])?.id ?? ''));
  return (
    <form
      className="plain-form work-form"
      aria-label="Start with the hub"
      noValidate
      onSubmit={(event) => {
        event.preventDefault();
        void act('pieces', 'The hub is marked. Now go from room to room.', {
          roomId: Number(room),
          pieces: [{ piece: 'hub', howMany: 1, controls: null }],
        });
      }}
    >
      <h4>Start with the hub</h4>
      <p className="quiet">Every other smart device talks to the hub. Put it near the middle of the home, and plug it in.</p>
      <label>
        Which room is the hub in?
        <select value={room} onChange={(e) => setRoom(e.target.value)}>
          {job.rooms.map((r) => (
            <option key={r.id} value={r.id}>
              {r.name}
            </option>
          ))}
        </select>
      </label>
      <div className="actions">
        <button type="submit" className="button" disabled={busy || room === ''}>
          The hub is installed here
        </button>
      </div>
    </form>
  );
}

/** A room starts again when its own smart devices change. Marking one room never empties what is typed in another. */
function contentOf(room: JobRoom): string {
  return JSON.stringify([room.id, room.installed.map((piece) => piece.id), room.suggested]);
}

type Line = { key: string; piece: string; name: string; ticked: boolean; howMany: string; controls: string };

/** One room: what is installed there, and what the customer's list says still belongs there. */
function Room({ room, job, busy, act, open }: { room: JobRoom; job: JobView; busy: boolean; act: Act; open: boolean }) {
  const left = (pieceKey: string) => {
    const line = job.bought.find((b) => b.pieceKey === pieceKey);
    return line ? line.howMany - line.installed : 0;
  };
  const others = job.bought.filter((line) => line.pieceKey !== 'hub' && line.howMany > line.installed);
  const [lines, setLines] = useState<Line[]>(() =>
    room.suggested.map((s, index) => ({
      key: `${s.pieceKey}-${index}`,
      piece: s.pieceKey,
      name: s.piece,
      ticked: true,
      howMany: String(s.howMany),
      controls: s.controls,
    })),
  );
  const [typed, setOther] = useState({ piece: '', howMany: '1', controls: '' });
  // The last one of a smart device can go to another room meanwhile. Then it is no longer on this list.
  const other = others.some((line) => line.pieceKey === typed.piece) ? typed : { ...typed, piece: '' };
  const [wrong, setWrong] = useState<string | null>(null);

  function change(key: string, more: Partial<Line>) {
    setLines(lines.map((line) => (line.key === key ? { ...line, ...more } : line)));
  }

  function send(event: FormEvent) {
    event.preventDefault();
    const pieces: { piece: string; howMany: number; controls: string }[] = [];
    const all = [...lines.filter((line) => line.ticked)];
    if (other.piece !== '') {
      const name = job.bought.find((b) => b.pieceKey === other.piece)?.piece ?? other.piece;
      all.push({ key: 'other', piece: other.piece, name, ticked: true, howMany: other.howMany, controls: other.controls });
    }
    for (const line of all) {
      const howMany = /^\d{1,3}$/.test(line.howMany.trim()) ? Number(line.howMany) : 0;
      if (howMany < 1) return setWrong(`Type how many of "${line.name}" you installed.`);
      if (line.controls.trim() === '') return setWrong(`Write what "${line.name}" controls, such as "TV".`);
      pieces.push({ piece: line.piece, howMany, controls: line.controls });
    }
    if (pieces.length === 0) return setWrong('Tick at least one smart device.');
    setWrong(null);
    void act('pieces', `Marked in the ${room.name}.`, { roomId: room.id, pieces });
  }

  const nothingLeft = lines.length === 0 && others.length === 0;
  const marked = room.installed.reduce((sum, piece) => sum + piece.howMany, 0);
  return (
    <div className="card card-fold job-room">
      <Fold
        level={3}
        title={room.name}
        fact={
          <>
            {room.outside && <span className="tag tag-quiet">Outside</span>} {job.hubRoomId === room.id && <span className="tag">The hub is here</span>}{' '}
            {lines.length > 0
              ? `${lines.length} ${lines.length === 1 ? 'kind of smart device' : 'kinds of smart devices'} to mark${marked > 0 ? ` · ${marked} marked` : ''}`
              : marked > 0
                ? `Done · ${marked} marked`
                : 'Nothing belongs here'}
          </>
        }
        open={open}
      >
      {room.installed.length > 0 && (
        <ul className="plain-list" aria-label={`Installed in the ${room.name}`}>
          {room.installed.map((piece) => (
            <li key={piece.id} className="row-line">
              <span className="long-words">
                <strong>
                  {piece.howMany} x {piece.piece}
                </strong>
                : {piece.controls}
              </span>
              {piece.pieceKey !== 'hub' && (
                <button
                  type="button"
                  className="button button-light button-small"
                  disabled={busy}
                  aria-label={`Take back ${piece.howMany} x ${piece.piece} in the ${room.name}: ${piece.controls}`}
                  onClick={(event) => {
                    if (!isSecondClick(event)) void act(`pieces/${piece.id}/take-back`, `Taken back in the ${room.name}.`);
                  }}
                >
                  Marked by mistake
                </button>
              )}
            </li>
          ))}
        </ul>
      )}
      {nothingLeft ? (
        <p className="quiet">{room.installed.length > 0 ? 'Nothing more belongs in this room.' : 'Nothing belongs in this room.'}</p>
      ) : (
        <form className="plain-form" onSubmit={send} noValidate aria-label={`Mark smart devices in the ${room.name}`}>
          {lines.map((line) => (
            <fieldset key={line.key} className="piece-line">
              <label className="choice">
                <input type="checkbox" checked={line.ticked} onChange={(e) => change(line.key, { ticked: e.target.checked })} />
                <span>
                  <strong>{line.name}</strong> ({left(line.piece)} to go)
                </span>
              </label>
              {line.ticked && (
                <div className="piece-fields">
                  <label>
                    How many
                    <input
                      className="count"
                      type="text"
                      inputMode="numeric"
                      maxLength={3}
                      value={line.howMany}
                      aria-label={`How many of "${line.name}" in the ${room.name}`}
                      onChange={(e) => change(line.key, { howMany: e.target.value })}
                    />
                  </label>
                  <label>
                    What it controls
                    <input
                      type="text"
                      maxLength={200}
                      value={line.controls}
                      aria-label={`What "${line.name}" controls in the ${room.name}`}
                      onChange={(e) => change(line.key, { controls: e.target.value })}
                    />
                  </label>
                </div>
              )}
            </fieldset>
          ))}
          {others.length > 0 && (
            <details className="piece-line">
              <summary>Another smart device in this room</summary>
              <div className="piece-fields">
                <label>
                  Smart device
                  <select value={other.piece} onChange={(e) => setOther({ ...other, piece: e.target.value })}>
                    <option value="">None</option>
                    {others.map((line) => (
                      <option key={line.pieceKey} value={line.pieceKey}>
                        {line.piece} ({line.howMany - line.installed} to go)
                      </option>
                    ))}
                  </select>
                </label>
                <label>
                  How many
                  <input className="count" type="text" inputMode="numeric" maxLength={3} value={other.howMany} onChange={(e) => setOther({ ...other, howMany: e.target.value })} />
                </label>
                <label>
                  What it controls
                  <input type="text" maxLength={200} value={other.controls} onChange={(e) => setOther({ ...other, controls: e.target.value })} />
                </label>
              </div>
            </details>
          )}
          {wrong && (
            <p className="form-error" role="alert">
              {wrong}
            </p>
          )}
          <div className="actions">
            <button type="submit" className="button" disabled={busy}>
              Mark as installed in the {room.name}
            </button>
          </div>
        </form>
      )}
      </Fold>
    </div>
  );
}

/** "She forgot something": an extra from the price guide. It is added only with the customer's written yes. */
function OfferExtra({ job, first, busy, act }: { job: JobView; first: string; busy: boolean; act: Act }) {
  const [piece, setPiece] = useState('');
  const [howMany, setHowMany] = useState('1');
  const [wrong, setWrong] = useState<string | null>(null);
  const chosen = job.canAdd.find((p) => String(p.id) === piece);
  const many = /^\d{1,3}$/.test(howMany.trim()) ? Number(howMany) : 0;

  async function send(event: FormEvent) {
    event.preventDefault();
    if (!chosen) return setWrong('Choose a smart device from the price guide.');
    if (many < 1 || many > 100) return setWrong('Type how many, from 1 to 100.');
    setWrong(null);
    if (await act('extras', `Offered. It is added only if ${first} says yes in writing on their own page.`, { pieceId: chosen.id, howMany: many })) {
      setPiece('');
      setHowMany('1');
    }
  }
  return (
    <details className="job-more">
      <summary>{first} forgot something: offer an extra</summary>
      <form className="plain-form" onSubmit={send} noValidate aria-label="Offer an extra">
        <p className="quiet">
          An extra comes from the price guide, at its price. Show {first} the cost. It is added to the last payment only
          if {first} says yes in writing on their own page. {first} can also say no.
        </p>
        <div className="form-row">
          <label>
            Smart device
            <select value={piece} onChange={(e) => setPiece(e.target.value)}>
              <option value="">Choose…</option>
              {job.canAdd.map((p) => (
                <option key={p.id} value={p.id}>
                  {p.name}, {dollars(p.priceCents)} {p.unit}
                </option>
              ))}
            </select>
          </label>
          <label>
            How many
            <input className="count" type="text" inputMode="numeric" maxLength={3} value={howMany} onChange={(e) => setHowMany(e.target.value)} />
          </label>
        </div>
        {chosen && many >= 1 && many <= 100 && (
          <p role="status">
            <strong>
              This costs {dollars(chosen.priceCents * many)}: {many} x {chosen.name}.
            </strong>
          </p>
        )}
        {wrong && (
          <p className="form-error" role="alert">
            {wrong}
          </p>
        )}
        <div className="actions">
          <button type="submit" className="button button-light" disabled={busy}>
            Offer this extra
          </button>
        </div>
      </form>
    </details>
  );
}

/** An outlet that is loose or hot is not used. The customer calls a licensed electrician. */
function UnsafeOutlet({ job, first, busy, act }: { job: JobView; first: string; busy: boolean; act: Act }) {
  const [room, setRoom] = useState('');
  const [controls, setControls] = useState('');
  const [what, setWhat] = useState('');
  const [wrong, setWrong] = useState<string | null>(null);
  const things = (job.rooms.find((r) => String(r.id) === room)?.suggested ?? []).filter((s) => s.pieceKey.startsWith('plug-'));

  async function send(event: FormEvent) {
    event.preventDefault();
    if (room === '') return setWrong('Choose the room.');
    if (controls.trim() === '') return setWrong('Write what the plug was for, such as "Heater".');
    if (what === '') return setWrong('Choose what is wrong with the outlet.');
    setWrong(null);
    if (
      await act('unsafe-outlet', `Saved. We emailed ${first} to call a licensed electrician. The plug comes off the last payment.`, {
        roomId: Number(room),
        controls,
        what,
      })
    ) {
      setControls('');
      setWhat('');
    }
  }
  return (
    <details className="job-more">
      <summary>An outlet is loose or hot</summary>
      <form className="plain-form" onSubmit={send} noValidate aria-label="An outlet is loose or hot">
        <p className="rule-line">Don't use the outlet, and don't repair it. We never do electrical wiring.</p>
        <p className="quiet">
          Tell {first} to call a licensed electrician. It is saved on the record, the plug for this outlet is not
          installed, and its price comes off the last payment.
        </p>
        <div className="form-row">
          <label>
            Room
            <select
              value={room}
              onChange={(e) => {
                setRoom(e.target.value);
                setControls('');
              }}
            >
              <option value="">Choose…</option>
              {job.rooms.map((r) => (
                <option key={r.id} value={r.id}>
                  {r.name}
                </option>
              ))}
            </select>
          </label>
          <label>
            What was the plug for?
            <input type="text" list="unsafe-things" maxLength={200} value={controls} onChange={(e) => setControls(e.target.value)} />
            <datalist id="unsafe-things">
              {things.map((thing) => (
                <option key={thing.controls} value={thing.controls} />
              ))}
            </datalist>
          </label>
        </div>
        <fieldset>
          <legend>What is wrong with the outlet?</legend>
          {['loose', 'hot', 'loose and hot'].map((each) => (
            <label className="choice" key={each}>
              <input type="radio" name="unsafe-what" checked={what === each} onChange={() => setWhat(each)} />
              It is {each}
            </label>
          ))}
        </fieldset>
        {wrong && (
          <p className="form-error" role="alert">
            {wrong}
          </p>
        )}
        <div className="actions">
          <button type="submit" className="button button-light" disabled={busy}>
            We don't use this outlet
          </button>
        </div>
      </form>
    </details>
  );
}

/** "A room is too far from the hub": the hub goes to another room, and a note says so. */
function HubMoved({ job, busy, act }: { job: JobView; busy: boolean; act: Act }) {
  const [room, setRoom] = useState('');
  const [why, setWhy] = useState('');
  const [wrong, setWrong] = useState<string | null>(null);

  async function send(event: FormEvent) {
    event.preventDefault();
    if (room === '') return setWrong('Choose the room the hub is in now.');
    setWrong(null);
    if (await act('hub-moved', 'Saved. A note on the record says the hub was moved.', { roomId: Number(room), why })) {
      setRoom('');
      setWhy('');
    }
  }
  return (
    <details className="job-more">
      <summary>A room is too far from the hub</summary>
      <form className="plain-form" onSubmit={send} noValidate aria-label="The hub was moved">
        <p className="quiet">Move the hub nearer to the middle of the home. A note on the record says where it is now.</p>
        <div className="form-row">
          <label>
            The hub is now in
            <select value={room} onChange={(e) => setRoom(e.target.value)}>
              <option value="">Choose…</option>
              {job.rooms
                .filter((r) => r.id !== job.hubRoomId)
                .map((r) => (
                  <option key={r.id} value={r.id}>
                    {r.name}
                  </option>
                ))}
            </select>
          </label>
          <label>
            Which room was too far?
            <input type="text" maxLength={300} value={why} onChange={(e) => setWhy(e.target.value)} />
          </label>
        </div>
        {wrong && (
          <p className="form-error" role="alert">
            {wrong}
          </p>
        )}
        <div className="actions">
          <button type="submit" className="button button-light" disabled={busy}>
            The hub was moved
          </button>
        </div>
      </form>
    </details>
  );
}

function JobNote({ busy, act }: { busy: boolean; act: Act }) {
  const [text, setText] = useState('');
  const [wrong, setWrong] = useState<string | null>(null);

  async function send(event: FormEvent) {
    event.preventDefault();
    if (text.trim() === '') return setWrong('Write the note first.');
    setWrong(null);
    if (await act('note', "The note is on the customer's record.", { text })) setText('');
  }
  return (
    <details className="job-more">
      <summary>Write a note about this job</summary>
      <form className="plain-form" onSubmit={send} noValidate aria-label="A note about this job">
        <label>
          Note
          <span className="hint">Such as how "Goodnight" is set up. Everyone who works for the customer reads it.</span>
          <textarea rows={3} maxLength={1000} value={text} onChange={(e) => setText(e.target.value)} />
        </label>
        {wrong && (
          <p className="form-error" role="alert">
            {wrong}
          </p>
        )}
        <div className="actions">
          <button type="submit" className="button button-light" disabled={busy}>
            Save the note
          </button>
        </div>
      </form>
    </details>
  );
}
