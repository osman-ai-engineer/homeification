import { useEffect, useId, useRef, useState } from 'react';
import type { CheckPhoto, PhotoKind } from './api';
import { messageOf } from './useLoaded';

const PHOTOS = 'image/jpeg,image/png,image/webp';
const BIGGEST = 5 * 1024 * 1024;

/** How a photo is described to someone who can't see it: "Outlet, Kitchen: kitchen-outlet.png". */
export function altOf(photo: CheckPhoto): string {
  return `${photo.kind}${photo.room ? `, ${photo.room}` : ''}: ${photo.fileName}`;
}

export function isPicture(photo: CheckPhoto): boolean {
  return photo.contentType.startsWith('image/');
}

function size(bytes: number): string {
  return bytes >= 1024 * 1024 ? `${(bytes / 1024 / 1024).toFixed(1)} MB` : `${Math.max(1, Math.round(bytes / 1024))} KB`;
}

/**
 * One kind of file to send: wall outlets, light sockets, or a renter's document. Files are sent as
 * soon as they are chosen, and what was sent is listed below with a way to take it out again.
 */
function Group({
  kind,
  title,
  hint,
  accept,
  photos,
  disabled,
  onUpload,
  onRemove,
}: {
  kind: PhotoKind;
  title: string;
  hint: string;
  /** The files it takes, or nothing when it only lists what was sent. */
  accept: string | null;
  photos: CheckPhoto[];
  disabled: boolean;
  onUpload: (kind: PhotoKind, roomId: number | null, files: File[]) => Promise<void>;
  onRemove: (photoId: number) => Promise<void>;
}) {
  const id = useId();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [done, setDone] = useState<string | null>(null);
  const working = useRef(false);
  const mine = photos.filter((photo) => photo.kind === kind);

  async function run(work: () => Promise<void>, said: string) {
    if (working.current) return;
    working.current = true;
    setBusy(true);
    setError(null);
    setDone(null);
    try {
      await work();
      setDone(said);
    } catch (e) {
      setError(messageOf(e));
    } finally {
      working.current = false;
      setBusy(false);
    }
  }

  function chosen(input: HTMLInputElement) {
    const files = Array.from(input.files ?? []);
    input.value = '';
    if (files.length === 0) return;
    const tooBig = files.find((file) => file.size > BIGGEST);
    if (tooBig) {
      setDone(null);
      setError(`"${tooBig.name}" is too big. A photo or a document can be 5 MB at most.`);
      return;
    }
    void run(() => onUpload(kind, null, files), files.length === 1 ? `Saved: ${files[0].name}.` : `Saved ${files.length} files.`);
  }

  return (
    <fieldset className="photo-group">
      <legend>{title}</legend>
      <p className="hint">{hint}</p>
      {accept !== null && (
        <label htmlFor={id}>
          Choose {kind === 'Document' ? 'the document' : 'photos'}: {title.toLowerCase()}
          <span className="hint">
            {kind === 'Document' ? 'A PDF, or a JPEG, PNG or WebP photo' : 'JPEG, PNG or WebP'}, 5 MB each at most. They are
            sent as soon as you choose them.
          </span>
          <input id={id} type="file" accept={accept} multiple disabled={busy || disabled} onChange={(e) => chosen(e.target)} />
        </label>
      )}
      <p role="status" className={busy || done ? 'done-note' : undefined}>
        {busy ? 'Sending…' : done}
      </p>
      {error && (
        <p className="form-error" role="alert">
          {error}
        </p>
      )}
      {mine.length === 0 ? (
        <p className="empty">Nothing sent yet.</p>
      ) : (
        <ul className="photo-list" aria-label={`Sent: ${title.toLowerCase()}`}>
          {mine.map((photo) => (
            <li key={photo.id}>
              {isPicture(photo) ? (
                <img src={photo.address} alt={altOf(photo)} width="96" height="96" loading="lazy" />
              ) : (
                <a className="document" href={photo.address} target="_blank" rel="noreferrer">
                  Open the document
                </a>
              )}
              <span className="photo-facts">
                <span className="long-words">{photo.fileName}</span>
                <span className="by-line">
                  {photo.room ? `${photo.room}, ` : ''}
                  {size(photo.sizeBytes)}
                </span>
                {photo.askedAgain && <span className="asked-again">We asked again for: {photo.askedAgain}</span>}
                <button
                  type="button"
                  className="button button-light button-small"
                  disabled={busy || disabled}
                  onClick={() => run(() => onRemove(photo.id), `Removed: ${photo.fileName}.`)}
                >
                  Remove{' '}<span className="visually-hidden">{photo.fileName}</span>
                </button>
              </span>
            </li>
          ))}
        </ul>
      )}
    </fieldset>
  );
}

const KINDS: { kind: PhotoKind; name: string; rule: string }[] = [
  { kind: 'Outlet', name: 'A wall outlet', rule: "Only take photos from the outside. Don't open or unscrew anything." },
  { kind: 'Light socket', name: 'A light socket', rule: 'Switch the light off first, and let a hot bulb cool down.' },
];

/**
 * The photos of one room, in that room's row of the list. "Add photos" asks what the photo shows,
 * then takes one file or several. A photo belongs to the row it was added in.
 */
