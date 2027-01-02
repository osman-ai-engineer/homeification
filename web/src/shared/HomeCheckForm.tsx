import { useState, type ReactNode } from 'react';
import type { HomeCheck, PhotoKind, RoomEntry } from './api';
import { DemoWarning } from './Logo';
import { PhotoUpload, RoomPhotos } from './PhotoUpload';
import { countsInWords, countsOf, draftsOf, entriesOf, RoomList, type RoomDraft } from './RoomList';
import { useWork } from './useWork';

/** A room of a list that was counted before, such as Maya's, to fill the boxes with one button. */
export type KnownRoom = { name: string; outside: boolean; outlets: number; lights: number; pluggedIn: string; toControl: string };

/** A sample photo of such a list: a file of the website itself, and the room it was taken in. */
export type KnownPhoto = { fileName: string; kind: PhotoKind; room: string; address: string };

/**
 * The list and the photos of one home: the rooms with their counts, the photos, the totals, and
 * the two buttons. The customer uses it on their own page, and the person who went uses it after
 * our visit. Each callback answers with the list and photos as they are afterwards.
 */
export function HomeCheckForm({
  homeCheck,
  yours,
  title,
  intro,
  fill,
  fillPhotos = [],
  saveLabel,
  sendLabel,
  onSave,
  onUpload,
  onRemove,
  onSend,
}: {
  homeCheck: HomeCheck;
  yours: boolean;
  title: string;
  intro: ReactNode;
  fill?: KnownRoom[];
  fillPhotos?: readonly KnownPhoto[];
  saveLabel: string;
  sendLabel: string;
  onSave: (rooms: RoomEntry[]) => Promise<HomeCheck>;
  onUpload: (kind: PhotoKind, roomId: number | null, files: File[]) => Promise<HomeCheck>;
  onRemove: (photoId: number) => Promise<HomeCheck>;
  onSend: (rooms: RoomEntry[]) => Promise<void>;
}) {
  const [check, setCheck] = useState(homeCheck);
  const [rooms, setRooms] = useState<RoomDraft[]>(() => draftsOf(homeCheck.rooms));
  const [done, setDone] = useState<string | null>(null);
  const { busy, error, setError, run } = useWork();
  // A photo goes by itself, as soon as it is chosen. Until it is there nothing else is sent: a list
  // sent meanwhile would close this form and lose the photo, and two answers could cross.
  const [sending, setSending] = useState(false);
  const locked = busy || sending;

  async function photoWork(work: () => Promise<void>) {
    setSending(true);
    try {
      await work();
    } finally {
      setSending(false);
    }
  }

  function fillIn(known: KnownRoom[]) {
    const names = new Set(rooms.map((room) => room.name.toLowerCase()));
    const filled = rooms.map((room) => {
      const match = known.find((each) => each.name.toLowerCase() === room.name.toLowerCase());
      return match
        ? { ...room, outlets: String(match.outlets), lights: String(match.lights), pluggedIn: match.pluggedIn, toControl: match.toControl }
        : room;
    });
    const missing = known
      .filter((each) => !names.has(each.name.toLowerCase()))
      .map((each) => ({
        key: `filled-${each.name}`,
        id: null,
        name: each.name,
        outside: each.outside,
        outlets: String(each.outlets),
        lights: String(each.lights),
        pluggedIn: each.pluggedIn,
        toControl: each.toControl,
        added: true,
        askedAgain: null,
      }));
    setRooms([...filled, ...missing]);
    setDone(null);
    setError(null);
    void run(() => attach(fillPhotos));
  }

  /** Sends the sample photos that are not there yet, each to its own room, the way a chosen photo is sent. */
  async function attach(known: readonly KnownPhoto[]) {
    let now = check;
    for (const photo of known) {
      const room = now.rooms.find((each) => each.name.toLowerCase() === photo.room.toLowerCase());
      if (!room || now.photos.some((each) => each.fileName === photo.fileName && each.roomId === room.id)) continue;
      const answer = await fetch(photo.address);
      if (!answer.ok) throw new Error(`The sample photo "${photo.fileName}" could not be loaded.`);
      const file = new File([await answer.blob()], photo.fileName, { type: 'image/png' });
      now = await onUpload(photo.kind, room.id, [file]);
      setCheck(now);
    }
  }

  /** A photo goes to its room. A room that is new is saved first, so that it has a place for the photo. */
  async function uploadTo(room: RoomDraft, kind: PhotoKind, files: File[]) {
    let roomId = room.id;
    if (roomId === null) {
      const saved = await onSave(entriesOf(rooms));
      setCheck(saved);
      const idOf = (name: string) => saved.rooms.find((each) => each.name.toLowerCase() === name.toLowerCase())?.id ?? null;
      // Only the new ids are taken over: the row stays, with what it says about its photo, and so
      // does whatever was typed since.
      setRooms((now) => now.map((each) => (each.id === null ? { ...each, id: idOf(each.name) } : each)));
      roomId = idOf(room.name);
    }
    setCheck(await onUpload(kind, roomId, files));
  }

  async function save() {
    setDone(null);
    await run(async () => {
      const saved = await onSave(entriesOf(rooms));
      setCheck(saved);
      setRooms(draftsOf(saved.rooms));
      setDone(yours ? 'Your list is saved. You can go on later.' : 'The list is saved.');
    });
  }

  async function send() {
    setDone(null);
    await run(() => onSend(entriesOf(rooms)));
  }

  return (
    <form
      className="plain-form work-form home-check"
      aria-label={title}
      noValidate
      onSubmit={(event) => {
        event.preventDefault();
        void send();
      }}
    >
      <h3 className="work-title">{title}</h3>
      {intro}
      {/* Above the first room, so nobody has to pass the whole list to find it. */}
      <div className="demo-line">
        <DemoWarning />
        {fill && (
          <button type="button" className="button button-light" disabled={locked} onClick={() => fillIn(fill)}>
            Load sample data
          </button>
        )}
      </div>
      <RoomList
        rooms={rooms}
        disabled={busy}
        onChange={(changed) => {
          setRooms(changed);
          setDone(null);
        }}
        photos={(room) => (
          <RoomPhotos
            room={room}
            photos={check.photos}
            disabled={locked}
            onUpload={(kind, files) => photoWork(() => uploadTo(room, kind, files))}
            onRemove={(photoId) => photoWork(async () => setCheck(await onRemove(photoId)))}
          />
        )}
      />
      <p className="quiet">
        Photos: one of each kind of wall outlet, and one of each kind of light socket with the light off. JPEG, PNG or
        WebP, 5 MB each at most. They are sent as soon as you choose them.
      </p>
      <p className="totals">
        <strong>Counted so far:</strong> {countsInWords(countsOf(rooms))}
      </p>

      <PhotoUpload
        photos={check.photos}
        rents={check.rents}
        yours={yours}
        disabled={locked}
        onUpload={(kind, roomId, files) => photoWork(async () => setCheck(await onUpload(kind, roomId, files)))}
        onRemove={(photoId) => photoWork(async () => setCheck(await onRemove(photoId)))}
      />

      <p role="status" className={done ? 'done-note' : undefined}>
        {done}
      </p>
      {error && (
        <p className="form-error" role="alert">
          {error}
        </p>
      )}
      <div className="actions">
        <button type="submit" className="button" disabled={locked}>
          {busy ? 'One moment…' : sendLabel}
        </button>
        <button type="button" className="button button-light" disabled={locked} onClick={save}>
          {saveLabel}
        </button>
      </div>
    </form>
  );
}
