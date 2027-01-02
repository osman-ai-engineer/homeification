import { useState, type FormEvent, type ReactNode } from 'react';
import type { HomeCheck, QuoteDraft } from '../../shared/api';
import { DemoWarning } from '../../shared/Logo';
import { altOf } from '../../shared/PhotoUpload';
import { dollars } from '../../shared/words';

// Sales and Marketing's forms for step 4: going through the list and photos, and writing the quote.
// Each one only gathers what was typed. SalesPart sends it, and shows what the backend answers.

function Buttons({ busy, save, saving, cancel = 'Not now', onCancel }: { busy: boolean; save: string; saving: string; cancel?: string; onCancel: () => void }) {
  return (
    <div className="actions">
      <button type="submit" className="button" disabled={busy}>
        {busy ? saving : save}
      </button>
      <button type="button" className="button button-light" disabled={busy} onClick={onCancel}>
        {cancel}
      </button>
    </div>
  );
}

function Form({ title, onSubmit, children }: { title: string; onSubmit: () => void; children: ReactNode }) {
  function submit(event: FormEvent) {
    event.preventDefault();
    onSubmit();
  }
  return (
    <form className="plain-form work-form" onSubmit={submit} noValidate aria-label={title}>
      <h4>{title}</h4>
      {children}
    </form>
  );
}

function Wrong({ children }: { children: string | null }) {
  if (children === null) return null;
  return (
    <p className="form-error" role="alert">
      {children}
    </p>
  );
}

type FormProps = { name: string; busy: boolean; onCancel: () => void };

/** A phone call after the first one, such as "Maya doesn't see the email: Priya calls her". */
export function CallForm({ name, busy, onSave, onCancel }: FormProps & { onSave: (answered: boolean, about: string) => void }) {
  const [answered, setAnswered] = useState('yes');
  const [about, setAbout] = useState('');
  return (
    <Form title="Save a phone call" onSubmit={() => onSave(answered === 'yes', about)}>
      <div className="form-row">
        <label>
          Did {name} answer?
          <select value={answered} onChange={(e) => setAnswered(e.target.value)}>
            <option value="yes">Yes, {name} answered</option>
            <option value="no">No answer</option>
          </select>
        </label>
        <label>
          What was the call about?
          <input type="text" value={about} maxLength={200} onChange={(e) => setAbout(e.target.value)} />
        </label>
      </div>
      <DemoWarning />
      <Buttons busy={busy} save="Save the call" saving="Saving…" onCancel={onCancel} />
    </Form>
  );
}

/** "A photo is blurry, or a room is missing": we ask for only that one again. */
export function AskAgainForm({
  name,
  busy,
  homeCheck,
  onSave,
  onCancel,
}: FormProps & { homeCheck: HomeCheck; onSave: (more: { photoId?: number; roomId?: number; what: string }) => void }) {
  const [which, setWhich] = useState('');
  const [what, setWhat] = useState('');

  function save() {
    const [kind, id] = which.split(':');
    onSave(kind === 'photo' ? { photoId: Number(id), what } : kind === 'room' ? { roomId: Number(id), what } : { what });
  }

  return (
    <Form title="Ask for one thing again" onSubmit={save}>
      <p>
        A photo is blurry, or a room is missing: ask for only that one again. Everything else stays saved. {name} gets
        an email, and the request waits for photos.
      </p>
      <label>
        What do we need again?
        <select value={which} onChange={(e) => setWhich(e.target.value)}>
          <option value="">A room is missing from the list</option>
          {homeCheck.photos.map((photo) => (
            <option key={`photo:${photo.id}`} value={`photo:${photo.id}`}>
              Photo: {altOf(photo)}
            </option>
          ))}
          {homeCheck.rooms.map((room) => (
            <option key={`room:${room.id}`} value={`room:${room.id}`}>
              Room: {room.name}
            </option>
          ))}
        </select>
      </label>
      <label>
        What should {name} do?
        <span className="hint">Such as "The photo is blurry. Please take it again." or "Please add the laundry room."</span>
        <textarea rows={2} value={what} maxLength={300} onChange={(e) => setWhat(e.target.value)} />
      </label>
      <Buttons busy={busy} save={`Ask ${name} for only this again`} saving="Asking…" onCancel={onCancel} />
    </Form>
  );
}

