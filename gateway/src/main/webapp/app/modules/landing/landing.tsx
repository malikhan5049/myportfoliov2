import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { translate } from 'react-jhipster';

import { useAppDispatch, useAppSelector } from 'app/config/store';
import { getEntities, partialUpdateEntity, reset } from 'app/entities/app-card/app-card.reducer';
import type { IAppCard } from 'app/shared/model/app-card.model';
import { Authority } from 'app/shared/jhipster/constants';

import { AdminAppForm } from './admin-app-form';
import { readCoverAsDataUrl } from './cover-upload';
import { LandingBar } from './landing-bar';
import { SettingsDrawer, readStoredLandingSettings } from './settings-drawer';
import { AppShell } from './landing-shell';
import { ALL_CLASSIFICATIONS, DEFAULT_LANDING_SETTINGS, LANDING_PAGE_SIZE, type LandingSettings } from './landing-settings';
import { WidgetBoard } from './widget-mode';
import { persistWidgetRail, readWidgetRail, type WidgetRailState } from './widget-rail';
import { useServiceStatus } from './use-service-status';
import { sortCardsByStatusThenDate } from './card-sort';

import './landing.scss';

// Keep the settings contract reachable from the module path other landing tasks import.
export { ALL_CLASSIFICATIONS, DEFAULT_LANDING_SETTINGS, LANDING_PAGE_SIZE } from './landing-settings';
export type { LandingDensity, LandingSettings } from './landing-settings';

const FEED_SORT = 'addedDate,desc';

/** Merges freshly loaded entities into the loaded feed, de-duplicating by id. */
const mergeCards = (current: IAppCard[], incoming: IAppCard[]): IAppCard[] => {
  if (incoming.length === 0) {
    return current;
  }
  const merged = new Map<number, IAppCard>();
  for (const card of [...current, ...incoming]) {
    if (card.id != null) {
      merged.set(card.id, card);
    }
  }
  return [...merged.values()];
};

/** Reads the `rel="next"` page number out of the generated API's Link header. */
const parseNextPage = (linkHeader?: string | null): number | null => {
  if (!linkHeader) {
    return null;
  }
  for (const part of linkHeader.split(',')) {
    const match = part.match(/<([^>]+)>\s*;\s*rel="?next"?/);
    if (match) {
      try {
        const page = new URL(match[1], 'http://localhost').searchParams.get('page');
        return page === null ? null : Number(page);
      } catch {
        return null;
      }
    }
  }
  return null;
};

