import { beforeEach, describe, expect, it, vi } from 'vitest';
import React from 'react';
import { MemoryRouter } from 'react-router';

import { render } from '@testing-library/react';
import { Provider } from 'react-redux';

import initStore from 'app/config/store';
import { ThemeProvider } from 'app/shared/theme/theme';

import Header from './header';

vi.mock('@module-federation/runtime', () => ({
  loadRemote: vi.fn(() => Promise.reject(new Error('Test only'))),
  init: vi.fn(),
}));

describe('Header', () => {
  let mountedWrapper;
  let mountedContainer;
  const devProps = {
    isAuthenticated: true,
    isAdmin: true,
    currentLocale: 'en',
    ribbonEnv: 'dev',
    isInProduction: false,
    isOpenAPIEnabled: true,
  };
  const prodProps = {
    ...devProps,
    ribbonEnv: 'prod',
    isInProduction: true,
    isOpenAPIEnabled: false,
  };
  const userProps = {
    ...prodProps,
    isAdmin: false,
  };
  const guestProps = {
    ...prodProps,
    isAdmin: false,
    isAuthenticated: false,
  };

  const wrapper = (props = devProps) => {
    if (!mountedWrapper) {
      const store = initStore();
      const { container } = render(
        <Provider store={store}>
          <MemoryRouter>
            <ThemeProvider>
              <Header {...props} />
            </ThemeProvider>
          </MemoryRouter>
        </Provider>,
      );
      mountedWrapper = container.innerHTML;
      mountedContainer = container;
    }
    return mountedWrapper;
  };

  beforeEach(() => {
    mountedWrapper = undefined;
    mountedContainer = undefined;
  });

  it('should render a Header component in dev profile with LoadingBar, Navbar, Nav and dev ribbon', () => {
    const html = wrapper();

    // Find Navbar component
    expect(html).toContain('navbar');
    // Vertical icon rail
    expect(html).toContain('jh-sidebar');
    // Find AdminMenu component
    expect(html).toContain('admin-menu');
    // Find EntitiesMenu component
    expect(html).toContain('entity-menu');
    // Find SettingsMenu component
    expect(html).toContain('settings-menu');
    // Brand title and version badge are not rendered in the rail
    expect(html).not.toContain('brand-title');
    expect(html).not.toContain('navbar-version');
    // Ribbon
    expect(html).toContain('ribbon');
  });

  it('should render a Header component in prod profile with LoadingBar, Navbar, Nav', () => {
    const html = wrapper(prodProps);

    // Find Navbar component
    expect(html).toContain('navbar');
    // Find AdminMenu component
    expect(html).toContain('admin-menu');
    // Find EntitiesMenu component
    expect(html).toContain('entity-menu');
    // Find SettingsMenu component
    expect(html).toContain('settings-menu');
    // No Ribbon
    expect(html).not.toContain('ribbon');
  });

  it('should render a Header component in prod profile with logged-in User', () => {
    const html = wrapper(userProps);

    // Find Navbar component
    expect(html).toContain('navbar');
    // Not find AdminMenu component
    expect(html).not.toContain('admin-menu');
    // Not find EntitiesMenu component (admin only)
    expect(html).not.toContain('entity-menu');
    // Find SettingsMenu component
    expect(html).toContain('settings-menu');
  });

  it('should render a Header component in prod profile with no logged-in User', () => {
    const html = wrapper(guestProps);

    // Find Navbar component
    expect(html).toContain('navbar');
    // Not find AdminMenu component
    expect(html).not.toContain('admin-menu');
    // Not find EntitiesMenu component
    expect(html).not.toContain('entity-menu');
    // Find AccountMenu component (sign in only for guests)
    expect(html).toContain('account-menu');
    // Find SettingsMenu component
    expect(html).toContain('settings-menu');
  });

  it('navbar has no hardcoded data-bs-theme', () => {
    wrapper();

    expect(mountedContainer.querySelector('nav[data-cy="navbar"]').getAttribute('data-bs-theme')).toBeNull();
  });
});
