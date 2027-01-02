import { api } from '../../shared/api';
import { Answer, useLoaded } from '../../shared/useLoaded';
import { day } from '../../shared/words';

/** The chatbot, counted by week. Someone who leaves no details can't be called, so they are only counted. */
export function ChatCounts() {
  const [weeks, again] = useLoaded(() => api.chatCounts());

  return (
    <section className="card" aria-labelledby="chat-counts">
      <h2 id="chat-counts">The chatbot, this week and last week</h2>
      <p className="quiet">
        Someone who opens the chatbot but leaves no details can't be called, so we only count them. Outside our
        area, we save only the zip code.
      </p>
      <Answer loaded={weeks} again={again} loading="Counting…">
        {(rows) => (
          <div className="table-wrap">
            <table className="stack">
              <thead>
                <tr>
                  <th scope="col">Week of</th>
                  <th scope="col">Opened the chatbot</th>
                  <th scope="col">Left their details</th>
                  <th scope="col">Left without details</th>
                  <th scope="col">Outside our area</th>
                </tr>
              </thead>
              <tbody>
                {rows.map((week) => (
                  <tr key={week.weekStarts}>
                    <th scope="row">{day(week.weekStarts)}</th>
                    <td data-label="Opened the chatbot">{week.opened}</td>
                    <td data-label="Left their details">{week.leftDetails}</td>
                    <td data-label="Left without details">{week.leftWithoutDetails}</td>
                    <td data-label="Outside our area">{week.outsideArea}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Answer>
      <p className="quiet">People outside our area are among those who left without details.</p>
    </section>
  );
}
