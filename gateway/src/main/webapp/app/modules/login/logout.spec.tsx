import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import React from 'react';

import { cleanup, render, waitFor } from '@testing-library/react';

import { POST_LOGIN_TARGET_KEY } from 'app/shared/auth/post-login-target';

import Logout from './logout';

const { dispatchMock, clearPwaCachesMock, authState } = vi.hoisted(() => ({
  dispatchMock: vi.fn(),
  clearPwaCachesMock: vi.fn(),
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

vi.mock('app/pwa/clear-pwa-caches', () => ({
  clearPwaCaches: clearPwaCachesMock,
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
    clearPwaCachesMock.mockReset();
    clearPwaCachesMock.mockResolvedValue(undefined);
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

  it('navigates to the Keycloak end-session URL', async () => {
    render(<Logout />);

    await waitFor(() => expect(locationStub.navigatedTo()).toBe(authState.current.logoutUrl));
  });

  it('falls back to the gateway root when there is no logout URL and the user is logged out', async () => {
    authState.current = { logoutUrl: undefined, isAuthenticated: false };

    render(<Logout />);

    await waitFor(() => expect(locationStub.navigatedTo()).toBe('/'));
  });

  it('clears the PWA caches before navigating to the logout URL', async () => {
    let resolveCaches!: () => void;
    clearPwaCachesMock.mockReturnValue(
      new Promise<void>(resolve => {
        resolveCaches = resolve;
      }),
    );

    render(<Logout />);

    expect(clearPwaCachesMock).toHaveBeenCalledTimes(1);
    expect(locationStub.navigatedTo()).toBeUndefined();

    resolveCaches();

    await waitFor(() => expect(locationStub.navigatedTo()).toBe(authState.current.logoutUrl));
  });

  it('waits for cache clearing before falling back to the gateway root', async () => {
    authState.current = { logoutUrl: undefined, isAuthenticated: false };
    let resolveCaches!: () => void;
    clearPwaCachesMock.mockReturnValue(
      new Promise<void>(resolve => {
        resolveCaches = resolve;
      }),
    );

    render(<Logout />);

    expect(locationStub.navigatedTo()).toBeUndefined();

    resolveCaches();

    await waitFor(() => expect(locationStub.navigatedTo()).toBe('/'));
  });

  it('still navigates when clearing the caches fails', async () => {
    clearPwaCachesMock.mockRejectedValue(new Error('cache storage unavailable'));

    render(<Logout />);

    await waitFor(() => expect(locationStub.navigatedTo()).toBe(authState.current.logoutUrl));
  });

  it('does not capture a post-login target itself', () => {
    render(<Logout />);

    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBeNull();
  });
});
