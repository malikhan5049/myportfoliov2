import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import React from 'react';

import { fireEvent, render } from '@testing-library/react';
import { MemoryRouter, Route, Routes, useLocation, useNavigate } from 'react-router';
import { TranslatorContext } from 'react-jhipster';

import { POST_LOGIN_SCOPE_KEY, POST_LOGIN_TARGET_KEY } from 'app/shared/auth/post-login-target';
import { ServiceScopeProvider } from 'app/shared/layout/service-scope';
import { THEME_COOKIE_NAME, ThemeProvider } from 'app/shared/theme/theme';

import { SettingsMenu } from './settings-menu';

const clearThemeCookie = () => {
  document.cookie = `${THEME_COOKIE_NAME}=; Max-Age=0; Path=/`;
};

const LocationProbe = () => {
  const { pathname } = useLocation();
  return <div data-cy="pathname">{pathname}</div>;
};

const FromProbe = () => {
  const location = useLocation();
  const from = (location.state as { from?: { pathname: string; search: string } } | null)?.from;
  return <div data-cy="login-from">{from ? `${from.pathname}${from.search}` : ''}</div>;
};

const renderSettingsMenu = (props = {}, initialPath = '/') => {
  clearThemeCookie();
  return render(
    <MemoryRouter initialEntries={[initialPath]}>
      <ThemeProvider>
        <SettingsMenu {...props} />
      </ThemeProvider>
      <Routes>
        <Route path="*" element={<LocationProbe />} />
      </Routes>
      <FromProbe />
    </MemoryRouter>,
  );
};

const ScopeNavigator = ({ to }: { to: string }) => {
  const navigate = useNavigate();
  return (
    <button type="button" data-cy="go-remote" onClick={() => navigate(to)}>
      go
    </button>
  );
};

/** Renders inside a real provider, with a button that drives an in-app (SPA) navigation. */
const renderScopedSettingsMenu = (initialPath = '/', to = '/orders/order') => {
  clearThemeCookie();
  return render(
    <MemoryRouter initialEntries={[initialPath]}>
      <ServiceScopeProvider>
        <ThemeProvider>
          <SettingsMenu isAuthenticated />
        </ThemeProvider>
        <ScopeNavigator to={to} />
      </ServiceScopeProvider>
      <Routes>
        <Route path="*" element={<LocationProbe />} />
      </Routes>
    </MemoryRouter>,
  );
};

const clickSignOut = (container: HTMLElement) => {
  const logout = container.querySelector('[data-cy="logout"]');
  expect(logout).not.toBeNull();
  fireEvent.click(logout!);
};

