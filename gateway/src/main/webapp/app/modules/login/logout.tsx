import React, { useLayoutEffect } from 'react';

import { useAppDispatch, useAppSelector } from 'app/config/store';
import { resolvePostLoginTarget, storePostLoginTarget } from 'app/shared/auth/post-login-target';
import { logout } from 'app/shared/reducers/authentication';

/**
 * Routes that carry no information about where the user was. They are the only places where the
 * stored post-login target must not be rewritten.
 */
const NO_TARGET_PATHS = ['/logout', '/sign-in'];

export const Logout = () => {
  const authentication = useAppSelector(state => state.authentication);
  const dispatch = useAppDispatch();

  useLayoutEffect(() => {
    dispatch(logout());
  }, [dispatch]);

  useLayoutEffect(() => {
    const pathname = globalThis.location.pathname;
    if (!NO_TARGET_PATHS.includes(pathname)) {
      // Remember where to come back after re-authentication. Keycloak returns to `/`, so without
      // this the user lands on the gateway home instead of the microfrontend they signed out from.
      storePostLoginTarget(resolvePostLoginTarget(pathname));
    }

    if (authentication.logoutUrl) {
      globalThis.location.href = authentication.logoutUrl;
    } else if (!authentication.isAuthenticated) {
      globalThis.location.href = '/';
    }
  }, [authentication]);

  return (
    <div className="p-5">
      <h4>Logged out successfully!</h4>
    </div>
  );
};

export default Logout;
