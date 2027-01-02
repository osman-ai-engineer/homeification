import { useState, type FormEvent, type Ref } from 'react';
import { api, type Piece, type PriceGuide, type Session } from '../../shared/api';
import { Answer, useLoaded } from '../../shared/useLoaded';
import { useFocusSwap } from '../../shared/useFocusSwap';
import { useWork } from '../../shared/useWork';
import { centsOf, dollars } from '../../shared/words';
import { isSecondClick } from '../secondClick';

export const EDIT_PRICE_GUIDE = 'product.price-guide.edit';

/**
 * The price guide: every smart device we sell, with its unit and its price. Sales and Marketing reads it
 * to write a quote; the Tangible products team keeps it up to date.
 */
export function PriceGuidePage({ session }: { session: Session }) {
  const [guide, again, show] = useLoaded(() => api.priceGuide());
  const mayEdit = session.permissions.includes(EDIT_PRICE_GUIDE);
  const [changing, setChanging] = useState<number | null>(null);
  const [done, setDone] = useState<string | null>(null);
  const { busy, error, setError, run } = useWork();
  const { opened, opener } = useFocusSwap(changing);

  async function act(work: () => Promise<PriceGuide>, said: string): Promise<boolean> {
    setDone(null);
    return run(async () => {
      show(await work());
      setDone(said);
      setChanging(null);
    });
  }

  return (
    <section className="card" aria-labelledby="price-guide">
      <h2 id="price-guide">The price guide</h2>
      <p className="quiet">
        A quote can only have smart devices from this guide, at the guide's price. If something isn't in it, the sales
        specialist asks Product and Services, and never guesses. A new price is only for new quotes: a quote we already
        sent keeps its prices for 30 days.
      </p>
      <Answer loaded={guide} again={again} loading="Loading the price guide…">
        {(g) => (
          <>
            {g.pieces.length === 0 ? (
              <p className="empty">The price guide has no smart devices yet.</p>
            ) : (
              <div className="table-wrap">
                <table className="stack" aria-label="The price guide">
                  <thead>
                    <tr>
                      <th scope="col">Smart device</th>
                      <th scope="col">Unit</th>
                      <th scope="col">Price</th>
                      <th scope="col">Sold</th>
                      {mayEdit && <th scope="col">Change</th>}
                    </tr>
                  </thead>
                  <tbody>
                    {g.pieces.map((piece) =>
                      changing === piece.id ? (
                        <tr key={piece.id}>
                          <td colSpan={5}>
                            <PieceForm
                              ref={opened}
                              title={`Change ${piece.name}`}
                              piece={piece}
                              busy={busy}
                              save="Save"
                              onProblem={setError}
                              onSave={(name, unit, cents) =>
                                act(() => api.changePiece(piece.id, name, unit, cents, piece.sold), `Saved: ${name.trim()}, ${dollars(cents)}.`)
                              }
                              onCancel={() => {
                                setChanging(null);
                                setError(null);
                              }}
                            />
                          </td>
                        </tr>
                      ) : (
                        <tr key={piece.id}>
                          <th scope="row">{piece.name}</th>
                          <td data-label="Unit">{piece.unit}</td>
                          <td data-label="Price">{dollars(piece.priceCents)}</td>
                          <td data-label="Sold">{piece.sold ? 'Yes' : <span className="tag tag-quiet">No longer sold</span>}</td>
                          {mayEdit && (
                            <td data-label="Change">
                              <span className="row-buttons">
                                <button
                                  type="button"
                                  className="button button-light button-small"
                                  disabled={busy}
                                  ref={opener(piece.id)}
                                  aria-label={`Change ${piece.name}`}
                                  onClick={() => {
                                    setChanging(piece.id);
                                    setDone(null);
                                    setError(null);
                                  }}
                                >
                                  Change
                                </button>
                                <button
                                  type="button"
                                  className="button button-light button-small"
                                  disabled={busy}
                                  aria-label={piece.sold ? `Stop selling ${piece.name}` : `Sell ${piece.name} again`}
                                  onClick={(event) => {
                                    if (isSecondClick(event)) return;
                                    void act(
                                      () => api.changePiece(piece.id, piece.name, piece.unit, piece.priceCents, !piece.sold),
                                      piece.sold ? `We no longer sell: ${piece.name}.` : `We sell it again: ${piece.name}.`,
                                    );
                                  }}
                                >
                                  {piece.sold ? 'Stop selling' : 'Sell again'}
                                </button>
                              </span>
                            </td>
                          )}
                        </tr>
                      ),
                    )}
                  </tbody>
                </table>
              </div>
            )}
            <p role="status" className={done ? 'done-note' : undefined}>
              {done}
            </p>
            {error && (
              <p className="form-error" role="alert">
                {error}
              </p>
            )}
            {!mayEdit && (
              <p className="quiet">
                Only the tangible products manager and specialists, and the chief product officer, change the price guide.
              </p>
            )}
            {mayEdit && (
              <PieceForm
                key={g.pieces.length}
                title="Add a smart device"
                busy={busy}
                save="Add to the price guide"
                onProblem={setError}
                onSave={(name, unit, cents) => act(() => api.addPiece(name, unit, cents), `Added to the price guide: ${name.trim()}, ${dollars(cents)}.`)}
              />
            )}
          </>
        )}
      </Answer>
    </section>
  );
}

function PieceForm({
  title,
  piece,
  busy,
  save,
  onSave,
  onProblem,
  onCancel,
  ref,
}: {
  title: string;
  piece?: Piece;
  busy: boolean;
  save: string;
  onSave: (name: string, unit: string, priceCents: number) => Promise<boolean>;
  onProblem: (message: string | null) => void;
  onCancel?: () => void;
  ref?: Ref<HTMLFormElement>;
}) {
  const [name, setName] = useState(piece?.name ?? '');
  const [unit, setUnit] = useState(piece?.unit ?? '');
  const [price, setPrice] = useState(piece ? (piece.priceCents / 100).toFixed(piece.priceCents % 100 === 0 ? 0 : 2) : '');

  function submit(event: FormEvent) {
    event.preventDefault();
    const cents = centsOf(price);
    if (cents === null || cents <= 0) {
      onProblem('Type the price in dollars, such as 25 or 25.50.');
      return;
    }
    void onSave(name, unit, cents);
  }

  return (
    <form ref={ref} className="plain-form work-form" onSubmit={submit} noValidate aria-label={title}>
      <h4>{title}</h4>
      <div className="form-row">
        <label>
          Smart device
          <input type="text" value={name} maxLength={80} onChange={(e) => setName(e.target.value)} />
        </label>
        <label>
          Unit
          <span className="hint">Such as "each", "a room" or "a home".</span>
          <input type="text" value={unit} maxLength={30} onChange={(e) => setUnit(e.target.value)} />
        </label>
        <label>
          Price, in dollars
          <span className="hint">Such as 25 or 25.50.</span>
          <input type="text" inputMode="decimal" value={price} maxLength={12} onChange={(e) => setPrice(e.target.value)} />
        </label>
      </div>
      <div className="actions">
        <button type="submit" className="button button-small" disabled={busy}>
          {save}
        </button>
        {onCancel && (
          <button type="button" className="button button-light button-small" disabled={busy} onClick={onCancel}>
            Cancel
          </button>
        )}
      </div>
    </form>
  );
}