export function RoomPhotos({
  room,
  photos,
  disabled,
  onUpload,
  onRemove,
}: {
  room: { id: number | null; name: string };
  photos: CheckPhoto[];
  disabled: boolean;
  onUpload: (kind: PhotoKind, files: File[]) => Promise<void>;
  onRemove: (photoId: number) => Promise<void>;
}) {
  const id = useId();
  const [open, setOpen] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [done, setDone] = useState<string | null>(null);
  const working = useRef(false);
  const kind = useRef<PhotoKind>('Outlet');
  const files = useRef<HTMLInputElement>(null);
  const opener = useRef<HTMLButtonElement>(null);
  const firstKind = useRef<HTMLButtonElement>(null);
  const mine = room.id === null ? [] : photos.filter((photo) => photo.roomId === room.id && photo.kind !== 'Document');

  // The keyboard goes to the first choice when the choices open.
  useEffect(() => {
    if (open) firstKind.current?.focus();
  }, [open]);

  async function run(work: () => Promise<void>, said: string) {
    if (working.current) return;
    working.current = true;
    setBusy(true);
    setError(null);
    setDone(null);
    try {
      await work();
      setDone(said);
    } catch (e) {
      setError(messageOf(e));
    } finally {
      working.current = false;
      setBusy(false);
    }
  }

  function close() {
    setOpen(false);
    opener.current?.focus();
  }

  function pick(picked: PhotoKind) {
    kind.current = picked;
    close();
    files.current?.click();
  }

  function chosen(input: HTMLInputElement) {
    const list = Array.from(input.files ?? []);
    input.value = '';
    if (list.length === 0) return;
    const tooBig = list.find((file) => file.size > BIGGEST);
    if (tooBig) {
      setDone(null);
      setError(`"${tooBig.name}" is too big. A photo or a document can be 5 MB at most.`);
      return;
    }
    void run(() => onUpload(kind.current, list), list.length === 1 ? `Saved: ${list[0].name}.` : `Saved ${list.length} files.`);
  }

  return (
    <div className="room-photos">
      {mine.length > 0 && (
        <ul className="room-photo-list" aria-label={`${room.name}: photos`}>
          {mine.map((photo) => (
            <li key={photo.id}>
              <img src={photo.address} alt={altOf(photo)} width="48" height="48" loading="lazy" />
              <button
                type="button"
                className="room-photo-remove"
                disabled={busy || disabled}
                onClick={() => run(() => onRemove(photo.id), `Removed: ${photo.fileName}.`)}
              >
                <span aria-hidden="true">×</span>
                <span className="visually-hidden">Remove {photo.fileName}</span>
              </button>
            </li>
          ))}
        </ul>
      )}
      {mine
        .filter((photo) => photo.askedAgain)
        .map((photo) => (
          <p key={photo.id} className="asked-again">
            We asked again for: {photo.askedAgain}
          </p>
        ))}
      <button
        type="button"
        ref={opener}
        className="button button-light button-small"
        aria-expanded={open}
        aria-controls={id}
        disabled={busy || disabled}
        onClick={() => setOpen((was) => !was)}
      >
        Add photos{' '}<span className="visually-hidden">for {room.name}</span>
      </button>
      {open && (
        <div
          id={id}
          className="room-photo-kinds"
          role="group"
          aria-label={`${room.name}: what does the photo show?`}
          onKeyDown={(event) => {
            if (event.key === 'Escape') close();
          }}
        >
          {KINDS.map((each, index) => (
            <button key={each.kind} type="button" ref={index === 0 ? firstKind : undefined} disabled={busy || disabled} onClick={() => pick(each.kind)}>
              <strong>{each.name}</strong>
              <span>{each.rule}</span>
            </button>
          ))}
        </div>
      )}
      <input
        ref={files}
        type="file"
        hidden
        tabIndex={-1}
        accept={PHOTOS}
        multiple
        aria-label={`${room.name}: photo files`}
        onChange={(e) => chosen(e.target)}
      />
      <p role="status" className={busy || done ? 'done-note' : undefined}>
        {busy ? 'Sending…' : done}
      </p>
      {error && (
        <p className="form-error" role="alert">
          {error}
        </p>
      )}
    </div>
  );
}

/**
 * What goes under the list of rooms: a renter's document, and any photo that was sent without a
 * room, so that it can still be seen and taken out. The photos of a room are in its own row.
 */
export function PhotoUpload({
  photos,
  rents,
  yours,
  disabled = false,
  onUpload,
  onRemove,
}: {
  photos: CheckPhoto[];
  rents: boolean;
  /** True on the customer's own page: the words say "your". */
  yours: boolean;
  /** True while something else of the same list is being sent. */
  disabled?: boolean;
  onUpload: (kind: PhotoKind, roomId: number | null, files: File[]) => Promise<void>;
  onRemove: (photoId: number) => Promise<void>;
}) {
  const loose = photos.filter((photo) => photo.kind !== 'Document' && photo.roomId === null);
  if (loose.length === 0 && !rents) return null;
  return (
    <div className="photo-groups">
      {(['Outlet', 'Light socket'] as const)
        .filter((kind) => loose.some((photo) => photo.kind === kind))
        .map((kind) => (
          <Group
            key={kind}
            kind={kind}
            title={kind === 'Outlet' ? 'Photos of wall outlets, with no room' : 'Photos of light sockets, with no room'}
            hint="These photos were sent without a room."
            accept={null}
            photos={loose}
            disabled={disabled}
            onUpload={onUpload}
            onRemove={onRemove}
          />
        ))}
      {rents && (
        <Group
          kind="Document"
          title={yours ? 'A valid document, such as your lease' : 'A valid document, such as the lease'}
          hint={
            yours
              ? 'You rent your home, so we need a document that shows you live there. We save it on your record.'
              : 'They rent their home, so we need a document that shows they live there. It is saved on their record.'
          }
          accept={PHOTOS + ',application/pdf'}
          photos={photos}
          disabled={disabled}
          onUpload={onUpload}
          onRemove={onRemove}
        />
      )}
    </div>
  );
}
