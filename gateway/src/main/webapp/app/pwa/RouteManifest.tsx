import { useLayoutEffect } from 'react';

import { useLocation } from 'react-router';

import { manifestHrefForPath } from './manifest-href';

/**
 * Re-applies the route-scoped manifest link on client-side navigation. The inline `manifest-boot`
 * script in `index.html` covers the first paint (and the offline precached document), but SPA
 * navigation does not reload the document, so the link would otherwise keep the previous route's href.
 */
export const RouteManifest = (): null => {
  const { pathname } = useLocation();

  useLayoutEffect(() => {
    const link = document.querySelector('link[rel="manifest"]');
    if (!link) {
      return;
    }
    const href = manifestHrefForPath(pathname);
    if (link.getAttribute('href') !== href) {
      link.setAttribute('href', href);
    }
  }, [pathname]);

  return null;
};

export default RouteManifest;
