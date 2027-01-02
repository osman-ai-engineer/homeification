import { useEffect, useRef, useState } from 'react';
import type { CheckPhoto, HomeCheck, PriceQuestion, StaffVisit } from '../../shared/api';
import { altOf, isPicture } from '../../shared/PhotoUpload';
import { countsInWords } from '../../shared/RoomList';
import { weekday, when } from '../../shared/words';
import { PriceQuestionCard } from '../product/PriceQuestions';

/** The customer's list, as everyone who works for them reads it: each room, its counts, and what Sales marked. */
export function TheList({ homeCheck, name, heading = true }: { homeCheck: HomeCheck; name: string; heading?: boolean }) {
  const counted = homeCheck.rooms.some((room) => room.outlets !== null || room.lights !== null);
  return (
    <>
      {heading && <h4 className="work-title">{name}'s list</h4>}
      {!counted ? (
        <p className="empty">Nobody has counted the outlets and lights yet.</p>
      ) : (
        <>
          <p className="totals">{countsInWords(homeCheck)}</p>
          {homeCheck.listCheckedBy && (
            <p className="quiet">
              {homeCheck.listCheckedBy} went through the list and photos
              {homeCheck.listCheckedAt && ` on ${when(homeCheck.listCheckedAt)}`}: they are complete.
            </p>
          )}
          <div className="table-wrap">
            <table className="stack" aria-label={`${name}'s list`}>
              <thead>
                <tr>
                  <th scope="col">Room</th>
                  <th scope="col">Outlets</th>
                  <th scope="col">Lights</th>
                  <th scope="col">Plugged in</th>
                  <th scope="col">To control</th>
                  <th scope="col">For an electrician first</th>
                </tr>
              </thead>
              <tbody>
                {homeCheck.rooms.map((room) => (
                  <tr key={room.id}>
                    <th scope="row">
                      {room.name}
                      {room.outside && ' (outside)'}
                      {room.askedAgain && <span className="asked-again">We asked again for: {room.askedAgain}</span>}
                    </th>
                    <td data-label="Outlets">{room.outlets ?? 'Not counted'}</td>
                    <td data-label="Lights">{room.lights ?? 'Not counted'}</td>
                    <td data-label="Plugged in">{room.pluggedIn || 'Nothing'}</td>
                    <td data-label="To control">{room.toControl || 'Nothing'}</td>
                    <td data-label="Electrician first">
                      {room.forElectrician > 0
                        ? `${room.forElectrician} ${room.forElectrician === 1 ? 'outlet' : 'outlets'}${room.forElectricianWhy ? `: ${room.forElectricianWhy}` : ''}`
                        : 'None'}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </>
      )}
    </>
  );
}

/** The photos and documents on a record. A photo opens larger; a document opens in its own tab. */
export function Photos({ homeCheck, name, heading = true }: { homeCheck: HomeCheck; name: string; heading?: boolean }) {
  const [open, setOpen] = useState<CheckPhoto | null>(null);
  return (
    <>
      {heading && <h4 className="work-title">{name}'s photos</h4>}
      {homeCheck.photos.length === 0 ? (
        <p className="empty">No photo has arrived yet.</p>
      ) : (
        <ul className="photo-list" aria-label={`${name}'s photos`}>
          {homeCheck.photos.map((photo) => (
            <li key={photo.id}>
              {isPicture(photo) ? (
                <button type="button" className="photo-button" aria-label={`Enlarge: ${altOf(photo)}`} onClick={() => setOpen(photo)}>
                  <img src={photo.address} alt={altOf(photo)} width="96" height="96" loading="lazy" />
                </button>
              ) : (
                <a className="document" href={photo.address} target="_blank" rel="noreferrer">
                  Open the document<span className="visually-hidden">: {photo.fileName}</span>
                </a>
              )}
              <span className="photo-facts">
                <span className="long-words">
                  {photo.kind}
                  {photo.room && `, ${photo.room}`}: {photo.fileName}
                </span>
                <span className="by-line">
                  {photo.sentBy}, {when(photo.sentAt)}
                </span>
                {photo.unsafe && <span className="tag tag-late">Burnt or broken outlet</span>}
                {photo.askedAgain && <span className="asked-again">We asked again for: {photo.askedAgain}</span>}
              </span>
            </li>
          ))}
        </ul>
      )}
      {open && <Enlarged photo={open} onClose={() => setOpen(null)} />}
    </>
  );
}

function Enlarged({ photo, onClose }: { photo: CheckPhoto; onClose: () => void }) {
  const close = useRef<HTMLButtonElement>(null);

  useEffect(() => {
    const before = document.activeElement as HTMLElement | null;
    close.current?.focus();
    const onKey = (event: KeyboardEvent) => {
      if (event.key === 'Escape') onClose();
      // "Close" is the only thing to reach in here: Tab never leads to the page behind the photo.
      if (event.key === 'Tab') {
        event.preventDefault();
        close.current?.focus();
      }
    };
    document.addEventListener('keydown', onKey);
    return () => {
      document.removeEventListener('keydown', onKey);
      before?.focus?.();
    };
  }, [onClose]);

  return (
    <div className="photo-dialog-back" onClick={onClose}>
      <div className="photo-dialog" role="dialog" aria-modal="true" aria-label={altOf(photo)} onClick={(event) => event.stopPropagation()}>
        <img src={photo.address} alt={altOf(photo)} />
        <p className="long-words">{altOf(photo)}</p>
        <button type="button" className="button" ref={close} onClick={onClose}>
          Close
        </button>
      </div>
    </div>
  );
}

/** The $199 visit on a record. */
export function TheVisit({ visit, heading = true }: { visit: StaffVisit; heading?: boolean }) {
  return (
    <>
      {heading && <h4 className="work-title">The visit</h4>}
      <dl className="facts">
        <div>
          <dt>Day</dt>
          <dd>
            {weekday(visit.day)}, {visit.part.toLowerCase()}
          </dd>
        </div>
        <div>
          <dt>State</dt>
          <dd>
            <span className="tag">{visit.state}</span>
          </dd>
        </div>
        <div>
          <dt>Who goes</dt>
          <dd>{visit.whoGoes ?? 'Operations has not chosen yet'}</dd>
        </div>
        <div>
          <dt>Booked and paid</dt>
          <dd>{when(visit.bookedAt)}</dd>
        </div>
        {visit.doneAt && (
          <div>
            <dt>Done</dt>
            <dd>{when(visit.doneAt)}</dd>
          </div>
        )}
      </dl>
    </>
  );
}

export function QuestionsToProduct({ questions, heading = true }: { questions: PriceQuestion[]; heading?: boolean }) {
  return (
    <>
      {heading && <h4 className="work-title">Questions to Product and Services</h4>}
      {questions.map((question) => (
        <PriceQuestionCard key={question.id} question={question} />
      ))}
    </>
  );
}
