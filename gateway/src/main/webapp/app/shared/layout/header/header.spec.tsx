import { beforeEach, describe, expect, it, vi } from 'vitest';
import React from 'react';
import { Link, MemoryRouter, useLocation } from 'react-router';

import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { Provider } from 'react-redux';
import { TranslatorContext } from 'react-jhipster';

import { loadRemote } from '@module-federation/runtime';

import initStore from 'app/config/store';
import { ServiceScopeProvider } from 'app/shared/layout/service-scope';
import { ThemeProvider } from 'app/shared/theme/theme';

import globalI18n from '../../../../i18n/en/global.json';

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
  const { pathname, search } = useLocation();
  return <span data-testid="location">{`${pathname}${search}`}</span>;
};

// The Home rail link carries only an icon (and is the first rail link), so read its target from href.
const homeHref = (container: HTMLElement) => container.querySelector('a.jh-rail-link')?.getAttribute('href');
// The brand logo is icon-only too, so read its target from href as well.
const brandHref = (container: HTMLElement) => container.querySelector('a.jh-rail-brand')?.getAttribute('href');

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

  beforeEach(() => {
    TranslatorContext.registerTranslations('en', globalI18n);
    window.history.replaceState(null, '');
  });

  const renderHeader = (initialPath = '/', extra?: React.ReactNode) =>
    render(
      <Provider store={initStore()}>
        <MemoryRouter initialEntries={[initialPath]}>
          <ServiceScopeProvider>
            <ThemeProvider>
              <Header {...devProps} />
              <LocationProbe />
              {extra}
            </ThemeProvider>
          </ServiceScopeProvider>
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

    const { container } = renderHeader();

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
    // Gateway context was kept by the entities flyout, so Home still targets the gateway landing page.
    expect(homeHref(container)).toBe('/');
  });

  it('keeps gateway branding after an app-card style navigation into a remote route', async () => {
    resolveRemotes();

    const { container } = renderHeader('/', <Link to="/payments/payment">payment-card</Link>);

    fireEvent.click(screen.getByText('payment-card'));
    expect(screen.getByTestId('location').textContent).toBe('/payments/payment');

    // The tab booted at the gateway, so every branding surface stays on the gateway regardless of which
    // link navigated: Home, brand target/tooltip, the administration menu and the entities menus.
    expect(homeHref(container)).toBe('/');
    expect(brandHref(container)).toBe('/');

    fireEvent.mouseOver(container.querySelector('a.jh-rail-brand'));
    await waitFor(() => {
      expect(screen.queryAllByRole('tooltip').map(tooltip => tooltip.textContent)).toContain('Gateway');
    });

    await screen.findByText('gateway-entities', undefined, { timeout: 3000 });
    await screen.findByText('blog-entities', undefined, { timeout: 3000 });
    await screen.findByText('payments-entities', undefined, { timeout: 3000 });

    const hrefs = adminMenuHrefs(container);
    expect(hrefs).toContain('/admin/metrics');
    expect(hrefs).toContain('/admin/logs');
    expect(hrefs).toContain('/admin/docs');
    expect(hrefs.some(href => href?.startsWith('/admin/docs?service='))).toBe(false);
  });

  it('targets the service landing page from a nested service route', () => {
    resolveRemotes();

    const { container } = renderHeader('/blog/post');

    expect(homeHref(container)).toBe('/blog');
  });

  it('targets the service landing page when a service route is loaded directly', () => {
    resolveRemotes();

    const { container } = renderHeader('/payments');

    expect(homeHref(container)).toBe('/payments');
    expect(homeHref(container)).not.toBe('/');
  });

  it('targets the gateway root from the brand logo on a gateway route', () => {
    resolveRemotes();

    const { container } = renderHeader('/');

    expect(brandHref(container)).toBe('/');
  });

  it('targets the service landing page from the brand logo when a service route is loaded directly', () => {
    resolveRemotes();

    const { container } = renderHeader('/payments');

    expect(brandHref(container)).toBe('/payments');
    expect(brandHref(container)).not.toBe('/');
  });

  it('targets the service landing page from the brand logo on a nested service route', () => {
    resolveRemotes();

    const { container } = renderHeader('/blog/post');

    expect(brandHref(container)).toBe('/blog');
  });

  it('keeps the gateway brand target after navigating to a remote entity from the gateway menu', async () => {
    resolveRemotes();

    const { container } = renderHeader();

    const blogLink = await screen.findByText('blog-entities', undefined, { timeout: 3000 });
    fireEvent.click(blogLink);
    expect(screen.getByTestId('location').textContent).toBe('/blog/post');

    // Gateway context was kept by the entities flyout, so the brand still targets the gateway root.
    expect(brandHref(container)).toBe('/');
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

  it('keeps the remote scope when the API docs page is loaded directly', async () => {
    resolveRemotes();

    const { container } = renderHeader('/admin/docs?service=blog');

    const hrefs = adminMenuHrefs(container);
    expect(hrefs).toContain('/admin/docs?service=blog');
    expect(hrefs).not.toContain('/admin/metrics');
    expect(hrefs).not.toContain('/admin/logs');
    // No unscoped docs link: the service lives in the query string, not in the pathname.
    expect(hrefs).not.toContain('/admin/docs');
    expect(homeHref(container)).toBe('/blog');
    expect(brandHref(container)).toBe('/blog');

    await screen.findByText('blog-entities', undefined, { timeout: 3000 });
    expect(screen.queryByText('gateway-entities')).toBeNull();
  });

  it('keeps the blog scope after clicking the API docs link from a service route', async () => {
    resolveRemotes();

    const { container } = renderHeader('/blog');

    const apiLink = container.querySelector('a[href="/admin/docs?service=blog"]');
    expect(apiLink).not.toBeNull();
    fireEvent.click(apiLink);

    expect(screen.getByTestId('location').textContent).toBe('/admin/docs?service=blog');

    const hrefs = adminMenuHrefs(container);
    expect(hrefs).toContain('/admin/docs?service=blog');
    expect(hrefs).not.toContain('/admin/metrics');
    expect(hrefs).not.toContain('/admin/logs');
    expect(hrefs).not.toContain('/admin/docs');
    expect(homeHref(container)).toBe('/blog');
    expect(brandHref(container)).toBe('/blog');

    await screen.findByText('blog-entities', undefined, { timeout: 3000 });
    expect(screen.queryByText('gateway-entities')).toBeNull();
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

  const wrapper = (props = devProps, initialPath = '/') => {
    if (!mountedWrapper) {
      const store = initStore();
      const { container } = render(
        <Provider store={store}>
          <MemoryRouter initialEntries={[initialPath]}>
            <ServiceScopeProvider>
              <ThemeProvider>
                <Header {...props} />
              </ThemeProvider>
            </ServiceScopeProvider>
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
    window.history.replaceState(null, '');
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
    // Not find AccountMenu component: guests sign in from inside SettingsMenu
    expect(html).not.toContain('account-menu');
    expect(html).not.toContain('accountMenu');
    // Find SettingsMenu component
    expect(html).toContain('settings-menu');
  });

  it('navbar has no hardcoded data-bs-theme', () => {
    wrapper();

    expect(mountedContainer.querySelector('nav[data-cy="navbar"]').getAttribute('data-bs-theme')).toBeNull();
  });

  it('targets the gateway root from Home on a gateway route', () => {
    wrapper(devProps, '/');

    expect(homeHref(mountedContainer)).toBe('/');
  });

  it('targets the gateway root from the brand logo on a gateway route', () => {
    wrapper(devProps, '/');

    expect(brandHref(mountedContainer)).toBe('/');
  });

  it('targets the service landing page from Home when a service route is loaded with the default (rejecting) remotes', () => {
    wrapper(devProps, '/payments');

    expect(homeHref(mountedContainer)).toBe('/payments');
    expect(homeHref(mountedContainer)).not.toBe('/');
  });
});

describe('global i18n service names', () => {
  it('names every microfrontend service used by the brand tooltip', () => {
    expect(globalI18n.global.service).toEqual({
      gateway: 'Gateway',
      blog: 'Blog',
      store: 'Store',
      orders: 'Orders',
      payments: 'Payments',
      mfg: 'MFG',
    });
  });
});

/**
 * Every microfrontend registers its whole i18n bundle on load and react-jhipster merges the bundles with
 * lodash/merge, so the last one registered wins. `global.title` is defined by all five apps, so the brand
 * tooltip must read the collision-proof `global.service.*` namespace instead.
 */
describe('brand tooltip title', () => {
  const props = {
    isAuthenticated: true,
    isAdmin: true,
    currentLocale: 'en',
    ribbonEnv: 'dev',
    isInProduction: false,
    isOpenAPIEnabled: true,
  };

  const renderHeader = (initialPath: string) =>
    render(
      <Provider store={initStore()}>
        <MemoryRouter initialEntries={[initialPath]}>
          <ServiceScopeProvider>
            <ThemeProvider>
              <Header {...props} />
            </ThemeProvider>
          </ServiceScopeProvider>
        </MemoryRouter>
      </Provider>,
    );

  beforeEach(() => {
    window.history.replaceState(null, '');
  });

  // Simulates a microfrontend registering its own bundle last, after the gateway bundle.
  const registerForeignBundle = (title: string) => {
    TranslatorContext.registerTranslations('en', globalI18n);
    TranslatorContext.registerTranslations('en', { global: { title } });
  };

  const brandTooltip = async (container: HTMLElement) => {
    fireEvent.mouseOver(container.querySelector('a.jh-rail-brand'));
    return screen.findByRole('tooltip');
  };

  it('keeps the gateway name on a gateway route when a microfrontend registers its bundle last', async () => {
    registerForeignBundle('Payments');

    const { container } = renderHeader('/');

    expect((await brandTooltip(container)).textContent).toBe('Gateway');
  });

  it('keeps the service name on a service route when a microfrontend registers its bundle last', async () => {
    registerForeignBundle('Store');

    const { container } = renderHeader('/payments');

    expect((await brandTooltip(container)).textContent).toBe('Payments');
  });
});
