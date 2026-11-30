import { beforeAll, describe, expect, it, vi } from 'vitest';
import React from 'react';
import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router';
import { TranslatorContext } from 'react-jhipster';

import EntityCard from './entity-card';
import EntityFeed from './entity-feed';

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

describe('store entity card/feed', () => {
  beforeAll(() => {
    TranslatorContext.registerTranslations('en', translations);
    TranslatorContext.setLocale('en');
  });

  it('renders product card with price meta and placeholder when no image', () => {
    const { container } = renderCard({ title: 'Widget', href: '/store/product/1', meta: '$12.00', accent: 'success' });
    const link = screen.getByRole('link', { name: /Widget/i });
    expect(link.getAttribute('href')).toBe('/store/product/1');
    expect(screen.getByText('$12.00')).toBeTruthy();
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
    const { container } = renderCard({ title: 'Widget', href: '/store/product/1', meta: '$12.00', imageSrc: '/content/widget.png' });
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
