import React, { useCallback, useEffect, useState } from 'react';
import { translate } from 'react-jhipster';
import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';
import { Dropdown } from 'react-bootstrap';
import { toast } from 'react-toastify';

import type { IAppCard } from 'app/shared/model/app-card.model';

import { AppCardGrid } from './app-card-grid';
import { type ServiceStatusMap } from './use-service-status';
import { WidgetGallery } from './widget-gallery';
import {
  WIDGET_KINDS,
  moveWidget,
  placeWidget,
  removeWidget,
  visibleWidgets,
  type WidgetKind,
  type WidgetMoveDirection,
  type WidgetPlacement,
  type WidgetRailState,
  type WidgetSize,
} from './widget-rail';
import type { WidgetBodyProps } from './widgets/types';

/** Widget bodies are lazy chunks: the landing page only pays for the widgets the user actually seated. */
const RecentlyAddedWidget = React.lazy(() => import('./widgets/recently-added'));
const BookmarksWidget = React.lazy(() => import('./widgets/bookmarks'));
const QuickLinksWidget = React.lazy(() => import('./widgets/quick-links'));
const GettingStartedWidget = React.lazy(() => import('./widgets/getting-started'));

const WIDGET_BODIES: Record<WidgetKind, React.LazyExoticComponent<React.ComponentType<WidgetBodyProps>>> = {
  recentlyAdded: RecentlyAddedWidget,
  bookmarks: BookmarksWidget,
  quickLinks: QuickLinksWidget,
  gettingStarted: GettingStartedWidget,
};

const sizeLabel = (size: WidgetSize) => translate(`landing.widget.size${size.charAt(0).toUpperCase()}${size.slice(1)}`);

/**
 * A widget id that cannot collide with a persisted placement.
 *
 * A per-mount counter is not safe here: the rail is rehydrated from `localStorage`, so the first widget of a
 * session would be `${kind}-1` again and `placeWidget` would replace the stored one instead of adding it.
 */
const createWidgetId = (kind: WidgetKind): string => {
  const cryptoApi = typeof globalThis.crypto === 'undefined' ? undefined : globalThis.crypto;
  if (cryptoApi && typeof cryptoApi.randomUUID === 'function') {
    return `${kind}-${cryptoApi.randomUUID()}`;
  }
  return `${kind}-${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 10)}`;
};

export interface WidgetShellProps {
  placement: WidgetPlacement;
  cards: IAppCard[];
  isEditing?: boolean;
  onRemove?: (id: string) => void;
  onMove?: (id: string, direction: WidgetMoveDirection) => void;
  onResize?: (id: string, size: WidgetSize) => void;
}

/**
 * One placed widget: chrome in customize mode, a lazy body otherwise. The body is `inert` while editing so
 * the card underneath can receive the gallery click and the widget's own controls cannot steal it.
 */
