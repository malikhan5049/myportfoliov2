import React, { useEffect } from 'react';
import { translate } from 'react-jhipster';
import { Navigate, useLocation } from 'react-router';

import { useAppSelector } from 'app/config/store';
import { hasAnyAuthority } from 'app/shared/auth/private-route';
import { Authority } from 'app/shared/jhipster/constants';
import { registerTranslations } from 'app/shared/reducers/locale';
import { REDIRECT_URL } from 'app/shared/util/url-utils';

import { AdminHome } from './components/AdminHome';
import { UserHome } from './components/UserHome';

// Register the microfrontend translations before the home screen is rendered by the host application.
await registerTranslations();

export const Home = () => {
  const pageLocation = useLocation();
  const authentication = useAppSelector(state => state.authentication);
  const authorities: string[] = authentication?.account?.authorities ?? [];
  const isAuthenticated = authentication?.isAuthenticated ?? false;
  const fetched = authentication?.sessionHasBeenFetched ?? false;

  useEffect(() => {
    const redirectURL = localStorage.getItem(REDIRECT_URL);
    if (redirectURL) {
      localStorage.removeItem(REDIRECT_URL);
      // Avoid a redundant full page reload when the stored target is the page we are
      // already on (e.g. login was initiated from the home page itself).
      if (redirectURL !== `${location.pathname}${location.search}`) {
        location.href = `${location.origin}${redirectURL}`;
      }
    }
  }, [pageLocation]);

  if (!fetched && !isAuthenticated) {
    return (
      <p className="text-body-secondary" role="status" data-cy="home-loading">
        {translate('home.loading')}
      </p>
    );
  }

  if (hasAnyAuthority(authorities, [Authority.ADMIN])) {
    return <AdminHome />;
  }

  if (hasAnyAuthority(authorities, [Authority.USER]) || isAuthenticated) {
    return <UserHome />;
  }

  return <Navigate to="browse" replace />;
};

export default Home;
