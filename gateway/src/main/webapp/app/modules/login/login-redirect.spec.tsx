import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import React from 'react';
import { MemoryRouter } from 'react-router';

import { cleanup, render } from '@testing-library/react';

import { POST_LOGIN_SCOPE_KEY, POST_LOGIN_TARGET_KEY } from 'app/shared/auth/post-login-target';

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

  const renderSignIn = (from?: string | { pathname: string; search?: string }, fromScope?: string) => {
    const location = createLocationStub();
    vi.stubGlobal('location', location.stub);
    const fromLocation = typeof from === 'string' ? { pathname: from } : from;
    render(
      <MemoryRouter
        initialEntries={[{ pathname: '/sign-in', state: fromLocation ? { from: fromLocation, ...(fromScope ? { fromScope } : {}) } : {} }]}
      >
        <LoginRedirect />
      </MemoryRouter>,
    );
    return location;
  };

  it('stores the exact route and source scope for a microfrontend deep link', () => {
    renderSignIn('/orders/order');

    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBe('/orders/order');
    expect(sessionStorage.getItem(POST_LOGIN_SCOPE_KEY)).toBe('orders');
  });

  it('stores the exact route including the query string and derives the scope from it', () => {
    renderSignIn({ pathname: '/admin/docs', search: '?service=orders' });

    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBe('/admin/docs?service=orders');
    expect(sessionStorage.getItem(POST_LOGIN_SCOPE_KEY)).toBe('orders');
  });

  it('stores a gateway scope for a non-microfrontend deep link', () => {
    renderSignIn('/admin/metrics');

    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBe('/admin/metrics');
    expect(sessionStorage.getItem(POST_LOGIN_SCOPE_KEY)).toBe('gateway');
  });

  it('keeps an existing target and scope when arriving from the gateway landing page', () => {
    sessionStorage.setItem(POST_LOGIN_TARGET_KEY, '/payments');
    sessionStorage.setItem(POST_LOGIN_SCOPE_KEY, 'orders');

    renderSignIn('/');

    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBe('/payments');
    expect(sessionStorage.getItem(POST_LOGIN_SCOPE_KEY)).toBe('orders');
  });

  it.each(['/', '/sign-in', '/logout'])('never stores the noise location %s', from => {
    renderSignIn(from);

    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBeNull();
    expect(sessionStorage.getItem(POST_LOGIN_SCOPE_KEY)).toBeNull();
  });

  it('writes neither key when the location carries no source', () => {
    renderSignIn();

    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBeNull();
    expect(sessionStorage.getItem(POST_LOGIN_SCOPE_KEY)).toBeNull();
  });

  it('prefers the scope latched by the tab over the one the source URL implies', () => {
    // A gateway-scoped tab sitting on `/blog` when its session expires: without the captured scope
    // the URL alone would relabel the tab as blog and "Home" would point at the blog landing page.
    renderSignIn({ pathname: '/blog', search: '' }, 'gateway');

    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBe('/blog');
    expect(sessionStorage.getItem(POST_LOGIN_SCOPE_KEY)).toBe('gateway');
  });

  it('falls back to the URL-derived scope when the redirect state carries no scope', () => {
    renderSignIn({ pathname: '/blog', search: '' });

    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBe('/blog');
    expect(sessionStorage.getItem(POST_LOGIN_SCOPE_KEY)).toBe('blog');
  });

  it('ignores an invalid scope in the redirect state and derives it from the URL', () => {
    renderSignIn({ pathname: '/blog', search: '' }, 'admin');

    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBe('/blog');
    expect(sessionStorage.getItem(POST_LOGIN_SCOPE_KEY)).toBe('blog');
  });

  it('still navigates to the OIDC authorization endpoint', () => {
    const location = renderSignIn('/payments/7');

    expect(location.navigatedTo()).toBe('/oauth2/authorization/oidc');
  });
});
