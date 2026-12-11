import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import React from 'react';
import { MemoryRouter } from 'react-router';

import { cleanup, render } from '@testing-library/react';

import { POST_LOGIN_TARGET_KEY } from 'app/shared/auth/post-login-target';

import LoginRedirect from './login-redirect';

const createLocationStub = () => {
  let navigatedTo: string | undefined;
  return {
    stub: {
      origin: 'http://localhost:9000',
      pathname: '/sign-in',
      search: '',
      get href() {
        return navigatedTo ?? 'http://localhost:9000/sign-in';
      },
      set href(value: string) {
        navigatedTo = value;
      },
    },
    navigatedTo: () => navigatedTo,
  };
};

describe('login-redirect', () => {
  beforeEach(() => {
    sessionStorage.clear();
  });

  afterEach(() => {
    cleanup();
    sessionStorage.clear();
    vi.unstubAllGlobals();
  });

  const renderSignIn = (from: string | { pathname: string; search?: string }, stored?: string) => {
    if (stored) {
      sessionStorage.setItem(POST_LOGIN_TARGET_KEY, stored);
    }
    const location = createLocationStub();
    vi.stubGlobal('location', location.stub);
    const fromLocation = typeof from === 'string' ? { pathname: from } : from;
    render(
      <MemoryRouter initialEntries={[{ pathname: '/sign-in', state: { from: fromLocation } }]}>
        <LoginRedirect />
      </MemoryRouter>,
    );
    return location;
  };

  it('stores the exact route for a microfrontend deep link', () => {
    renderSignIn('/orders/3');

    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBe('/orders/3');
  });

  it('stores the exact route including the query string', () => {
    renderSignIn({ pathname: '/admin/docs', search: '?service=orders' });

    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBe('/admin/docs?service=orders');
  });

  it('stores a non-microfrontend deep link as-is', () => {
    renderSignIn('/admin/metrics');

    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBe('/admin/metrics');
  });

  it('keeps an existing target when arriving from the gateway landing page', () => {
    renderSignIn('/', '/payments');

    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBe('/payments');
  });

  it.each(['/', '/sign-in', '/logout'])('never stores the noise location %s', from => {
    renderSignIn(from);

    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBeNull();
  });

  it('still navigates to the OIDC authorization endpoint', () => {
    const location = renderSignIn('/payments/7');

    expect(location.navigatedTo()).toBe('/oauth2/authorization/oidc');
  });
});
