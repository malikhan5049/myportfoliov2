import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import React from 'react';
import { TranslatorContext } from 'react-jhipster';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router';

import { configureStore } from '@reduxjs/toolkit';
import { render } from '@testing-library/react';
import { Provider } from 'react-redux';

import { Authority } from 'app/shared/jhipster/constants';
import { ServiceScopeProvider } from 'app/shared/layout/service-scope';

import PrivateRoute, { hasAnyAuthority } from './private-route';

const TestComp = () => <div>Test</div>;

describe('private-route component', () => {
  beforeAll(() => {
    TranslatorContext.registerTranslations('en', {
      'error.http.403': 'You are not authorized to access this page.',
    });
  });

  const wrapper = (Elem: React.JSX.Element, authentication) => {
    const store = configureStore({
      reducer: {
        authentication: () => authentication,
      },
    });
    return render(
      <Provider store={store}>
        <MemoryRouter>{Elem}</MemoryRouter>
      </Provider>,
    );
  };

  it('should throw error when falsy children are provided', () => {
    const originalError = console.error;
    console.error = vi.fn();
    expect(() =>
      wrapper(<PrivateRoute>{null}</PrivateRoute>, {
        isAuthenticated: true,
        sessionHasBeenFetched: true,
        account: {
          authorities: [],
        },
      }),
    ).toThrow(Error);
    console.error = originalError;
  });

  it('should render an error message when the user has no authorities', () => {
    const { container } = wrapper(
      <PrivateRoute>
        <TestComp />
      </PrivateRoute>,
      {
        isAuthenticated: true,
        sessionHasBeenFetched: true,
        account: {
          authorities: [],
        },
      },
    );
    expect(container.innerHTML).toMatch(/<div class="insufficient-authority"><div class="alert alert-danger">.*<\/div><\/div>/);
  });

  it('should render a route for the component provided when authenticated', () => {
    const { container } = wrapper(
      <PrivateRoute>
        <TestComp />
      </PrivateRoute>,
      {
        isAuthenticated: true,
        sessionHasBeenFetched: true,
        account: {
          authorities: ['ADMIN'],
        },
      },
    );
    expect(container.innerHTML).toEqual('<div>Test</div>');
  });

  it('should redirect when not authenticated', () => {
    const { container } = wrapper(
      <Routes>
        <Route
          path="/"
          element={
            <PrivateRoute>
              <TestComp />
            </PrivateRoute>
          }
        />
        <Route path="/sign-in" element={<div>Login</div>} />
      </Routes>,
      {
        isAuthenticated: false,
        sessionHasBeenFetched: true,
        account: {
          authorities: ['ADMIN'],
        },
      },
    );
    expect(container.innerHTML).not.toEqual('<div>Test</div>');
    expect(container.innerHTML).toEqual('<div>Login</div>');
  });
});

describe('private-route redirect state', () => {
  const renderUnauthenticatedAt = (initialEntry: string) => {
    const store = configureStore({
      reducer: {
        authentication: () => ({ isAuthenticated: false, sessionHasBeenFetched: true, account: { authorities: ['ADMIN'] } }),
      },
    });
    let capturedState: Record<string, unknown> | undefined;
    const CaptureState = () => {
      capturedState = useLocation().state;
      return <div>Login</div>;
    };
    render(
      <Provider store={store}>
        <MemoryRouter initialEntries={[initialEntry]}>
          <ServiceScopeProvider>
            <Routes>
              <Route
                path="/"
                element={
                  <PrivateRoute>
                    <TestComp />
                  </PrivateRoute>
                }
              />
              <Route
                path="/blog"
                element={
                  <PrivateRoute>
                    <TestComp />
                  </PrivateRoute>
                }
              />
              <Route path="/sign-in" element={<CaptureState />} />
            </Routes>
          </ServiceScopeProvider>
        </MemoryRouter>
      </Provider>,
    );
    return () => capturedState;
  };

  afterEach(() => {
    window.history.replaceState({}, '');
  });

  it('carries the scope latched by the tab so a gateway tab on a remote route stays gateway', () => {
    window.history.replaceState({ gatewayScope: true }, '');
    const state = renderUnauthenticatedAt('/blog')();

    expect(state?.from).toMatchObject({ pathname: '/blog' });
    expect(state?.fromScope).toBe('gateway');
  });

  it('carries the URL-derived scope for a direct render on a remote route', () => {
    const state = renderUnauthenticatedAt('/blog')();

    expect(state?.from).toMatchObject({ pathname: '/blog' });
    expect(state?.fromScope).toBe('blog');
  });
});

describe('hasAnyAuthority', () => {
  it('should return false when authorities is invalid', () => {
    expect(hasAnyAuthority(undefined, undefined)).toEqual(false);
    expect(hasAnyAuthority(null, [])).toEqual(false);
    expect(hasAnyAuthority([], [])).toEqual(false);
    expect(hasAnyAuthority([], [Authority.USER])).toEqual(false);
  });

  it('should return true when authorities is valid and hasAnyAuthorities is empty', () => {
    expect(hasAnyAuthority([Authority.USER], [])).toEqual(true);
  });

  it('should return true when authorities is valid and hasAnyAuthorities contains an authority', () => {
    expect(hasAnyAuthority([Authority.USER], [Authority.USER])).toEqual(true);
    expect(hasAnyAuthority([Authority.USER, Authority.ADMIN], [Authority.USER])).toEqual(true);
    expect(hasAnyAuthority([Authority.USER, Authority.ADMIN], [Authority.USER, Authority.ADMIN])).toEqual(true);
    expect(hasAnyAuthority([Authority.USER, Authority.ADMIN], [Authority.USER, 'ROLEADMIN'])).toEqual(true);
    expect(hasAnyAuthority([Authority.USER, Authority.ADMIN], [Authority.ADMIN])).toEqual(true);
  });

  it('should return false when authorities is valid and hasAnyAuthorities does not contain an authority', () => {
    expect(hasAnyAuthority([Authority.USER], [Authority.ADMIN])).toEqual(false);
    expect(hasAnyAuthority([Authority.USER, Authority.ADMIN], ['ROLE_USERSS'])).toEqual(false);
    expect(hasAnyAuthority([Authority.USER, Authority.ADMIN], ['ROLEUSER', 'ROLEADMIN'])).toEqual(false);
  });
});
