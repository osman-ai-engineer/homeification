import { useState } from 'react';
import { Link } from 'react-router-dom';
import { api, type Lesson } from '../shared/api';
import { Paged } from '../shared/Pager';
import { Answer, useLoaded } from '../shared/useLoaded';
import { useWork } from '../shared/useWork';
import { when } from '../shared/words';

/**
 * "What we learned": what Customer Service's tickets taught us, the newest first. Operations and
 * Product and Services read it on their own portals, and say when they have taken a lesson up.
 * It names no customer.
 */
export function Lessons({ portalKey }: { portalKey: string }) {
  const [lessons, again, show] = useLoaded(() => api.lessons());
  const [done, setDone] = useState<string | null>(null);

  return (
    <section className="card" aria-labelledby="lessons">
      <div className="card-top">
        <h2 id="lessons">What we learned</h2>
        <button type="button" className="button button-light button-small" onClick={again}>
          Look again
        </button>
      </div>
      <p className="quiet">
        When a ticket shows something we could do better, Customer Service tells Operations and Product and Services
        what happened, so the next customer doesn't have the same problem. Each department says here when it has taken
        a lesson up.
      </p>
      {done && (
        <p role="status" className="done-note">
          {done}
        </p>
      )}
      <Answer loaded={lessons} again={again} loading="Loading what we learned…">
        {(rows) =>
          rows.length === 0 ? (
            <p className="empty">No ticket has taught us anything yet.</p>
          ) : (
            <Paged rows={rows} label="Pages of what we learned">
              {(shown) =>
                shown.map((lesson) => (
                  <LessonCard
                    key={lesson.id}
                    lesson={lesson}
                    portalKey={portalKey}
                    onTry={() => setDone(null)}
                    onTakenUp={(after) => {
                      show(after);
                      setDone('Saved: your department took it up.');
                    }}
                  />
                ))
              }
            </Paged>
          )
        }
      </Answer>
    </section>
  );
}

function LessonCard({
  lesson,
  portalKey,
  onTry,
  onTakenUp,
}: {
  lesson: Lesson;
  portalKey: string;
  onTry: () => void;
  onTakenUp: (rows: Lesson[]) => void;
}) {
  const { busy, error, run } = useWork();
  return (
    <article className="quote" aria-label={`What we learned on ${when(lesson.toldAt)}`}>
      <h3>Told by {lesson.toldBy}, {when(lesson.toldAt)}</h3>
      {lesson.ticketId !== null && (
        <p className="long-words">
          From <Link to={`/portal/${portalKey}/tickets/${lesson.ticketId}`}>ticket {lesson.ticketId}</Link>
          {lesson.about ? `: "${lesson.about}"` : ''}
        </p>
      )}
      <p className="long-words">
        <strong>What happened:</strong> {lesson.whatHappened}
      </p>
      <p className="long-words">
        <strong>What we do from now on:</strong> {lesson.whatWeDo}
      </p>
      {lesson.takenUp.length === 0 ? (
        <p>
          <span className="tag tag-late">Not taken up yet</span>
        </p>
      ) : (
        <ul className="plain-list" aria-label="Who took it up">
          {lesson.takenUp.map((each) => (
            <li key={each.department}>
              <span className="tag">Taken up</span> {each.department}: {each.by}, {when(each.at)}
            </li>
          ))}
        </ul>
      )}
      {error && (
        <p className="form-error" role="alert">
          {error}
        </p>
      )}
      {lesson.youMayTakeUp && (
        <div className="actions">
          <button
            type="button"
            className="button button-small"
            disabled={busy}
            onClick={() => {
              onTry();
              void run(async () => onTakenUp(await api.lessonTakenUp(lesson.id)));
            }}
          >
            We took this up
          </button>
        </div>
      )}
    </article>
  );
}
