import { existsSync, readFileSync } from 'node:fs';
import path from 'node:path';

import React from 'react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { Provider } from 'react-redux';
import { ReducersMapObject, combineReducers, configureStore } from '@reduxjs/toolkit';
import { MemoryRouter } from 'react-router';
import { TranslatorContext } from 'react-jhipster';
import dayjs from 'dayjs';

import entitiesReducers from 'app/entities/reducers';
import sharedReducers from 'app/shared/reducers';
import { getAccount } from 'app/shared/reducers/authentication';
import type { IAppCard } from 'app/shared/model/app-card.model';

const { getMock } = vi.hoisted(() => ({ getMock: vi.fn() }));

vi.mock('axios', () => ({ default: { get: getMock } }));

vi.mock('react-infinite-scroll-component', () => ({
  default: ({
    children,
    next,
    hasMore,
    loader,
  }: {
    children: React.ReactNode;
    next: () => void;
    hasMore: boolean;
    loader: React.ReactNode;
  }) => (
    <div data-testid="infinite-scroll" data-has-more={hasMore ? 'true' : 'false'}>
      {children}
      {hasMore ? (
        <div>
          {loader}
          <button type="button" data-testid="load-more" onClick={() => next()}>
            load more
          </button>
        </div>
      ) : null}
    </div>
  ),
}));

import { Landing } from './landing';
import { LandingBar } from './landing-bar';

const translations = {
  'landing.title': 'Service catalog',
  'landing.subtitle': 'Every service your account can reach, in one place',
  'landing.bar.search': 'Search',
  'landing.bar.searchPlaceholder': 'Search by name, tag or developer',
  'landing.bar.allClassifications': 'All classifications',
  'landing.bar.addService': 'Add service',
  'landing.bar.empty': 'No service matches your filters',
  'landing.feed.loading': 'Loading services...',
  'landing.card.internal': 'Internal',
  'landing.card.external': 'External',
  'landing.card.open': 'Open service',
  'landing.card.setupTime': '{{ minutes }} min setup',
  'landing.card.addedOn': 'Added {{ date }}',
  'landing.card.tags': 'Tags',
  'landing.card.noTags': 'No tags',
  'landing.widget.title': 'My services',
  'landing.admin.title': 'Add a service',
};

const buildCard = (id: number, classification: string, internal: boolean): IAppCard => ({
  id,
  title: `Service ${id}`,
  classification,
  internal,
  targetUrl: internal ? `/service-${id}` : `https://example.com/service-${id}`,
  addedDate: dayjs('2026-01-01'),
  tags: 'alpha, beta',
  developerName: 'Ada',
});

const pageOne: IAppCard[] = Array.from({ length: 12 }, (_, index) =>
  buildCard(index + 1, index < 10 ? 'Productivity' : 'External', index % 2 === 0),
);
const pageTwo: IAppCard[] = Array.from({ length: 12 }, (_, index) => buildCard(index + 13, 'Productivity', index % 2 === 0));

const pages: Record<number, IAppCard[]> = { 0: pageOne, 1: pageTwo };

// R34: build the store from the production reducer maps, never from the shape a component happens to
// assume. The entities slice is injected by the router under the `gateway` namespace, so a hand-built
// root-level `appCard` key hides the crash the page hits on a cold load (deep link to `/`).
const createStore = (authorities: string[] = ['ROLE_USER']) => {
  const store = configureStore({
    reducer: combineReducers({
      ...sharedReducers,
      gateway: combineReducers(entitiesReducers as ReducersMapObject),
    }),
  });
  store.dispatch({ type: getAccount.fulfilled.type, payload: { data: { activated: true, authorities } } });
  return store;
};

const renderWithStore = (store: ReturnType<typeof createStore>) =>
  render(
    <Provider store={store}>
      <MemoryRouter>
        <Landing />
      </MemoryRouter>
    </Provider>,
  );

const renderLanding = (authorities: string[] = ['ROLE_USER']) => renderWithStore(createStore(authorities));

const cardCount = (container: HTMLElement) => container.querySelectorAll('[data-cy="appCard"]').length;

