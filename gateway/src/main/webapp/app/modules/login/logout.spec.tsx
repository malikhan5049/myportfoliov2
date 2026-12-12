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

const createLocationStub = () => {
  let navigatedTo: string | undefined;
  return {
    stub: {
      origin: 'http://localhost:9000',
      pathname: '/logout',
      search: '',
      get href() {
        return navigatedTo ?? 'http://localhost:9000/logout';
      },
      set href(value: string) {
        navigatedTo = value;
      },
    },
    navigatedTo: () => navigatedTo,
  };
};

describe('logout', () => {
  let locationStub: ReturnType<typeof createLocationStub>;

  beforeEach(() => {
    sessionStorage.clear();
    dispatchMock.mockClear();
    authState.current = {
      logoutUrl: 'https://keycloak.example/realms/jhipster/protocol/openid-connect/logout',
      isAuthenticated: true,
    };
    locationStub = createLocationStub();
    vi.stubGlobal('location', locationStub.stub);
  });

  afterEach(() => {
    cleanup();
    sessionStorage.clear();
    vi.unstubAllGlobals();
  });

  it('dispatches the logout action', () => {
    render(<Logout />);

    expect(dispatchMock).toHaveBeenCalled();
  });

  it('navigates to the Keycloak end-session URL', () => {
    render(<Logout />);

    expect(locationStub.navigatedTo()).toBe(authState.current.logoutUrl);
  });

  it('falls back to the gateway root when there is no logout URL and the user is logged out', () => {
    authState.current = { logoutUrl: undefined, isAuthenticated: false };

    render(<Logout />);

    expect(locationStub.navigatedTo()).toBe('/');
  });

  it('does not capture a post-login target itself', () => {
    render(<Logout />);

    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBeNull();
  });
});
