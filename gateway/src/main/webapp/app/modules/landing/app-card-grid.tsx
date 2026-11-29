import React from 'react';
import InfiniteScroll from 'react-infinite-scroll-component';
import { translate } from 'react-jhipster';

import type { IAppCard } from 'app/shared/model/app-card.model';

import { AppCard } from './app-card';
import { CardMenu } from './card-menu';

export interface AppCardGridProps {
  items: IAppCard[];
  hasMore: boolean;
  loadMore: () => void;
}

export function AppCardGrid({ items, hasMore, loadMore }: AppCardGridProps) {
  return (
    <InfiniteScroll
      dataLength={items.length}
      next={loadMore}
      hasMore={hasMore}
      loader={
        <p className="landing-feed-loader" data-cy="landingLoader">
          {translate('landing.feed.loading')}
        </p>
      }
    >
      <div className="landing-grid" data-cy="landingGrid">
        {items.map(card => (
          <AppCard key={card.id} card={card} menu={<CardMenu card={card} />} />
        ))}
        {/* Task 10 replaces this inert container with the real widget rail. */}
        <div className="landing-widget-placeholder" data-cy="landingWidgetPlaceholder" aria-hidden="true" />
      </div>
    </InfiniteScroll>
  );
}

export default AppCardGrid;
