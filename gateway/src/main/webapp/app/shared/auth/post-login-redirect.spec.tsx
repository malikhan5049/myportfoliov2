import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import React, { StrictMode } from 'react';
import { MemoryRouter, useLocation } from 'react-router';

import { cleanup, render } from '@testing-library/react';

import { POST_LOGIN_SCOPE_KEY, POST_LOGIN_TARGET_KEY } from 'app/shared/auth/post-login-target';
import { ServiceScopeProvider, useServiceScope } from 'app/shared/layout/service-scope';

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

const LocationProbe = () => {
  const { pathname, search } = useLocation();
  return <div data-cy="location">{`${pathname}${search}`}</div>;
};

const ScopeProbe = () => <div data-cy="scope">{useServiceScope()}</div>;

const renderRedirect = ({
  strict = false,
  withScope = false,
  initialPath = '/',
}: {
  strict?: boolean;
  withScope?: boolean;
  initialPath?: string;
} = {}) => {
  const content = (
    <>
      <PostLoginRedirect />
      {withScope && <ScopeProbe />}
      <LocationProbe />
    </>
  );
  const wrapped = strict ? <StrictMode>{content}</StrictMode> : content;
  return render(
    <MemoryRouter initialEntries={[initialPath]}>
      {withScope ? <ServiceScopeProvider>{wrapped}</ServiceScopeProvider> : wrapped}
    </MemoryRouter>,
  );
};

const currentLocation = (container: HTMLElement) => container.querySelector('[data-cy="location"]')!.textContent;

