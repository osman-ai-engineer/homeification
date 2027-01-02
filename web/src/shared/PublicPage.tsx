import { useEffect, useId, useState, type ReactNode } from 'react';
import { Link, NavLink, useLocation } from 'react-router-dom';
import { FictionNote, Logo } from './Logo';
import { useSession } from './session';
import { usePageTitle } from './usePageTitle';

const PAGES = [
  { to: '/', label: 'Home' },
  { to: '/how-it-works', label: 'How it works' },
  { to: '/pricing', label: 'Pricing' },
  { to: '/help', label: 'Help' },
  { to: '/contact', label: 'Contact' },
];

/**
 * The top of every public page: the logo, the pages, and the way into the portals.
 * On a small screen the pages fold into a Menu button. `overNight` lays it over the home page's night.
 */
export function PublicHeader({ overNight = false }: { overNight?: boolean }) {
  const { session } = useSession();
  const { pathname } = useLocation();
  const [open, setOpen] = useState(false);
  const menu = useId();
  const signedIn = session?.signedIn === true;

  // Over the night the header is see-through at the very top, and solid once the page moves under it.
  const [movedOn, setMovedOn] = useState(false);
  useEffect(() => {
    if (!overNight) return;
    const look = () => setMovedOn(window.scrollY > 24);
    look();
    window.addEventListener('scroll', look, { passive: true });
    return () => window.removeEventListener('scroll', look);
  }, [overNight]);

  // Going to another page closes the menu.
  useEffect(() => setOpen(false), [pathname]);

  return (
    <header className={overNight ? (movedOn || open ? 'public-top public-top-night public-top-solid' : 'public-top public-top-night') : 'public-top'}>
      <Logo onDark />
      <button
        type="button"
        className="menu-button"
        aria-expanded={open}
        aria-controls={menu}
        onClick={() => setOpen((was) => !was)}
      >
        Menu
      </button>
      <div id={menu} className={open ? 'public-menu public-menu-open' : 'public-menu'}>
        <nav aria-label="Homeification">
          {PAGES.map((page) => (
            <NavLink key={page.to} to={page.to} end={page.to === '/'}>
              {page.label}
            </NavLink>
          ))}
        </nav>
        <Link className="button button-on-dark" to={signedIn ? '/portal' : '/sign-in'}>
          {signedIn ? 'Your pages' : "Follow Maya's journey"}
        </Link>
      </div>
    </header>
  );
}

/** The bottom of every public page. It says, on every page, that the company is made up. */
export function PublicFooter() {
  return (
    <footer className="page-foot page-foot-dark public-foot">
      <nav aria-label="More about Homeification">
        {PAGES.map((page) => (
          <Link key={page.to} to={page.to}>
            {page.label}
          </Link>
        ))}
      </nav>
      <p className="foot-line">We start after the outlet. We do no electrical wiring.</p>
      <FictionNote />
    </footer>
  );
}

/** A public page: the shared top and bottom, a heading band, and the page's own content. */
export function PublicPage({
  eyebrow,
  title,
  lede,
  children,
  after,
}: {
  eyebrow?: string;
  title: string;
  lede?: ReactNode;
  children: ReactNode;
  /** Something that floats over the page, such as the button that opens the chatbot. */
  after?: ReactNode;
}) {
  usePageTitle(title);

  return (
    <div className="public">
      <a className="skip-link" href="#content">
        Skip to the page
      </a>
      <PublicHeader />
      <main id="content">
        <section className="page-head">
          <div className="wrap">
            {eyebrow && <p className="eyebrow">{eyebrow}</p>}
            <h1>{title}</h1>
            {lede && <p className="lede">{lede}</p>}
          </div>
        </section>
        {children}
      </main>
      <PublicFooter />
      {after}
    </div>
  );
}
