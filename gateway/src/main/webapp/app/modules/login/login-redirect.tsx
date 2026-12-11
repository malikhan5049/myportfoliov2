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
    const from: string | undefined = pageLocation.state?.from?.pathname;
    if (from) {
      const target = resolvePostLoginTarget(from);
      if (!NO_TARGET_PATHS.includes(target)) {
        storePostLoginTarget(target);
      }
    }
    globalThis.location.href = '/oauth2/authorization/oidc';
  });

  return null;
};

export default LoginRedirect;
