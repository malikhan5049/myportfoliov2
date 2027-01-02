import React from 'react';
import { configureStore } from '@reduxjs/toolkit';
import axios from 'axios';
import { Provider } from 'react-redux';
import { TranslatorContext, translate } from 'react-jhipster';
import { MemoryRouter, Route, Routes, useLocation, useNavigate } from 'react-router';
import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import localeReducer from 'app/shared/reducers/locale';

import arBrowse from '../../../../i18n/ar-ly/mfgBrowse.json';
import enBrowse from '../../../../i18n/en/mfgBrowse.json';
import type { NearbySearchResponse, OfferInsights, OfferSummary, TaxonomyTerm } from '../api/types';
import browseReducer, { applyInsightFilter, setFilters } from '../store/browse-slice';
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

const mockApi = (handler: NearbyHandler, taxonomy: TaxonomyTerm[] = [], insights: OfferInsights | null | Error = null) => {
  let nearbyCallCount = 0;
  return vi.spyOn(axios, 'get').mockImplementation(((url: string, config?: { params?: Record<string, unknown> }) => {
    if (url === NEARBY_URL) {
      const callIndex = nearbyCallCount;
      nearbyCallCount += 1;
      return handler(config?.params ?? {}, callIndex);
    }
    if (url === TAXONOMY_URL) {
      return Promise.resolve({ data: taxonomy });
    }
    if (url === INSIGHTS_URL) {
      if (insights instanceof Error) {
        return Promise.reject(Object.assign(insights, { response: { status: 404 } }));
      }
      return Promise.resolve({ data: insights });
    }
    return Promise.reject(new Error(`unexpected GET ${url}`));
  }) as never);
};

const INSIGHTS: OfferInsights = {
  scope: 'ALL_ACTIVE',
  asOf: '2026-12-29T00:00:00Z',
  totalOffers: 120,
  totalStores: 1,
  totalIssuers: 2,
  banks: [
    { issuer: 'SAIB', offerCount: 50, cardCount: 3 },
    { issuer: 'Al Rajhi', offerCount: 25, cardCount: 2 },
  ],
  stores: [{ merchantId: 42, merchantSlug: 'lulu', brandKey: 'lulu', nameEn: 'Lulu', nameAr: 'لولو', offerCount: 30 }],
  categories: [{ code: 'food_drink.grocery', offerCount: 40 }],
  offerTypes: [{ code: 'coupon_code', offerCount: 35 }],
};

const TAXONOMY: TaxonomyTerm[] = [
  { code: 'food_drink', dimension: 'DOMAIN', parentCode: null, labelEn: 'Food & drink', labelAr: 'طعام', sortOrder: 0 },
  {
    code: 'food_drink.grocery',
    dimension: 'DOMAIN',
    parentCode: 'food_drink',
    labelEn: 'Groceries',
    labelAr: 'بقالة',
    sortOrder: 1,
  },
  {
    code: 'food_drink.dining',
    dimension: 'DOMAIN',
    parentCode: 'food_drink',
    labelEn: 'Dining',
    labelAr: 'مطاعم',
    sortOrder: 2,
  },
  { code: 'shopping', dimension: 'DOMAIN', parentCode: null, labelEn: 'Shopping', labelAr: 'تسوق', sortOrder: 3 },
  {
    code: 'shopping.fashion',
    dimension: 'DOMAIN',
    parentCode: 'shopping',
    labelEn: 'Fashion',
    labelAr: 'أزياء',
    sortOrder: 4,
  },
  { code: 'coupon_code', dimension: 'OFFER_TYPE', parentCode: null, labelEn: 'Coupon code', labelAr: 'كود', sortOrder: 10 },
];

const nearbyParams = (spy: { mock: { calls: readonly (readonly unknown[])[] } }): Record<string, unknown>[] =>
  spy.mock.calls
    .filter(call => call[0] === NEARBY_URL)
    .map(call => {
      const config = call[1] as { params?: Record<string, unknown> } | undefined;
      return config?.params ?? {};
    });

const insightCalls = (spy: { mock: { calls: readonly (readonly unknown[])[] } }): number =>
  spy.mock.calls.filter(call => call[0] === INSIGHTS_URL).length;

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