describe('post-login-redirect', () => {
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

  it('performs a full document navigation to a same-scope target and clears both keys', () => {
    sessionStorage.setItem(POST_LOGIN_TARGET_KEY, '/orders/order');
    sessionStorage.setItem(POST_LOGIN_SCOPE_KEY, 'orders');

    const { replace } = createLocationStub();
    const { container } = renderRedirect();

    expect(replace).toHaveBeenCalledTimes(1);
    expect(replace).toHaveBeenCalledWith('/orders/order');
    expect(currentLocation(container)).toBe('/');
    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBeNull();
    expect(sessionStorage.getItem(POST_LOGIN_SCOPE_KEY)).toBeNull();
  });

  it('performs a full document navigation when no scope was stored', () => {
    sessionStorage.setItem(POST_LOGIN_TARGET_KEY, '/orders/order');

    const { replace } = createLocationStub();
    renderRedirect();

    expect(replace).toHaveBeenCalledTimes(1);
    expect(replace).toHaveBeenCalledWith('/orders/order');
    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBeNull();
  });

  it('preserves the query string of a same-scope target', () => {
    sessionStorage.setItem(POST_LOGIN_TARGET_KEY, '/admin/docs?service=orders');
    sessionStorage.setItem(POST_LOGIN_SCOPE_KEY, 'orders');

    const { replace } = createLocationStub();
    renderRedirect();

    expect(replace).toHaveBeenCalledTimes(1);
    expect(replace).toHaveBeenCalledWith('/admin/docs?service=orders');
    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBeNull();
  });

  it('restores gateway scope on a remote target with an SPA navigation, never a full reload', () => {
    sessionStorage.setItem(POST_LOGIN_TARGET_KEY, '/orders/order');
    sessionStorage.setItem(POST_LOGIN_SCOPE_KEY, 'gateway');

    const { replace } = createLocationStub();
    const { container } = renderRedirect();

    expect(replace).not.toHaveBeenCalled();
    expect(currentLocation(container)).toBe('/orders/order');
    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBeNull();
    expect(sessionStorage.getItem(POST_LOGIN_SCOPE_KEY)).toBeNull();
  });

  it('keeps the provider gateway-scoped so Home stays `/` after restoring a gateway tab on a remote target', () => {
    sessionStorage.setItem(POST_LOGIN_TARGET_KEY, '/orders/order');
    sessionStorage.setItem(POST_LOGIN_SCOPE_KEY, 'gateway');

    const { replace } = createLocationStub();
    const { container } = renderRedirect({ withScope: true, initialPath: '/' });

    expect(replace).not.toHaveBeenCalled();
    expect(container.querySelector('[data-cy="scope"]')!.textContent).toBe('gateway');
    expect(currentLocation(container)).toBe('/orders/order');
    // The provider's own effect mirrors the latch onto the new history entry.
    expect(window.history.state?.gatewayScope).toBe(true);
  });

  it('restores gateway scope on a query-only remote target with an SPA navigation', () => {
    sessionStorage.setItem(POST_LOGIN_TARGET_KEY, '/admin/docs?service=orders');
    sessionStorage.setItem(POST_LOGIN_SCOPE_KEY, 'gateway');

    const { replace } = createLocationStub();
    const { container } = renderRedirect();

    expect(replace).not.toHaveBeenCalled();
    expect(currentLocation(container)).toBe('/admin/docs?service=orders');
    expect(sessionStorage.getItem(POST_LOGIN_SCOPE_KEY)).toBeNull();
  });

  it('does not reload when the target is the current page and still consumes the scope', () => {
    sessionStorage.setItem(POST_LOGIN_TARGET_KEY, '/orders?service=orders');
    sessionStorage.setItem(POST_LOGIN_SCOPE_KEY, 'orders');

    const { replace } = createLocationStub({ pathname: '/orders', search: '?service=orders' });
    renderRedirect();

    expect(replace).not.toHaveBeenCalled();
    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBeNull();
    expect(sessionStorage.getItem(POST_LOGIN_SCOPE_KEY)).toBeNull();
  });

  it('does not loop when a gateway-scoped tab signs out from `/`', () => {
    sessionStorage.setItem(POST_LOGIN_TARGET_KEY, '/');
    sessionStorage.setItem(POST_LOGIN_SCOPE_KEY, 'gateway');

    const { replace } = createLocationStub();
    const { container } = renderRedirect();

    expect(replace).not.toHaveBeenCalled();
    expect(currentLocation(container)).toBe('/');
    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBeNull();
    expect(sessionStorage.getItem(POST_LOGIN_SCOPE_KEY)).toBeNull();
  });

  it('consumes a stale scope even when no target is stored', () => {
    sessionStorage.setItem(POST_LOGIN_SCOPE_KEY, 'gateway');

    const { replace } = createLocationStub();
    const { container } = renderRedirect();

    expect(replace).not.toHaveBeenCalled();
    expect(currentLocation(container)).toBe('/');
    expect(sessionStorage.getItem(POST_LOGIN_SCOPE_KEY)).toBeNull();
  });

  it('ignores a corrupt stored scope instead of trusting it', () => {
    sessionStorage.setItem(POST_LOGIN_TARGET_KEY, '/orders/order');
    sessionStorage.setItem(POST_LOGIN_SCOPE_KEY, 'not-a-service');

    const { replace } = createLocationStub();
    renderRedirect();

    expect(replace).toHaveBeenCalledTimes(1);
    expect(replace).toHaveBeenCalledWith('/orders/order');
    expect(sessionStorage.getItem(POST_LOGIN_SCOPE_KEY)).toBeNull();
  });

  it('does not let a stale scope survive one restore into a later boot', () => {
    sessionStorage.setItem(POST_LOGIN_TARGET_KEY, '/orders/order');
    sessionStorage.setItem(POST_LOGIN_SCOPE_KEY, 'gateway');

    const first = createLocationStub();
    renderRedirect();
    expect(first.replace).not.toHaveBeenCalled();

    cleanup();
    const second = createLocationStub();
    const { container } = renderRedirect();

    expect(second.replace).not.toHaveBeenCalled();
    expect(currentLocation(container)).toBe('/');
    expect(sessionStorage.getItem(POST_LOGIN_SCOPE_KEY)).toBeNull();
  });

  it('does nothing when there is no stored target', () => {
    const { replace } = createLocationStub();
    renderRedirect();

    expect(replace).not.toHaveBeenCalled();
    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBeNull();
  });

  it.each(['http://evil.example/x', '//evil.example'])('ignores and clears the unsafe target %s', target => {
    sessionStorage.setItem(POST_LOGIN_TARGET_KEY, target);
    sessionStorage.setItem(POST_LOGIN_SCOPE_KEY, 'gateway');

    const { replace } = createLocationStub();
    renderRedirect();

    expect(replace).not.toHaveBeenCalled();
    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBeNull();
    expect(sessionStorage.getItem(POST_LOGIN_SCOPE_KEY)).toBeNull();
  });

  it('navigates only once when StrictMode runs the effect twice', () => {
    sessionStorage.setItem(POST_LOGIN_TARGET_KEY, '/payments');

    const { replace } = createLocationStub();
    renderRedirect({ strict: true });

    expect(replace).toHaveBeenCalledTimes(1);
    expect(replace).toHaveBeenCalledWith('/payments');
    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBeNull();
  });
});
