import { useEffect, useRef, useState, type PointerEvent } from 'react';

/** How the customer signs: a drawing as a small picture, or their typed name. */
export type Signature = { how: 'draw' | 'type'; drawn: string | null; typedName: string };

export const NOT_SIGNED: Signature = { how: 'draw', drawn: null, typedName: '' };

const WIDTH = 600;
const HEIGHT = 180;
const INK = '#0e3b43';

/**
 * A place to sign. Drawing needs a finger or a mouse, so "Type my name" is always offered beside
 * it: it works with a keyboard and a screen reader, and signs just as well.
 */
export function SignaturePad({
  id,
  legend = 'Sign here',
  value,
  disabled,
  onChange,
}: {
  id: string;
  legend?: string;
  value: Signature;
  disabled: boolean;
  onChange: (signature: Signature) => void;
}) {
  const canvas = useRef<HTMLCanvasElement>(null);
  const last = useRef<{ x: number; y: number } | null>(null);
  const [drew, setDrew] = useState(false);

  // When the form starts again, the drawing goes too.
  useEffect(() => {
    if (value.drawn === null && drew) wipe();
    // Only what the form holds decides this.
  }, [value.drawn]);

  function pen(): CanvasRenderingContext2D | null {
    return canvas.current?.getContext('2d') ?? null;
  }

  function wipe() {
    pen()?.clearRect(0, 0, WIDTH, HEIGHT);
    setDrew(false);
  }

  /** Where the finger or mouse is, in the picture's own points: the page may show it smaller. */
  function point(event: PointerEvent<HTMLCanvasElement>) {
    const box = event.currentTarget.getBoundingClientRect();
    const x = box.width > 0 ? ((event.clientX - box.left) * WIDTH) / box.width : 0;
    const y = box.height > 0 ? ((event.clientY - box.top) * HEIGHT) / box.height : 0;
    return { x, y };
  }

  function start(event: PointerEvent<HTMLCanvasElement>) {
    if (disabled) return;
    event.preventDefault();
    event.currentTarget.setPointerCapture?.(event.pointerId);
    last.current = point(event);
    line(last.current, last.current);
  }

  function move(event: PointerEvent<HTMLCanvasElement>) {
    if (disabled || last.current === null) return;
    event.preventDefault();
    const next = point(event);
    line(last.current, next);
    last.current = next;
  }

  function stop() {
    if (last.current === null) return;
    last.current = null;
    setDrew(true);
    onChange({ ...value, drawn: canvas.current?.toDataURL('image/png') ?? null });
  }

  function line(from: { x: number; y: number }, to: { x: number; y: number }) {
    const ctx = pen();
    if (!ctx) return;
    ctx.strokeStyle = INK;
    ctx.lineWidth = 3;
    ctx.lineCap = 'round';
    ctx.lineJoin = 'round';
    ctx.beginPath();
    ctx.moveTo(from.x, from.y);
    // A tap leaves a dot.
    ctx.lineTo(to.x + (from.x === to.x && from.y === to.y ? 0.1 : 0), to.y);
    ctx.stroke();
  }

  return (
    <fieldset className="signature">
      <legend>{legend}</legend>
      <div className="sign-ways">
        <label className="choice">
          <input
            type="radio"
            name={`sign-how-${id}`}
            checked={value.how === 'draw'}
            disabled={disabled}
            onChange={() => onChange({ ...value, how: 'draw' })}
          />
          Draw my signature
        </label>
        <label className="choice">
          <input
            type="radio"
            name={`sign-how-${id}`}
            checked={value.how === 'type'}
            disabled={disabled}
            // The drawing goes with its box, so nothing is ever sent that isn't on the page.
            onChange={() => onChange({ ...value, how: 'type', drawn: null })}
          />
          Type my name to sign
        </label>
      </div>

      {value.how === 'draw' ? (
        <>
          <p className="hint" id={`sign-hint-${id}`}>
            Draw with your finger or your mouse. If you use a keyboard or a screen reader, choose "Type my name to
            sign": it signs just as well.
          </p>
          <canvas
            ref={canvas}
            className="signature-pad"
            width={WIDTH}
            height={HEIGHT}
            role="img"
            aria-label={value.drawn ? 'Your drawn signature' : 'An empty place to draw your signature'}
            aria-describedby={`sign-hint-${id}`}
            onPointerDown={start}
            onPointerMove={move}
            onPointerUp={stop}
            onPointerCancel={stop}
            onPointerLeave={stop}
          />
          <div className="actions signature-actions">
            <button
              type="button"
              className="button button-light button-small"
              disabled={disabled || value.drawn === null}
              onClick={() => {
                wipe();
                onChange({ ...value, drawn: null });
              }}
            >
              Clear and draw again
            </button>
            <span role="status" className="quiet">
              {value.drawn ? 'Your signature is drawn.' : 'Nothing is drawn yet.'}
            </span>
          </div>
        </>
      ) : (
        <label>
          Your full name
          <span className="hint">Typing your name here is your signature.</span>
          <input
            type="text"
            className="typed-signature"
            value={value.typedName}
            maxLength={100}
            autoComplete="off"
            disabled={disabled}
            onChange={(e) => onChange({ ...value, typedName: e.target.value })}
          />
        </label>
      )}
      <p className="demo-warning" role="note">
        <strong>This is a demo.</strong> Draw any scribble or type a made-up name. Never copy a signature from an ID
        or a passport.
      </p>
    </fieldset>
  );
}