/** The settings drawer is portalled to `document.body`, so queries must not be scoped to the render container. */
const byCy = (selector: string): HTMLElement => {
  const node = document.querySelector(selector);
  if (!node) {
    throw new Error(`${selector} is not rendered`);
  }
  return node as HTMLElement;
};

// Every test here renders twelve full cards, which costs 1-4s per test even in isolation. Under the
// full suite's parallel load the 5s default budget is routinely exceeded by whichever test happens to
// run slowest, so the allowance is raised for the whole suite instead of one test at a time: the
// assertions are unchanged, only the wall-clock budget is.
describe('Landing', { timeout: 20_000 }, () => {
  beforeEach(() => {
    TranslatorContext.setDefaultLocale('en');
    TranslatorContext.setLocale('en');
    TranslatorContext.registerTranslations('en', translations);
    window.localStorage.clear();

    getMock.mockReset();
    // `useServiceStatus` chains `.then` on the axios result, so every branch must be a Promise.
    // The default status response is empty, keeping the existing fixtures (no `serviceKey`) unaffected.
    getMock.mockImplementation((url: string) => {
      if (url === 'api/gateway/service-status') {
        return Promise.resolve({ data: [] });
      }
      if (url.startsWith('api/app-cards')) {
        const page = Number(new URL(url, 'http://localhost').searchParams.get('page') ?? '0');
        return Promise.resolve({
          data: pages[page] ?? [],
          headers:
            page === 0
              ? { link: '<http://localhost/api/app-cards?page=1&size=12>; rel="next"', 'x-total-count': '24' }
              : { 'x-total-count': '24' },
        });
      }
      return Promise.reject(new Error(`unexpected url: ${url}`));
    });
  });

  it('builds the production store shape with the entities slice under the gateway namespace', () => {
    const store = createStore();

    // Tripwire: the entities reducer is injected under `gateway`, exactly like `app/entities/routes.tsx`.
    expect(store.getState().gateway.appCard).toBeDefined();
    expect((store.getState() as any).appCard).toBeUndefined();
  });

  it('renders the first page with the all-classifications sentinel applied', async () => {
    const { container } = renderLanding();

    await waitFor(() => expect(cardCount(container)).toBe(12));
    expect(container.querySelector('.landing')!.className).toContain('landing--compact');
    expect(screen.getByRole('button', { name: 'All classifications' }).getAttribute('aria-pressed')).toBe('true');
    expect(getMock).toHaveBeenCalledWith(expect.stringContaining('page=0'));
  });

  it('filters the loaded cards by classification when a chip is clicked', async () => {
    const { container } = renderLanding();
    await waitFor(() => expect(cardCount(container)).toBe(12));

    fireEvent.click(screen.getByRole('button', { name: 'External' }));

    await waitFor(() => expect(cardCount(container)).toBe(2));
    expect(screen.getByRole('button', { name: 'External' }).getAttribute('aria-pressed')).toBe('true');
  });

  it('loads the next page when the infinite scroll requests more', async () => {
    const { container } = renderLanding();
    await waitFor(() => expect(cardCount(container)).toBe(12));

    fireEvent.click(screen.getByTestId('load-more'));

    await waitFor(() => expect(cardCount(container)).toBe(24));
    expect(screen.getByTestId('infinite-scroll').getAttribute('data-has-more')).toBe('false');
    expect(screen.queryByTestId('load-more')).toBeNull();
    expect(screen.queryByText('Loading services...')).toBeNull();
  });

  it('hides the add-service action for a non admin user', async () => {
    const { container } = renderLanding(['ROLE_USER']);
    await waitFor(() => expect(cardCount(container)).toBe(12));

    expect(screen.queryByText('Add service')).toBeNull();
  });

  it('shows the add-service action for an admin user', async () => {
    const { container } = renderLanding(['ROLE_USER', 'ROLE_ADMIN']);
    await waitFor(() => expect(cardCount(container)).toBe(12));

    expect(screen.getByText('Add service')).toBeTruthy();
  });

  it('opens the admin dialog from the add-service action', async () => {
    const { container } = renderLanding(['ROLE_USER', 'ROLE_ADMIN']);
    await waitFor(() => expect(cardCount(container)).toBe(12));

    const addButton = container.querySelector('[data-cy="landingAddService"]') as HTMLElement;
    expect(addButton.getAttribute('aria-haspopup')).toBe('dialog');

    fireEvent.click(addButton);

    expect(await screen.findByRole('dialog', { name: 'Add a service' })).toBeTruthy();
  });

  it('applies the saved display settings to the feed and hides the classification', async () => {
    const { container } = renderLanding();
    await waitFor(() => expect(cardCount(container)).toBe(12));

    fireEvent.click(byCy('[data-cy="landingSettings"]'));
    fireEvent.click(byCy('[data-cy="landingSettingsHidden-External"]'));
    fireEvent.click(byCy('[data-cy="landingSettingsSave"]'));

    await waitFor(() => expect(cardCount(container)).toBe(10));
    expect(screen.queryByRole('button', { name: 'External' })).toBeNull();
    expect(document.querySelector('[data-cy="landingSettingsDrawer"]')).toBeNull();
    expect(JSON.parse(window.localStorage.getItem('portfolio-landing-settings') ?? '{}').hiddenClassifications).toEqual(['External']);
  });

  it('hides a classification the feed stores with stray whitespace', async () => {
    // The drawer persists a trimmed value, so a card whose classification arrives untrimmed must
    // still be matched and hidden; otherwise "hide External" silently leaves those cards visible.
    const padded = [buildCard(1, 'Productivity', true), buildCard(2, ' External ', false), buildCard(3, 'Productivity', false)];
    getMock.mockImplementation((url: string) => {
      if (url === 'api/gateway/service-status') {
        return Promise.resolve({ data: [] });
      }
      return Promise.resolve({ data: padded, headers: { 'x-total-count': '3' } });
    });

    const { container } = renderLanding();
    await waitFor(() => expect(cardCount(container)).toBe(3));

    fireEvent.click(byCy('[data-cy="landingSettings"]'));
    fireEvent.click(byCy('[data-cy="landingSettingsHidden-External"]'));
    fireEvent.click(byCy('[data-cy="landingSettingsSave"]'));

    await waitFor(() => expect(cardCount(container)).toBe(2));
    expect(screen.queryByRole('button', { name: 'External' })).toBeNull();
  });

  it('keeps the current settings when the drawer is cancelled', async () => {
    const { container } = renderLanding();
    await waitFor(() => expect(cardCount(container)).toBe(12));

    fireEvent.click(byCy('[data-cy="landingSettings"]'));
    fireEvent.click(byCy('[data-cy="landingSettingsHidden-External"]'));
    fireEvent.click(byCy('[data-cy="landingSettingsCancel"]'));

    await waitFor(() => expect(document.querySelector('[data-cy="landingSettingsDrawer"]')).toBeNull());
    expect(cardCount(container)).toBe(12);
    expect(window.localStorage.getItem('portfolio-landing-settings')).toBeNull();
  });

  it('restores a hidden classification from the drawer', async () => {
    const { container } = renderLanding();
    await waitFor(() => expect(cardCount(container)).toBe(12));

    fireEvent.click(byCy('[data-cy="landingSettings"]'));
    fireEvent.click(byCy('[data-cy="landingSettingsHidden-External"]'));
    fireEvent.click(byCy('[data-cy="landingSettingsSave"]'));

    await waitFor(() => expect(cardCount(container)).toBe(10));
    expect(screen.queryByRole('button', { name: 'External' })).toBeNull();

    // Reopening must list the hidden classification so the hide can be undone.
    fireEvent.click(byCy('[data-cy="landingSettings"]'));
    const hiddenCheckbox = byCy('[data-cy="landingSettingsHidden-External"]') as HTMLInputElement;
    expect(hiddenCheckbox.checked).toBe(true);

    fireEvent.click(hiddenCheckbox);
    fireEvent.click(byCy('[data-cy="landingSettingsSave"]'));

    await waitFor(() => expect(cardCount(container)).toBe(12));
    expect(screen.getByRole('button', { name: 'External' })).toBeTruthy();
    expect(JSON.parse(window.localStorage.getItem('portfolio-landing-settings') ?? '{}').hiddenClassifications).toEqual([]);
  });

  it('hides and restores the engagement footer from the show-engagement switch', async () => {
    const { container } = renderLanding();
    await waitFor(() => expect(cardCount(container)).toBe(12));

    const engagementFooters = () => container.querySelectorAll('[data-cy="appCard-engagement"]').length;
    expect(engagementFooters()).toBe(12);

    fireEvent.click(byCy('[data-cy="landingSettings"]'));
    fireEvent.click(byCy('[data-cy="landingSettingsShowEngagement"]'));
    fireEvent.click(byCy('[data-cy="landingSettingsSave"]'));

    await waitFor(() => expect(engagementFooters()).toBe(0));

    fireEvent.click(byCy('[data-cy="landingSettings"]'));
    fireEvent.click(byCy('[data-cy="landingSettingsShowEngagement"]'));
    fireEvent.click(byCy('[data-cy="landingSettingsSave"]'));

    await waitFor(() => expect(engagementFooters()).toBe(12));
  });

  it('keeps the active classification when saving only display settings', async () => {
    const { container } = renderLanding();
    await waitFor(() => expect(cardCount(container)).toBe(12));

    fireEvent.click(screen.getByRole('button', { name: 'External' }));
    await waitFor(() => expect(cardCount(container)).toBe(2));

    fireEvent.click(byCy('[data-cy="landingSettings"]'));
    fireEvent.click(byCy('[data-cy="landingSettingsDensity-comfortable"]'));
    fireEvent.click(byCy('[data-cy="landingSettingsSave"]'));

    await waitFor(() => expect(document.querySelector('[data-cy="landingSettingsDrawer"]')).toBeNull());
    expect(cardCount(container)).toBe(2);
    expect(screen.getByRole('button', { name: 'External' }).getAttribute('aria-pressed')).toBe('true');
    // The radio only reaches the page through draft → save → `landing--${density}`; assert the stamp.
    expect(container.querySelector('.landing')!.className).toContain('landing--comfortable');
  });

  it('keeps the feed paginating when the active classification matches nothing yet', async () => {
    const firstPage = [buildCard(1, 'Productivity', true), buildCard(2, 'Productivity', false), buildCard(3, 'Moderation ', true)];
    const secondPage = [buildCard(4, 'Moderation', true), buildCard(5, 'Moderation', false)];
    getMock.mockImplementation((url: string) => {
      if (url === 'api/gateway/service-status') {
        return Promise.resolve({ data: [] });
      }
      const page = Number(new URL(url, 'http://localhost').searchParams.get('page') ?? '0');
      const data = page === 0 ? firstPage : page === 1 ? secondPage : [];
      return Promise.resolve({
        data,
        headers:
          page === 0
            ? { link: '<http://localhost/api/app-cards?page=1&size=12>; rel="next"', 'x-total-count': '5' }
            : { 'x-total-count': '5' },
      });
    });

    const { container } = renderLanding();
    await waitFor(() => expect(cardCount(container)).toBe(3));

    // The chip is trimmed from `Moderation `, so no loaded card matches it yet.
    fireEvent.click(screen.getByRole('button', { name: 'Moderation' }));

    await waitFor(() => expect(cardCount(container)).toBe(0));
    expect(screen.getByText('No service matches your filters')).toBeTruthy();
    expect(screen.getByTestId('load-more')).toBeTruthy();

    fireEvent.click(screen.getByTestId('load-more'));

    await waitFor(() => expect(getMock).toHaveBeenCalledWith(expect.stringContaining('page=1')));
    await waitFor(() => expect(cardCount(container)).toBe(2));
  });

  it('resets the shared feed on remount so stale pages never lead the list', async () => {
    const firstPage = [1, 2, 3].map(index => ({ ...buildCard(index, 'Productivity', true), title: `first-${index}` }));
    const secondPage = [21, 22, 23].map(index => ({ ...buildCard(index, 'Productivity', true), title: `second-${index}` }));
    getMock.mockImplementation((url: string) => {
      if (url === 'api/gateway/service-status') {
        return Promise.resolve({ data: [] });
      }
      const page = Number(new URL(url, 'http://localhost').searchParams.get('page') ?? '0');
      return Promise.resolve({
        data: page === 0 ? firstPage : page === 1 ? secondPage : [],
        headers:
          page === 0
            ? { link: '<http://localhost/api/app-cards?page=1&size=12>; rel="next"', 'x-total-count': '6' }
            : { 'x-total-count': '6' },
      });
    });

    const store = createStore();
    const first = renderWithStore(store);
    await waitFor(() => expect(cardCount(first.container)).toBe(3));

    fireEvent.click(screen.getByTestId('load-more'));
    await waitFor(() => expect(cardCount(first.container)).toBe(6));

    first.unmount();

    const second = renderWithStore(store);
    await waitFor(() => expect(cardCount(second.container)).toBe(3));

    const renderedTitles = [...second.container.querySelectorAll('[data-cy="appCard"]')].map(node => node.textContent ?? '');
    expect(renderedTitles[0]).toContain('first-1');
    expect(second.container.textContent).not.toContain('second-');
  });

  it('applies DOWN, NOT_RUNNING, and no status to the matching cards', async () => {
    getMock.mockImplementation((url: string) => {
      if (url === 'api/gateway/service-status') {
        return Promise.resolve({ data: [{ serviceId: 'blog', status: 'DOWN' }] });
      }
      if (url.startsWith('api/app-cards')) {
        return Promise.resolve({
          data: [
            { ...buildCard(1, 'Productivity', true), title: 'Blog', serviceKey: 'blog' },
            { ...buildCard(2, 'Productivity', true), title: 'Store', serviceKey: 'store' },
            { ...buildCard(3, 'Partners', false), title: 'External catalog' },
          ],
          headers: { 'x-total-count': '3' },
        });
      }
      return Promise.reject(new Error(`unexpected url: ${url}`));
    });

    renderLanding();

    const blog = (await screen.findByText('Blog')).closest('article')!;
    const store = (await screen.findByText('Store')).closest('article')!;
    const external = (await screen.findByText('External catalog')).closest('article')!;

    // This suite has no jest-dom matchers, so assert on the class list like `app-card.spec.tsx` does.
    expect(blog.classList.contains('app-card--down')).toBe(true);
    expect(store.classList.contains('app-card--not-running')).toBe(true);
    expect(external.classList.contains('app-card--down')).toBe(false);
    expect(external.classList.contains('app-card--not-running')).toBe(false);
    expect(external.querySelector('[data-cy="appCard-status"]')).toBeNull();
  });

  it('orders running cards before down, not running, and unknown, newest first', async () => {
    getMock.mockImplementation((url: string) => {
      if (url === 'api/gateway/service-status') {
        return Promise.resolve({
          data: [
            { serviceId: 'blog', status: 'UP' },
            { serviceId: 'store', status: 'DOWN' },
            { serviceId: 'orders', status: 'UP' },
          ],
        });
      }
      if (url.startsWith('api/app-cards')) {
        return Promise.resolve({
          data: [
            { ...buildCard(1, 'Productivity', true), title: 'Silent', serviceKey: null, addedDate: dayjs('2026-03-01') },
            { ...buildCard(2, 'Productivity', true), title: 'Down service', serviceKey: 'store', addedDate: dayjs('2026-02-01') },
            { ...buildCard(3, 'Productivity', true), title: 'Running service', serviceKey: 'blog', addedDate: dayjs('2026-01-01') },
            { ...buildCard(4, 'Productivity', true), title: 'Stopped service', serviceKey: 'payments', addedDate: dayjs('2026-04-01') },
            { ...buildCard(5, 'Productivity', true), title: 'Finance service', serviceKey: 'orders', addedDate: dayjs('2026-05-01') },
          ],
          headers: { 'x-total-count': '5' },
        });
      }
      return Promise.reject(new Error(`unexpected url: ${url}`));
    });

    const { container } = renderLanding();

    await waitFor(() => {
      const titles = [...container.querySelectorAll('[data-cy="appCard"]')].map(node => node.querySelector('h3')?.textContent ?? '');
      expect(titles).toEqual(['Finance service', 'Running service', 'Down service', 'Stopped service', 'Silent']);
    });
  });

  it('wraps the title and the filter bar in one topbar element', () => {
    const { container } = renderLanding();
    const topbar = container.querySelector('.landing-topbar');

    expect(topbar).not.toBeNull();
    expect(topbar!.querySelector('.landing-header')).not.toBeNull();
    expect(topbar!.querySelector('[data-cy="landingBar"]')).not.toBeNull();
  });

  it('groups the toolbar actions in their own element', () => {
    const { container } = renderLanding();
    const actions = container.querySelector('.landing-bar-actions');

    expect(actions).not.toBeNull();
    expect(actions!.querySelector('[data-cy="landingSettings"]')).not.toBeNull();
  });

  it('renders the action group even when the widgets button is not offered', () => {
    // `landing.tsx` always supplies `onCustomizeWidgets`, so the wrapper's single-child case has to
    // be pinned on `LandingBar` directly rather than through `renderLanding()`, which can never omit it.
    const { container } = render(
      <LandingBar classifications={[]} active="" onSelect={() => {}} isAdmin={false} onAddApp={() => {}} onOpenSettings={() => {}} />,
    );
    const actions = container.querySelector('.landing-bar-actions');

    expect(actions).not.toBeNull();
    expect(actions?.querySelector('[data-cy="landingCustomizeWidgets"]')).toBeNull();
    expect(actions?.querySelector('[data-cy="landingSettings"]')).not.toBeNull();
  });

  it('keeps the admin add-service action inside the action group', () => {
    const { container } = render(
      <LandingBar
        classifications={[]}
        active=""
        onSelect={() => {}}
        isAdmin
        onAddApp={() => {}}
        onOpenSettings={() => {}}
        onCustomizeWidgets={() => {}}
      />,
    );
    const actions = container.querySelector('.landing-bar-actions');

    expect(actions?.querySelector('[data-cy="landingAddService"]')).not.toBeNull();
    expect(actions?.querySelectorAll('button').length).toBe(3);
  });
});

