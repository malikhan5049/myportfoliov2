import React, { useMemo } from 'react';
import InfiniteScroll from 'react-infinite-scroll-component';
import { translate } from 'react-jhipster';

import type { IAppCard } from 'app/shared/model/app-card.model';

import { AppCard } from './app-card';
import { CardBookmark, CardFooter } from './card-footer';
import { CardMenu } from './card-menu';
import { useEngagement, type EngagementCounts } from './engagement';
import { serviceStatusFor, type ServiceStatusMap } from './use-service-status';
import { widgetSpans, type WidgetPlacement } from './widget-rail';

export interface AppCardGridProps {
  items: IAppCard[];
  hasMore: boolean;
  loadMore: () => void;
  /** Landing `showEngagement` setting; `false` drops the per-card engagement footer. */
  showEngagement?: boolean;
  /** Visible widget placements; each sits where the card at its `slot` would render. */
  widgets?: WidgetPlacement[];
  /** Customize mode: cards select their slot instead of navigating, and widget chrome is shown. */
  isEditing?: boolean;
  onPickSlot?: (slot: number) => void;
  /** Renders one placed widget. Supplied by `WidgetBoard`, which keeps this module free of widget chrome. */
  renderWidget?: (placement: WidgetPlacement) => React.ReactNode;
  /** Admins may replace a card's cover image from the feed. */
  canEdit?: boolean;
  onCoverChange?: (card: IAppCard, file: File) => void;
  /** Resolved service availability keyed by lower-cased `serviceKey`, shared by every internal card. */
  serviceStatuses?: ServiceStatusMap | null;
  /** Current user's authorities, forwarded to each card menu to filter internal links. */
  authorities?: string[];
}

export type GridEntry = { type: 'card'; card: IAppCard; index: number } | { type: 'widget'; placement: WidgetPlacement; index: number };

/**
 * Flattens cards and widget slots into one render list.
 *
 * A widget **replaces** the card at its slot: the card is consumed, not pushed after the widget, so the card
 * really does hand its place over and every later widget keeps the slot the rail stored for it. Slots past the
 * end of a (shorter) feed clamp to the tail so a placement never disappears when the filter shrinks the list.
 */
export const buildGridEntries = (cards: IAppCard[], widgets: WidgetPlacement[] = []): GridEntry[] => {
  const bySlot = new Map<number, WidgetPlacement[]>();
  for (const widget of widgets) {
    const slot = Math.min(Math.max(0, Math.trunc(widget.slot ?? 0)), cards.length);
    const bucket = bySlot.get(slot);
    if (bucket) {
      bucket.push(widget);
    } else {
      bySlot.set(slot, [widget]);
    }
  }

  const entries: GridEntry[] = [];
  for (let index = 0; index <= cards.length; index += 1) {
    const occupants = bySlot.get(index) ?? [];
    for (const placement of occupants) {
      entries.push({ type: 'widget', placement, index });
    }
    // The card at an occupied slot is consumed by the widget(s) that took its place.
    if (index < cards.length && occupants.length === 0) {
      entries.push({ type: 'card', card: cards[index], index });
    }
  }
  return entries;
};

/**
 * One grid cell. The engagement hook is called here, not inside the parent's `map`, so each card keeps its
 * own optimistic state and the rules of hooks hold. The generated `id` is numeric (R11), so it is
 * stringified for the storage keys only - the generated model stays untouched.
 */
