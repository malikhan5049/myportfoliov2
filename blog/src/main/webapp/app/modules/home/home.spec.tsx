import { beforeAll, describe, expect, it, vi } from 'vitest';
import React from 'react';
import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router';
import { TranslatorContext } from 'react-jhipster';
import EntityCard from './entity-card';
import EntityFeed from './entity-feed';

vi.mock('react-infinite-scroll-component', () => ({
  default: ({ children, next, hasMore, loader }: any) => (
    <div data-testid="infinite-scroll" data-has-more={hasMore ? 'true' : 'false'}>
      {children}
      {hasMore ? (
        <button type="button" data-testid="load-more" onClick={() => next()}>
          {loader}
        </button>
      ) : null}
    </div>
  ),
}));

const renderCard = (props: React.ComponentProps<typeof EntityCard>) =>
  render(
    <MemoryRouter>
      <EntityCard {...props} />
    </MemoryRouter>,
  );

describe('blog entity card/feed', () => {
  beforeAll(() => {
    TranslatorContext.registerTranslations('en', {
      'home.feed.loading': 'Loading more...',
      'home.feed.empty': 'Nothing here yet.',
      'home.feed.end': 'You have seen it all.',
    });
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
    expect(screen.queryByText('You have seen it all.')).toBeNull();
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
    expect(screen.queryByText('You have seen it all.')).toBeNull();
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
    expect(screen.getByText('You have seen it all.')).toBeTruthy();
  });
});
