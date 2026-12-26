import React from 'react';
import { useLocation } from 'react-router';

import { PostLoginRedirect } from 'app/shared/auth/post-login-redirect';
import { isSafePostLoginTarget, peekPostLoginTarget } from 'app/shared/auth/post-login-target';
import PrivateRoute from 'app/shared/auth/private-route';
import { Authority } from 'app/shared/jhipster/constants';

import { LandingRoute } from './landing-route';

/**
 * Gateway index `/` route. When sign-out stored a safe post-login target for another route, render
 * only `PostLoginRedirect` so its effect restores that landing before the root auth guard can bounce
 * an unauthenticated browser to `/sign-in` (and on to Keycloak). Without a pending target, `/` stays
 * behind the guard and renders the usual `LandingRoute`.
 */
export const GatewayIndexRoute = () => {
  const location = useLocation();
  const target = peekPostLoginTarget();
  const currentLocation = `${location.pathname}${location.search}`;
  if (isSafePostLoginTarget(target) && target !== currentLocation) {
    return <PostLoginRedirect />;
  }
  return (
    <PrivateRoute hasAnyAuthorities={[Authority.USER]}>
      <LandingRoute />
    </PrivateRoute>
  );
};

export default GatewayIndexRoute;
