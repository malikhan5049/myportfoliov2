import { useEffect, useRef } from 'react';
import { useNavigate } from 'react-router';

import { consumePostLoginScope, consumePostLoginTarget } from 'app/shared/auth/post-login-target';
import { getActiveService } from 'app/shared/layout/menus/active-service';

/** Split an already-validated root-relative target into the path `getActiveService` needs. */
const splitTarget = (target: string): { pathname: string; search: string } => {
  const queryIndex = target.indexOf('?');
  if (queryIndex === -1) {
    return { pathname: target, search: '' };
  }
  return { pathname: target.slice(0, queryIndex), search: target.slice(queryIndex) };
};

export const PostLoginRedirect = () => {
  const navigate = useNavigate();
  const handledRef = useRef(false);

  useEffect(() => {
    // React 18 StrictMode runs effects twice in development; only the first run may consume the key.
    if (handledRef.current) {
      return;
    }
    handledRef.current = true;

    // Always clear the keys once they have been observed so they can never leak into a remote landing.
    // Accepted edge: this component only mounts on the gateway landing route (`/`), so a stored
    // target is consumed only when the auth flow lands there. Landing on any other route leaves the
    // keys in place until the next `/` visit, where this effect then redirects.
    const target = consumePostLoginTarget();
    const storedScope = consumePostLoginScope();
    if (!target) {
      return;
    }

    const currentLocation = `${window.location.pathname}${window.location.search}`;
    if (target === currentLocation) {
      return;
    }

    const targetLocation = splitTarget(target);
    if (storedScope && storedScope !== getActiveService(targetLocation.pathname, targetLocation.search)) {
      // The tab was gateway-scoped when it signed out but the target belongs to a remote (the
      // aggregated Entities menu case). An SPA navigation keeps `ServiceScopeProvider` mounted, so it
      // keeps its in-memory gateway latch and stamps the new history entry; a full document reload
      // would discard the latch and re-derive the scope from the URL.
      navigate(target);
      return;
    }

    try {
      // Full document navigation, not an SPA `navigate`: the shell must boot at the destination so
      // `ServiceScopeProvider` derives the service scope from the URL instead of inheriting the
      // gateway-locked latch acquired by rendering the login landing page (`/`).
      globalThis.location.replace(target);
    } catch {
      // A malformed target must never surface as an uncaught error; the landing page stays.
    }
  }, [navigate]);

  return null;
};

export default PostLoginRedirect;
