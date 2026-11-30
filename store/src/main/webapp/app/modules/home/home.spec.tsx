import { beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import React from 'react';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { Provider } from 'react-redux';
import { Middleware, UnknownAction, combineReducers, configureStore } from '@reduxjs/toolkit';
import { MemoryRouter } from 'react-router';
import { TranslatorContext } from 'react-jhipster';

import productReducer from 'app/entities/store/product/product.reducer';
import { IProduct } from 'app/shared/model/store/product.model';

import { Home } from './home';
import EntityCard from './entity-card';
import EntityFeed from './entity-feed';

const { getMock } = vi.hoisted(() => ({ getMock: vi.fn() }));

vi.mock('axios', () => ({ default: { get: getMock, isAxiosError: () => false } }));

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

const translations = {
  'home.title': 'Reactive Store',
  'home.subtitle': 'Products from the store service',
  'home.intro': 'Browse the product catalog — more loads as you scroll.',
  'home.logged.message': 'You are signed in as {{username}}.',
  'home.login.prompt': 'Sign in to browse products.',
  'home.sections.products': 'Products',
  'home.card.price': 'Price: {{price}}',
  'home.feed.loading': 'Loading more...',
  'home.feed.empty': 'No products yet.',
  'home.feed.end': "You've reached the end.",
};

const renderCard = (props: React.ComponentProps<typeof EntityCard>) =>
  render(
    <MemoryRouter>
      <EntityCard {...props} />
    </MemoryRouter>,
  );

const buildProduct = (id: number, overrides: Partial<IProduct> = {}): IProduct => ({
  id: String(id),
  title: `Product ${id}`,
  price: 10 + id,
  image: null,
  imageContentType: null,
  ...overrides,
});

interface StoreOptions {
  isAuthenticated?: boolean;
  login?: string;
}

const createStore = ({ isAuthenticated = true, login = 'user' }: StoreOptions = {}) => {
  const actions: UnknownAction[] = [];
  const recordActions: Middleware = () => next => action => {
    actions.push(action as UnknownAction);
    return next(action);
  };

  const store = configureStore({
    reducer: combineReducers({
      authentication: () => ({ isAuthenticated, account: isAuthenticated ? { login } : {}, loading: false }),
      store: combineReducers({ product: productReducer }),
    }),
    middleware: getDefaultMiddleware => getDefaultMiddleware({ serializableCheck: false }).concat(recordActions),
  });

  return { store, actions };
};

const renderHome = (store: ReturnType<typeof createStore>['store']) =>
  render(
    <Provider store={store}>
      <MemoryRouter>
        <Home />
      </MemoryRouter>
    </Provider>,
  );

const setScrollY = (value: number) => {
  Object.defineProperty(window, 'scrollY', { value, configurable: true });
};

const pageOf = (url: string) => Number(new URL(url, 'http://localhost').searchParams.get('page') ?? '0');

const productResponse = (data: IProduct[], totalItems: string | number) => ({
  data,
  headers: { 'x-total-count': String(totalItems) },
});

const actionRequests = (actions: UnknownAction[], type: string) =>
  actions.filter(action => typeof action.type === 'string' && (action.type as string).includes(type));

describe('store entity card/feed', () => {
  beforeAll(() => {
    TranslatorContext.registerTranslations('en', translations);
    TranslatorContext.setLocale('en');
  });

  it('renders product card with price meta and placeholder when no image', () => {
    const { container } = renderCard({ title: 'Widget', href: '/store/product/1', meta: 'Price: 12.00', accent: 'success' });
    const link = screen.getByRole('link', { name: /Widget/i });
    expect(link.getAttribute('href')).toBe('/store/product/1');
    expect(screen.getByText('Price: 12.00')).toBeTruthy();
    expect(container.querySelector('.entity-card-image')).toBeNull();
    expect(container.querySelector('.entity-card-image-placeholder')?.getAttribute('aria-hidden')).toBe('true');
  });

  it('renders a decorative thumbnail when an image source is provided', () => {
    const { container } = renderCard({ title: 'Widget', href: '/store/product/1', imageSrc: '/content/widget.png', imageAlt: 'Widget' });
    const image = container.querySelector('.entity-card-image') as HTMLImageElement;
    expect(image).toBeTruthy();
    expect(image.getAttribute('src')).toBe('/content/widget.png');
    // Thumbnails sit next to the card title, so they stay decorative for screen readers.
    expect(image.getAttribute('alt')).toBe('');
    expect(container.querySelector('.entity-card-image-placeholder')).toBeNull();
  });

  it('exposes exactly one focus target and no nested interactive controls', () => {
    const { container } = renderCard({ title: 'Widget', href: '/store/product/1', meta: 'Price: 12.00', imageSrc: '/content/widget.png' });
    expect(screen.getAllByRole('link')).toHaveLength(1);
    expect(container.querySelectorAll('button, input, select, textarea')).toHaveLength(0);
  });

  it('omits the meta line when not provided', () => {
    const { container } = renderCard({ title: 'Bare Product', href: '/store/product/2' });
    expect(container.querySelector('.entity-card-meta')).toBeNull();
  });

  it('applies the accent modifier, defaulting to success', () => {
    const { container: defaultCard } = renderCard({ title: 'Default', href: '/store/product/3' });
    const { container: primaryCard } = renderCard({ title: 'Primary', href: '/store/product/4', accent: 'primary' });
    expect(defaultCard.querySelector('.entity-card').classList.contains('entity-card--success')).toBe(true);
    expect(primaryCard.querySelector('.entity-card').classList.contains('entity-card--primary')).toBe(true);
  });

  it('renders empty feed message', () => {
    render(
      <EntityFeed
        items={[]}
        hasMore={false}
        emptyMessageKey="home.feed.empty"
        endMessageKey="home.feed.end"
        loaderMessageKey="home.feed.loading"
      />,
    );
    expect(screen.getByText('No products yet.')).toBeTruthy();
  });

  it('renders the loader instead of the empty message while loading with no items', () => {
    render(
      <EntityFeed
        items={[]}
        hasMore={false}
        emptyMessageKey="home.feed.empty"
        endMessageKey="home.feed.end"
        loaderMessageKey="home.feed.loading"
        loading
      />,
    );
    expect(screen.getByRole('status').textContent).toBe('Loading more...');
    expect(screen.queryByText('No products yet.')).toBeNull();
    expect(screen.queryByText("You've reached the end.")).toBeNull();
  });

  it('renders the empty message when loading finishes with no items', () => {
    render(
      <EntityFeed
        items={[]}
        hasMore={false}
        emptyMessageKey="home.feed.empty"
        endMessageKey="home.feed.end"
        loaderMessageKey="home.feed.loading"
        loading={false}
      />,
    );
    expect(screen.getByText('No products yet.')).toBeTruthy();
    expect(screen.queryByRole('status')).toBeNull();
  });

  it('renders a plain grid without a loader when not scrollable', () => {
    const { container } = render(
      <EntityFeed
        items={[<span key="a">first</span>]}
        hasMore
        onLoadMore={vi.fn()}
        emptyMessageKey="home.feed.empty"
        endMessageKey="home.feed.end"
        loaderMessageKey="home.feed.loading"
      />,
    );
    expect(container.querySelector('.row')).toBeTruthy();
    expect(screen.getByText('first')).toBeTruthy();
    expect(screen.queryByTestId('infinite-scroll')).toBeNull();
    expect(screen.queryByText("You've reached the end.")).toBeNull();
  });

  it('wraps the grid in InfiniteScroll when scrollable and loads more', () => {
    const onLoadMore = vi.fn();
    render(
      <EntityFeed
        items={[<span key="a">first</span>]}
        hasMore
        onLoadMore={onLoadMore}
        emptyMessageKey="home.feed.empty"
        endMessageKey="home.feed.end"
        loaderMessageKey="home.feed.loading"
        scrollable
      />,
    );
    expect(screen.getByTestId('infinite-scroll').getAttribute('data-has-more')).toBe('true');
    expect(screen.getByText('Loading more...')).toBeTruthy();
    expect(screen.queryByText("You've reached the end.")).toBeNull();
    screen.getByTestId('load-more').click();
    expect(onLoadMore).toHaveBeenCalledTimes(1);
  });

  it('shows the end message once the scrollable feed is exhausted', () => {
    render(
      <EntityFeed
        items={[<span key="a">first</span>]}
        hasMore={false}
        onLoadMore={vi.fn()}
        emptyMessageKey="home.feed.empty"
        endMessageKey="home.feed.end"
        loaderMessageKey="home.feed.loading"
        scrollable
      />,
    );
    expect(screen.getByTestId('infinite-scroll').getAttribute('data-has-more')).toBe('false');
    expect(screen.getByText("You've reached the end.")).toBeTruthy();
  });
});

describe('store home landing', () => {
  beforeAll(() => {
    TranslatorContext.setDefaultLocale('en');
    TranslatorContext.setLocale('en');
    TranslatorContext.registerTranslations('en', translations);
  });

  beforeEach(() => {
    window.localStorage.clear();
    setScrollY(0);
    getMock.mockReset();
  });

  it('renders hero and sign-in prompt when signed out and dispatches nothing', () => {
    const { store, actions } = createStore({ isAuthenticated: false });

    renderHome(store);

    expect(screen.getByRole('heading', { level: 1, name: 'Reactive Store' })).toBeTruthy();
    expect(screen.getByText('Products from the store service')).toBeTruthy();
    expect(screen.getByText('Sign in to browse products.')).toBeTruthy();
    expect(screen.queryByTestId('load-more')).toBeNull();
    expect(screen.queryByTestId('infinite-scroll')).toBeNull();
    expect(store.getState().store.product.loading).toBe(false);
    expect(store.getState().store.product.entities).toHaveLength(0);
    expect(actions.some(action => action.type === 'product/fetch_entity_list/pending')).toBe(false);
    expect(getMock).not.toHaveBeenCalled();
  });

  it('renders without crashing when the product entity slice is not yet injected', () => {
    getMock.mockResolvedValue(productResponse([], 0));
    const store = configureStore({
      reducer: combineReducers({
        authentication: () => ({ isAuthenticated: true, account: { login: 'user' }, loading: false }),
      }),
      middleware: getDefaultMiddleware => getDefaultMiddleware({ serializableCheck: false }),
    });

    renderHome(store as any);

    expect(screen.getByRole('heading', { level: 1, name: 'Reactive Store' })).toBeTruthy();
    expect(screen.getByRole('heading', { level: 2, name: 'Products' })).toBeTruthy();
  });

  it('shows the signed-in badge for an authenticated visitor', async () => {
    getMock.mockResolvedValue(productResponse([buildProduct(1)], 1));
    const { store } = createStore({ login: 'ada' });

    renderHome(store);

    expect(await screen.findByText('You are signed in as ada.')).toBeTruthy();
  });

  it('renders product cards and appends the next page without duplicates', async () => {
    const pageZero = [buildProduct(1), buildProduct(2)];
    const pageOne = [buildProduct(2, { title: 'Product 2 reloaded' }), buildProduct(3)];
    getMock.mockImplementation((url: string) => (pageOf(url) === 0 ? productResponse(pageZero, 3) : productResponse(pageOne, 3)));
    const { store, actions } = createStore();

    const { container } = renderHome(store);

    expect(await screen.findByText('Product 1')).toBeTruthy();
    expect(screen.getByRole('heading', { level: 1, name: 'Reactive Store' })).toBeTruthy();
    expect(screen.getByRole('heading', { level: 2, name: 'Products' })).toBeTruthy();
    expect(container.querySelectorAll('.entity-card')).toHaveLength(2);
    expect(screen.getByTestId('infinite-scroll').getAttribute('data-has-more')).toBe('true');

    setScrollY(200);
    fireEvent.click(screen.getByTestId('load-more'));

    await waitFor(() => {
      const pages = actionRequests(actions, 'product/fetch_entity_list/pending').map(action => (action.meta as any)?.arg?.page);
      expect(pages).toContain(1);
    });
    expect(await screen.findByText('Product 3')).toBeTruthy();
    expect(screen.getByText('Product 1')).toBeTruthy();
    // The duplicate id is merged, not rendered twice.
    expect(container.querySelectorAll('.entity-card')).toHaveLength(3);
    expect(screen.getAllByText(/^Product 2/)).toHaveLength(1);
    expect(screen.getByTestId('infinite-scroll').getAttribute('data-has-more')).toBe('false');

    const pages = actionRequests(actions, 'product/fetch_entity_list/pending').map(action => (action.meta as any)?.arg?.page);
    expect(pages).toEqual([0, 1]);
  });

  it('does not load the next page when the window is not scrolled', async () => {
    getMock.mockImplementation((url: string) =>
      pageOf(url) === 0 ? productResponse([buildProduct(1), buildProduct(2)], 3) : productResponse([buildProduct(3)], 3),
    );
    const { store, actions } = createStore();

    renderHome(store);
    expect(await screen.findByText('Product 1')).toBeTruthy();
    expect(screen.getByTestId('infinite-scroll').getAttribute('data-has-more')).toBe('true');

    setScrollY(0);
    fireEvent.click(screen.getByTestId('load-more'));

    const pages = actionRequests(actions, 'product/fetch_entity_list/pending').map(action => (action.meta as any)?.arg?.page);
    expect(pages).toEqual([0]);
    expect(screen.queryByText('Product 3')).toBeNull();
  });

  it('treats an invalid total count as no further pages', async () => {
    getMock.mockResolvedValue({ data: [buildProduct(1)], headers: { 'x-total-count': 'not-a-number' } });
    const { store } = createStore();

    renderHome(store);

    expect(await screen.findByText('Product 1')).toBeTruthy();
    expect(screen.queryByTestId('load-more')).toBeNull();
    expect(screen.getByTestId('infinite-scroll').getAttribute('data-has-more')).toBe('false');
    expect(screen.getByText("You've reached the end.")).toBeTruthy();
  });

  it('treats a zero total count with products present as no further pages', async () => {
    getMock.mockResolvedValue({ data: [buildProduct(1)], headers: { 'x-total-count': '0' } });
    const { store } = createStore();

    renderHome(store);

    expect(await screen.findByText('Product 1')).toBeTruthy();
    expect(screen.queryByTestId('load-more')).toBeNull();
  });

  it('treats a missing total count as no further pages', async () => {
    getMock.mockResolvedValue({ data: [buildProduct(1)], headers: {} });
    const { store } = createStore();

    renderHome(store);

    expect(await screen.findByText('Product 1')).toBeTruthy();
    expect(screen.queryByTestId('load-more')).toBeNull();
    expect(screen.getByText("You've reached the end.")).toBeTruthy();
  });

  it('formats the price meta line and omits it for products without a price', async () => {
    getMock.mockResolvedValue(
      productResponse([buildProduct(1, { title: 'Priced', price: 12.5 }), buildProduct(2, { title: 'Unpriced', price: null })], 2),
    );
    const { store } = createStore();

    const { container } = renderHome(store);

    expect(await screen.findByText('Priced')).toBeTruthy();
    expect(screen.getByText('Price: 12.50')).toBeTruthy();
    expect(screen.getByText('Unpriced')).toBeTruthy();
    const cards = Array.from(container.querySelectorAll('.entity-card'));
    const unpricedCard = cards.find(card => card.textContent?.includes('Unpriced'));
    expect(unpricedCard?.querySelector('.entity-card-meta')).toBeNull();
  });

  it('renders an image thumbnail from the base64 payload', async () => {
    getMock.mockResolvedValue(productResponse([buildProduct(1, { image: 'aW1n', imageContentType: 'image/png' })], 1));
    const { store } = createStore();

    const { container } = renderHome(store);

    expect(await screen.findByText('Product 1')).toBeTruthy();
    const image = container.querySelector('.entity-card-image') as HTMLImageElement;
    expect(image.getAttribute('src')).toBe('data:image/png;base64,aW1n');
    expect(image.getAttribute('alt')).toBe('');
  });

  it('resets the product slice on unmount', async () => {
    getMock.mockResolvedValue(productResponse([buildProduct(1)], 1));
    const { store, actions } = createStore();

    const { unmount } = renderHome(store);
    expect(await screen.findByText('Product 1')).toBeTruthy();

    unmount();

    expect(actions.some(action => action.type === 'product/reset')).toBe(true);
  });

  it('shows the loader instead of the empty message while the first products page is in flight', async () => {
    getMock.mockImplementation(() => new Promise(() => {}));
    const { store } = createStore();

    renderHome(store);

    await waitFor(() => expect(screen.getByRole('status').textContent).toBe('Loading more...'));
    expect(screen.queryByText('No products yet.')).toBeNull();
    // The loader is the standalone in-flight state, not the infinite-scroll loader.
    expect(screen.queryByTestId('infinite-scroll')).toBeNull();
  });
});
