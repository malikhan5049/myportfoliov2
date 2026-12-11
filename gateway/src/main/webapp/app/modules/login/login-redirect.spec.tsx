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

  const renderSignIn = (from: string, stored?: string) => {
    if (stored) {
      sessionStorage.setItem(POST_LOGIN_TARGET_KEY, stored);
    }
    const location = createLocationStub();
    vi.stubGlobal('location', location.stub);
    render(
      <MemoryRouter initialEntries={[{ pathname: '/sign-in', state: { from: { pathname: from } } }]}>
        <LoginRedirect />
      </MemoryRouter>,
    );
    return location;
  };

  it('stores the microfrontend landing page for a deep link', () => {
    renderSignIn('/orders/3');

    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBe('/orders');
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
