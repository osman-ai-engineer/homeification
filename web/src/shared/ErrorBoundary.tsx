import { Component, type ReactNode } from 'react';
import { useLocation } from 'react-router-dom';
import { FictionNote, Logo } from './Logo';

/** Without this, one page that breaks while it is drawn leaves an empty window. Another address starts fresh. */
export function ErrorBoundary({ children }: { children: ReactNode }) {
  return <Boundary address={useLocation().pathname}>{children}</Boundary>;
}

class Boundary extends Component<{ address: string; children: ReactNode }, { broken: boolean }> {
  state = { broken: false };

  static getDerivedStateFromError() {
    return { broken: true };
  }

  componentDidUpdate(before: { address: string }) {
    if (this.state.broken && before.address !== this.props.address) this.setState({ broken: false });
  }

  render() {
    if (!this.state.broken) return this.props.children;
    return (
      <main className="plain-page">
        <Logo />
        <div role="alert">
          <h1>Something went wrong</h1>
          <p>Please try again.</p>
        </div>
        <button type="button" className="button" onClick={() => window.location.reload()}>
          Try again
        </button>
        <FictionNote />
      </main>
    );
  }
}
