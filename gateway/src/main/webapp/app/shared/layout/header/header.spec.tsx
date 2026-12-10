import { beforeEach, describe, expect, it, vi } from 'vitest';
import React from 'react';
import { Link, MemoryRouter, useLocation } from 'react-router';

import { fireEvent, render, screen } from '@testing-library/react';
import { Provider } from 'react-redux';

import { loadRemote } from '@module-federation/runtime';

import initStore from 'app/config/store';
import { ThemeProvider } from 'app/shared/theme/theme';

import Header from './header';

vi.mock('@module-federation/runtime', () => ({
  loadRemote: vi.fn(() => Promise.reject(new Error('Test only'))),
  init: vi.fn(),
}));

// The gateway's own entities menu is a local module; label it like the remotes so the navigation test
// can assert that the gateway scope keeps every service menu rendered.
vi.mock('app/entities/menu', () => ({
  default: () => <Link to="/app-card">gateway-entities</Link>,
}));

const LocationProbe = () => {
  const { pathname } = useLocation();
  return <span data-testid="location">{pathname}</span>;
};

/**
 * Declared before the general Header suite on purpose: React.lazy caches a rejected remote import for
 * the lifetime of the module, so the gateway-scope navigation test must resolve the remotes before any
 * test renders them with the rejecting default mock.
 */
describe('Header entities navigation scope', () => {
  const devProps = {
    isAuthenticated: true,
    isAdmin: true,
    currentLocale: 'en',
    ribbonEnv: 'dev',
    isInProduction: false,
    isOpenAPIEnabled: true,
  };

  const renderHeader = (initialPath = '/') =>
    render(
      <Provider store={initStore()}>
        <MemoryRouter initialEntries={[initialPath]}>
          <ThemeProvider>
            <Header {...devProps} />
            <LocationProbe />
          </ThemeProvider>
        </MemoryRouter>
      </Provider>,
    );

  const resolveRemotes = () =>
    vi.mocked(loadRemote).mockImplementation((request: string) =>
      Promise.resolve({
        default: () => <Link to={`/${request.split('/')[0]}/post`}>{`${request.split('/')[0]}-entities`}</Link>,
      }),
    );

  const adminMenuHrefs = (container: HTMLElement) =>
    Array.from(container.querySelectorAll('#admin-menu a')).map(link => link.getAttribute('href'));

  it('keeps every entities menu rendered after navigating to a remote entity from the gateway menu', async () => {
    resolveRemotes();

    renderHeader();

    const blogLink = await screen.findByText('blog-entities', undefined, { timeout: 3000 });
    await screen.findByText('store-entities', undefined, { timeout: 3000 });
    await screen.findByText('orders-entities', undefined, { timeout: 3000 });
    await screen.findByText('payments-entities', undefined, { timeout: 3000 });
    expect(screen.getByText('gateway-entities')).not.toBeNull();

    fireEvent.click(blogLink);

    expect(screen.getByTestId('location').textContent).toBe('/blog/post');
    await screen.findByText('gateway-entities', undefined, { timeout: 3000 });
    await screen.findByText('store-entities', undefined, { timeout: 3000 });
    await screen.findByText('orders-entities', undefined, { timeout: 3000 });
    await screen.findByText('payments-entities', undefined, { timeout: 3000 });
    expect(screen.getByText('blog-entities')).not.toBeNull();
  });

  it('keeps the full gateway administration menu after navigating to a remote entity from the gateway menu', async () => {
    resolveRemotes();

    const { container } = renderHeader();

    const blogLink = await screen.findByText('blog-entities', undefined, { timeout: 3000 });
    fireEvent.click(blogLink);
    expect(screen.getByTestId('location').textContent).toBe('/blog/post');

    const adminMenu = container.querySelector('#admin-menu');
    expect(adminMenu).not.toBeNull();
    const hrefs = adminMenuHrefs(container);
    expect(hrefs).toContain('/admin/metrics');
    expect(hrefs).toContain('/admin/logs');
    // Gateway context keeps the API docs link unscoped; no service param.
    expect(hrefs).toContain('/admin/docs');
    expect(hrefs.some(href => href?.startsWith('/admin/docs?service='))).toBe(false);
  });

  it('shows only the API item when a service route is loaded directly', () => {
    resolveRemotes();

    const { container } = renderHeader('/blog');

    const adminMenu = container.querySelector('#admin-menu');
    expect(adminMenu).not.toBeNull();
    const hrefs = adminMenuHrefs(container);
    expect(hrefs).not.toContain('/admin/metrics');
    expect(hrefs).not.toContain('/admin/logs');
    expect(hrefs).toContain('/admin/docs?service=blog');
  });
});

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
    // Find EntitiesMenu component
    expect(html).toContain('entity-menu');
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
