import { useEffect } from 'react';

/** The website is one page that draws its own screens, so each screen names itself in the browser's tab. */
export function usePageTitle(title: string) {
  useEffect(() => {
    document.title = `${title} | Homeification`;
    return () => {
      document.title = 'Homeification';
    };
  }, [title]);
}
