import { Link } from 'react-router-dom';
import { Logo } from '../shared/Logo';
import { usePageTitle } from '../shared/usePageTitle';

export function NotFoundPage() {
  usePageTitle("This page doesn't exist");
  return (
    <main className="plain-page">
      <Logo />
      <h1>This page doesn't exist</h1>
      <p>The address may be mistyped, or the page may have moved.</p>
      <Link className="button" to="/">
        Go to the home page
      </Link>
    </main>
  );
}
