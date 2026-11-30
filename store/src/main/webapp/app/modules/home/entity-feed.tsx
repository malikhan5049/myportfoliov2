import React from 'react';
import { Translate } from 'react-jhipster';
import InfiniteScroll from 'react-infinite-scroll-component';

import './entity-feed.scss';

export interface EntityFeedProps {
  items: React.ReactNode[];
  hasMore: boolean;
  onLoadMore?: () => void;
  emptyMessageKey: string;
  endMessageKey: string;
  loaderMessageKey: string;
  scrollable?: boolean;
}

const GRID_CLASS = 'row g-3';

/**
 * Responsive grid of entity cards. Plain grid by default; when `scrollable` is set
 * (and a loader callback is supplied) the grid is wrapped in `InfiniteScroll` and the
 * end message is shown once `hasMore` turns false.
 */
export const EntityFeed = ({
  items,
  hasMore,
  onLoadMore,
  emptyMessageKey,
  endMessageKey,
  loaderMessageKey,
  scrollable = false,
}: EntityFeedProps) => {
  if (items.length === 0) {
    return (
      <p className="entity-feed-empty">
        <Translate contentKey={emptyMessageKey} />
      </p>
    );
  }

  const grid = (
    <div className={GRID_CLASS}>
      {items.map((item, index) => (
        <div key={index} className="col-12 col-md-6 col-xl-4">
          {item}
        </div>
      ))}
    </div>
  );

  if (!scrollable || !onLoadMore) {
    return grid;
  }

  return (
    <div className="entity-feed">
      <InfiniteScroll
        dataLength={items.length}
        next={onLoadMore}
        hasMore={hasMore}
        loader={
          <div className="entity-feed-loader" role="status">
            <Translate contentKey={loaderMessageKey} />
          </div>
        }
      >
        {grid}
      </InfiniteScroll>
      {!hasMore ? (
        <p className="entity-feed-end">
          <Translate contentKey={endMessageKey} />
        </p>
      ) : null}
    </div>
  );
};

export default EntityFeed;
