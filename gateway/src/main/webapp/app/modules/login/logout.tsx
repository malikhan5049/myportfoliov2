import React, { useLayoutEffect } from 'react';

import { useAppDispatch, useAppSelector } from 'app/config/store';
import { logout } from 'app/shared/reducers/authentication';

export const Logout = () => {
  const authentication = useAppSelector(state => state.authentication);
  const dispatch = useAppDispatch();

  useLayoutEffect(() => {
    dispatch(logout());
  }, [dispatch]);

  // The post-login target is captured by the sign-out control (`SettingsMenu`) before it navigates
  // here, because this component always renders at `/logout` and can no longer see the origin route.
  useLayoutEffect(() => {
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
