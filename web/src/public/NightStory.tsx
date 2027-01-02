import { useEffect, useState } from 'react';
import { NightHouse } from './NightHouse';
import { END, ROUND, sceneAt, TAGLINE } from './night-story';

const prefersStill = () => typeof matchMedia === 'function' && matchMedia('(prefers-reduced-motion: reduce)').matches;

/**
 * The first thing on the home page: one night before Homeification, and the same night after it.
 * It plays by itself. A click on the house, the button and the bar all control it, and it waits while
 * it is off the screen. Someone who asked their device for less motion sees the finished picture.
 */
export function NightStory({ inView }: { inView: boolean }) {
  const [t, setT] = useState(() => (prefersStill() ? END : 0));
  const [paused, setPaused] = useState(prefersStill);
  const scene = sceneAt(t);
  const playing = !paused && !scene.ended && inView;

  useEffect(() => {
    if (!playing) return;
    let last: number | null = null;
    let frame = requestAnimationFrame(function tick(now) {
      // After a hidden tab or a slow moment the story goes on from where it was: it never jumps.
      const passed = last === null ? 0 : Math.min(0.1, (now - last) / 1000);
      last = now;
      setT((was) => Math.min(END, was + passed));
      frame = requestAnimationFrame(tick);
    });
    return () => cancelAnimationFrame(frame);
  }, [playing]);

  const clickTheHouse = () => {
    if (scene.ended) {
      setT(0);
      setPaused(false);
    } else {
      setPaused((was) => !was);
    }
  };

  const line = scene.line;
  return (
    <div className="night-stage">
      <h1 className="visually-hidden">{TAGLINE.join(' ')}</h1>
      <p className="visually-hidden">
        Before Homeification, Maya puts the kids to bed, and she and her husband walk through the whole house to switch
        off every light and device. After Homeification, one tap on her phone does it. The fridge, the Wi-Fi and the
        kids’ lamps stay on.
      </p>

      <div className="night-copy">
        <div aria-hidden="true">
          {line === null ? (
            <>
              <p className="night-above">{scene.ended ? 'Your home, looking after itself.' : 'Homeification'}</p>
              <p className="night-tagline" key={scene.ended ? 'end' : 'start'}>
                {TAGLINE[0]} <span>{TAGLINE[1]}</span>
              </p>
            </>
          ) : (
            <>
              <p className={scene.after ? 'night-chip night-chip-after' : 'night-chip'}>
                {scene.after ? 'After Homeification' : 'Before Homeification'}
              </p>
              <p className="night-line" key={line}>{line}</p>
            </>
          )}
          {scene.everyNight && (
            <ul className="night-round">
              {ROUND.map(({ count, what }) => (
                <li key={what}>
                  <b>{count}</b> {what}
                </li>
              ))}
            </ul>
          )}
          {scene.staysOn && <p className="night-stays">Fridge. Wi-Fi. The kids’ lamps.</p>}
        </div>
        <a className="button button-on-dark" href="#ask">
          Make my home smart
        </a>
      </div>

      <div className="night-scene">
        <div className={paused && !scene.ended ? 'night-screen night-screen-paused' : 'night-screen'} onClick={clickTheHouse}>
          <NightHouse scene={scene} />
          <svg className="night-sign" viewBox="0 0 80 80" aria-hidden="true" focusable="false">
            <circle cx="40" cy="40" r="38" fill="#061a1f" fillOpacity=".82" stroke="#f5b83d" strokeWidth="3" />
            <path
              fill="#f5b83d"
              d={
                scene.ended
                  ? 'M40 22a18 18 0 1 0 18 18h-6a12 12 0 1 1-12-12v8l14-11-14-11Z'
                  : paused
                    ? 'M31 22 60 40 31 58Z'
                    : 'M27 23h9v34h-9ZM44 23h9v34h-9Z'
              }
            />
          </svg>
        </div>
        <input
          type="range"
          className="night-bar"
          min={0}
          max={END}
          step={0.1}
          value={t}
          onChange={(event) => setT(Number(event.target.value))}
          aria-label="Move through the story"
          aria-valuetext={line ?? TAGLINE.join(' ')}
        />
        <div className="night-controls">
          {!scene.ended && (
            <button type="button" className="button button-quiet button-small" onClick={() => setPaused((was) => !was)}>
              {paused ? 'Play' : 'Pause'}
            </button>
          )}
        </div>
      </div>
    </div>
  );
}
