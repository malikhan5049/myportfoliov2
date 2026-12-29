import React from 'react';
import { configureStore } from '@reduxjs/toolkit';
import axios from 'axios';
import { Provider } from 'react-redux';
import { TranslatorContext, translate } from 'react-jhipster';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router';
import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import localeReducer from 'app/shared/reducers/locale';

import arBrowse from '../../../../i18n/ar-ly/mfgBrowse.json';
import enBrowse from '../../../../i18n/en/mfgBrowse.json';
import type { NearbySearchResponse, OfferSummary } from '../api/types';
import browseReducer, { setFilters } from '../store/browse-slice';
import BrowseResults from './BrowseResults';

const NEARBY_URL = '/services/mfg/api/offers/nearby';
const TAXONOMY_URL = '/services/mfg/api/public/offers/taxonomy';
const INSIGHTS_URL = '/services/mfg/api/offers/insights';
const LOCATION_STORAGE_KEY = 'mfg.browse.location';

const makeOffer = (overrides: Partial<OfferSummary> = {}): OfferSummary => ({
  id: 1,
  offerKey: 'offer-1',
  titleEn: 'Coffee deal',
  titleAr: 'عرض قهوة',
  category: 'DINING',
  channel: 'IN_STORE',
  sourceUrl: 'https://example.test/offer-1',
  lastVerifiedAt: '2026-12-01T00:00:00Z',
  ...overrides,
});

const makeResponse = (overrides: Partial<NearbySearchResponse> = {}): NearbySearchResponse => ({
  nearby: [],
  online: [],
  unmatched: [],
  centreLatitude: 24.7136,
  centreLongitude: 46.6753,
  radiusMetres: 10000,
  total: 0,
  returned: 0,
  hasMore: false,
  nextOffset: 0,
  marketResolved: true,
  resolvedCountry: 'SA',
  taxonomyVersion: 1,
  applied: { category: [], offerTypes: [], merchantIds: [], issuers: [] },
  facets: { domain: [], offerType: [] },
  ...overrides,
});

type NearbyHandler = (params: Record<string, unknown>, callIndex: number) => Promise<{ data: NearbySearchResponse }>;

const mockApi = (handler: NearbyHandler) => {
  let nearbyCallCount = 0;
  return vi.spyOn(axios, 'get').mockImplementation(((url: string, config?: { params?: Record<string, unknown> }) => {
    if (url === NEARBY_URL) {
      const callIndex = nearbyCallCount;
      nearbyCallCount += 1;
      return handler(config?.params ?? {}, callIndex);
    }
    if (url === TAXONOMY_URL) {
      return Promise.resolve({ data: [] });
    }
    if (url === INSIGHTS_URL) {
      return Promise.resolve({ data: null });
    }
    return Promise.reject(new Error(`unexpected GET ${url}`));
  }) as never);
};

const nearbyParams = (spy: { mock: { calls: readonly (readonly unknown[])[] } }): Record<string, unknown>[] =>
  spy.mock.calls
    .filter(call => call[0] === NEARBY_URL)
    .map(call => {
      const config = call[1] as { params?: Record<string, unknown> } | undefined;
      return config?.params ?? {};
    });

const deferred = <T,>() => {
  let resolve!: (value: T) => void;
  let reject!: (reason?: unknown) => void;
  const promise = new Promise<T>((res, rej) => {
    resolve = res;
    reject = rej;
  });
  return { promise, resolve, reject };
};

type PositionSuccess = (position: { coords: { latitude: number; longitude: number } }) => void;
type PositionError = (reason?: unknown) => void;

const installGeolocation = (impl?: (success: PositionSuccess, error: PositionError) => void) => {
  const getCurrentPosition = vi.fn(impl ?? (() => undefined));
  Object.defineProperty(navigator, 'geolocation', {
    value: impl ? { getCurrentPosition } : undefined,
    configurable: true,
  });
  return getCurrentPosition;
};

const LocationProbe = () => {
  const location = useLocation();
  return <div data-testid="location-search">{location.search}</div>;
};

const renderResults = (initialEntry = '/browse') => {
  const store = configureStore({ reducer: { browse: browseReducer, locale: localeReducer } });
  return {
    store,
    ...render(
      <Provider store={store}>
        <MemoryRouter initialEntries={[initialEntry]}>
          <LocationProbe />
          <Routes>
            <Route path="/browse/*" element={<BrowseResults />} />
          </Routes>
        </MemoryRouter>
      </Provider>,
    ),
  };
};