export function Landing() {
  const dispatch = useAppDispatch();
  const entities = useAppSelector(state => state.gateway.appCard.entities);
  const loading = useAppSelector(state => state.gateway.appCard.loading);
  const account = useAppSelector(state => state.authentication.account);
  // The page's only service-status fetch: one GET on mount, no polling or refresh.
  const serviceStatuses = useServiceStatus();
  // R26: the feed reads the optional `landingSettings.settings` slice. The drawer persists the same
  // contract to `portfolio-landing-settings`, so overlay the stored values on that slice instead of
  // introducing a second settings store.
  const providedSettings = useAppSelector(
    state => (state as typeof state & { landingSettings?: { settings?: LandingSettings } }).landingSettings?.settings,
  );
  const [storedSettings, setStoredSettings] = useState<LandingSettings | null>(readStoredLandingSettings);
  const settings = storedSettings ?? providedSettings ?? DEFAULT_LANDING_SETTINGS;

  const [cards, setCards] = useState<IAppCard[]>([]);
  const [hasMore, setHasMore] = useState(false);
  const [query, setQuery] = useState('');
  const [addingApp, setAddingApp] = useState(false);
  const [settingsOpen, setSettingsOpen] = useState(false);
  const [coverError, setCoverError] = useState(false);
  // The widget rail is a versioned `localStorage` document (no Redux slice): the stored list is the write
  // base and the board derives what it can render. Editing is view state, never persisted.
  const [widgetRail, setWidgetRail] = useState<WidgetRailState>(readWidgetRail);
  const [widgetEditing, setWidgetEditing] = useState(false);
  const nextPageRef = useRef(0);
  // The appCard slice outlives navigation, so the entities present on the first render belong
  // to the previous visit. Remember that exact array and never merge it into a fresh feed.
  const staleEntitiesRef = useRef<IAppCard[] | null>(entities);

  const initialClassification =
    settings.defaultClassification && settings.defaultClassification !== ALL_CLASSIFICATIONS
      ? settings.defaultClassification
      : ALL_CLASSIFICATIONS;
  const [active, setActive] = useState(initialClassification);

  const loadPage = useCallback(
    async (page: number) => {
      try {
        const response = await dispatch(getEntities({ page, size: LANDING_PAGE_SIZE, sort: FEED_SORT })).unwrap();
        const nextPage = parseNextPage(response.headers?.['link'] ?? response.headers?.['Link']);
        nextPageRef.current = nextPage ?? page;
        setHasMore(nextPage !== null);
      } catch {
        setHasMore(false);
      }
    },
    [dispatch],
  );

  useEffect(() => {
    // Clear the previous visit's pages before page 0 lands, otherwise page-2 cards are merged
    // ahead of the first page and the feed opens misordered.
    dispatch(reset());
    nextPageRef.current = 0;
    setHasMore(false);
    void loadPage(0);
  }, [dispatch, loadPage]);

  useEffect(() => {
    if (entities === staleEntitiesRef.current) {
      return;
    }
    setCards(current => mergeCards(current, entities));
  }, [entities]);

  const isAdmin = account?.authorities?.includes(Authority.ADMIN) ?? false;

  // Every classification the loaded feed knows about, hidden ones included: the drawer must be able
  // to tick a classification it already hides, otherwise a saved hide could never be undone.
  const knownClassifications = useMemo(() => {
    const seen = new Set<string>();
    for (const card of cards) {
      const classification = card.classification?.trim();
      if (classification) {
        seen.add(classification);
      }
    }
    return [...seen].sort((left, right) => left.localeCompare(right));
  }, [cards]);

  const classifications = useMemo(
    () => knownClassifications.filter(classification => !settings.hiddenClassifications.includes(classification)),
    [knownClassifications, settings.hiddenClassifications],
  );

  const visibleCards = useMemo(() => {
    const needle = query.trim().toLowerCase();
    const filtered = cards.filter(card => {
      // The stored settings value is trimmed, so an untrimmed classification must be trimmed before
      // comparison or a hidden classification silently keeps its whitespace-padded cards visible.
      const classification = card.classification?.trim();
      if (classification && settings.hiddenClassifications.includes(classification)) {
        return false;
      }
      if (active !== ALL_CLASSIFICATIONS && card.classification !== active) {
        return false;
      }
      if (needle) {
        const haystack = [card.title, card.tags, card.developerName, card.classification].filter(Boolean).join(' ').toLowerCase();
        if (!haystack.includes(needle)) {
          return false;
        }
      }
      return true;
    });
    return sortCardsByStatusThenDate(filtered, serviceStatuses);
  }, [cards, active, query, settings.hiddenClassifications, serviceStatuses]);

  const loadMore = useCallback(() => {
    void loadPage(nextPageRef.current);
  }, [loadPage]);

  const closeAddApp = useCallback(() => setAddingApp(false), []);

  // The new card must reach the feed immediately, so rewind and reload page 0. `mergeCards` is
  // append-only, so the cleared feed and the generated slice's `reset()` both have to happen
  // before the reload, otherwise the new card (sorted `addedDate,desc` by the API) lands last.
  const handleAppCreated = useCallback(() => {
    setAddingApp(false);
    setCards([]);
    dispatch(reset());
    nextPageRef.current = 0;
    setHasMore(false);
    void loadPage(0);
  }, [dispatch, loadPage]);

  const handleCoverChange = useCallback(
    async (card: IAppCard, file: File) => {
      if (card.id == null) {
        return;
      }
      try {
        const coverImageUrl = await readCoverAsDataUrl(file);
        // `@Valid` on PATCH validates every @NotNull field, so a two-key body would 400.
        // The feed card is a complete entity from the API; send it whole with the new cover.
        const result = await dispatch(partialUpdateEntity({ ...card, coverImageUrl }));
        setCoverError(partialUpdateEntity.rejected.match(result));
      } catch {
        setCoverError(true);
      }
    },
    [dispatch],
  );

  const openSettings = useCallback(() => setSettingsOpen(true), []);
  const cancelSettings = useCallback(() => setSettingsOpen(false), []);

  const handleRailChange = useCallback((next: WidgetRailState) => {
    setWidgetRail(next);
    persistWidgetRail(next);
  }, []);

  // Customizing a hidden rail first reveals it, otherwise the cards would be picked for invisible widgets.
  const startWidgetCustomize = useCallback(() => {
    if (widgetRail.hidden) {
      handleRailChange({ ...widgetRail, hidden: false });
    }
    setWidgetEditing(true);
  }, [widgetRail, handleRailChange]);

  // Saving applies the drawer's draft to the feed. The chip the user is browsing survives unless it
  // just became hidden, so tweaking density/engagement does not silently reset the filter; `'all'` is
  // the no-filter sentinel (R23) and a saved default that is itself hidden opens to it too.
  const handleSettingsSaved = useCallback((next: LandingSettings) => {
    setStoredSettings(next);
    setSettingsOpen(false);
    setActive(current => (current !== ALL_CLASSIFICATIONS && next.hiddenClassifications.includes(current) ? ALL_CLASSIFICATIONS : current));
  }, []);

  return (
    <AppShell>
      <section className={`landing landing--${settings.density}`} data-cy="landing">
        <div className="landing-topbar">
          <header className="landing-header">
            <h1 className="landing-title">{translate('landing.title')}</h1>
            <p className="landing-subtitle">{translate('landing.subtitle')}</p>
          </header>

          <LandingBar
            classifications={classifications}
            active={active}
            onSelect={setActive}
            isAdmin={isAdmin}
            onAddApp={() => setAddingApp(true)}
            onOpenSettings={openSettings}
            onCustomizeWidgets={startWidgetCustomize}
            widgetsHidden={widgetRail.hidden === true}
            query={query}
            onQuery={setQuery}
          />
        </div>

        <SettingsDrawer
          open={settingsOpen}
          settings={settings}
          classifications={knownClassifications}
          onCancel={cancelSettings}
          onSave={handleSettingsSaved}
        />

        {addingApp ? <AdminAppForm onClose={closeAddApp} onCreated={handleAppCreated} /> : null}

        {visibleCards.length === 0 && !loading ? (
          <p className="landing-empty" data-cy="landingEmpty">
            {translate('landing.bar.empty')}
          </p>
        ) : null}

        {coverError ? (
          <div className="alert alert-danger" role="alert" data-cy="landingCoverError">
            {translate('landing.card.coverUploadError')}
          </div>
        ) : null}

        <WidgetBoard
          cards={visibleCards}
          hasMore={hasMore}
          loadMore={loadMore}
          serviceStatuses={serviceStatuses}
          showEngagement={settings.showEngagement}
          rail={widgetRail}
          isEditing={widgetEditing}
          onRailChange={handleRailChange}
          onEditingChange={setWidgetEditing}
          canEdit={isAdmin}
          onCoverChange={handleCoverChange}
          authorities={account?.authorities}
        />
      </section>
    </AppShell>
  );
}

export default Landing;
