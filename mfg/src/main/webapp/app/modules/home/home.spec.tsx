import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import React from 'react';
import { configureStore } from '@reduxjs/toolkit';
import { Provider } from 'react-redux';
import { TranslatorContext } from 'react-jhipster';
import { MemoryRouter, Route, Routes } from 'react-router';

import { cleanup, render, screen } from '@testing-library/react';

import authenticationReducer, { AuthenticationState, initialState as authenticationInitialState } from 'app/shared/reducers/authentication';
import localeReducer from 'app/shared/reducers/locale';
import { REDIRECT_URL } from 'app/shared/util/url-utils';

import arLyHome from '../../../i18n/ar-ly/home.json';
import enHome from '../../../i18n/en/home.json';
import Home from './home';

vi.mock('./components/UserHome', () => ({
  UserHome: () => <div data-testid="user-home">user home sentinel</div>,
}));

vi.mock('./components/AdminHome', () => ({
  AdminHome: () => <div data-testid="admin-home">admin home sentinel</div>,
}));

const buildAuthState = (overrides: Partial<AuthenticationState> = {}): AuthenticationState => ({
  ...authenticationInitialState,
  ...overrides,
});

const anonymousFetched = buildAuthState({
  sessionHasBeenFetched: true,
  isAuthenticated: false,
  account: { authorities: [] },
});

const loadingState = buildAuthState({
  sessionHasBeenFetched: false,
  isAuthenticated: false,
  account: {},
});

describe('Home', () => {
  const createLocationStub = () => {
    let navigatedTo: string | undefined;
    const stub = {
      origin: 'http://localhost:9005',
      pathname: '/',
      search: '',
      get href() {
        return navigatedTo ?? 'http://localhost:9005/';
      },
      set href(value: string) {
        navigatedTo = value;
      },
    };
    return {
      stub,
      wasNavigated: () => navigatedTo !== undefined,
      navigatedTo: () => navigatedTo,
    };
  };

  let locationStub: ReturnType<typeof createLocationStub>;

  beforeEach(() => {
    localStorage.clear();
    locationStub = createLocationStub();
    vi.stubGlobal('location', locationStub.stub);
    TranslatorContext.registerTranslations('en', enHome);
    TranslatorContext.registerTranslations('ar-ly', arLyHome);
    TranslatorContext.setLocale('en');
  });

  afterEach(() => {
    cleanup();
    vi.unstubAllGlobals();
    localStorage.clear();
    TranslatorContext.setLocale('en');
  });

  const createStore = (authState: AuthenticationState = anonymousFetched) =>
    configureStore({
      reducer: { authentication: authenticationReducer, locale: localeReducer },
      preloadedState: { authentication: authState },
    });

  const renderHome = (authState: AuthenticationState = anonymousFetched, initialPath = '/', mountPath = '/') =>
    render(
      <Provider store={createStore(authState)}>
        <MemoryRouter initialEntries={[initialPath]}>
          <Routes>
            <Route path={mountPath} element={<Home />} />
            <Route
              path={`${mountPath === '/' ? '' : mountPath}/browse/*`}
              element={<div>{mountPath === '/' ? 'browse page' : 'mfg browse page'}</div>}
            />
          </Routes>
        </MemoryRouter>
      </Provider>,
    );

  describe('stored redirect', () => {
    it('should render the user home instead of redirecting to browse when mounted at the root', async () => {
      renderHome();

      expect(await screen.findByTestId('user-home')).toBeTruthy();
      expect(screen.queryByText('browse page')).toBeNull();
      expect(screen.queryByTestId('admin-home')).toBeNull();
    });

    it('should render the user home instead of redirecting to /mfg/browse when mounted under /mfg', async () => {
      renderHome(anonymousFetched, '/mfg', '/mfg');

      expect(await screen.findByTestId('user-home')).toBeTruthy();
      expect(screen.queryByText('mfg browse page')).toBeNull();
      expect(screen.queryByTestId('admin-home')).toBeNull();
    });

    it('should not reload when the stored redirect target is the page we are already on', () => {
      localStorage.setItem(REDIRECT_URL, '/');

      renderHome();

      expect(locationStub.wasNavigated()).toBe(false);
      expect(localStorage.getItem(REDIRECT_URL)).toBeNull();
    });

    it('should still redirect when the stored target is a different page', () => {
      localStorage.setItem(REDIRECT_URL, '/admin/metrics');

      renderHome();

      expect(locationStub.navigatedTo()).toBe('http://localhost:9005/admin/metrics');
      expect(localStorage.getItem(REDIRECT_URL)).toBeNull();
    });

    it('should do nothing when no redirect is stored', () => {
      renderHome();

      expect(locationStub.wasNavigated()).toBe(false);
    });
  });

  describe('role-aware landing', () => {
    it('renders the user home for an anonymous fetched session instead of redirecting to /mfg/browse', async () => {
      renderHome(anonymousFetched, '/mfg', '/mfg');

      expect(await screen.findByTestId('user-home')).toBeTruthy();
      expect(screen.queryByText('mfg browse page')).toBeNull();
      expect(screen.queryByTestId('admin-home')).toBeNull();
    });

    it('shows the loading status while the session has not been fetched and does not redirect', () => {
      renderHome(loadingState, '/mfg', '/mfg');

      const loading = document.querySelector('[data-cy="home-loading"]');
      expect(loading).toBeTruthy();
      expect(loading?.getAttribute('role')).toBe('status');
      expect(screen.queryByText('mfg browse page')).toBeNull();
      expect(screen.queryByTestId('user-home')).toBeNull();
      expect(screen.queryByTestId('admin-home')).toBeNull();
    });

    it('renders the user home for a ROLE_USER account', async () => {
      const userState = buildAuthState({
        sessionHasBeenFetched: true,
        isAuthenticated: true,
        account: { login: 'sara', firstName: 'Sara', authorities: ['ROLE_USER'] },
      });

      renderHome(userState, '/mfg', '/mfg');

      expect(await screen.findByTestId('user-home')).toBeTruthy();
      expect(screen.queryByTestId('admin-home')).toBeNull();
      expect(screen.queryByText('mfg browse page')).toBeNull();
    });

    it('renders the admin home when the account has both ROLE_ADMIN and ROLE_USER', async () => {
      const adminState = buildAuthState({
        sessionHasBeenFetched: true,
        isAuthenticated: true,
        account: { login: 'root', firstName: 'Root', authorities: ['ROLE_ADMIN', 'ROLE_USER'] },
      });

      renderHome(adminState, '/mfg', '/mfg');

      expect(await screen.findByTestId('admin-home')).toBeTruthy();
      expect(screen.queryByTestId('user-home')).toBeNull();
    });

    it('renders the admin home for a ROLE_ADMIN-only account', async () => {
      const adminOnlyState = buildAuthState({
        sessionHasBeenFetched: true,
        isAuthenticated: true,
        account: { login: 'root', firstName: 'Root', authorities: ['ROLE_ADMIN'] },
      });

      renderHome(adminOnlyState, '/mfg', '/mfg');

      expect(await screen.findByTestId('admin-home')).toBeTruthy();
      expect(screen.queryByTestId('user-home')).toBeNull();
    });
  });
});
