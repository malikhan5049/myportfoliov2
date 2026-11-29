import React from 'react';
import InfiniteScroll from 'react-infinite-scroll-component';
import { translate } from 'react-jhipster';

import type { IAppCard } from 'app/shared/model/app-card.model';

import { AppCard } from './app-card';
import { CardBookmark, CardFooter } from './card-footer';
import { CardMenu } from './card-menu';
import { useEngagement, type EngagementCounts } from './engagement';

export interface AppCardGridProps {
  items: IAppCard[];
  hasMore: boolean;
  loadMore: () => void;
  /** Landing `showEngagement` setting; `false` drops the per-card engagement footer. */
  showEngagement?: boolean;
}

/**
 * One grid cell. The engagement hook is called here, not inside the parent's `map`, so each card keeps its
 * own optimistic state and the rules of hooks hold. The generated `id` is numeric (R11), so it is
 * stringified for the storage keys only - the generated model stays untouched.
 */
function AppCardGridItem({ card, showEngagement }: { card: IAppCard; showEngagement: boolean }) {
  const initialCounts: EngagementCounts = {
    upvotes: card.upvotes ?? 0,
    downvotes: card.downvotes ?? 0,
    commentCount: card.commentCount ?? 0,
    impressions: card.impressions ?? 0,
  };
  const engagement = useEngagement(String(card.id), initialCounts);

  return (
    <AppCard
      card={card}
      bookmark={<CardBookmark engagement={engagement} />}
      menu={<CardMenu card={card} />}
      footer={showEngagement ? <CardFooter engagement={engagement} /> : undefined}
    />
  );
}

export function AppCardGrid({ items, hasMore, loadMore, showEngagement = true }: AppCardGridProps) {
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
          <AppCardGridItem key={card.id} card={card} showEngagement={showEngagement} />
        ))}
        {/* Task 10 replaces this inert container with the real widget rail. */}
        <div className="landing-widget-placeholder" data-cy="landingWidgetPlaceholder" aria-hidden="true" />
      </div>
    </InfiniteScroll>
  );
}

export default AppCardGrid;
