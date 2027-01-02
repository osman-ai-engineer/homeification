import { Link } from 'react-router-dom';

export function Logo({ onDark = false }: { onDark?: boolean }) {
  return (
    <Link to="/" className={onDark ? 'logo logo-on-dark' : 'logo'} aria-label="Homeification, home page">
      <img src="/logo.svg" alt="" width="32" height="32" />
      <span>Homeification</span>
    </Link>
  );
}

/** The company is made up, and every page says so. */
export function FictionNote() {
  return (
    <p className="fiction-note">
      Homeification is a fictional company, made for training. Its people, prices and customers are invented.
    </p>
  );
}

/** Shown wherever someone can type details. */
export function DemoWarning() {
  return (
    <p className="demo-warning" role="note">
      <strong>This is a demo.</strong> Everything here is made up. Please don't enter real personal details.
    </p>
  );
}