/** A photo shows a burnt or broken outlet: the specialist calls at once, and the call is saved. */
export function UnsafeOutletForm({
  name,
  busy,
  homeCheck,
  onSave,
  onCancel,
}: FormProps & { homeCheck: HomeCheck; onSave: (photoId: number | null, where: string) => void }) {
  const outlets = homeCheck.photos.filter((photo) => photo.kind !== 'Document');
  const [photo, setPhoto] = useState('');
  const [where, setWhere] = useState('');
  return (
    <Form title="A photo shows a burnt or broken outlet" onSubmit={() => onSave(photo === '' ? null : Number(photo), where)}>
      <p className="rule-line">
        Call {name} at once: stop using it, and have a licensed electrician look at it.
      </p>
      <p>We don't work on wiring, and we never explain it. When you have called, save the call here. It goes on the record as a call and a note.</p>
      <div className="form-row">
        <label>
          Which photo shows it?
          <select value={photo} onChange={(e) => setPhoto(e.target.value)}>
            <option value="">Choose the photo</option>
            {outlets.map((each) => (
              <option key={each.id} value={each.id}>
                {altOf(each)}
              </option>
            ))}
          </select>
        </label>
        <label>
          Which outlet is it?
          <span className="hint">Such as "Kitchen, beside the window".</span>
          <input type="text" value={where} maxLength={200} onChange={(e) => setWhere(e.target.value)} />
        </label>
      </div>
      <Buttons busy={busy} save={`I called ${name}: save the call`} saving="Saving…" onCancel={onCancel} />
    </Form>
  );
}

const WHY = ['only two holes', 'burnt or broken'];
const ANOTHER = 'another reason';

type Mark = { outlets: string; choice: string; other: string };

