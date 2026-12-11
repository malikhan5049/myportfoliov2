import { useEffect } from 'react';
import { useLocation } from 'react-router';

import { resolvePostLoginTarget, storePostLoginTarget } from 'app/shared/auth/post-login-target';

/**
 * Locations that carry no information about where the user wanted to go. Storing them would
 * overwrite a real target with `/`, which is exactly the post-logout bug this guards against.
 */
const NO_TARGET_PATHS = ['/', '/sign-in', '/logout'];

export const LoginRedirect = () => {
  const pageLocation = useLocation();

  useEffect(() => {
    // The whole `from` location is needed: the query string is part of the intended destination
    // (`/admin/docs?service=orders`), not just the pathname.
    const from: { pathname: string; search?: string } | undefined = pageLocation.state?.from;
    if (from?.pathname) {
      const target = resolvePostLoginTarget({ pathname: from.pathname, search: from.search });
      if (!NO_TARGET_PATHS.includes(from.pathname)) {
        storePostLoginTarget(target);
      }
    }
    globalThis.location.href = '/oauth2/authorization/oidc';
  });

  return null;
};

export default LoginRedirect;
