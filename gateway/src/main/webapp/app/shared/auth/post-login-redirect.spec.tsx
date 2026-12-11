import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import React, { StrictMode } from 'react';

import { cleanup, render } from '@testing-library/react';

import { POST_LOGIN_TARGET_KEY } from 'app/shared/auth/post-login-target';

import { PostLoginRedirect } from './post-login-redirect';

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

const renderRedirect = (strict = false) => {
  const element = <PostLoginRedirect />;
  return render(strict ? <StrictMode>{element}</StrictMode> : element);
};

describe('post-login-redirect', () => {
  beforeEach(() => {
    sessionStorage.clear();
  });

  afterEach(() => {
    cleanup();
    sessionStorage.clear();
    vi.unstubAllGlobals();
  });

  it('performs a full document navigation to the stored target and clears it', () => {
    sessionStorage.setItem(POST_LOGIN_TARGET_KEY, '/orders/order');

    const { replace } = createLocationStub();
    renderRedirect();

    expect(replace).toHaveBeenCalledTimes(1);
    expect(replace).toHaveBeenCalledWith('/orders/order');
    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBeNull();
  });

  it('preserves the query string of the stored target', () => {
    sessionStorage.setItem(POST_LOGIN_TARGET_KEY, '/admin/docs?service=orders');

    const { replace } = createLocationStub();
    renderRedirect();

    expect(replace).toHaveBeenCalledTimes(1);
    expect(replace).toHaveBeenCalledWith('/admin/docs?service=orders');
    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBeNull();
  });

  it('clears the key without navigating when the target is the current page', () => {
    sessionStorage.setItem(POST_LOGIN_TARGET_KEY, '/orders?service=orders');

    const { replace } = createLocationStub({ pathname: '/orders', search: '?service=orders' });
    renderRedirect();

    expect(replace).not.toHaveBeenCalled();
    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBeNull();
  });

  it('does nothing when there is no stored target', () => {
    const { replace } = createLocationStub();
    renderRedirect();

    expect(replace).not.toHaveBeenCalled();
    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBeNull();
  });

  it.each(['http://evil.example/x', '//evil.example'])('ignores and clears the unsafe target %s', target => {
    sessionStorage.setItem(POST_LOGIN_TARGET_KEY, target);

    const { replace } = createLocationStub();
    renderRedirect();

    expect(replace).not.toHaveBeenCalled();
    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBeNull();
  });

  it('navigates only once when StrictMode runs the effect twice', () => {
    sessionStorage.setItem(POST_LOGIN_TARGET_KEY, '/payments');

    const { replace } = createLocationStub();
    renderRedirect(true);

    expect(replace).toHaveBeenCalledTimes(1);
    expect(replace).toHaveBeenCalledWith('/payments');
    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBeNull();
  });
});
