import { useState } from 'react';
import { api, type MyRequest, type VisitPart as Part } from '../shared/api';
import { useWork } from '../shared/useWork';
import { dollars, weekday } from '../shared/words';
import { DayPicker } from './DayPicker';

/** "Visit requested": the customer picks a day and a half of the day, and pays with the pretend payment. */
export function PickAVisit({ request, onChanged }: { request: MyRequest; onChanged: (requests: MyRequest[]) => void }) {
  const [time, setTime] = useState('');
  const { busy, error, setError, run } = useWork();
  const visit = request.visit;
  if (!visit) return null;
  const fee = dollars(visit.feeCents);
  const pickedDay = time.split(' ')[0];

  function book(paymentWorks: boolean) {
    if (time === '') {
      setError('Pick a day first.');
      return;
    }
    const [day, part] = time.split(' ');
    if (!part) {
      setError('Pick the morning or the afternoon.');
      return;
    }
    void run(async () => onChanged(await api.bookMyVisit(request.id, day, part as Part, paymentWorks)));
  }

  return (
    <>
      <form
        className="plain-form work-form"
        aria-label="Pick a day for our visit"
        noValidate
        onSubmit={(event) => {
          event.preventDefault();
          book(true);
        }}
      >
        <h3 className="work-title">Pick a day for our visit</h3>
        <p>
          An installation specialist checks your home for you. It costs {fee}, and we take it off the price if you go
          ahead. Please make sure an adult is home.
        </p>
        {visit.times.length === 0 ? (
          <p className="empty">We have no free day right now. Please look again tomorrow, or call us.</p>
        ) : (
          <>
            <fieldset>
              <legend>The days we have room</legend>
              <DayPicker
                name={`visit-day-${request.id}`}
                days={[...new Set(visit.times.map((each) => each.day))]}
                value={pickedDay}
                disabled={busy}
                onChange={(day) => {
                  // A day with one half free needs no second choice.
                  const parts = visit.times.filter((each) => each.day === day);
                  setTime(parts.length === 1 ? `${day} ${parts[0].part}` : day);
                }}
              />
            </fieldset>
            {pickedDay !== '' && (
              <fieldset>
                <legend>Morning or afternoon?</legend>
                <div className="times">
                  {visit.times
                    .filter((each) => each.day === pickedDay)
                    .map((each) => {
                      const value = `${each.day} ${each.part}`;
                      return (
                        <label className="choice" key={value}>
                          <input
                            type="radio"
                            name={`time-${request.id}`}
                            value={value}
                            aria-label={`${weekday(each.day)}, ${each.part.toLowerCase()}`}
                            checked={time === value}
                            disabled={busy}
                            onChange={() => setTime(value)}
                          />
                          {each.part}
                        </label>
                      );
                    })}
                </div>
              </fieldset>
            )}
            <p className="demo-warning" role="note">
              <strong>This is a pretend payment.</strong> No card is needed.
            </p>
          </>
        )}
        {error && (
          <p className="form-error" role="alert">
            {error}
          </p>
        )}
        {visit.times.length > 0 && (
          <div className="actions">
            <button type="submit" className="button" disabled={busy}>
              {busy ? 'One moment…' : `Book and pay ${fee}`}
            </button>
            <button type="button" className="button button-light" disabled={busy} onClick={() => book(false)}>
              Try a payment that fails
            </button>
          </div>
        )}
      </form>

      <OwnCheck request={request} onChanged={onChanged} />
    </>
  );
}

function OwnCheck({ request, onChanged }: { request: MyRequest; onChanged: (requests: MyRequest[]) => void }) {
  const { busy, error, run } = useWork();
  return (
    <section className="aside-card" aria-labelledby={`own-check-${request.id}`}>
      <h3 id={`own-check-${request.id}`}>Would you rather do it yourself?</h3>
      <p>It's free, and our guide shows you how.</p>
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
          onClick={() => run(async () => onChanged(await api.checkMyself(request.id)))}
        >
          I'll check my home myself
        </button>
      </div>
    </section>
  );
}

/** "Visit booked": the day is theirs, and Operations chooses who comes. */
export function BookedVisit({ request }: { request: MyRequest }) {
  const booked = request.visit?.booked;
  if (!booked) return null;
  return (
    <section className="aside-card" aria-labelledby={`visit-${request.id}`}>
      <h3 id={`visit-${request.id}`}>Your visit</h3>
      <dl className="facts">
        <div>
          <dt>Day</dt>
          <dd>
            {weekday(booked.day)}, in the {booked.part.toLowerCase()}
          </dd>
        </div>
        <div>
          <dt>Who comes</dt>
          <dd>{booked.whoGoes ?? 'We tell you here as soon as we have chosen'}</dd>
        </div>
        <div>
          <dt>Paid</dt>
          <dd>{dollars(request.visit!.feeCents)}. We take it off the price if you go ahead.</dd>
        </div>
      </dl>
      <p>Please make sure an adult is home. Whoever comes counts your outlets and lights, and takes the photos for you.</p>
    </section>
  );
}
