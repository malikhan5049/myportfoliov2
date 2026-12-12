import { useEffect } from 'react';
import { useLocation } from 'react-router';

import { isPostLoginScope, resolvePostLoginTarget, storePostLoginScope, storePostLoginTarget } from 'app/shared/auth/post-login-target';
import { getActiveService } from 'app/shared/layout/menus/active-service';

/**
 * Locations that carry no information about where the user wanted to go. Storing them would
 * overwrite a real target with `/`, which is exactly the post-logout bug this guards against.
 */
const NO_TARGET_PATHS = ['/', '/sign-in', '/logout'];

export const LoginRedirect = () => {
  const pageLocation = useLocation();

  useEffect(() => {
    // The whole `from` location is needed: the query string is part of the intended destination
    // (`/admin/docs?service=orders`), not just the pathname. `PrivateRoute` captures the tab's
    // effective scope beside it, because `/sign-in` is a gateway route and would report `gateway`
    // for every source once we render there — the in-memory latch only survives in this state.
    const state = pageLocation.state as { from?: { pathname: string; search?: string }; fromScope?: unknown } | undefined;
    const from = state?.from;
    if (from?.pathname) {
      const target = resolvePostLoginTarget({ pathname: from.pathname, search: from.search });
      if (!NO_TARGET_PATHS.includes(from.pathname)) {
        storePostLoginTarget(target);
        // Prefer the scope latched by the tab over the one the source URL implies: a gateway-scoped
        // tab on `/blog` must come back gateway-scoped, or the header Home link points at the blog
        // landing page. The URL is only the fallback when no valid scope was captured.
        const capturedScope = typeof state?.fromScope === 'string' ? state.fromScope : null;
        storePostLoginScope(isPostLoginScope(capturedScope) ? capturedScope : getActiveService(from.pathname, from.search));
      }
    }
    globalThis.location.href = '/oauth2/authorization/oidc';
  });

  return null;
};

export default LoginRedirect;
