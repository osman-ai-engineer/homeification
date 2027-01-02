import { useEffect } from 'react';
import { useLocation, useNavigationType } from 'react-router-dom';

/**
 * A link to another page opens it at the top, as on any website. Going back keeps the place the
 * browser remembers, and a link to one part of a page (#ask) is left to that page.
 */
export function StartAtTheTop() {
  const { pathname, hash } = useLocation();
  const how = useNavigationType();
  useEffect(() => {
    if (how !== 'POP' && hash === '') window.scrollTo({ top: 0, behavior: 'instant' });
    // Only another page moves it. Opening a part of the same page (?tab=) does not.
  }, [pathname]);
  return null;
}