beforeEach(() => {
  localStorage.clear();
  TranslatorContext.registerTranslations('en', enBrowse);
  TranslatorContext.registerTranslations('ar-ly', arBrowse);
  TranslatorContext.setLocale('en');
  installGeolocation(undefined);
});

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
  localStorage.clear();
  TranslatorContext.setLocale('en');
});

describe('BrowseResults', () => {
  it('renders cards-only browse with radius slider label Within 10 km, count Showing 50 of 342 offers and no map toggle or city list', async () => {
    const response = makeResponse({
      nearby: [makeOffer({ id: 1, channel: 'IN_STORE', distanceMetres: 800, anchorType: 'BRANCH' })],
      total: 342,
      returned: 50,
      hasMore: true,
      nextOffset: 50,
    });
    mockApi(() => Promise.resolve({ data: response }));

    renderResults();

    await waitFor(() => expect(screen.getByText('Coffee deal')).toBeTruthy());

    expect(screen.queryByTestId('offer-map')).toBeNull();
    expect(screen.queryByText(/map/i)).toBeNull();
    expect(screen.queryByRole('combobox')).toBeNull();
    expect(screen.queryByRole('button', { name: /map/i })).toBeNull();
    expect(screen.getByTestId('browse-filter-rail')).toBeTruthy();
    expect(screen.getByText('Within 10 km')).toBeTruthy();
    expect(screen.getByText('Showing 50 of 342 offers')).toBeTruthy();
    expect(document.querySelector('[data-cy="results-count"]')?.getAttribute('aria-live')).toBe('polite');
    expect(screen.getByText('342 offers found')).toBeTruthy();
  });

  it('renders all three groups nearby online unmatched and never shows distance on unmatched or online without anchor', async () => {
    const response = makeResponse({
      nearby: [makeOffer({ id: 1, titleEn: 'Nearby coffee', channel: 'IN_STORE', distanceMetres: 800, anchorType: 'BRANCH' })],
      online: [makeOffer({ id: 2, titleEn: 'Online flight', channel: 'ONLINE', distanceMetres: 650, anchorType: 'NONE' })],
      unmatched: [makeOffer({ id: 3, titleEn: 'Loose offer', channel: 'IN_STORE', distanceMetres: 700, anchorType: 'NONE' })],
      total: 3,
      returned: 3,
    });
    mockApi(() => Promise.resolve({ data: response }));

    renderResults();

    await waitFor(() => expect(screen.getByText('Loose offer')).toBeTruthy());

    const headings = screen
      .getAllByRole('heading', { level: 2 })
      .map(heading => heading.textContent)
      .filter(text => text !== (translate('mfgBrowse.filters.title') as string));
    expect(headings).toEqual([
      translate('mfgBrowse.results.nearbyHeading') as string,
      translate('mfgBrowse.results.onlineHeading') as string,
      translate('mfgBrowse.results.unmatchedHeading') as string,
    ]);

    const nearbySection = document.querySelector('[data-cy="results-nearby"]') as HTMLElement;
    const onlineSection = document.querySelector('[data-cy="results-online"]') as HTMLElement;
    const unmatchedSection = document.querySelector('[data-cy="results-unmatched"]') as HTMLElement;

    expect(within(nearbySection).getByText('Nearby coffee')).toBeTruthy();
    expect(within(nearbySection).getByText('800 m')).toBeTruthy();

    expect(within(onlineSection).getByText('Online flight')).toBeTruthy();
    expect(within(onlineSection).queryByText(/650/)).toBeNull();
    expect(onlineSection.querySelector('[data-cy="result-card-distance"]')).toBeNull();

    expect(within(unmatchedSection).getByText('Loose offer')).toBeTruthy();
    expect(within(unmatchedSection).queryByText(/700/)).toBeNull();
    expect(unmatchedSection.querySelector('[data-cy="result-card-distance"]')).toBeNull();
  });

  it('requests initial page of 50 and load more appends 50 via offset', async () => {
    const firstPage = makeResponse({
      nearby: [makeOffer({ id: 1, titleEn: 'First offer', distanceMetres: 800, anchorType: 'BRANCH' })],
      total: 100,
      returned: 50,
      hasMore: true,
      nextOffset: 50,
    });
    const secondPage = makeResponse({
      nearby: [makeOffer({ id: 2, titleEn: 'Second offer', distanceMetres: 900, anchorType: 'BRANCH' })],
      total: 100,
      returned: 52,
      hasMore: false,
      nextOffset: 52,
    });
    const getSpy = mockApi((_params, callIndex) => Promise.resolve({ data: callIndex === 0 ? firstPage : secondPage }));

    renderResults();

    await waitFor(() => expect(screen.getByText('First offer')).toBeTruthy());
    expect(nearbyParams(getSpy)[0]).toEqual(expect.objectContaining({ limit: 50, radius: 10000 }));
    expect(nearbyParams(getSpy)[0].offset ?? 0).toBe(0);

    fireEvent.click(screen.getByRole('button', { name: translate('mfgBrowse.results.loadMore') as string }));

    await waitFor(() => expect(screen.getByText('Second offer')).toBeTruthy());
    expect(nearbyParams(getSpy).length).toBe(2);
    expect(nearbyParams(getSpy)[1]).toEqual(expect.objectContaining({ offset: 50, limit: 50 }));

    const cardTitles = Array.from(document.querySelectorAll('[data-cy="offer-title"]')).map(node => node.textContent);
    expect(cardTitles).toEqual(['First offer', 'Second offer']);
    expect(screen.queryByRole('button', { name: translate('mfgBrowse.results.loadMore') as string })).toBeNull();
  });

  it('radius slider changes query radius in metres and resets offset to 0', async () => {
    const getSpy = mockApi(() => Promise.resolve({ data: makeResponse({ nearby: [makeOffer()], total: 1, returned: 1 }) }));

    renderResults();

    await waitFor(() => expect(screen.getByText('Coffee deal')).toBeTruthy());

    fireEvent.change(screen.getByRole('slider'), { target: { value: '25' } });

    await waitFor(() => expect(nearbyParams(getSpy).length).toBe(2));
    const params = nearbyParams(getSpy)[1];
    expect(params).toEqual(expect.objectContaining({ radius: 25000, limit: 50 }));
    expect(params.offset ?? 0).toBe(0);
    expect(screen.getByText('Within 25 km')).toBeTruthy();
  });

  it('location denial falls back to Riyadh with approximate notice and retry action', async () => {
    let geoCalls = 0;
    const geoSpy = installGeolocation((success, error) => {
      geoCalls += 1;
      if (geoCalls === 1) {
        error(new Error('denied'));
      } else {
        success({ coords: { latitude: 21.5433, longitude: 39.1728 } });
      }
    });
    const getSpy = mockApi(() => Promise.resolve({ data: makeResponse({ nearby: [makeOffer()], total: 1, returned: 1 }) }));

    renderResults();

    await waitFor(() => expect(nearbyParams(getSpy).length).toBe(1));
    expect(nearbyParams(getSpy)[0]).toEqual(expect.objectContaining({ lat: 24.7136, lon: 46.6753, radius: 10000 }));
    expect(screen.getByTestId('location-fallback-notice')).toBeTruthy();

    fireEvent.click(screen.getByRole('button', { name: translate('mfgBrowse.location.useMyLocation') as string }));

    await waitFor(() => expect(nearbyParams(getSpy).length).toBe(2));
    expect(nearbyParams(getSpy)[1]).toEqual(expect.objectContaining({ lat: 21.5433, lon: 39.1728 }));
    await waitFor(() => expect(screen.queryByTestId('location-fallback-notice')).toBeNull());
    expect(geoSpy).toHaveBeenCalledTimes(2);
  });

  it('uses last approved location from localStorage before geolocation fallback', async () => {
    localStorage.setItem(LOCATION_STORAGE_KEY, JSON.stringify({ lat: 26.2172, lon: 50.1971 }));
    const geoSpy = installGeolocation(() => undefined);
    const getSpy = mockApi(() => Promise.resolve({ data: makeResponse({ nearby: [makeOffer()], total: 1, returned: 1 }) }));

    renderResults();

    await waitFor(() => expect(screen.getByText('Coffee deal')).toBeTruthy());
    expect(nearbyParams(getSpy)[0]).toEqual(expect.objectContaining({ lat: 26.2172, lon: 50.1971, radius: 10000 }));
    expect(geoSpy).not.toHaveBeenCalled();
    expect(screen.queryByTestId('location-fallback-notice')).toBeNull();
  });

  it('shows skeleton cards while loading', async () => {
    const pending = deferred<{ data: NearbySearchResponse }>();
    mockApi(() => pending.promise);

    renderResults();

    await waitFor(() => expect(screen.getAllByTestId('offer-skeleton').length).toBeGreaterThan(0));
    expect(screen.queryByRole('button', { name: translate('mfgBrowse.results.loadMore') as string })).toBeNull();

    act(() => {
      pending.resolve({ data: makeResponse({ nearby: [makeOffer()], total: 1, returned: 1 }) });
    });

    await waitFor(() => expect(screen.getByText('Coffee deal')).toBeTruthy());
    expect(screen.queryByTestId('offer-skeleton')).toBeNull();
  });

  it('retains previous results on error with retry', async () => {
    const getSpy = mockApi((_params, callIndex) => {
      if (callIndex === 1) {
        return Promise.reject(new Error('network down'));
      }
      const offer = callIndex === 0 ? makeOffer({ id: 1, titleEn: 'Old offer' }) : makeOffer({ id: 2, titleEn: 'New offer' });
      return Promise.resolve({ data: makeResponse({ nearby: [offer], total: 1, returned: 1 }) });
    });

    renderResults();

    await waitFor(() => expect(screen.getByText('Old offer')).toBeTruthy());

    fireEvent.change(screen.getByRole('slider'), { target: { value: '25' } });

    await waitFor(() => expect(screen.getByRole('alert').textContent).toContain(translate('mfgBrowse.results.error') as string));
    expect(screen.getByText('Old offer')).toBeTruthy();
    expect(screen.queryByTestId('offer-skeleton')).toBeNull();

    fireEvent.click(screen.getByRole('button', { name: translate('mfgBrowse.results.retry') as string }));

    await waitFor(() => expect(screen.getByText('New offer')).toBeTruthy());
    expect(screen.queryByRole('alert')).toBeNull();
    expect(nearbyParams(getSpy).length).toBe(3);
  });

  it('suggests clearing filters when empty and clear filters requeries', async () => {
    const getSpy = mockApi(() => Promise.resolve({ data: makeResponse({ total: 0, returned: 0 }) }));

    renderResults('/browse?category=food_drink.grocery');

    await waitFor(() => expect(document.querySelector('[data-cy="results-empty"]')).not.toBeNull());
    expect(screen.getByText(translate('mfgBrowse.results.widenRadiusHint') as string)).toBeTruthy();
    expect(screen.getByText(translate('mfgBrowse.results.clearFiltersHint') as string)).toBeTruthy();
    expect(nearbyParams(getSpy)[0]).toEqual(expect.objectContaining({ category: 'food_drink.grocery' }));

    fireEvent.click(screen.getByRole('button', { name: translate('mfgBrowse.results.clearFilters') as string }));

    await waitFor(() => expect(nearbyParams(getSpy).length).toBe(2));
    expect(nearbyParams(getSpy)[1].category).toBeUndefined();
    await waitFor(() => expect(screen.getByTestId('location-search').textContent).toBe(''));
  });

  it('mirrors active filters into URL query string and reads them on mount', async () => {
    const getSpy = mockApi(() =>
      Promise.resolve({ data: makeResponse({ nearby: [makeOffer({ titleEn: 'Grocery deal' })], total: 1, returned: 1 }) }),
    );

    const { store } = renderResults('/browse?category=food_drink.grocery&offerTypes=coupon_code');

    await waitFor(() => expect(nearbyParams(getSpy).length).toBe(1));
    expect(nearbyParams(getSpy)[0]).toEqual(expect.objectContaining({ category: 'food_drink.grocery', offerTypes: 'coupon_code' }));

    act(() => {
      store.dispatch(
        setFilters({
          category: ['food_drink.restaurant'],
          offerTypes: ['coupon_code'],
          merchantIds: [],
          issuers: [],
          brandKeys: [],
          q: '',
        }),
      );
    });

    await waitFor(() => {
      const search = decodeURIComponent(screen.getByTestId('location-search').textContent ?? '');
      expect(search).toContain('category=food_drink.restaurant');
      expect(search).toContain('offerTypes=coupon_code');
      expect(search).not.toContain('food_drink.grocery');
    });
  });
});
