import React from 'react';

import { Link, MemoryRouter, useLocation } from 'react-router';

import { fireEvent, render, renderHook, screen } from '@testing-library/react';
import { beforeEach, describe, expect, it } from 'vitest';

import { isGatewayEntry, SERVICE_SCOPE_HISTORY_KEY, ServiceScopeProvider, stampGatewayEntry, useServiceScope } from './service-scope';

const ScopeProbe = () => {
  const scope = useServiceScope();
  const { pathname, search } = useLocation();
  return (
    <>
      <span data-testid="scope">{scope}</span>
      <span data-testid="route">{`${pathname}${search}`}</span>
    </>
  );
};

/**
 * Renders the provider with a small navigation surface. Every link is a plain router link, so the tests
 * prove the scope does not depend on how the navigation was triggered (entities menu, app-card kebab,
 * landing widget, bookmark): the latch only cares that the tab once booted on a gateway route.
 */
const renderAt = (initialEntry = '/', extra?: React.ReactNode) =>
  render(
    <MemoryRouter initialEntries={[initialEntry]}>
      <ServiceScopeProvider>
        <ScopeProbe />
        <Link to="/blog/post/5">to-blog-post</Link>
        <Link to="/store">to-store</Link>
        <Link to="/">to-gateway</Link>
        <Link to="/admin/metrics">to-admin</Link>
        <Link to="/admin/docs?service=store">to-store-docs</Link>
        {extra}
      </ServiceScopeProvider>
    </MemoryRouter>,
  );

const scopeText = () => screen.getByTestId('scope').textContent;
const routeText = () => screen.getByTestId('route').textContent;

describe('useServiceScope', () => {
  beforeEach(() => {
    window.history.replaceState(null, '');
  });

  it('defaults to the gateway scope outside the provider', () => {
    const { result } = renderHook(() => useServiceScope());

    expect(result.current).toBe('gateway');
  });

  it('scopes a gateway route to the gateway', () => {
    renderAt('/');

    expect(scopeText()).toBe('gateway');
  });

  it('scopes a directly loaded nested service route to that service', () => {
    renderAt('/blog/post/5');

    expect(scopeText()).toBe('blog');
  });

  it('keeps the service scope while navigating inside the service that was opened directly', () => {
    renderAt('/blog');
    fireEvent.click(screen.getByText('to-blog-post'));

    expect(routeText()).toBe('/blog/post/5');
    expect(scopeText()).toBe('blog');
  });

  it('scopes the API docs route to the service in the query string on direct entry', () => {
    renderAt('/admin/docs?service=blog');

    expect(scopeText()).toBe('blog');
  });

  it('keeps the API docs route on the gateway without a service query param', () => {
    renderAt('/admin/docs');

    expect(scopeText()).toBe('gateway');
  });

  it('prefers a service pathname over the docs query param', () => {
    renderAt('/blog?service=store');

    expect(scopeText()).toBe('blog');
  });

  // Requirement A: a tab booted at a gateway route stays gateway for every later in-app navigation,
  // regardless of which link performed it.
  it('keeps the gateway scope for every later in-app navigation out of a gateway tab', () => {
    renderAt('/');

    fireEvent.click(screen.getByText('to-blog-post'));
    expect(routeText()).toBe('/blog/post/5');
    expect(scopeText()).toBe('gateway');

    fireEvent.click(screen.getByText('to-store'));
    expect(routeText()).toBe('/store');
    expect(scopeText()).toBe('gateway');

    fireEvent.click(screen.getByText('to-store-docs'));
    expect(routeText()).toBe('/admin/docs?service=store');
    expect(scopeText()).toBe('gateway');
  });

  it('keeps the gateway scope when the tab booted at a non-service gateway route', () => {
    renderAt('/admin/metrics');

    fireEvent.click(screen.getByText('to-blog-post'));

    expect(routeText()).toBe('/blog/post/5');
    expect(scopeText()).toBe('gateway');
  });

  // Requirement C: the latch survives a reload of the same history entry.
  it('persists the gateway scope on the current history entry', () => {
    renderAt('/');
    fireEvent.click(screen.getByText('to-blog-post'));

    expect(window.history.state[SERVICE_SCOPE_HISTORY_KEY]).toBe(true);
  });

  it('preserves the existing history state, including the react-router idx', () => {
    window.history.replaceState({ idx: 7, usr: { toast: 'hello' } }, '');
    renderAt('/');
    fireEvent.click(screen.getByText('to-blog-post'));

    expect(window.history.state).toEqual({ idx: 7, usr: { toast: 'hello' }, gatewayScope: true });
  });

  it('restores the gateway scope from the history entry after a reload on a remote route', () => {
    window.history.replaceState({ idx: 3, gatewayScope: true }, '');
    renderAt('/payments');

    expect(scopeText()).toBe('gateway');
  });

  it('does not adopt a gateway scope for direct entry when the history entry has unrelated state', () => {
    window.history.replaceState({ idx: 3 }, '');
    renderAt('/payments');

    expect(scopeText()).toBe('payments');
  });

  // Requirement B: direct entry never gets the flag, so the service scope survives reloads of its routes.
  it('never stamps a direct-entry tab with the gateway scope', () => {
    renderAt('/blog/post/5');

    expect(isGatewayEntry()).toBe(false);
  });

  // Requirement E.
  it('keeps the gateway scope after returning to a gateway route', () => {
    renderAt('/');
    fireEvent.click(screen.getByText('to-blog-post'));
    fireEvent.click(screen.getByText('to-admin'));

    expect(routeText()).toBe('/admin/metrics');
    expect(scopeText()).toBe('gateway');

    fireEvent.click(screen.getByText('to-blog-post'));
    fireEvent.click(screen.getByText('to-gateway'));

    expect(routeText()).toBe('/');
    expect(scopeText()).toBe('gateway');
  });
});

describe('gateway history-entry helpers', () => {
  beforeEach(() => {
    window.history.replaceState(null, '');
  });

  it('reports no gateway entry for an empty history state', () => {
    expect(isGatewayEntry()).toBe(false);
  });

  it('recognises only the exact boolean flag', () => {
    stampGatewayEntry();
    expect(isGatewayEntry()).toBe(true);

    window.history.replaceState({ gatewayScope: 'yes' }, '');
    expect(isGatewayEntry()).toBe(false);
  });

  it('stamps the entry without dropping existing keys', () => {
    window.history.replaceState({ idx: 2, key: 'abc' }, '');

    stampGatewayEntry();

    expect(window.history.state).toEqual({ idx: 2, key: 'abc', gatewayScope: true });
  });

  it('is idempotent', () => {
    stampGatewayEntry();
    stampGatewayEntry();

    expect(window.history.state).toEqual({ gatewayScope: true });
  });
});
