import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import React from 'react';

import { cleanup, render } from '@testing-library/react';

import { POST_LOGIN_TARGET_KEY } from 'app/shared/auth/post-login-target';

import Logout from './logout';

const { dispatchMock, authState } = vi.hoisted(() => ({
  dispatchMock: vi.fn(),
  authState: {
    current: {
      logoutUrl: 'https://keycloak.example/realms/jhipster/protocol/openid-connect/logout',
      isAuthenticated: true,
    } as { logoutUrl?: string; isAuthenticated: boolean },
  },
}));

vi.mock('app/config/store', () => ({
  useAppDispatch: () => dispatchMock,
  useAppSelector: (selector: (state: { authentication: typeof authState.current }) => unknown) =>
    selector({ authentication: authState.current }),
}));

const createLocationStub = (pathname: string) => {
  let navigatedTo: string | undefined;
  return {
    stub: {
      origin: 'http://localhost:9000',
      pathname,
      search: '',
      get href() {
        return navigatedTo ?? `http://localhost:9000${pathname}`;
      },
      set href(value: string) {
        navigatedTo = value;
      },
    },
    navigatedTo: () => navigatedTo,
  };
};

describe('logout', () => {
  beforeEach(() => {
    sessionStorage.clear();
    authState.current = {
      logoutUrl: 'https://keycloak.example/realms/jhipster/protocol/openid-connect/logout',
      isAuthenticated: true,
    };
  });

  afterEach(() => {
    cleanup();
    sessionStorage.clear();
    vi.unstubAllGlobals();
  });

  const renderLogoutAt = (pathname: string) => {
    const location = createLocationStub(pathname);
    vi.stubGlobal('location', location.stub);
    render(<Logout />);
    return location;
  };

  it.each([
    ['/payments/7', '/payments'],
    ['/blog/post', '/blog'],
    ['/store/products', '/store'],
    ['/orders/3', '/orders'],
    ['/', '/'],
    ['/admin/metrics', '/admin/metrics'],
  ])('stores the post-login target when signing out from %s', (pathname, expected) => {
    renderLogoutAt(pathname);

    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBe(expected);
  });

  it.each(['/logout', '/sign-in'])('does not overwrite the stored target when signing out from %s', pathname => {
    sessionStorage.setItem(POST_LOGIN_TARGET_KEY, '/payments');

    renderLogoutAt(pathname);

    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBe('/payments');
  });

  it('still navigates to the Keycloak end-session URL', () => {
    const location = renderLogoutAt('/payments/7');

    expect(location.navigatedTo()).toBe(authState.current.logoutUrl);
  });
});
