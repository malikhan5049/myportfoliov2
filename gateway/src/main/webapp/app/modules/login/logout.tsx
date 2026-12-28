import React, { useLayoutEffect, useRef } from 'react';

import { useAppDispatch, useAppSelector } from 'app/config/store';
import { clearPwaCaches } from 'app/pwa/clear-pwa-caches';
import { logout } from 'app/shared/reducers/authentication';

export const Logout = () => {
  const authentication = useAppSelector(state => state.authentication);
  const dispatch = useAppDispatch();
  const cacheClearance = useRef<Promise<void> | null>(null);

  useLayoutEffect(() => {
    dispatch(logout());
  }, [dispatch]);

  useLayoutEffect(() => {
    if (!cacheClearance.current) {
      cacheClearance.current = clearPwaCaches().catch(() => undefined);
    }
  }, []);

  // The post-login target is captured by the sign-out control (`SettingsMenu`) before it navigates
  // here, because this component always renders at `/logout` and can no longer see the origin route.
  useLayoutEffect(() => {
    const target = authentication.logoutUrl ?? (!authentication.isAuthenticated ? '/' : undefined);
    if (!target) {
      return undefined;
    }
    let cancelled = false;
    const pendingClearance = cacheClearance.current ?? clearPwaCaches().catch(() => undefined);
    void pendingClearance.finally(() => {
      if (!cancelled) {
        globalThis.location.href = target;
      }
    });
    return () => {
      cancelled = true;
    };
  }, [authentication]);

  return (
    <div className="p-5">
      <h4>Logged out successfully!</h4>
    </div>
  );
};

export default Logout;