/** Which outlets need a licensed electrician first, such as outlets with only two holes: our plugs need three. */
export function ElectricianForm({
  busy,
  homeCheck,
  onSave,
  onCancel,
}: Omit<FormProps, 'name'> & { homeCheck: HomeCheck; onSave: (rooms: { roomId: number; outlets: number; why: string }[]) => void }) {
  const [marks, setMarks] = useState<Record<number, Mark>>(() =>
    Object.fromEntries(
      homeCheck.rooms.map((room) => {
        const why = room.forElectricianWhy ?? '';
        const known = WHY.includes(why);
        return [
          room.id,
          { outlets: room.forElectrician > 0 ? String(room.forElectrician) : '', choice: why === '' ? WHY[0] : known ? why : ANOTHER, other: known ? '' : why },
        ];
      }),
    ),
  );

  const [wrong, setWrong] = useState<string | null>(null);

  function change(roomId: number, what: Partial<Mark>) {
    setMarks((was) => ({ ...was, [roomId]: { ...was[roomId], ...what } }));
  }

  function save() {
    // An empty field means none. Anything else that isn't a number is never quietly saved as none.
    const unclear = homeCheck.rooms.find((room) => !/^\d{0,3}$/.test(marks[room.id].outlets.trim()));
    if (unclear) return setWrong(`${unclear.name}: type how many outlets as a whole number, or leave it empty.`);
    setWrong(null);
    onSave(
      homeCheck.rooms.map((room) => {
        const mark = marks[room.id];
        const outlets = Number(mark.outlets.trim());
        return { roomId: room.id, outlets, why: outlets === 0 ? '' : mark.choice === ANOTHER ? mark.other : mark.choice };
      }),
    );
  }

  return (
    <Form title="Outlets for an electrician first" onSubmit={save}>
      <p>
        Our plugs need three holes. If a plug won't fit an outlet, or an outlet isn't safe, a licensed electrician has
        to fix that first, and it isn't in our price. Leave a room empty when all its outlets are fine.
      </p>
      <div className="table-wrap">
        <table className="stack" aria-label="Outlets for an electrician first">
          <thead>
            <tr>
              <th scope="col">Room</th>
              <th scope="col">Outlets it has</th>
              <th scope="col">How many need an electrician</th>
              <th scope="col">Why</th>
            </tr>
          </thead>
          <tbody>
            {homeCheck.rooms.map((room) => {
              const mark = marks[room.id];
              return (
                <tr key={room.id}>
                  <th scope="row">
                    {room.name}
                    {room.outside && ' (outside)'}
                  </th>
                  <td data-label="Outlets it has">{room.outlets ?? 'Not counted'}</td>
                  <td data-label="For an electrician">
                    <input
                      type="text"
                      inputMode="numeric"
                      className="count"
                      maxLength={3}
                      aria-label={`${room.name}: outlets for an electrician`}
                      value={mark.outlets}
                      onChange={(e) => change(room.id, { outlets: e.target.value })}
                    />
                  </td>
                  <td data-label="Why">
                    <span>
                      <select aria-label={`${room.name}: why`} value={mark.choice} onChange={(e) => change(room.id, { choice: e.target.value })}>
                        {[...WHY, ANOTHER].map((why) => (
                          <option key={why} value={why}>
                            {why}
                          </option>
                        ))}
                      </select>
                      {mark.choice === ANOTHER && (
                        <input
                          type="text"
                          maxLength={120}
                          aria-label={`${room.name}: the reason, in a few words`}
                          value={mark.other}
                          onChange={(e) => change(room.id, { other: e.target.value })}
                        />
                      )}
                    </span>
                  </td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>
      <Wrong>{wrong}</Wrong>
      <Buttons busy={busy} save="Save the outlets for an electrician" saving="Saving…" onCancel={onCancel} />
    </Form>
  );
}

/** "Something isn't in the price guide: the specialist asks Product and Services, and never guesses." */
export function ProductQuestionForm({ busy, onAsk, onCancel }: Omit<FormProps, 'name'> & { onAsk: (question: string) => void }) {
  const [question, setQuestion] = useState('');
  return (
    <Form title="Ask Product and Services" onSubmit={() => onAsk(question)}>
      <p>Something isn't in the price guide? Ask Product and Services, and never guess. The quote waits for their answer.</p>
      <label>
        Your question
        <span className="hint">Such as "The customer wants a smart plug for a 240-volt dryer outlet. Do we sell one, and what does it cost?"</span>
        <textarea rows={3} value={question} maxLength={1000} onChange={(e) => setQuestion(e.target.value)} />
      </label>
      <Buttons busy={busy} save="Send the question" saving="Sending…" onCancel={onCancel} />
    </Form>
  );
}

/** The answer to the customer's question about their price. It is emailed to them. */
export function AnswerQuestionForm({
  name,
  busy,
  question,
  onSend,
  onCancel,
}: FormProps & { question: string | null; onSend: (text: string) => void }) {
  const [text, setText] = useState('');
  return (
    <Form title={`Answer ${name}'s question`} onSubmit={() => onSend(text)}>
      {question && (
        <p>
          {name} asked: <strong className="long-words">"{question}"</strong>
        </p>
      )}
      <label>
        Your answer
        <span className="hint">We email it to {name}. If you called instead, save the call, and write here what you said.</span>
        <textarea rows={3} value={text} maxLength={1000} onChange={(e) => setText(e.target.value)} />
      </label>
      <Buttons busy={busy} save="Send the answer" saving="Sending…" onCancel={onCancel} />
    </Form>
  );
}

export type QuoteBody = {
  lines: { pieceId: number; howMany: number }[];
  electrician: string;
  askedFor: boolean;
  numbersMatch: boolean;
  fitsPhotos: boolean;
};

/**
 * The quote: one row for each smart device of the price guide, with how many, at the guide's price. The
 * numbers start from the customer's list. Before it is sent, the specialist answers three questions.
 */
export function QuoteForm({ name, busy, draft, onSend, onCancel }: FormProps & { draft: QuoteDraft; onSend: (body: QuoteBody) => void }) {
  const [counts, setCounts] = useState<Record<number, string>>(() =>
    Object.fromEntries(draft.pieces.map((piece) => [piece.id, String(draft.suggested.find((s) => s.pieceId === piece.id)?.howMany ?? 0)])),
  );
  const [electrician, setElectrician] = useState(draft.electrician);
  const [askedFor, setAskedFor] = useState(false);
  const [numbersMatch, setNumbersMatch] = useState(false);
  const [fitsPhotos, setFitsPhotos] = useState(false);

  const [wrong, setWrong] = useState<string | null>(null);

  const howMany = (pieceId: number) => (/^\d{1,4}$/.test((counts[pieceId] ?? '').trim()) ? Number(counts[pieceId]) : 0);
  const total = draft.pieces.reduce((sum, piece) => sum + piece.priceCents * howMany(piece.id), 0);
  const needsCheck = total > draft.checkAboveCents;

  function send() {
    // A count that isn't a number would leave the smart device out of the price, so it is asked again.
    const unclear = draft.pieces.find((piece) => !/^\d{0,4}$/.test((counts[piece.id] ?? '').trim()));
    if (unclear) return setWrong(`"${unclear.name}": type how many as a whole number, or 0.`);
    setWrong(null);
    onSend({
      lines: draft.pieces.map((piece) => ({ pieceId: piece.id, howMany: howMany(piece.id) })).filter((line) => line.howMany > 0),
      electrician,
      askedFor,
      numbersMatch,
      fitsPhotos,
    });
  }

  return (
    <Form title={`The quote for ${name}`} onSubmit={send}>
      <p>
        We counted these from {name}'s list. Check each one. Every smart device and every price comes from the price guide. If
        something isn't in it, ask Product and Services, and never guess.
      </p>
      {draft.pieces.length === 0 ? (
        <p className="empty">The price guide has no smart devices we sell right now. Ask Product and Services.</p>
      ) : (
        <div className="table-wrap">
          <table className="stack price-table" aria-label="How many of each smart device">
            <thead>
              <tr>
                <th scope="col">Smart device</th>
                <th scope="col">Unit</th>
                <th scope="col">Price for each</th>
                <th scope="col">How many</th>
                <th scope="col">Total</th>
              </tr>
            </thead>
            <tbody>
              {draft.pieces.map((piece) => (
                <tr key={piece.id}>
                  <th scope="row">{piece.name}</th>
                  <td data-label="Unit">{piece.unit}</td>
                  <td data-label="Price for each">{dollars(piece.priceCents)}</td>
                  <td data-label="How many">
                    <input
                      type="text"
                      inputMode="numeric"
                      className="count"
                      maxLength={4}
                      aria-label={`${piece.name}: how many`}
                      value={counts[piece.id] ?? ''}
                      onChange={(e) => setCounts((was) => ({ ...was, [piece.id]: e.target.value }))}
                    />
                  </td>
                  <td data-label="Total">{dollars(piece.priceCents * howMany(piece.id))}</td>
                </tr>
              ))}
            </tbody>
            <tfoot>
              <tr>
                <th scope="row" colSpan={4}>
                  Total
                </th>
                <td data-label="Total" aria-live="polite">
                  {dollars(total)}
                </td>
              </tr>
              {draft.visitCreditCents > 0 && (
                <tr className="credit-line">
                  <th scope="row" colSpan={4}>
                    Already paid for our visit
                  </th>
                  <td data-label="Taken off">{dollars(-draft.visitCreditCents)}</td>
                </tr>
              )}
            </tfoot>
          </table>
        </div>
      )}
      {draft.visitCreditCents > 0 && (
        <p className="quiet">
          {name} paid {dollars(draft.visitCreditCents)} for our visit. We take it off what they pay when they sign.
        </p>
      )}
      {needsCheck && (
        <p className="rule-line" role="note">
          Above {dollars(draft.checkAboveCents)}: the sales manager checks it before it is sent.
        </p>
      )}
      <label>
        What an electrician must do first
        <span className="hint">It is printed under the total. Leave it empty when every outlet fits our plugs.</span>
        <textarea rows={3} value={electrician} maxLength={600} onChange={(e) => setElectrician(e.target.value)} />
      </label>
      <fieldset>
        <legend>The check, before it is sent</legend>
        <label className="choice">
          <input type="checkbox" checked={askedFor} onChange={(e) => setAskedFor(e.target.checked)} />
          Is everything {name} asked for in it?
        </label>
        <label className="choice">
          <input type="checkbox" checked={numbersMatch} onChange={(e) => setNumbersMatch(e.target.checked)} />
          Do the numbers match {name}'s list?
        </label>
        <label className="choice">
          <input type="checkbox" checked={fitsPhotos} onChange={(e) => setFitsPhotos(e.target.checked)} />
          Does each plug and bulb fit what is in {name}'s photos?
        </label>
      </fieldset>
      <Wrong>{wrong}</Wrong>
      <Buttons
        busy={busy}
        save={needsCheck ? `Give it to the sales manager to check: ${dollars(total)}` : `Send this price: ${dollars(total)}`}
        saving="Sending…"
        onCancel={onCancel}
      />
    </Form>
  );
}
