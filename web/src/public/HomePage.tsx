import { useEffect, useRef, useState } from 'react';
import { Link, useLocation } from 'react-router-dom';
import { PublicFooter, PublicHeader } from '../shared/PublicPage';
import { Chatbot } from './Chatbot';
import { NightStory } from './NightStory';

// Each picture is one line drawing: a plug, a price tag and a check mark.
const PROMISES = [
  {
    title: 'No wiring',
    text: 'Your outlets and lights stay as they are.',
    picture: 'M9 3v5M15 3v5M6 8h12v3a6 6 0 0 1-12 0zM12 17v4',
  },
  {
    title: 'One fixed price',
    text: 'Every smart device is listed.',
    picture: 'M4 4h8l8.5 8.5-8 8L4 12zM8.5 8.5h.01',
  },
  {
    title: 'You say when it works',
    text: 'Only then do you pay the second half.',
    picture: 'M12 3a9 9 0 1 0 0 18a9 9 0 0 0 0-18M8 12.2l2.8 2.8L16 9.5',
  },
];

export function HomePage() {
  const { hash } = useLocation();
  const night = useRef<HTMLElement>(null);
  const ask = useRef<HTMLElement>(null);
  const [nightInView, setNightInView] = useState(true);
  const [askInView, setAskInView] = useState(false);

  // A link from another page to the chatbot (/#ask) lands on the chatbot.
  // It waits for the page to be laid out, and jumps: a smooth scroll this long can be cut short.
  useEffect(() => {
    if (hash !== '#ask') return;
    const frame = requestAnimationFrame(() => ask.current?.scrollIntoView({ behavior: 'instant' }));
    return () => cancelAnimationFrame(frame);
  }, [hash]);

  // The story waits while it is off the screen. The "Make my home smart" button in the corner steps aside
  // while the story, which has its own, or the chatbot itself is on screen.
  useEffect(() => {
    if (typeof IntersectionObserver === 'undefined') return;
    const watch = (element: HTMLElement | null, threshold: number, tell: (inView: boolean) => void) => {
      if (!element) return undefined;
      const watcher = new IntersectionObserver((entries) => tell(entries.at(-1)!.isIntersecting), { threshold });
      watcher.observe(element);
      return watcher;
    };
    const watchers = [watch(night.current, 0.3, setNightInView), watch(ask.current, 0.15, setAskInView)];
    return () => watchers.forEach((watcher) => watcher?.disconnect());
  }, []);

  return (
    <div className="home">
      <a className="skip-link" href="#what-we-do">
        Skip the story, and read what we do
      </a>

      <PublicHeader overNight />

      <main>
        <section className="night" ref={night} aria-label="One night, before and after Homeification">
          <NightStory inView={nightInView} />
        </section>

        <section className="ask" id="ask" ref={ask} aria-labelledby="ask-title">
          <div className="ask-inside">
            <div className="ask-copy">
              <h2 id="ask-title">We turn the home you already have into a smart home.</h2>
              <p className="lede">
                Tell the chatbot what you need, and a sales specialist calls you, usually within two working days.
              </p>
            </div>
            <Chatbot />
          </div>
        </section>

        <section className="what-we-do" id="what-we-do" aria-label="What we do">
          <ul className="promises">
            {PROMISES.map((promise) => (
              <li key={promise.title}>
                <svg viewBox="0 0 24 24" aria-hidden="true">
                  <path d={promise.picture} />
                </svg>
                <h2>{promise.title}</h2>
                <p>{promise.text}</p>
              </li>
            ))}
          </ul>

          <div className="follow-maya">
            <h2>One customer, from her first question to her last test</h2>
            <Link className="button" to="/sign-in">
              Follow Maya's journey
            </Link>
          </div>
        </section>
      </main>

      <PublicFooter />

      <a className="chat-launcher" href="#ask" hidden={askInView || nightInView}>
        Make my home smart
      </a>
    </div>
  );
}
