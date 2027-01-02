import React, { useCallback, useEffect, useRef, useState } from 'react';
import { Button } from 'react-bootstrap';
import { translate } from 'react-jhipster';
import { useNavigate, useSearchParams } from 'react-router';

import { useAppDispatch, useAppSelector } from 'app/config/store';

import type { Coordinates, OfferSummary } from '../api/types';
import {
  filtersFromSearchParams,
  filtersToSearchParams,
  hasActiveFilters,
  type BrowseFilters,
  type InsightFilterItem,
  type InsightFilterKind,
} from '../browse-filters';
import { CITY_CENTRES, DEFAULT_CITY, getLocalStorage, readLastLocation } from '../location';
import {
  applyInsightFilter,
  clearAllFilters,
  loadInsights,
  loadMoreNearby,
  loadNearby,
  loadTaxonomy,
  removeActiveFilter,
  setFallbackLocation,
  setFilters,
  setGeolocationCoords,
  setRadiusMetres,
  toggleDomainSelection,
  toggleOfferTypeSelection,
} from '../store/browse-slice';
import ActiveFilterChips from './ActiveFilterChips';
import FacetFilterPanel from './FacetFilterPanel';
import LocationFallbackNotice from './LocationFallbackNotice';
import OfferInsights from './OfferInsights';
import RadiusSlider from './RadiusSlider';
import ResultCard from './ResultCard';

const GEOLOCATION_OPTIONS: PositionOptions = {
  timeout: 5000,
  maximumAge: 300000,
};

const SKELETON_COUNT = 6;
export const RADIUS_DEBOUNCE_MS = 300;

type OfferGroup = 'nearby' | 'online' | 'unmatched';

const GROUP_META: Record<OfferGroup, { titleKey: string; cy: string }> = {
  nearby: { titleKey: 'mfgBrowse.results.nearbyHeading', cy: 'results-nearby' },
  online: { titleKey: 'mfgBrowse.results.onlineHeading', cy: 'results-online' },
  unmatched: { titleKey: 'mfgBrowse.results.unmatchedHeading', cy: 'results-unmatched' },
};

const filtersContentKey = (filters: BrowseFilters): string =>
  JSON.stringify([filters.category, filters.offerTypes, filters.merchantIds, filters.issuers, filters.brandKeys, filters.q.trim()]);

const baseRequestKeyFor = (filters: BrowseFilters, coords: Coordinates | null): string =>
  JSON.stringify([
    filters.category,
    filters.offerTypes,
    filters.merchantIds,
    filters.issuers,
    filters.brandKeys,
    filters.q.trim(),
    coords?.lat ?? null,
    coords?.lon ?? null,
  ]);

const requestKeyFor = (filters: BrowseFilters, coords: Coordinates | null, radiusMetres: number): string =>
  JSON.stringify([baseRequestKeyFor(filters, coords), radiusMetres]);

const offerForGroup = (offer: OfferSummary, group: OfferGroup): OfferSummary => {
  const anchorMissing = !offer.anchorType || offer.anchorType === 'NONE';
  if (group === 'unmatched' || (group === 'online' && anchorMissing)) {
    return { ...offer, distanceMetres: null };
  }
  return offer;
};