const renderResults = (initialEntry: string | string[] = '/browse', initialIndex?: number) => {
  const store = configureStore({ reducer: { browse: browseReducer, locale: localeReducer } });
  const navigateRef: { current: ((to: number | string) => void) | null } = { current: null };
  const NavigationProbe = () => {
    navigateRef.current = useNavigate();
    return null;
  };
  const entries = Array.isArray(initialEntry) ? initialEntry : [initialEntry];
  return {
    store,
    navigate: (to: number | string) => navigateRef.current?.(to),
    ...render(
      <Provider store={store}>
        <MemoryRouter initialEntries={entries} initialIndex={initialIndex}>
          <LocationProbe />
          <NavigationProbe />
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
  it('renders cards-only browse with radius slider label Within 10 km, count Showing 1 of 342 offers and no map toggle or city list', async () => {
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
    expect(document.querySelector('[data-cy="radius-value"]')?.textContent).toBe('10 km');
    const radiusControl = document.querySelector('[data-cy="radius-slider-control"]') as HTMLElement;
    expect(radiusControl.classList.contains('mfg-radius-slider')).toBe(true);
    expect(radiusControl.querySelector('.mfg-radius-slider__head')).toBeTruthy();
    expect(radiusControl.querySelector('.mfg-radius-slider__scale')?.textContent).toContain('1 km');
    expect(radiusControl.querySelector('.mfg-radius-slider__scale')?.textContent).toContain('50 km');
    const radiusSlider = radiusControl.querySelector('[data-cy="radius-slider"]') as HTMLInputElement;
    expect(radiusSlider.classList.contains('mfg-radius-slider__input')).toBe(true);
    expect(radiusSlider.style.getPropertyValue('--mfg-radius-progress')).toBe(`${((10 - 1) / (50 - 1)) * 100}%`);
    expect(screen.getByText('Showing 1 of 342 offers')).toBeTruthy();
    expect(document.querySelector('[data-cy="results-count"]')?.getAttribute('aria-live')).toBe('polite');
    await waitFor(() => expect(document.querySelector('[data-cy="results-total"]')?.textContent).toBe('1 of 342 offers'));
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
    expect(document.querySelector('[data-cy="radius-value"]')?.textContent).toBe('25 km');
    expect((screen.getByRole('slider') as HTMLInputElement).style.getPropertyValue('--mfg-radius-progress')).toBe(
      `${((25 - 1) / (50 - 1)) * 100}%`,
    );
  });

  it('keeps zero-count facets enabled and applies a category filter when clicked', async () => {
    const response = makeResponse({
      nearby: [makeOffer({ id: 1, titleEn: 'Zero facet offer', distanceMetres: 800, anchorType: 'BRANCH' })],
      total: 1,
      returned: 1,
      facets: {
        domain: [
          { code: 'food_drink', count: 0 },
          { code: 'food_drink.grocery', count: 0 },
          { code: 'food_drink.dining', count: 0 },
          { code: 'shopping', count: 0 },
          { code: 'shopping.fashion', count: 0 },
        ],
        offerType: [{ code: 'coupon_code', count: 0 }],
      },
    });
    const getSpy = mockApi(() => Promise.resolve({ data: response }), TAXONOMY);

    const { store } = renderResults();

    await waitFor(() => expect(screen.getByText('Zero facet offer')).toBeTruthy());

    const groceries = screen.getByRole('checkbox', { name: 'Groceries' }) as HTMLInputElement;
    const coupon = screen.getByRole('checkbox', { name: 'Coupon code' }) as HTMLInputElement;
    expect(groceries.disabled).toBe(false);
    expect(coupon.disabled).toBe(false);
    expect(document.querySelector('[data-cy="facet-count-domain-food_drink.grocery"]')?.textContent).toBe('0');
    expect(document.querySelector('[data-cy="facet-count-offer-type-coupon_code"]')?.textContent).toBe('0');

    fireEvent.click(groceries);

    await waitFor(() => expect(nearbyParams(getSpy).length).toBe(2));
    expect(nearbyParams(getSpy)[1]).toEqual(expect.objectContaining({ category: 'food_drink.grocery' }));
    expect(nearbyParams(getSpy)[1].offset ?? 0).toBe(0);
    expect(groceries.checked).toBe(true);
    expect(store.getState().browse.filters.category).toEqual(['food_drink.grocery']);
    await waitFor(() => expect(screen.getByTestId('location-search').textContent).toContain('category=food_drink.grocery'));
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

  it('applies OR within and AND across dimensions in the API request and resets offset on every filter change', async () => {
    const response = makeResponse({
      nearby: [makeOffer({ id: 1, titleEn: 'Filtered offer', distanceMetres: 800, anchorType: 'BRANCH' })],
      total: 100,
      returned: 50,
      hasMore: true,
      nextOffset: 50,
      facets: {
        domain: [
          { code: 'food_drink', count: 5 },
          { code: 'food_drink.grocery', count: 3 },
          { code: 'food_drink.dining', count: 2 },
          { code: 'shopping', count: 4 },
          { code: 'shopping.fashion', count: 4 },
        ],
        offerType: [{ code: 'coupon_code', count: 4 }],
      },
    });
    const getSpy = mockApi(
      (_params, callIndex) =>
        Promise.resolve({
          data: {
            ...response,
            nearby: [
              makeOffer({
                id: callIndex === 4 ? 2 : 1,
                titleEn: 'Filtered offer',
                distanceMetres: 800,
                anchorType: 'BRANCH',
              }),
            ],
          },
        }),
      TAXONOMY,
    );

    renderResults();

    await waitFor(() => expect(screen.getByText('Filtered offer')).toBeTruthy());
    await waitFor(() => expect((screen.getByRole('checkbox', { name: 'Groceries' }) as HTMLInputElement).disabled).toBe(false));

    fireEvent.click(screen.getByRole('checkbox', { name: 'Groceries' }));
    await waitFor(() => expect(nearbyParams(getSpy).length).toBe(2));
    expect(nearbyParams(getSpy)[1]).toEqual(expect.objectContaining({ category: 'food_drink.grocery' }));
    expect(nearbyParams(getSpy)[1].offerTypes).toBeUndefined();
    expect(nearbyParams(getSpy)[1].offset ?? 0).toBe(0);

    fireEvent.click(screen.getByRole('checkbox', { name: 'Fashion' }));
    await waitFor(() => expect(nearbyParams(getSpy).length).toBe(3));
    expect(nearbyParams(getSpy)[2]).toEqual(expect.objectContaining({ category: 'food_drink.grocery,shopping.fashion' }));
    expect(nearbyParams(getSpy)[2].offset ?? 0).toBe(0);

    fireEvent.click(screen.getByRole('checkbox', { name: 'Coupon code' }));
    await waitFor(() => expect(nearbyParams(getSpy).length).toBe(4));
    expect(nearbyParams(getSpy)[3]).toEqual(
      expect.objectContaining({ category: 'food_drink.grocery,shopping.fashion', offerTypes: 'coupon_code' }),
    );
    expect(nearbyParams(getSpy)[3].offset ?? 0).toBe(0);

    fireEvent.click(screen.getByRole('button', { name: translate('mfgBrowse.results.loadMore') as string }));
    await waitFor(() => expect(nearbyParams(getSpy).length).toBe(5));
    expect(nearbyParams(getSpy)[4]).toEqual(
      expect.objectContaining({ offset: 50, category: 'food_drink.grocery,shopping.fashion', offerTypes: 'coupon_code' }),
    );

    fireEvent.click(screen.getByRole('checkbox', { name: 'Dining' }));
    await waitFor(() => expect(nearbyParams(getSpy).length).toBe(6));
    expect(nearbyParams(getSpy)[5]).toEqual(
      expect.objectContaining({
        category: 'food_drink.grocery,shopping.fashion,food_drink.dining',
        offerTypes: 'coupon_code',
      }),
    );
    expect(nearbyParams(getSpy)[5].offset ?? 0).toBe(0);
  });

  it('selects a parent category and all descendants, shows active chips, removes a chip and clears all', async () => {
    const response = makeResponse({
      nearby: [makeOffer({ id: 1, titleEn: 'Parent offer', distanceMetres: 700, anchorType: 'BRANCH' })],
      total: 1,
      returned: 1,
      facets: {
        domain: [
          { code: 'food_drink', count: 5 },
          { code: 'food_drink.grocery', count: 3 },
          { code: 'food_drink.dining', count: 2 },
        ],
        offerType: [{ code: 'coupon_code', count: 4 }],
      },
    });
    const getSpy = mockApi(() => Promise.resolve({ data: response }), TAXONOMY);

    renderResults();

    await waitFor(() => expect(screen.getByText('Parent offer')).toBeTruthy());
    await waitFor(() => expect((screen.getByRole('checkbox', { name: 'Food & drink' }) as HTMLInputElement).disabled).toBe(false));

    fireEvent.click(screen.getByRole('checkbox', { name: 'Food & drink' }));
    await waitFor(() => expect(nearbyParams(getSpy).length).toBe(2));
    expect(nearbyParams(getSpy)[1]).toEqual(expect.objectContaining({ category: 'food_drink,food_drink.grocery,food_drink.dining' }));
    expect((screen.getByRole('checkbox', { name: 'Food & drink' }) as HTMLInputElement).checked).toBe(true);
    expect((screen.getByRole('checkbox', { name: 'Groceries' }) as HTMLInputElement).checked).toBe(true);
    expect((screen.getByRole('checkbox', { name: 'Dining' }) as HTMLInputElement).checked).toBe(true);

    const chips = within(screen.getByTestId('browse-active-chips'));
    expect(chips.getByText('Food & drink')).toBeTruthy();
    expect(chips.getByText('Groceries')).toBeTruthy();
    expect(chips.getByText('Dining')).toBeTruthy();

    fireEvent.click(chips.getByRole('button', { name: 'Remove Groceries' }));
    await waitFor(() => expect(nearbyParams(getSpy).length).toBe(3));
    expect(nearbyParams(getSpy)[2]).toEqual(expect.objectContaining({ category: 'food_drink,food_drink.dining' }));
    expect(nearbyParams(getSpy)[2].offset ?? 0).toBe(0);
    await waitFor(() => expect(within(screen.getByTestId('browse-active-chips')).queryByText('Groceries')).toBeNull());

    fireEvent.click(
      within(screen.getByTestId('browse-active-chips')).getByRole('button', {
        name: translate('mfgBrowse.filters.clearAll') as string,
      }),
    );
    // Clearing returns to the initial query, which is still in the nearby cache.
    await waitFor(() => expect(screen.getByTestId('location-search').textContent).toBe(''));
    expect(nearbyParams(getSpy).length).toBe(3);
    await waitFor(() => expect(screen.getByText('Parent offer')).toBeTruthy());
    expect(within(screen.getByTestId('browse-active-chips')).queryByText('Food & drink')).toBeNull();
  });

  it('opens the facet filters in a mobile dialog drawer and closes it with the close button and Escape', async () => {
    mockApi(() => Promise.resolve({ data: makeResponse({ nearby: [makeOffer()], total: 1, returned: 1 }) }), TAXONOMY);

    renderResults();
    await waitFor(() => expect(screen.getByText('Coffee deal')).toBeTruthy());

    const openButton = screen.getByRole('button', { name: translate('mfgBrowse.filters.open') as string });
    expect(openButton.getAttribute('aria-expanded')).toBe('false');
    fireEvent.click(openButton);

    const dialog = await screen.findByRole('dialog', { name: translate('mfgBrowse.filters.title') as string });
    expect(dialog.getAttribute('aria-modal')).toBe('true');
    expect(openButton.getAttribute('aria-expanded')).toBe('true');
    expect(document.querySelectorAll('[id="domain-food_drink.grocery"]').length).toBe(1);

    fireEvent.click(screen.getByRole('button', { name: translate('mfgBrowse.filters.close') as string }));
    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
    expect(openButton.getAttribute('aria-expanded')).toBe('false');

    fireEvent.click(openButton);
    const reopened = await screen.findByRole('dialog');
    fireEvent.keyDown(reopened, { key: 'Escape' });
    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
  });

  it('updates the header summary nearby count when the radius slider moves', async () => {
    const initial = makeResponse({
      nearby: [],
      online: [makeOffer({ id: 9, titleEn: 'Online anchor', channel: 'ONLINE', anchorType: 'NONE' })],
      total: 8,
      returned: 1,
    });
    const widened = makeResponse({
      nearby: [1, 2, 3, 4].map(index =>
        makeOffer({ id: index, titleEn: `Nearby offer ${index}`, distanceMetres: 800 * index, anchorType: 'BRANCH' }),
      ),
      online: [makeOffer({ id: 9, titleEn: 'Online anchor', channel: 'ONLINE', anchorType: 'NONE' })],
      total: 8,
      returned: 5,
      radiusMetres: 25000,
    });
    const getSpy = mockApi((_params, callIndex) => Promise.resolve({ data: callIndex === 0 ? initial : widened }));

    renderResults();

    await waitFor(() => expect(screen.getByText('Online anchor')).toBeTruthy());
    await waitFor(() => expect(document.querySelector('[data-cy="results-total"]')?.textContent).toBe('0 of 8 offers'));

    fireEvent.change(screen.getByRole('slider'), { target: { value: '25' } });

    await waitFor(() => expect(nearbyParams(getSpy).length).toBe(2));
    await waitFor(() => expect(document.querySelector('[data-cy="results-total"]')?.textContent).toBe('4 of 8 offers'));
  });

  it('reloads from offset 0 when filters change outside the filter handlers', async () => {
    const response = makeResponse({
      nearby: [makeOffer({ id: 1, titleEn: 'External filter offer', distanceMetres: 800, anchorType: 'BRANCH' })],
      total: 100,
      returned: 50,
      hasMore: true,
      nextOffset: 50,
      facets: {
        domain: [{ code: 'food_drink.grocery', count: 3 }],
        offerType: [{ code: 'coupon_code', count: 4 }],
      },
    });
    const getSpy = mockApi(
      (_params, callIndex) =>
        Promise.resolve({
          data: {
            ...response,
            nearby: [
              makeOffer({
                id: callIndex === 1 ? 2 : 1,
                titleEn: 'External filter offer',
                distanceMetres: 800,
                anchorType: 'BRANCH',
              }),
            ],
          },
        }),
      TAXONOMY,
    );

    const { store } = renderResults();

    await waitFor(() => expect(screen.getByText('External filter offer')).toBeTruthy());
    expect(nearbyParams(getSpy).length).toBe(1);

    fireEvent.click(screen.getByRole('button', { name: translate('mfgBrowse.results.loadMore') as string }));
    await waitFor(() => expect(nearbyParams(getSpy).length).toBe(2));
    expect(nearbyParams(getSpy)[1].offset).toBe(50);

    act(() => {
      store.dispatch(applyInsightFilter('bank', { issuer: 'SAIB' }));
    });

    await waitFor(() => expect(nearbyParams(getSpy).length).toBe(3));
    expect(nearbyParams(getSpy)[2]).toEqual(expect.objectContaining({ issuers: 'SAIB' }));
    expect(nearbyParams(getSpy)[2].offset ?? 0).toBe(0);
    expect(screen.getByText('Issuer: SAIB')).toBeTruthy();

    act(() => {
      store.dispatch(applyInsightFilter('category', { code: 'food_drink.grocery' }));
    });

    await waitFor(() => expect(nearbyParams(getSpy).length).toBe(4));
    expect(nearbyParams(getSpy)[3]).toEqual(expect.objectContaining({ issuers: 'SAIB', category: 'food_drink.grocery' }));
    expect(nearbyParams(getSpy)[3].offset ?? 0).toBe(0);
  });

  it('hydrates filters from browser back/forward URLs without rewriting the URL or double-fetching', async () => {
    const response = makeResponse({
      nearby: [makeOffer({ id: 1, titleEn: 'History offer', distanceMetres: 800, anchorType: 'BRANCH' })],
      total: 1,
      returned: 1,
    });
    const getSpy = mockApi(() => Promise.resolve({ data: response }), TAXONOMY);

    const { navigate } = renderResults(
      ['/browse?category=food_drink.grocery', '/browse?category=shopping.fashion&offerTypes=coupon_code'],
      1,
    );

    await waitFor(() => expect(nearbyParams(getSpy).length).toBe(1));
    expect(nearbyParams(getSpy)[0]).toEqual(expect.objectContaining({ category: 'shopping.fashion', offerTypes: 'coupon_code' }));
    expect(screen.getByTestId('location-search').textContent).toBe('?category=shopping.fashion&offerTypes=coupon_code');
    await waitFor(() => expect((screen.getByRole('checkbox', { name: 'Fashion' }) as HTMLInputElement).checked).toBe(true));

    act(() => {
      navigate(-1);
    });

    await waitFor(() => expect(nearbyParams(getSpy).length).toBe(2));
    expect(nearbyParams(getSpy)[1]).toEqual(expect.objectContaining({ category: 'food_drink.grocery' }));
    expect(nearbyParams(getSpy)[1].offerTypes).toBeUndefined();
    expect(nearbyParams(getSpy)[1].offset ?? 0).toBe(0);
    await waitFor(() => expect((screen.getByRole('checkbox', { name: 'Groceries' }) as HTMLInputElement).checked).toBe(true));
    expect((screen.getByRole('checkbox', { name: 'Fashion' }) as HTMLInputElement).checked).toBe(false);
    await waitFor(() => expect(screen.getByTestId('location-search').textContent).toBe('?category=food_drink.grocery'));
    await new Promise(resolve => setTimeout(resolve, 25));
    expect(nearbyParams(getSpy).length).toBe(2);
    expect(screen.getByTestId('location-search').textContent).toBe('?category=food_drink.grocery');

    act(() => {
      navigate(1);
    });

    await waitFor(() =>
      expect(screen.getByTestId('location-search').textContent).toBe('?category=shopping.fashion&offerTypes=coupon_code'),
    );
    await waitFor(() => expect((screen.getByRole('checkbox', { name: 'Fashion' }) as HTMLInputElement).checked).toBe(true));
    await waitFor(() => expect(screen.getByText('History offer')).toBeTruthy());
    // Revisiting the earlier URL within the cache TTL reuses the cached response instead of refetching.
    expect(nearbyParams(getSpy).length).toBe(2);
    await new Promise(resolve => setTimeout(resolve, 25));
    expect(nearbyParams(getSpy).length).toBe(2);
    expect(screen.getByTestId('location-search').textContent).toBe('?category=shopping.fashion&offerTypes=coupon_code');
  });

  it('loads insights once, keeps graph values when filters or pagination change, and renders them above the results count', async () => {
    const response = makeResponse({
      nearby: [makeOffer({ id: 1, titleEn: 'Insight offer one', distanceMetres: 800, anchorType: 'BRANCH' })],
      total: 342,
      returned: 50,
      hasMore: true,
      nextOffset: 50,
    });
    const getSpy = mockApi(
      (_params, callIndex) =>
        Promise.resolve({
          data: {
            ...response,
            nearby: [
              makeOffer({
                id: callIndex === 0 ? 1 : 100 + callIndex,
                titleEn: callIndex === 0 ? 'Insight offer one' : `Insight offer ${callIndex + 1}`,
                distanceMetres: 800,
                anchorType: 'BRANCH',
              }),
            ],
          },
        }),
      TAXONOMY,
      INSIGHTS,
    );

    renderResults();

    await waitFor(() => expect(screen.getByText('Insight offer one')).toBeTruthy());
    const insightsSection = await screen.findByTestId('offer-insights');
    expect(insightsSection).toBeTruthy();
    await waitFor(() => expect(document.querySelector('[data-cy="results-total"]')?.textContent).toBe('1 of 120 offers'));
    expect(screen.getByText('120 offers')).toBeTruthy();
    expect(screen.getByTestId('offer-insights-scope').textContent).toBe('Across all offers in the catalogue');
    expect(insightCalls(getSpy)).toBe(1);
    const resultsCount = document.querySelector('[data-cy="results-count"]');
    expect(insightsSection.compareDocumentPosition(resultsCount as Node)).toBe(Node.DOCUMENT_POSITION_FOLLOWING);
    const graphValues = screen.getAllByTestId('insight-bar-value').map(node => node.textContent);
    expect(graphValues).toContain('50');

    fireEvent.click(screen.getByRole('button', { name: translate('mfgBrowse.results.loadMore') as string }));
    await waitFor(() => expect(nearbyParams(getSpy).length).toBe(2));
    await waitFor(() => expect(screen.getByText('Insight offer 2')).toBeTruthy());
    expect(insightCalls(getSpy)).toBe(1);
    expect(screen.getByText('120 offers')).toBeTruthy();
    expect(screen.getAllByTestId('insight-bar-value').map(node => node.textContent)).toEqual(graphValues);

    fireEvent.click(screen.getByRole('button', { name: /Al Rajhi/ }));
    await waitFor(() => expect(nearbyParams(getSpy).length).toBe(3));
    const params = nearbyParams(getSpy);
    expect(params[2]).toEqual(expect.objectContaining({ issuers: 'Al Rajhi' }));
    expect(params[2].offset ?? 0).toBe(0);
    expect(insightCalls(getSpy)).toBe(1);
    expect(screen.getByText('120 offers')).toBeTruthy();
    expect(screen.getAllByTestId('insight-bar-value').map(node => node.textContent)).toEqual(graphValues);
  });

  it('requests insights only after the first nearby response settles', async () => {
    const response = makeResponse({
      nearby: [makeOffer({ id: 1, titleEn: 'Deferred offer', distanceMetres: 800, anchorType: 'BRANCH' })],
      total: 1,
      returned: 1,
    });
    const nearbyDeferred = deferred<{ data: NearbySearchResponse }>();
    const getSpy = mockApi(() => nearbyDeferred.promise, TAXONOMY, INSIGHTS);

    renderResults();

    await waitFor(() => expect(nearbyParams(getSpy).length).toBe(1));
    await new Promise(resolve => setTimeout(resolve, 25));
    expect(insightCalls(getSpy)).toBe(0);

    nearbyDeferred.resolve({ data: response });

    await waitFor(() => expect(screen.getByText('Deferred offer')).toBeTruthy());
    await waitFor(() => expect(insightCalls(getSpy)).toBe(1));
    expect(await screen.findByTestId('offer-insights')).toBeTruthy();
    expect(insightCalls(getSpy)).toBe(1);
  });

  it('hides the insights section when insights fail to load while results still render', async () => {
    const response = makeResponse({
      nearby: [makeOffer({ id: 1, titleEn: 'Fallback offer', distanceMetres: 800, anchorType: 'BRANCH' })],
      total: 1,
      returned: 1,
    });
    const getSpy = mockApi(() => Promise.resolve({ data: response }), TAXONOMY, new Error('Request failed with status code 404'));

    const { store } = renderResults();

    await waitFor(() => expect(screen.getByText('Fallback offer')).toBeTruthy());
    await waitFor(() => expect(store.getState().browse.insightsUnavailable).toBe(true));
    expect(insightCalls(getSpy)).toBe(1);
    expect(screen.queryByTestId('offer-insights')).toBeNull();
    expect(screen.queryByText('Offer insights')).toBeNull();
    expect(screen.getByText('Showing 1 of 1 offers')).toBeTruthy();
  });

  it('clicking an insight bar applies the corresponding API filter and scrolls to results', async () => {
    const response = makeResponse({
      nearby: [makeOffer({ id: 1, titleEn: 'Filterable offer', distanceMetres: 800, anchorType: 'BRANCH' })],
      total: 1,
      returned: 1,
    });
    const getSpy = mockApi(() => Promise.resolve({ data: response }), TAXONOMY, INSIGHTS);
    const scrollSpy = vi.fn();
    const originalScrollIntoView = Element.prototype.scrollIntoView;
    Element.prototype.scrollIntoView = scrollSpy;

    try {
      renderResults();

      const bankBar = await screen.findByRole('button', { name: /SAIB/ });
      fireEvent.click(bankBar);

      await waitFor(() => expect(nearbyParams(getSpy).length).toBe(2));
      const params = nearbyParams(getSpy);
      expect(params[1]).toEqual(expect.objectContaining({ issuers: 'SAIB' }));
      expect(params[1].offset ?? 0).toBe(0);
      expect(insightCalls(getSpy)).toBe(1);

      expect(scrollSpy).toHaveBeenCalledWith({ behavior: 'smooth', block: 'start' });
      const contexts = scrollSpy.mock.contexts as unknown[];
      expect(contexts[contexts.length - 1]).toBe(document.getElementById('browse-results'));
      expect(document.getElementById('browse-results')).not.toBeNull();
    } finally {
      Element.prototype.scrollIntoView = originalScrollIntoView;
    }
  });

  it('collapses the offer insights section from its toggle', async () => {
    const response = makeResponse({
      nearby: [makeOffer({ id: 1, titleEn: 'Collapsible offer', distanceMetres: 800, anchorType: 'BRANCH' })],
      total: 1,
      returned: 1,
    });
    mockApi(() => Promise.resolve({ data: response }), TAXONOMY, INSIGHTS);

    renderResults();

    const collapse = await screen.findByRole('button', { name: 'Hide offer insights' });
    expect(collapse.getAttribute('aria-expanded')).toBe('true');
    expect(screen.getByRole('group', { name: 'Banks by offer count' })).toBeTruthy();

    fireEvent.click(collapse);

    expect(screen.getByRole('button', { name: 'Show offer insights' }).getAttribute('aria-expanded')).toBe('false');
    expect(screen.queryByRole('group', { name: 'Banks by offer count' })).toBeNull();
  });
});
