import { beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import React from 'react';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { Provider } from 'react-redux';
import { Middleware, UnknownAction, combineReducers, configureStore } from '@reduxjs/toolkit';
import { MemoryRouter } from 'react-router';
import { TranslatorContext } from 'react-jhipster';
import dayjs from 'dayjs';

import blogReducer from 'app/entities/blog/blog/blog.reducer';
import postReducer from 'app/entities/blog/post/post.reducer';
import tagReducer from 'app/entities/blog/tag/tag.reducer';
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
  'home.title': 'Reactive Blog',
  'home.subtitle': 'Posts, tags and blogs from the blog service',
  'home.intro': 'Browse the latest posts and tags — more loads as you scroll.',
  'home.logged.message': 'You are signed in as {{username}}.',
  'home.login.prompt': 'Sign in to browse blogs, posts, and tags.',
  'home.sections.blogs': 'Blogs',
  'home.sections.posts': 'Posts',
  'home.sections.tags': 'Tags',
  'home.card.by': 'By {{name}}',
  'home.feed.loading': 'Loading more...',
  'home.feed.empty': 'Nothing here yet.',
  'home.feed.end': "You've reached the end.",
};

const renderCard = (props: React.ComponentProps<typeof EntityCard>) =>
  render(
    <MemoryRouter>
      <EntityCard {...props} />
    </MemoryRouter>,
  );

const buildPost = (id: number, overrides: Record<string, any> = {}) => ({
  id: String(id),
  title: `Post ${id}`,
  content: `Content ${id}`,
  date: dayjs('2026-01-02'),
  blog: { id: '1', name: 'Blog One' },
  tags: [{ id: '1', name: 'react' }],
  ...overrides,
});

const lastPageLink = (resource: string) => `<http://localhost/${resource}?page=0>; rel="last"`;

const jsonResponse = (data: any[], link: string, totalItems: number) => ({
  data,
  headers: { link, 'x-total-count': String(totalItems) },
});

const emptyResponse = (resource: string) => jsonResponse([], lastPageLink(resource), 0);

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
      blog: combineReducers({ blog: blogReducer, post: postReducer, tag: tagReducer }),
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

const entityRequests = (actions: UnknownAction[], type: string) =>
  actions.filter(action => typeof action.type === 'string' && (action.type as string).includes(type));