describe('SettingsMenu', () => {
  beforeEach(() => {
    sessionStorage.clear();
    // A gateway-latched provider stamps `window.history.state`; clear it so a later cold-entry test
    // starts from a genuinely unstamped history entry.
    window.history.replaceState(null, '');
    TranslatorContext.setDefaultLocale('en');
    TranslatorContext.setLocale('en');
    TranslatorContext.registerTranslations('en', {
      'global.menu.theme.dark': 'Dark',
      'global.menu.theme.light': 'Light',
      'global.menu.theme.system': 'System',
      'global.menu.account.login': 'Sign in',
      'global.menu.account.logout': 'Sign out',
    });
    vi.stubGlobal(
      'matchMedia',
      vi.fn().mockImplementation((query: string) => ({
        matches: false,
        media: query,
        addEventListener: vi.fn(),
        removeEventListener: vi.fn(),
      })),
    );
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
    document.documentElement.removeAttribute('data-bs-theme');
    clearThemeCookie();
    sessionStorage.clear();
    window.history.replaceState(null, '');
  });

  it('renders the settings rail item', () => {
    const { container } = renderSettingsMenu();
    expect(container.querySelector('[data-cy="settingsMenu"]')).not.toBeNull();
  });

  it('renders three theme options with the active one marked', () => {
    const { container } = renderSettingsMenu();
    const dark = container.querySelector('[data-cy="theme-dark"]');
    const light = container.querySelector('[data-cy="theme-light"]');
    const system = container.querySelector('[data-cy="theme-system"]');
    expect(dark).not.toBeNull();
    expect(light).not.toBeNull();
    expect(system).not.toBeNull();
    expect(dark!.getAttribute('aria-pressed')).toBe('false');
    expect(light!.getAttribute('aria-pressed')).toBe('false');
    expect(system!.getAttribute('aria-pressed')).toBe('true'); // default theme is 'system'
    expect(dark!.getAttribute('title')).toBe('Dark');
    expect(light!.getAttribute('title')).toBe('Light');
    expect(system!.getAttribute('title')).toBe('System');
  });

  it('clicking the dark option applies the dark theme', () => {
    const { container } = renderSettingsMenu();
    fireEvent.click(container.querySelector('[data-cy="theme-dark"]')!);
    expect(document.documentElement.getAttribute('data-bs-theme')).toBe('dark');
    expect(container.querySelector('[data-cy="theme-dark"]')!.getAttribute('aria-pressed')).toBe('true');
  });

  it('clicking the light option applies the light theme', () => {
    const { container } = renderSettingsMenu();
    fireEvent.click(container.querySelector('[data-cy="theme-light"]')!);
    expect(document.documentElement.getAttribute('data-bs-theme')).toBe('light');
  });

  it('renders the sign out item when authenticated', () => {
    const { container } = renderSettingsMenu({ isAuthenticated: true });
    expect(container.querySelector('[data-cy="logout"]')).not.toBeNull();
  });

  it('does not render the sign out item when unauthenticated', () => {
    const { container } = renderSettingsMenu({ isAuthenticated: false });
    expect(container.querySelector('[data-cy="logout"]')).toBeNull();
  });

  it('renders the sign in item when unauthenticated', () => {
    const { container } = renderSettingsMenu({ isAuthenticated: false });
    expect(container.querySelector('[data-cy="login"]')).not.toBeNull();
    expect(container.querySelector('[data-cy="login"]')!.textContent).toContain('Sign in');
  });

  it('does not render the sign in item when authenticated', () => {
    const { container } = renderSettingsMenu({ isAuthenticated: true });
    expect(container.querySelector('[data-cy="login"]')).toBeNull();
  });

  it('navigates to sign in with the current page as post-login state when a guest clicks Sign in', () => {
    const { container } = renderSettingsMenu({ isAuthenticated: false }, '/payments/7?tab=offers');

    fireEvent.click(container.querySelector('[data-cy="login"]')!);

    expect(container.querySelector('[data-cy="pathname"]')!.textContent).toBe('/sign-in');
    expect(container.querySelector('[data-cy="login-from"]')!.textContent).toBe('/payments/7?tab=offers');
  });

  it('stores the exact route when signing out from /payments/7', () => {
    const { container } = renderSettingsMenu({ isAuthenticated: true }, '/payments/7');

    clickSignOut(container);

    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBe('/payments/7');
  });

  it('stores the exact route when signing out from /blog/post', () => {
    const { container } = renderSettingsMenu({ isAuthenticated: true }, '/blog/post');

    clickSignOut(container);

    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBe('/blog/post');
  });

  it('stores the exact route including the query string', () => {
    const { container } = renderSettingsMenu({ isAuthenticated: true }, '/admin/docs?service=orders');

    clickSignOut(container);

    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBe('/admin/docs?service=orders');
  });

  it('captures the origin route at click time, before the router moves to /logout', () => {
    const { container } = renderSettingsMenu({ isAuthenticated: true }, '/payments/7');

    clickSignOut(container);

    // The click still navigates to the logout route...
    expect(container.querySelector('[data-cy="pathname"]')!.textContent).toBe('/logout');
    // ...so the target must have been captured before that navigation, not read afterwards.
    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBe('/payments/7');
  });

  it('stores the gateway root when signing out from the landing page', () => {
    const { container } = renderSettingsMenu({ isAuthenticated: true }, '/');

    clickSignOut(container);

    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBe('/');
  });

  it('stores the gateway scope when a gateway-latched tab signs out from a remote URL', () => {
    const { container } = renderScopedSettingsMenu('/');

    fireEvent.click(container.querySelector('[data-cy="go-remote"]')!);
    expect(container.querySelector('[data-cy="pathname"]')!.textContent).toBe('/orders/order');

    clickSignOut(container);

    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBe('/orders/order');
    expect(sessionStorage.getItem(POST_LOGIN_SCOPE_KEY)).toBe('gateway');
  });

  it('stores the orders scope when signing out from a direct orders entry', () => {
    const { container } = renderScopedSettingsMenu('/orders/order');

    clickSignOut(container);

    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBe('/orders/order');
    expect(sessionStorage.getItem(POST_LOGIN_SCOPE_KEY)).toBe('orders');
  });

  it('keeps the query string in the target when signing out from the docs page', () => {
    const { container } = renderScopedSettingsMenu('/', '/admin/docs?service=orders');

    fireEvent.click(container.querySelector('[data-cy="go-remote"]')!);

    clickSignOut(container);

    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBe('/admin/docs?service=orders');
    expect(sessionStorage.getItem(POST_LOGIN_SCOPE_KEY)).toBe('gateway');
  });
});