function AppCardGridItem({
  card,
  showEngagement,
  canEdit,
  onCoverChange,
  serviceStatuses,
  authorities,
}: {
  card: IAppCard;
  showEngagement: boolean;
  canEdit?: boolean;
  onCoverChange?: (card: IAppCard, file: File) => void;
  serviceStatuses?: ServiceStatusMap | null;
  authorities?: string[];
}) {
  const initialCounts: EngagementCounts = {
    upvotes: card.upvotes ?? 0,
    downvotes: card.downvotes ?? 0,
    commentCount: card.commentCount ?? 0,
    impressions: card.impressions ?? 0,
  };
  const engagement = useEngagement(String(card.id), initialCounts);
  const serviceStatus = serviceStatusFor(card, serviceStatuses);

  return (
    <AppCard
      card={card}
      bookmark={<CardBookmark engagement={engagement} />}
      menu={<CardMenu card={card} authorities={authorities} />}
      footer={showEngagement ? <CardFooter engagement={engagement} /> : undefined}
      canEdit={canEdit}
      onCoverChange={onCoverChange}
      serviceStatus={serviceStatus}
    />
  );
}

interface CardSlotProps {
  card: IAppCard;
  index: number;
  showEngagement: boolean;
  isEditing: boolean;
  onPickSlot?: (slot: number) => void;
  canEdit?: boolean;
  onCoverChange?: (card: IAppCard, file: File) => void;
  serviceStatuses?: ServiceStatusMap | null;
  authorities?: string[];
}

/**
 * A card cell. In customize mode the click is captured before the card's own anchors run, so picking a slot
 * never navigates away from the feed (the gallery takes over instead).
 */
function CardSlot({
  card,
  index,
  showEngagement,
  isEditing,
  onPickSlot,
  canEdit,
  onCoverChange,
  serviceStatuses,
  authorities,
}: CardSlotProps) {
  const pick = (event: React.SyntheticEvent) => {
    event.preventDefault();
    event.stopPropagation();
    onPickSlot?.(index);
  };

  return (
    <div
      className={`landing-slot${isEditing ? ' landing-slot--editing' : ''}`}
      data-cy="landingCardSlot"
      data-slot={index}
      role={isEditing ? 'button' : undefined}
      tabIndex={isEditing ? 0 : undefined}
      aria-label={isEditing ? translate('landing.widget.pickCard') : undefined}
      onClickCapture={isEditing ? pick : undefined}
      onKeyDown={
        isEditing
          ? event => {
              if (event.key === 'Enter' || event.key === ' ') {
                event.preventDefault();
                onPickSlot?.(index);
              }
            }
          : undefined
      }
    >
      <AppCardGridItem
        card={card}
        showEngagement={showEngagement}
        canEdit={canEdit}
        onCoverChange={onCoverChange}
        serviceStatuses={serviceStatuses}
        authorities={authorities}
      />
    </div>
  );
}

export function AppCardGrid({
  items,
  hasMore,
  loadMore,
  showEngagement = true,
  widgets = [],
  isEditing = false,
  onPickSlot,
  renderWidget,
  canEdit,
  onCoverChange,
  serviceStatuses,
  authorities,
}: AppCardGridProps) {
  const entries = useMemo(() => buildGridEntries(items, renderWidget ? widgets : []), [items, widgets, renderWidget]);
  const spans = useMemo(
    () =>
      widgetSpans(
        entries.map(entry =>
          entry.type === 'widget' ? { type: 'widget' as const, size: entry.placement.size } : { type: 'card' as const },
        ),
      ),
    [entries],
  );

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
      <div className="landing-grid row g-3" data-cy="landingGrid">
        {entries.map((entry, position) =>
          entry.type === 'widget' ? (
            <div className={spans[position]} key={`widget-${entry.placement.id}`} data-cy="landingWidgetSlot">
              {renderWidget?.(entry.placement)}
            </div>
          ) : (
            <div className={spans[position]} key={`card-${entry.card.id ?? entry.index}`}>
              <CardSlot
                card={entry.card}
                index={entry.index}
                showEngagement={showEngagement}
                isEditing={isEditing}
                onPickSlot={onPickSlot}
                canEdit={canEdit}
                onCoverChange={onCoverChange}
                serviceStatuses={serviceStatuses}
                authorities={authorities}
              />
            </div>
          ),
        )}
      </div>
    </InfiniteScroll>
  );
}

export default AppCardGrid;