describe('blog entity card/feed', () => {
  beforeAll(() => {
    TranslatorContext.registerTranslations('en', translations);
    TranslatorContext.setLocale('en');
  });

  it('renders a card as a single link with pills', () => {
    renderCard({ title: 'My Post', href: '/blog/post/1', meta: '2026-01-01', pills: ['react'] });
    const link = screen.getByRole('link', { name: /My Post/i });
    expect(link.getAttribute('href')).toBe('/blog/post/1');
    expect(screen.getByText('#react')).toBeTruthy();
  });

  it('exposes exactly one focus target and no nested interactive controls', () => {
    const { container } = renderCard({ title: 'My Post', href: '/blog/post/1', meta: '2026-01-01', pills: ['react', 'java'] });
    expect(screen.getAllByRole('link')).toHaveLength(1);
    expect(container.querySelectorAll('button, input, select, textarea')).toHaveLength(0);
  });

  it('omits the meta line and pill list when not provided', () => {
    const { container } = renderCard({ title: 'Bare Post', href: '/blog/post/2' });
    expect(container.querySelector('.entity-card-meta')).toBeNull();
    expect(container.querySelector('.entity-card-pills')).toBeNull();
  });

  it('applies the accent modifier, defaulting to primary', () => {
    const { container: primaryCard } = renderCard({ title: 'Primary', href: '/blog/post/3' });
    const { container: successCard } = renderCard({ title: 'Success', href: '/blog/post/4', accent: 'success' });
    expect(primaryCard.querySelector('.entity-card').classList.contains('entity-card--primary')).toBe(true);
    expect(successCard.querySelector('.entity-card').classList.contains('entity-card--success')).toBe(true);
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
    expect(screen.getByText('Nothing here yet.')).toBeTruthy();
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
    expect(screen.queryByText('Nothing here yet.')).toBeNull();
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
    expect(screen.getByText('Nothing here yet.')).toBeTruthy();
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

describe('blog home landing', () => {
  beforeAll(() => {
    TranslatorContext.setDefaultLocale('en');
    TranslatorContext.setLocale('en');
    TranslatorContext.registerTranslations('en', translations);
  });

  beforeEach(() => {
    window.localStorage.clear();
    setScrollY(0);
    getMock.mockReset();
    getMock.mockImplementation((url: string) => {
      if (url.includes('/posts')) {
        return emptyResponse('posts');
      }
      if (url.includes('/tags')) {
        return emptyResponse('tags');
      }
      if (url.includes('/blogs')) {
        return { data: [], headers: {} };
      }
      return { data: [], headers: {} };
    });
  });

  it('renders hero and sign-in prompt when signed out and dispatches nothing', () => {
    const { store } = createStore({ isAuthenticated: false });

    renderHome(store);

    expect(screen.getByRole('heading', { level: 1, name: 'Reactive Blog' })).toBeTruthy();
    expect(screen.getByText('Posts, tags and blogs from the blog service')).toBeTruthy();
    expect(screen.getByText('Sign in to browse blogs, posts, and tags.')).toBeTruthy();
    expect(screen.queryByTestId('load-more')).toBeNull();
    expect(screen.queryByRole('tablist')).toBeNull();
    expect(store.getState().blog.post.loading).toBe(false);
    expect(store.getState().blog.post.entities).toHaveLength(0);
    expect(getMock).not.toHaveBeenCalled();
  });

  it('renders without crashing when the blog entity slices are not yet injected', () => {
    getMock.mockResolvedValue(emptyResponse('posts'));
    const store = configureStore({
      reducer: combineReducers({
        authentication: () => ({ isAuthenticated: true, account: { login: 'user' }, loading: false }),
      }),
      middleware: getDefaultMiddleware => getDefaultMiddleware({ serializableCheck: false }),
    });

    renderHome(store as any);

    expect(screen.getByRole('heading', { level: 1, name: 'Reactive Blog' })).toBeTruthy();
    expect(screen.getByRole('heading', { level: 2, name: 'Posts' })).toBeTruthy();
  });

  it('renders the signed-in badge for an authenticated visitor', () => {
    const { store } = createStore({ login: 'ada' });

    renderHome(store);

    expect(screen.getByText('You are signed in as ada.')).toBeTruthy();
  });

  it('renders posts tab by default and loads next page', async () => {
    const pageZero = [buildPost(1), buildPost(2)];
    const pageOne = [buildPost(3)];
    getMock.mockImplementation((url: string) => {
      if (!url.includes('/posts')) {
        return emptyResponse('other');
      }
      const page = Number(new URL(url, 'http://localhost').searchParams.get('page') ?? '0');
      return page === 0
        ? jsonResponse(pageZero, '<http://localhost/posts?page=1>; rel="next", <http://localhost/posts?page=1>; rel="last"', 3)
        : jsonResponse(pageOne, '<http://localhost/posts?page=0>; rel="first"', 3);
    });
    const { store, actions } = createStore();

    renderHome(store);

    expect(await screen.findByText('Post 1')).toBeTruthy();
    expect(screen.getByRole('tab', { name: 'Posts' }).getAttribute('aria-selected')).toBe('true');
    expect(screen.getByRole('tabpanel').getAttribute('aria-labelledby')).toBe('home-tab-posts');
    expect(screen.getByTestId('infinite-scroll').getAttribute('data-has-more')).toBe('true');

    setScrollY(100);
    fireEvent.click(screen.getByTestId('load-more'));

    await waitFor(() => {
      const pages = entityRequests(actions, 'post/fetch_entity_list').map(action => (action.meta as any)?.arg?.page);
      expect(pages).toContain(1);
    });
    expect(await screen.findByText('Post 3')).toBeTruthy();
    // The reducer appends pages when scrolled, so page 1 must not replace page 0.
    expect(screen.getByText('Post 1')).toBeTruthy();
    expect(screen.getByText('Post 2')).toBeTruthy();
  });

  it('does not load the next page when the window is not scrolled', async () => {
    const pageZero = [buildPost(1), buildPost(2)];
    getMock.mockImplementation((url: string) => {
      if (!url.includes('/posts')) {
        return emptyResponse('other');
      }
      const page = Number(new URL(url, 'http://localhost').searchParams.get('page') ?? '0');
      return page === 0
        ? jsonResponse(pageZero, '<http://localhost/posts?page=1>; rel="next", <http://localhost/posts?page=1>; rel="last"', 3)
        : jsonResponse([buildPost(3)], '<http://localhost/posts?page=0>; rel="first"', 3);
    });
    const { store, actions } = createStore();

    renderHome(store);
    expect(await screen.findByText('Post 1')).toBeTruthy();
    expect(screen.getByTestId('infinite-scroll').getAttribute('data-has-more')).toBe('true');

    setScrollY(0);
    fireEvent.click(screen.getByTestId('load-more'));

    const pages = entityRequests(actions, 'post/fetch_entity_list/pending').map(action => (action.meta as any)?.arg?.page);
    expect(pages).toEqual([0]);
    expect(screen.queryByText('Post 3')).toBeNull();
  });

  it('switches tabs and resets the previous slice', async () => {
    getMock.mockImplementation((url: string) => {
      if (url.includes('/posts')) {
        return jsonResponse([buildPost(1)], lastPageLink('posts'), 1);
      }
      return emptyResponse('tags');
    });
    const { store, actions } = createStore();

    renderHome(store);
    expect(await screen.findByText('Post 1')).toBeTruthy();

    fireEvent.click(screen.getByRole('tab', { name: 'Tags' }));

    await waitFor(() => {
      expect(entityRequests(actions, 'tag/fetch_entity_list')).not.toHaveLength(0);
    });
    expect(actions.some(action => action.type === 'post/reset')).toBe(true);
    expect(screen.getByRole('tab', { name: 'Tags' }).getAttribute('aria-selected')).toBe('true');
    expect(screen.getByRole('tabpanel').getAttribute('aria-labelledby')).toBe('home-tab-tags');
    expect(screen.queryByText('Post 1')).toBeNull();
  });

  it('blogs panel renders plain grid without loader', async () => {
    getMock.mockImplementation((url: string) => {
      if (url.includes('/blogs')) {
        return {
          data: [{ id: '1', name: 'Blog One', handle: 'blog-one', user: { login: 'ada' } }],
          headers: {},
        };
      }
      return emptyResponse('posts');
    });
    const { store, actions } = createStore();

    renderHome(store);

    fireEvent.click(screen.getByRole('tab', { name: 'Blogs' }));

    expect(await screen.findByText('Blog One')).toBeTruthy();
    expect(screen.getByText(/blog-one/)).toBeTruthy();
    expect(screen.getByText(/By ada/)).toBeTruthy();
    expect(screen.queryByTestId('infinite-scroll')).toBeNull();
    expect(screen.queryByTestId('load-more')).toBeNull();

    const blogRequests = entityRequests(actions, 'blog/fetch_entity_list/pending');
    expect(blogRequests).toHaveLength(1);
    expect((blogRequests[0].meta as any)?.arg?.sort).toBe('id,desc');
  });

  it('shows the loader instead of the empty message while the first posts page is in flight', async () => {
    getMock.mockImplementation((url: string) => (url.includes('/posts') ? new Promise(() => {}) : emptyResponse('other')));
    const { store } = createStore();

    renderHome(store);

    await waitFor(() => expect(screen.getByRole('status').textContent).toBe('Loading more...'));
    expect(screen.queryByText('Nothing here yet.')).toBeNull();
    // The loader is the standalone in-flight state, not the infinite-scroll loader.
    expect(screen.queryByTestId('infinite-scroll')).toBeNull();
  });

  it('requests posts and tags newest first by default', async () => {
    getMock.mockImplementation((url: string) =>
      url.includes('/posts') ? jsonResponse([buildPost(1)], lastPageLink('posts'), 1) : emptyResponse('tags'),
    );
    const { store, actions } = createStore();

    renderHome(store);
    expect(await screen.findByText('Post 1')).toBeTruthy();

    fireEvent.click(screen.getByRole('tab', { name: 'Tags' }));

    await waitFor(() => {
      expect(entityRequests(actions, 'tag/fetch_entity_list/pending')).toHaveLength(1);
    });

    const postSorts = entityRequests(actions, 'post/fetch_entity_list/pending').map(action => (action.meta as any)?.arg?.sort);
    const tagSorts = entityRequests(actions, 'tag/fetch_entity_list/pending').map(action => (action.meta as any)?.arg?.sort);
    expect(postSorts).toEqual(['id,desc']);
    expect(tagSorts).toEqual(['id,desc']);
  });
});