export function WidgetShell({ placement, cards, isEditing = false, onRemove, onMove, onResize }: WidgetShellProps) {
  const Body = WIDGET_BODIES[placement.kind];
  const title = translate(`landing.widget.kinds.${placement.kind}`);

  return (
    <article
      className={`landing-widget landing-widget--${placement.size}${isEditing ? ' landing-widget--editing' : ''}`}
      data-cy="landingWidget"
      data-widget-kind={placement.kind}
      data-slot={placement.slot ?? 0}
    >
      <header className="landing-widget-header">
        <h3 className="landing-widget-title">{title}</h3>
        {isEditing ? (
          <div className="landing-widget-tools">
            <Dropdown align="end">
              <Dropdown.Toggle
                id={`landing-widget-menu-${placement.id}`}
                size="sm"
                variant="outline-secondary"
                className="landing-widget-menu-toggle"
                aria-haspopup="menu"
                aria-label={translate('landing.widget.settings')}
                title={translate('landing.widget.settings')}
                data-cy="widgetMenu"
              >
                <FontAwesomeIcon icon="cog" aria-hidden="true" />
              </Dropdown.Toggle>
              <Dropdown.Menu role="menu" data-cy="widgetMenuList">
                <Dropdown.Item role="menuitem" onClick={() => onMove?.(placement.id, 'start')}>
                  {translate('landing.widget.moveStart')}
                </Dropdown.Item>
                <Dropdown.Item role="menuitem" onClick={() => onMove?.(placement.id, 'left')}>
                  {translate('landing.widget.moveLeft')}
                </Dropdown.Item>
                <Dropdown.Item role="menuitem" onClick={() => onMove?.(placement.id, 'right')}>
                  {translate('landing.widget.moveRight')}
                </Dropdown.Item>
                <Dropdown.Item role="menuitem" onClick={() => onMove?.(placement.id, 'end')}>
                  {translate('landing.widget.moveEnd')}
                </Dropdown.Item>
                <Dropdown.Divider />
                <Dropdown.Header>{translate('landing.widget.size')}</Dropdown.Header>
                {(['small', 'tall', 'wide'] as WidgetSize[]).map(size => (
                  <Dropdown.Item key={size} role="menuitem" active={size === placement.size} onClick={() => onResize?.(placement.id, size)}>
                    {sizeLabel(size)}
                  </Dropdown.Item>
                ))}
                <Dropdown.Divider />
                <Dropdown.Item role="menuitem" onClick={() => onRemove?.(placement.id)}>
                  {translate('landing.widget.remove')}
                </Dropdown.Item>
              </Dropdown.Menu>
            </Dropdown>
            <button
              type="button"
              className="landing-widget-remove"
              onClick={() => onRemove?.(placement.id)}
              aria-label={translate('landing.widget.remove')}
              title={translate('landing.widget.remove')}
              data-cy="widgetRemove"
            >
              <FontAwesomeIcon icon="trash" aria-hidden="true" />
            </button>
          </div>
        ) : null}
      </header>

      <div className="landing-widget-body" data-cy="landingWidgetBody" inert={isEditing ? true : undefined}>
        <React.Suspense fallback={<p className="landing-widget-loading">{translate('landing.widget.loading')}</p>}>
          <Body placement={placement} cards={cards} />
        </React.Suspense>
      </div>
    </article>
  );
}

function UndoToast({ onUndo }: { onUndo: () => void }) {
  return (
    <div className="landing-widget-undo" data-cy="widgetUndoToast">
      <span>{translate('landing.widget.removed')}</span>
      <button type="button" className="btn btn-sm btn-link" onClick={onUndo}>
        {translate('landing.widget.undo')}
      </button>
    </div>
  );
}

export interface WidgetBoardProps {
  cards: IAppCard[];
  hasMore: boolean;
  loadMore: () => void;
  /** Landing `showEngagement` setting, forwarded to the cards. */
  showEngagement?: boolean;
  rail: WidgetRailState;
  isEditing: boolean;
  onRailChange: (rail: WidgetRailState) => void;
  onEditingChange: (editing: boolean) => void;
  /** Admins may replace a feed card's cover image; widget bodies stay read-only. */
  canEdit?: boolean;
  onCoverChange?: (card: IAppCard, file: File) => void;
  /** Kinds this build can render; persisted rails may still carry retired kinds. */
  availableKinds?: WidgetKind[];
  /** Resolved service availability keyed by lower-cased `serviceKey`, forwarded to the cards. */
  serviceStatuses?: ServiceStatusMap | null;
  /** Current user's authorities, forwarded to the cards' menus to filter internal links. */
  authorities?: string[];
}

/**
 * Feeding grid plus widget customization: the board renders the rail among the cards, owns the gallery,
 * the floating toolbar and the undo toast, while the caller keeps the persisted rail and edit state.
 */
