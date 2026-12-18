import React, { useEffect } from 'react';
import { Navigate, useLocation } from 'react-router';

import { REDIRECT_URL } from 'app/shared/util/url-utils';

export const Home = () => {
  const pageLocation = useLocation();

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

  return <Navigate to="browse" replace />;
};

export default Home;
