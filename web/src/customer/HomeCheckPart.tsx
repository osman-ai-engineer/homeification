import { Link } from 'react-router-dom';
import { MAYAS_PHOTOS, MAYAS_ROOMS } from '../public/maya';
import { api, type HomeCheck, type MyRequest } from '../shared/api';
import { HomeCheckForm } from '../shared/HomeCheckForm';
import { useWork } from '../shared/useWork';
import { dollars } from '../shared/words';

export const VISIT_FEE_CENTS = 19900;

function checkOf(requests: MyRequest[], id: number): HomeCheck {
  const check = requests.find((request) => request.id === id)?.homeCheck;
  if (!check) throw new Error('The list is no longer open.');
  return check;
}

/**
 * "Waiting for photos": the customer's rooms with a place for the counts, the photos, and the way
 * to switch to our visit. Everything goes straight to their own record.
 */
export function HomeCheckPart({
  request,
  isMaya,
  onChanged,
}: {
  request: MyRequest;
  isMaya: boolean;
  onChanged: (requests: MyRequest[]) => void;
}) {
  const { busy, error, run } = useWork();
  if (!request.homeCheck) return null;
  const asked = [
    ...request.homeCheck.rooms.filter((room) => room.askedAgain).map((room) => `${room.name}: ${room.askedAgain}`),
    ...request.homeCheck.photos.filter((photo) => photo.askedAgain).map((photo) => `${photo.fileName}: ${photo.askedAgain}`),
  ];

  return (
    <>
      {asked.length > 0 && (
        <div className="asked-again-box" role="note" aria-label="What we asked for again">
          <strong>We need only this again. Everything else is saved.</strong>
          <ul>
            {asked.map((line) => (
              <li key={line} className="long-words">
                We asked again for: {line}
              </li>
            ))}
          </ul>
        </div>
      )}
      <HomeCheckForm
        key={request.id}
        homeCheck={request.homeCheck}
        yours
        title="Your list and photos"
        intro={
          <>
            <p>
              Read <Link to="/check-your-home">the guide: Check your home yourself</Link> first. Go from room to room,
              count the outlets and the lights, and write down what is plugged into each outlet.
            </p>
            <p className="rule-line">If an outlet is burnt, broken or hot, stop using it and call us.</p>
          </>
        }
        fill={isMaya ? MAYAS_ROOMS : undefined}
        fillPhotos={isMaya ? MAYAS_PHOTOS : undefined}
        saveLabel="Save my list for later"
        sendLabel="Send my list and photos"
        onSave={async (rooms) => checkOf(await api.saveMyRooms(request.id, rooms), request.id)}
        onUpload={async (kind, roomId, files) => checkOf(await api.uploadMyPhotos(request.id, kind, roomId, files), request.id)}
        onRemove={async (photoId) => checkOf(await api.removeMyPhoto(request.id, photoId), request.id)}
        onSend={async (rooms) => onChanged(await api.sendMyList(request.id, rooms))}
      />

      <section className="aside-card" aria-labelledby={`too-much-${request.id}`}>
        <h3 id={`too-much-${request.id}`}>Too much work?</h3>
        <p>
          We can do the check for you. The visit costs {dollars(VISIT_FEE_CENTS)}, and we take it off the price if you
          go ahead.
        </p>
        {error && (
          <p className="form-error" role="alert">
            {error}
          </p>
        )}
        <div className="actions">
          <button
            type="button"
            className="button button-light"
            disabled={busy}
            onClick={() => run(async () => onChanged(await api.wantAVisit(request.id)))}
          >
            I'd like a visit instead
          </button>
        </div>
      </section>
    </>
  );
}
