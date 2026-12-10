import { useEffect, useRef } from 'react';
import { useNavigate } from 'react-router';

import { REDIRECT_URL } from 'app/shared/util/url-utils';

const isSafeRootRelativePath = (target: string) => target.startsWith('/') && !target.startsWith('//');

export const PostLoginRedirect = () => {
  const navigate = useNavigate();
  const handledRef = useRef(false);

  useEffect(() => {
    // React 18 StrictMode runs effects twice in development; only the first run may consume the key.
    if (handledRef.current) {
      return;
    }
    handledRef.current = true;

    const target = localStorage.getItem(REDIRECT_URL);
    if (!target) {
      return;
    }

    // Always clear the key once it has been observed so it can never leak into a remote landing.
    // Accepted edge: this component only mounts on the gateway landing route (`/`), so a stored
    // target is consumed only when the auth flow lands there. Landing on any other route leaves the
    // key in place until the next `/` visit, where this effect then redirects.
    localStorage.removeItem(REDIRECT_URL);

    const currentLocation = `${window.location.pathname}${window.location.search}`;
    if (isSafeRootRelativePath(target) && target !== currentLocation) {
      navigate(target, { replace: true });
    }
  }, [navigate]);

  return null;
};

export default PostLoginRedirect;
