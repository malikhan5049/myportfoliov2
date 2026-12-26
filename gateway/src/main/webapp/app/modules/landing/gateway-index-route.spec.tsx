import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import React from 'react';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router';

import { configureStore } from '@reduxjs/toolkit';
import { cleanup, render } from '@testing-library/react';
import { Provider } from 'react-redux';

import { POST_LOGIN_SCOPE_KEY, POST_LOGIN_TARGET_KEY } from 'app/shared/auth/post-login-target';
import { ServiceScopeProvider } from 'app/shared/layout/service-scope';

import { GatewayIndexRoute } from './gateway-index-route';

const createLocationStub = ({ pathname = '/', search = '' }: { pathname?: string; search?: string } = {}) => {
  const replace = vi.fn();
  const stub = {
    pathname,
    search,
    replace,
  };
  vi.stubGlobal('location', stub);
  return { stub, replace };
};

const LocationProbe = () => {
  const { pathname, search } = useLocation();
  return <div data-cy="location">{`${pathname}${search}`}</div>;
};

const renderIndexRoute = () => {
  const store = configureStore({
    reducer: {
      authentication: () => ({ isAuthenticated: false, sessionHasBeenFetched: true, account: { authorities: [] } }),
    },
  });
  return render(
    <Provider store={store}>
      <MemoryRouter initialEntries={['/']}>
        <ServiceScopeProvider>
          <Routes>
            <Route
              path="/"
              element={
                <>
                  <GatewayIndexRoute />
                  <LocationProbe />
                </>
              }
            />
            <Route path="/sign-in" element={<div data-cy="sign-in">Sign in</div>} />
            <Route path="*" element={<LocationProbe />} />
          </Routes>
        </ServiceScopeProvider>
      </MemoryRouter>
    </Provider>,
  );
};

describe('gateway-index-route', () => {
  beforeEach(() => {
    sessionStorage.clear();
    window.history.replaceState(null, '');
  });

  afterEach(() => {
    cleanup();
    sessionStorage.clear();
    window.history.replaceState(null, '');
    vi.unstubAllGlobals();
  });

  it.each([
    ['/blog', 'blog'],
    ['/store', 'store'],
    ['/orders', 'orders'],
    ['/payments', 'payments'],
    ['/mfg', 'mfg'],
  ])('restores a stored %s landing before the sign-in guard can run', (target, scope) => {
    sessionStorage.setItem(POST_LOGIN_TARGET_KEY, target);
    sessionStorage.setItem(POST_LOGIN_SCOPE_KEY, scope);

    const { replace } = createLocationStub();
    const { container } = renderIndexRoute();

    expect(replace).toHaveBeenCalledTimes(1);
    expect(replace).toHaveBeenCalledWith(target);
    expect(container.querySelector('[data-cy="sign-in"]')).toBeNull();
    expect(container.querySelector('[data-cy="location"]')?.textContent).toBe('/');
    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBeNull();
    expect(sessionStorage.getItem(POST_LOGIN_SCOPE_KEY)).toBeNull();
  });

  it('uses SPA navigation for a remote target stored from a gateway-scoped tab', () => {
    sessionStorage.setItem(POST_LOGIN_TARGET_KEY, '/mfg');
    sessionStorage.setItem(POST_LOGIN_SCOPE_KEY, 'gateway');

    const { replace } = createLocationStub();
    const { container } = renderIndexRoute();

    expect(replace).not.toHaveBeenCalled();
    expect(container.querySelector('[data-cy="sign-in"]')).toBeNull();
    expect(container.querySelector('[data-cy="location"]')?.textContent).toBe('/mfg');
    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBeNull();
    expect(sessionStorage.getItem(POST_LOGIN_SCOPE_KEY)).toBeNull();
  });

  it('keeps `/` behind the sign-in guard when no post-login target is stored', () => {
    const { replace } = createLocationStub();
    const { container } = renderIndexRoute();

    expect(replace).not.toHaveBeenCalled();
    expect(container.querySelector('[data-cy="sign-in"]')).not.toBeNull();
    expect(container.querySelector('[data-cy="location"]')).toBeNull();
  });

  it('keeps `/` behind the sign-in guard when the stored target is `/` itself', () => {
    sessionStorage.setItem(POST_LOGIN_TARGET_KEY, '/');
    sessionStorage.setItem(POST_LOGIN_SCOPE_KEY, 'gateway');

    const { replace } = createLocationStub();
    const { container } = renderIndexRoute();

    expect(replace).not.toHaveBeenCalled();
    expect(container.querySelector('[data-cy="sign-in"]')).not.toBeNull();
  });

  it.each(['http://evil.example/x', '//evil.example'])('ignores the unsafe stored target %s and keeps the sign-in guard', target => {
    sessionStorage.setItem(POST_LOGIN_TARGET_KEY, target);
    sessionStorage.setItem(POST_LOGIN_SCOPE_KEY, 'gateway');

    const { replace } = createLocationStub();
    const { container } = renderIndexRoute();

    expect(replace).not.toHaveBeenCalled();
    expect(container.querySelector('[data-cy="sign-in"]')).not.toBeNull();
  });
});