export const BrowseResults = () => {
  const dispatch = useAppDispatch();
  const navigate = useNavigate();
  const [searchParams, setSearchParams] = useSearchParams();

  const locationSource = useAppSelector(state => state.browse.locationSource);
  const approximate = useAppSelector(state => state.browse.approximate);
  const coords = useAppSelector(state => state.browse.coords);
  const radiusMetres = useAppSelector(state => state.browse.radiusMetres);
  const filters = useAppSelector(state => state.browse.filters);
  const taxonomyTerms = useAppSelector(state => state.browse.taxonomyTerms);
  const facets = useAppSelector(state => state.browse.facets);
  const applied = useAppSelector(state => state.browse.applied);
  const nearby = useAppSelector(state => state.browse.nearby);
  const online = useAppSelector(state => state.browse.online);
  const unmatched = useAppSelector(state => state.browse.unmatched);
  const total = useAppSelector(state => state.browse.total);
  const returned = useAppSelector(state => state.browse.returned);
  const hasMore = useAppSelector(state => state.browse.hasMore);
  const loading = useAppSelector(state => state.browse.loading);
  const loadingMore = useAppSelector(state => state.browse.loadingMore);
  const error = useAppSelector(state => state.browse.error);
  const insights = useAppSelector(state => state.browse.insights);
  const insightsUnavailable = useAppSelector(state => state.browse.insightsUnavailable);
  const locale = useAppSelector(state => state.locale?.currentLocale || 'en');

  const mountedRef = useRef(false);
  const geolocationGenerationRef = useRef(0);
  const urlSyncReadyRef = useRef(false);
  const lastSeenSearchRef = useRef<string | null>(null);
  const pendingExternalUrlRef = useRef<{ search: string; contentKey: string } | null>(null);
  const reloadArmedRef = useRef(false);
  const lastHandledKeyRef = useRef<string | null>(null);
  const lastBaseKeyRef = useRef<string | null>(null);
  const radiusTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null);
  const nearbyLoadStartedRef = useRef(false);
  const insightsRequestedRef = useRef(false);
  const filtersRef = useRef(filters);
  const radiusRef = useRef(radiusMetres);
  filtersRef.current = filters;
  radiusRef.current = radiusMetres;
  const [drawerOpen, setDrawerOpen] = useState(false);

  const cancelRadiusDebounce = useCallback(() => {
    if (radiusTimerRef.current !== null) {
      clearTimeout(radiusTimerRef.current);
      radiusTimerRef.current = null;
    }
  }, []);

  const markHandled = useCallback((handledFilters: BrowseFilters, handledCoords: Coordinates | null, handledRadius: number) => {
    lastHandledKeyRef.current = requestKeyFor(handledFilters, handledCoords, handledRadius);
    lastBaseKeyRef.current = baseRequestKeyFor(handledFilters, handledCoords);
  }, []);

  const flushPendingRadiusReload = useCallback(() => {
    if (radiusTimerRef.current === null) {
      return;
    }
    clearTimeout(radiusTimerRef.current);
    radiusTimerRef.current = null;
    dispatch(loadNearby());
  }, [dispatch]);

  const fallbackToDefaultLocation = useCallback(() => {
    if (!mountedRef.current) {
      return;
    }
    const fallbackCoords = { ...CITY_CENTRES[DEFAULT_CITY] };
    cancelRadiusDebounce();
    dispatch(setFallbackLocation());
    markHandled(filtersRef.current, fallbackCoords, radiusRef.current);
    dispatch(loadNearby());
  }, [cancelRadiusDebounce, dispatch, markHandled]);

  const requestLocation = useCallback(() => {
    if (typeof navigator === 'undefined' || !navigator.geolocation) {
      fallbackToDefaultLocation();
      return;
    }
    const generation = geolocationGenerationRef.current + 1;
    geolocationGenerationRef.current = generation;
    try {
      navigator.geolocation.getCurrentPosition(
        position => {
          if (!mountedRef.current || geolocationGenerationRef.current !== generation) {
            return;
          }
          const { latitude, longitude } = position.coords;
          const nextCoords = { lat: latitude, lon: longitude };
          cancelRadiusDebounce();
          dispatch(setGeolocationCoords(nextCoords));
          markHandled(filtersRef.current, nextCoords, radiusRef.current);
          dispatch(loadNearby());
        },
        () => {
          if (!mountedRef.current || geolocationGenerationRef.current !== generation) {
            return;
          }
          fallbackToDefaultLocation();
        },
        GEOLOCATION_OPTIONS,
      );
    } catch {
      if (mountedRef.current && geolocationGenerationRef.current === generation) {
        fallbackToDefaultLocation();
      }
    }
  }, [cancelRadiusDebounce, dispatch, fallbackToDefaultLocation, markHandled]);

  useEffect(() => {
    if (mountedRef.current) {
      return;
    }
    mountedRef.current = true;

    const initialFilters = filtersFromSearchParams(searchParams);
    filtersRef.current = initialFilters;
    markHandled(initialFilters, null, radiusRef.current);
    dispatch(setFilters(initialFilters));
    dispatch(loadTaxonomy());

    const storedLocation = readLastLocation(getLocalStorage());
    if (storedLocation) {
      dispatch(setGeolocationCoords(storedLocation));
      markHandled(initialFilters, storedLocation, radiusRef.current);
      dispatch(loadNearby());
    } else {
      requestLocation();
    }

    return () => {
      mountedRef.current = false;
      geolocationGenerationRef.current += 1;
      cancelRadiusDebounce();
    };
  }, []);

  // Insights load lazily after the first nearby search settles, so they never compete with the hot search path.
  useEffect(() => {
    if (loading) {
      nearbyLoadStartedRef.current = true;
      return;
    }
    if (!nearbyLoadStartedRef.current || insightsRequestedRef.current) {
      return;
    }
    insightsRequestedRef.current = true;
    dispatch(loadInsights());
  }, [loading, dispatch]);

  // Browser back/forward or external URL changes hydrate filters; the reload effect then refetches from offset 0.
  useEffect(() => {
    const search = searchParams.toString();
    if (lastSeenSearchRef.current === null) {
      lastSeenSearchRef.current = search;
      return;
    }
    if (lastSeenSearchRef.current === search) {
      return;
    }
    lastSeenSearchRef.current = search;
    const parsed = filtersFromSearchParams(searchParams);
    const parsedKey = filtersContentKey(parsed);
    if (parsedKey !== filtersContentKey(filtersRef.current)) {
      // Remember the external target so the mirror effect does not overwrite it with the stale filters of this render.
      pendingExternalUrlRef.current = { search, contentKey: parsedKey };
      dispatch(setFilters(parsed));
    }
  }, [searchParams, dispatch]);

  useEffect(() => {
    if (!urlSyncReadyRef.current) {
      urlSyncReadyRef.current = true;
      return;
    }
    const search = searchParams.toString();
    const currentContentKey = filtersContentKey(filters);
    const pending = pendingExternalUrlRef.current;
    if (pending) {
      if (pending.search === search) {
        if (currentContentKey === pending.contentKey) {
          pendingExternalUrlRef.current = null;
        }
        return;
      }
      pendingExternalUrlRef.current = null;
    }
    const next = filtersToSearchParams(filters);
    if (next.toString() !== search) {
      setSearchParams(next, { replace: true });
    }
  }, [filters, searchParams, setSearchParams]);

  // Single reload source for filters, location and radius (including non-handler mutations such as insights or popstate).
  useEffect(() => {
    if (!reloadArmedRef.current) {
      reloadArmedRef.current = true;
      return;
    }
    const baseKey = baseRequestKeyFor(filters, coords);
    const key = requestKeyFor(filters, coords, radiusMetres);
    if (key === lastHandledKeyRef.current) {
      return;
    }
    if (baseKey === lastBaseKeyRef.current) {
      cancelRadiusDebounce();
      lastHandledKeyRef.current = key;
      radiusTimerRef.current = setTimeout(() => {
        radiusTimerRef.current = null;
        dispatch(loadNearby());
      }, RADIUS_DEBOUNCE_MS);
      return;
    }
    cancelRadiusDebounce();
    lastHandledKeyRef.current = key;
    lastBaseKeyRef.current = baseKey;
    dispatch(loadNearby());
  }, [filters, coords, radiusMetres, dispatch, cancelRadiusDebounce]);

  const handleRadiusChange = (km: number) => {
    dispatch(setRadiusMetres(km * 1000));
  };

  const handleClearFilters = () => {
    if (!hasActiveFilters(filtersRef.current)) {
      dispatch(clearAllFilters());
      dispatch(loadNearby());
      return;
    }
    dispatch(clearAllFilters());
  };

  const handleToggleCategory = (code: string) => {
    dispatch(toggleDomainSelection(code));
  };

  const handleToggleOfferType = (code: string) => {
    dispatch(toggleOfferTypeSelection(code));
  };

  const handleRemoveFilter = (kind: keyof BrowseFilters, value?: string | number) => {
    dispatch(removeActiveFilter(kind, value));
  };

  const handleCloseDrawer = useCallback(() => {
    setDrawerOpen(false);
  }, []);

  const handleOpen = (id: number) => {
    navigate(`offers/${id}`);
  };

  const handleApplyInsight = (kind: InsightFilterKind, item: InsightFilterItem) => {
    dispatch(applyInsightFilter(kind, item));
    const results = document.getElementById('browse-results');
    results?.scrollIntoView?.({ behavior: 'smooth', block: 'start' });
  };

  const showSkeletons = loading && nearby.length === 0 && online.length === 0 && unmatched.length === 0;
  const showEmpty = !loading && !error && total === 0;
  const showFallbackNotice = approximate && locationSource === 'default';
  const catalogueTotal = insights?.totalOffers ?? total;

  const renderGroup = (group: OfferGroup, offers: OfferSummary[]) => {
    if (offers.length === 0) {
      return null;
    }
    const { titleKey, cy } = GROUP_META[group];
    const heading = translate(titleKey) as string;
    return (
      <section key={group} className="browse-results__section mb-4" data-cy={cy} aria-label={heading}>
        <h2 className="h5 mb-3">{heading}</h2>
        <div className="browse-card-list row g-3">
          {offers.map(offer => (
            <div className="col-12 col-md-6 col-xl-4" key={`${group}-${offer.id}`}>
              <ResultCard offer={offerForGroup(offer, group)} locale={locale} onOpen={handleOpen} />
            </div>
          ))}
        </div>
      </section>
    );
  };

  return (
    <div id="browse-results" className="browse-results" data-testid="browse-results" data-cy="browse-results">
      <header className="browse-results__header d-flex flex-wrap justify-content-between align-items-start gap-3 mb-3">
        <div>
          <h1 className="mb-1">{translate('mfgBrowse.title')}</h1>
          {showFallbackNotice ? (
            <LocationFallbackNotice onRetry={requestLocation} />
          ) : (
            <p className="text-body-secondary mb-0" data-cy="location-status">
              {translate(locationSource === 'geolocation' ? 'mfgBrowse.location.active' : 'mfgBrowse.location.fallback')}
            </p>
          )}
        </div>
        <div className="browse-results__summary text-body-secondary" data-cy="results-total">
          {translate('mfgBrowse.results.summary', { nearby: nearby.length, total: catalogueTotal })}
        </div>
      </header>

      <div className="browse-results__toolbar d-flex flex-wrap align-items-center gap-3 mb-3">
        <div className="browse-results__radius flex-grow-1">
          <RadiusSlider valueKm={radiusMetres / 1000} onChange={handleRadiusChange} onCommit={flushPendingRadiusReload} />
        </div>
        <Button
          type="button"
          variant="outline-secondary"
          size="sm"
          className="browse-results__filters-toggle d-lg-none"
          aria-expanded={drawerOpen}
          aria-controls={drawerOpen ? 'browse-mobile-filters' : undefined}
          onClick={() => setDrawerOpen(true)}
          data-cy="filters-open"
        >
          {translate('mfgBrowse.filters.open') as string}
        </Button>
      </div>

      <div className="browse-results__layout">
        <aside
          className="browse-results__rail d-none d-lg-block"
          data-testid="browse-filter-rail"
          aria-label={translate('mfgBrowse.filters.title') as string}
        >
          {drawerOpen ? null : (
            <FacetFilterPanel
              terms={taxonomyTerms}
              facets={facets}
              filters={filters}
              onToggleCategory={handleToggleCategory}
              onToggleOfferType={handleToggleOfferType}
              onRemoveFilter={handleRemoveFilter}
              onClearAll={handleClearFilters}
              locale={locale}
              showActiveChips={false}
            />
          )}
        </aside>

        <div className="browse-results__main">
          <div className="browse-results__chips" data-testid="browse-active-chips">
            <ActiveFilterChips
              filters={filters}
              terms={taxonomyTerms}
              applied={applied}
              locale={locale}
              onRemove={handleRemoveFilter}
              onClearAll={handleClearFilters}
            />
          </div>

          {!insightsUnavailable && insights ? (
            <OfferInsights insights={insights} locale={locale} terms={taxonomyTerms} onApplyFilter={handleApplyInsight} />
          ) : null}

          <p className="browse-results__count text-body-secondary" aria-live="polite" aria-atomic="true" data-cy="results-count">
            {translate('mfgBrowse.results.showing', { returned, total })}
          </p>

          {showSkeletons ? (
            <div className="browse-results__skeletons" role="status" data-cy="browse-loading">
              <span className="visually-hidden">{translate('mfgBrowse.results.loading')}</span>
              <div className="browse-card-list row g-3" aria-hidden="true">
                {Array.from({ length: SKELETON_COUNT }).map((_, index) => (
                  <div className="col-12 col-md-6 col-xl-4" key={index}>
                    <div className="card browse-result-card browse-skeleton" data-testid="offer-skeleton" data-cy="offer-skeleton">
                      <div className="card-body">
                        <div className="browse-skeleton__line browse-skeleton__line--title" />
                        <div className="browse-skeleton__line" />
                        <div className="browse-skeleton__line browse-skeleton__line--short" />
                      </div>
                    </div>
                  </div>
                ))}
              </div>
            </div>
          ) : null}

          {error ? (
            <div
              className="browse-results__error alert alert-danger d-flex flex-wrap align-items-center gap-3"
              role="alert"
              data-cy="browse-error"
            >
              <span>{translate('mfgBrowse.results.error')}</span>
              <Button type="button" size="sm" variant="outline-danger" onClick={() => dispatch(loadNearby())} data-cy="results-retry">
                {translate('mfgBrowse.results.retry')}
              </Button>
            </div>
          ) : null}

          {showEmpty ? (
            <div className="browse-results__empty card" data-cy="results-empty">
              <div className="card-body d-flex flex-column gap-2 align-items-start">
                <h2 className="h5 mb-0">{translate('mfgBrowse.results.noOffersNearby')}</h2>
                <p className="mb-0">{translate('mfgBrowse.results.widenRadiusHint')}</p>
                <p className="mb-0">{translate('mfgBrowse.results.clearFiltersHint')}</p>
                <Button type="button" size="sm" variant="outline-secondary" onClick={handleClearFilters} data-cy="results-clear-filters">
                  {translate('mfgBrowse.results.clearFilters')}
                </Button>
              </div>
            </div>
          ) : null}

          {renderGroup('nearby', nearby)}
          {renderGroup('online', online)}
          {renderGroup('unmatched', unmatched)}

          {hasMore ? (
            <div className="browse-results__load-more d-flex justify-content-center mt-3">
              <Button
                type="button"
                variant="outline-primary"
                disabled={loadingMore}
                onClick={() => dispatch(loadMoreNearby())}
                data-cy="load-more"
              >
                {translate('mfgBrowse.results.loadMore')}
              </Button>
            </div>
          ) : null}
        </div>
      </div>

      {drawerOpen ? (
        <FacetFilterPanel
          terms={taxonomyTerms}
          facets={facets}
          filters={filters}
          onToggleCategory={handleToggleCategory}
          onToggleOfferType={handleToggleOfferType}
          onRemoveFilter={handleRemoveFilter}
          onClearAll={handleClearFilters}
          locale={locale}
          open
          onClose={handleCloseDrawer}
          showActiveChips={false}
        />
      ) : null}
    </div>
  );
};

export default BrowseResults;
