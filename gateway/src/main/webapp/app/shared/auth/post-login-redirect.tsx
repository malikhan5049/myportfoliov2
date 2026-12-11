import { useEffect, useRef } from 'react';

import { consumePostLoginTarget } from 'app/shared/auth/post-login-target';

export const PostLoginRedirect = () => {
  const handledRef = useRef(false);

  useEffect(() => {
    // React 18 StrictMode runs effects twice in development; only the first run may consume the key.
    if (handledRef.current) {
      return;
    }
    handledRef.current = true;

    // Always clear the key once it has been observed so it can never leak into a remote landing.
    // Accepted edge: this component only mounts on the gateway landing route (`/`), so a stored
    // target is consumed only when the auth flow lands there. Landing on any other route leaves the
    // key in place until the next `/` visit, where this effect then redirects.
    const target = consumePostLoginTarget();
    if (!target) {
      return;
    }

    const currentLocation = `${window.location.pathname}${window.location.search}`;
    if (target !== currentLocation) {
      try {
        // Full document navigation, not an SPA `navigate`: the shell must boot at the destination so
        // `ServiceScopeProvider` derives the service scope from the URL instead of inheriting the
        // gateway-locked latch acquired by rendering the login landing page (`/`).
        globalThis.location.replace(target);
      } catch {
        // A malformed target must never surface as an uncaught error; the landing page stays.
      }
    }
  }, []);

  return null;
};

export default PostLoginRedirect;