export function WidgetBoard({
  cards,
  hasMore,
  loadMore,
  showEngagement = true,
  rail,
  isEditing,
  onRailChange,
  onEditingChange,
  availableKinds = WIDGET_KINDS,
  canEdit,
  onCoverChange,
  serviceStatuses,
  authorities,
}: WidgetBoardProps) {
  const [galleryOpen, setGalleryOpen] = useState(false);
  const [pickedSlot, setPickedSlot] = useState(0);

  useEffect(() => {
    if (!isEditing) {
      setGalleryOpen(false);
      return undefined;
    }

    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key !== 'Escape') {
        return;
      }
      event.preventDefault();
      // Escape closes the gallery first; a second Escape leaves customize mode.
      if (galleryOpen) {
        setGalleryOpen(false);
        return;
      }
      onEditingChange(false);
    };

    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [isEditing, galleryOpen, onEditingChange]);

  const handlePickSlot = useCallback((slot: number) => {
    setPickedSlot(slot);
    setGalleryOpen(true);
  }, []);

  const handleAdd = useCallback(
    (kind: WidgetKind, size: WidgetSize, keepOpen: boolean) => {
      const placement: WidgetPlacement = { id: createWidgetId(kind), kind, size };
      onRailChange(placeWidget(rail, placement, pickedSlot));

      if (keepOpen) {
        // "Add another" keeps the gallery open and targets the next card, mirroring the design.
        setPickedSlot(current => current + 1);
        return;
      }

      setGalleryOpen(false);
      onEditingChange(false);
    },
    [rail, pickedSlot, onRailChange, onEditingChange],
  );

  const handleRemove = useCallback(
    (id: string) => {
      const previous = rail;
      onRailChange(removeWidget(rail, id));
      toast.info(<UndoToast onUndo={() => onRailChange(previous)} />, { autoClose: 6000, closeOnClick: false });
    },
    [rail, onRailChange],
  );

  const handleMove = useCallback(
    (id: string, direction: WidgetMoveDirection) => {
      onRailChange(moveWidget(rail, id, direction, cards.length));
    },
    [rail, cards.length, onRailChange],
  );

  const handleResize = useCallback(
    (id: string, size: WidgetSize) => {
      onRailChange({ ...rail, widgets: rail.widgets.map(widget => (widget.id === id ? { ...widget, size } : widget)) });
    },
    [rail, onRailChange],
  );

  const handleHide = useCallback(() => {
    onRailChange({ ...rail, hidden: true });
    onEditingChange(false);
  }, [rail, onRailChange, onEditingChange]);

  const widgets = visibleWidgets(rail, availableKinds);

  return (
    <>
      <AppCardGrid
        items={cards}
        hasMore={hasMore}
        loadMore={loadMore}
        showEngagement={showEngagement}
        widgets={widgets}
        isEditing={isEditing}
        onPickSlot={handlePickSlot}
        canEdit={canEdit}
        onCoverChange={onCoverChange}
        serviceStatuses={serviceStatuses}
        authorities={authorities}
        renderWidget={placement => (
          <WidgetShell
            placement={placement}
            cards={cards}
            isEditing={isEditing}
            onRemove={handleRemove}
            onMove={handleMove}
            onResize={handleResize}
          />
        )}
      />

      {isEditing ? (
        <div
          className="landing-widget-toolbar"
          role="toolbar"
          aria-label={translate('landing.widget.toolbarPrompt')}
          data-cy="widgetToolbar"
        >
          <p className="landing-widget-toolbar-prompt">{translate('landing.widget.toolbarPrompt')}</p>
          <div className="landing-widget-toolbar-actions">
            <button type="button" className="btn btn-outline-secondary" onClick={handleHide} data-cy="widgetHide">
              {translate('landing.widget.hide')}
            </button>
            <button type="button" className="btn btn-primary" onClick={() => onEditingChange(false)} data-cy="widgetDone">
              {translate('landing.widget.done')}
            </button>
          </div>
        </div>
      ) : null}

      <WidgetGallery open={galleryOpen} onClose={() => setGalleryOpen(false)} onAdd={handleAdd} />
    </>
  );
}

export default WidgetBoard;