describe('landing density styles', () => {
  // jsdom never applies SCSS, so the source is read directly. The candidate list keeps the spec
  // working whether Vitest is launched from the app (workspace scripts) or from the repo root.
  const candidates = [
    'app/modules/landing/landing.scss',
    'src/main/webapp/app/modules/landing/landing.scss',
    'gateway/src/main/webapp/app/modules/landing/landing.scss',
  ];
  const landingStyles = (() => {
    const filePath = candidates.map(candidate => path.resolve(process.cwd(), candidate)).find(existsSync);
    if (!filePath) {
      throw new Error(`landing.scss not found from ${process.cwd()}`);
    }
    return readFileSync(filePath, 'utf8');
  })();

  // `landing.tsx` stamps `landing landing--<density>` on a SINGLE <section>, so the compact gutter
  // override has to be self-referential. Nested as a bare `.landing--compact`, the rule compiles to
  // `.landing .landing--compact .landing-grid` — a descendant that never exists — so choosing Compact
  // silently keeps the comfortable gutter.
  it('scopes the compact gutter rule to the element that also carries .landing', () => {
    const rule = landingStyles.match(/[^\n{}]*\.landing--compact[^\n{}]*\.landing-grid[^\n{}]*\{/);

    expect(rule).not.toBeNull();
    const selector = rule?.[0].trim() ?? '';
    expect(['&.landing--compact', '.landing.landing--compact'].some(form => selector.startsWith(form))).toBe(true);
  });

  it('sets the compact gutter to 1rem on both axes and drops the old 0.5rem', () => {
    expect(landingStyles).toMatch(
      /\.landing--compact[^\n{}]*\.landing-grid[^\n{}]*\{[^}]*--bs-gutter-x:\s*1rem;[^}]*--bs-gutter-y:\s*1rem;/,
    );
    expect(landingStyles).not.toMatch(/--bs-gutter-y:\s*0\.5rem/);
  });

  // react-infinite-scroll-component adds `.infinite-scroll-component__outerdiv` around the feed; the
  // two-space indentation pins the rule one level deep, i.e. directly under `.landing`, so it cannot
  // leak into any other feed that uses the same library.
  it('gives the landing feed wrapper a 1rem top margin', () => {
    expect(landingStyles).toMatch(/^ {2}\.infinite-scroll-component__outerdiv \{\n[^}]*margin-top: 1rem;/m);
  });
});
