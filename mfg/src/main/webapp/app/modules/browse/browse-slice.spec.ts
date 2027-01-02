import { configureStore } from '@reduxjs/toolkit';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { fetchInsights, fetchNearby, fetchOfferDetail, fetchTaxonomy } from './api/browse-api';
import type { NearbySearchResponse, OfferDetail, OfferInsights, OfferSummary, TaxonomyTerm } from './api/types';
import { emptyFilters } from './browse-filters';
import { LAST_LOCATION_STORAGE_KEY } from './location';
import browseReducer, {
  loadInsights,
  loadMoreNearby,
  loadNearby,
  loadOfferDetail,
  loadTaxonomy,
  setFallbackLocation,
  setFilters,
  setGeolocationCoords,
  setRadiusMetres,
  toggleDomainSelection,
  toggleOfferTypeSelection,
} from './store/browse-slice';

vi.mock('./api/browse-api', async importOriginal => {
  const actual = await importOriginal<typeof import('./api/browse-api')>();
  return {
    ...actual,
    fetchNearby: vi.fn(),
    fetchTaxonomy: vi.fn(),
    fetchInsights: vi.fn(),
    fetchOfferDetail: vi.fn(),
    fetchSocialProof: vi.fn(),
  };
});

const mockedFetchNearby = vi.mocked(fetchNearby);
const mockedFetchTaxonomy = vi.mocked(fetchTaxonomy);
const mockedFetchInsights = vi.mocked(fetchInsights);
const mockedFetchOfferDetail = vi.mocked(fetchOfferDetail);

const makeStore = () => configureStore({ reducer: { browse: browseReducer } });

const summary = (id: number): OfferSummary => ({
  id,
  offerKey: `offer-${id}`,
  titleEn: `Offer ${id}`,
  category: 'DINING',
  channel: 'IN_STORE',
  sourceUrl: `https://example.test/${id}`,
  lastVerifiedAt: '2026-12-29T00:00:00Z',
});

const page = (overrides: Partial<NearbySearchResponse> = {}): NearbySearchResponse => ({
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
  taxonomyVersion: 2,
  applied: { category: [], offerTypes: [], merchantIds: [], issuers: [] },
  facets: { domain: [], offerType: [] },
  ...overrides,
});

const taxonomyTerms: TaxonomyTerm[] = [
  { code: 'food_drink', dimension: 'DOMAIN', parentCode: null, labelEn: 'Food & drink', labelAr: 'طعام وشراب', sortOrder: 1, active: true },
  {
    code: 'food_drink.grocery',
    dimension: 'DOMAIN',
    parentCode: 'food_drink',
    labelEn: 'Grocery',
    labelAr: 'بقالة',
    sortOrder: 2,
    active: true,
  },
  { code: 'shopping', dimension: 'DOMAIN', parentCode: null, labelEn: 'Shopping', labelAr: 'تسوق', sortOrder: 3, active: true },
];

const insights: OfferInsights = {
  scope: 'ALL_ACTIVE',
  asOf: '2026-12-29T00:00:00Z',
  totalOffers: 10,
  totalStores: 4,
  totalIssuers: 2,
  banks: [{ issuer: 'SAIB', offerCount: 4, cardCount: 2 }],
  stores: [{ merchantId: 42, merchantSlug: 'lulu', brandKey: 'lulu', nameEn: 'Lulu', nameAr: 'لولو', offerCount: 3 }],
  categories: [{ code: 'food_drink', offerCount: 6 }],
  offerTypes: [{ code: 'coupon_code', offerCount: 2 }],
};

beforeEach(() => {
  vi.clearAllMocks();
  localStorage.clear();
});

describe('browse slice', () => {
  it('starts with default radius 10000, empty filters, empty result arrays and no city state', () => {
    const state = makeStore().getState().browse;

    expect(state.coords).toBeNull();
    expect(state.locationSource).toBe('default');
    expect(state.approximate).toBe(false);
    expect(state.radiusMetres).toBe(10000);
    expect(state.filters).toEqual(emptyFilters());
    expect(state.selectedChips).toEqual([]);
    expect(state.queryText).toBe('');
    expect(state.taxonomyTerms).toEqual([]);
    expect(state.nearby).toEqual([]);
    expect(state.online).toEqual([]);
    expect(state.unmatched).toEqual([]);
    expect(state.total).toBe(0);
    expect(state.returned).toBe(0);
    expect(state.hasMore).toBe(false);
    expect(state.nextOffset).toBe(0);
    expect(state.facets).toEqual({ domain: [], offerType: [] });
    expect(state.applied).toEqual({ category: [], offerTypes: [], merchantIds: [], issuers: [] });
    expect(state.marketResolved).toBe(false);
    expect(state.resolvedCountry).toBeNull();
    expect(state.taxonomyVersion).toBe(0);
    expect(state.loading).toBe(false);
    expect(state.loadingMore).toBe(false);
    expect(state.error).toBeNull();
    expect(state.insights).toBeNull();
    expect(state.insightsUnavailable).toBe(false);
    expect(state.detail).toBeNull();
    expect(state.detailNotFound).toBe(false);
    expect(state).not.toHaveProperty('city');
  });

  it('ignores a stale loadNearby response when a newer request has been dispatched', async () => {
    const newer = summary(2);
    const older = summary(1);
    let resolveFirst!: (value: NearbySearchResponse) => void;
    let resolveSecond!: (value: NearbySearchResponse) => void;
    mockedFetchNearby
      .mockImplementationOnce(
        () =>
          new Promise<NearbySearchResponse>(resolve => {
            resolveFirst = resolve;
          }),
      )
      .mockImplementationOnce(
        () =>
          new Promise<NearbySearchResponse>(resolve => {
            resolveSecond = resolve;
          }),
      );

    const store = makeStore();
    const first = store.dispatch(loadNearby());
    const second = store.dispatch(loadNearby());
    expect(store.getState().browse.loading).toBe(true);

    resolveSecond(page({ nearby: [newer], total: 2, returned: 1, hasMore: true, nextOffset: 1 }));
    await second;

    let state = store.getState().browse;
    expect(state.nearby).toEqual([newer]);
    expect(state.total).toBe(2);
    expect(state.nextOffset).toBe(1);
    expect(state.loading).toBe(false);

    resolveFirst(page({ nearby: [older], total: 1, returned: 1, nextOffset: 0 }));
    await first;

    state = store.getState().browse;
    expect(state.nearby).toEqual([newer]);
    expect(state.total).toBe(2);
    expect(state.returned).toBe(1);
    expect(state.nextOffset).toBe(1);
    expect(state.hasMore).toBe(true);
    expect(state.loading).toBe(false);
  });

  it('ignores a stale loadNearby rejection after the latest request succeeded', async () => {
    let rejectFirst!: (reason?: unknown) => void;
    mockedFetchNearby
      .mockImplementationOnce(
        () =>
          new Promise<NearbySearchResponse>((_resolve, reject) => {
            rejectFirst = reject;
          }),
      )
      .mockResolvedValueOnce(page({ nearby: [summary(2)], total: 1, returned: 1 }));

    const store = makeStore();
    const first = store.dispatch(loadNearby());
    await store.dispatch(loadNearby());

    rejectFirst(new Error('stale failure'));
    await first;

    const state = store.getState().browse;
    expect(state.error).toBeNull();
    expect(state.loading).toBe(false);
    expect(state.nearby).toEqual([summary(2)]);
    expect(state.total).toBe(1);
  });

  it('loadNearby sends filters and offset 0 and loadMore sends nextOffset and appends groups', async () => {
    const a = summary(1);
    const b = summary(2);
    const c = summary(3);
    const d = summary(4);
    mockedFetchNearby.mockResolvedValueOnce(
      page({
        nearby: [a],
        online: [b],
        unmatched: [c],
        total: 4,
        returned: 3,
        hasMore: true,
        nextOffset: 3,
        facets: { domain: [{ code: 'food_drink', count: 2 }], offerType: [{ code: 'coupon_code', count: 1 }] },
        applied: { category: ['food_drink'], offerTypes: [], merchantIds: [], issuers: [] },
      }),
    );
    const store = makeStore();
    store.dispatch(setFilters({ ...emptyFilters(), category: ['food_drink'] }));

    await store.dispatch(loadNearby());

    expect(mockedFetchNearby).toHaveBeenLastCalledWith(
      expect.objectContaining({
        lat: 24.7136,
        lon: 46.6753,
        radius: 10000,
        limit: 50,
        offset: 0,
        category: ['food_drink'],
      }),
      expect.objectContaining({ signal: expect.any(AbortSignal) }),
    );
    let state = store.getState().browse;
    expect(state.nearby).toEqual([a]);
    expect(state.online).toEqual([b]);
    expect(state.unmatched).toEqual([c]);
    expect(state.total).toBe(4);
    expect(state.returned).toBe(3);
    expect(state.hasMore).toBe(true);
    expect(state.nextOffset).toBe(3);
    expect(state.facets).toEqual({ domain: [{ code: 'food_drink', count: 2 }], offerType: [{ code: 'coupon_code', count: 1 }] });
    expect(state.applied.category).toEqual(['food_drink']);
    expect(state.marketResolved).toBe(true);
    expect(state.resolvedCountry).toBe('SA');
    expect(state.taxonomyVersion).toBe(2);

    mockedFetchNearby.mockResolvedValueOnce(
      page({
        nearby: [d],
        total: 4,
        returned: 1,
        hasMore: false,
        nextOffset: 4,
      }),
    );
    await store.dispatch(loadMoreNearby());

    expect(mockedFetchNearby).toHaveBeenLastCalledWith(
      expect.objectContaining({ limit: 50, offset: 3, category: ['food_drink'] }),
      expect.objectContaining({ signal: expect.any(AbortSignal) }),
    );
    state = store.getState().browse;
    expect(state.nearby.map(offer => offer.id)).toEqual([1, 4]);
    expect(state.online.map(offer => offer.id)).toEqual([2]);
    expect(state.unmatched.map(offer => offer.id)).toEqual([3]);
    expect(state.total).toBe(4);
    expect(state.returned).toBe(4);
    expect(state.nextOffset).toBe(4);
    expect(state.hasMore).toBe(false);
    expect(state.loadingMore).toBe(false);
  });

  it('ignores loadMore while a page request is loading or when hasMore is false', async () => {
    const a = summary(1);
    const b = summary(2);
    mockedFetchNearby.mockResolvedValueOnce(page({ nearby: [a], total: 2, returned: 1, hasMore: true, nextOffset: 1 }));
    const store = makeStore();
    await store.dispatch(loadNearby());

    let resolvePage: (value: NearbySearchResponse) => void = () => undefined;
    const pending = new Promise<NearbySearchResponse>(resolve => {
      resolvePage = resolve;
    });
    mockedFetchNearby.mockReturnValueOnce(pending);
    const firstLoadMore = store.dispatch(loadMoreNearby());
    expect(store.getState().browse.loadingMore).toBe(true);

    await store.dispatch(loadMoreNearby());
    expect(mockedFetchNearby).toHaveBeenCalledTimes(2);

    resolvePage(page({ nearby: [b], total: 2, returned: 1, hasMore: false, nextOffset: 2 }));
    await firstLoadMore;
    expect(store.getState().browse.nearby.map(offer => offer.id)).toEqual([1, 2]);
    expect(store.getState().browse.hasMore).toBe(false);

    await store.dispatch(loadMoreNearby());
    expect(mockedFetchNearby).toHaveBeenCalledTimes(2);
  });

  it('discards a stale loadMore response after a filter change starts a new query', async () => {
    const a = summary(1);
    mockedFetchNearby.mockResolvedValueOnce(page({ nearby: [a], total: 3, returned: 1, hasMore: true, nextOffset: 1 }));
    const store = makeStore();
    await store.dispatch(loadNearby());

    let resolveStale: (value: NearbySearchResponse) => void = () => undefined;
    const stalePromise = new Promise<NearbySearchResponse>(resolve => {
      resolveStale = resolve;
    });
    mockedFetchNearby.mockReturnValueOnce(stalePromise);
    const staleLoadMore = store.dispatch(loadMoreNearby());

    store.dispatch(setFilters({ ...emptyFilters(), category: ['food_drink'] }));
    const fresh = summary(9);
    mockedFetchNearby.mockResolvedValueOnce(page({ nearby: [fresh], total: 1, returned: 1, hasMore: false, nextOffset: 1 }));
    await store.dispatch(loadNearby());

    resolveStale(page({ nearby: [summary(8)], total: 3, returned: 1, hasMore: true, nextOffset: 2 }));
    await staleLoadMore;

    const state = store.getState().browse;
    expect(state.nearby.map(offer => offer.id)).toEqual([9]);
    expect(state.hasMore).toBe(false);
    expect(state.loadingMore).toBe(false);
    expect(state.error).toBeNull();
  });

  it('dedupes appended offers by id across a loadMore page and keeps returned equal to displayed count', async () => {
    const a = summary(1);
    const b = summary(2);
    const c = summary(3);
    mockedFetchNearby.mockResolvedValueOnce(page({ nearby: [a, b], total: 6, returned: 2, hasMore: true, nextOffset: 2 }));
    const store = makeStore();
    await store.dispatch(loadNearby());
    expect(store.getState().browse.returned).toBe(2);

    mockedFetchNearby.mockResolvedValueOnce(
      page({
        nearby: [b, c, c],
        online: [summary(2), summary(5)],
        unmatched: [summary(6)],
        total: 6,
        returned: 4,
        hasMore: false,
        nextOffset: 4,
      }),
    );
    await store.dispatch(loadMoreNearby());

    const state = store.getState().browse;
    expect(state.nearby.map(offer => offer.id)).toEqual([1, 2, 3]);
    expect(state.online.map(offer => offer.id)).toEqual([2, 5]);
    expect(state.unmatched.map(offer => offer.id)).toEqual([6]);
    expect(state.returned).toBe(6);
  });

  it('does not fetch loadMore when there are no more pages', async () => {
    mockedFetchNearby.mockResolvedValueOnce(page({ nearby: [summary(1)], total: 1, returned: 1, hasMore: false }));
    const store = makeStore();
    await store.dispatch(loadNearby());

    await store.dispatch(loadMoreNearby());

    expect(mockedFetchNearby).toHaveBeenCalledTimes(1);
  });

  it('filter changes reset offset to 0 and keep previous results on error', async () => {
    const a = summary(1);
    const b = summary(2);
    const c = summary(3);
    mockedFetchNearby.mockResolvedValueOnce(
      page({ nearby: [a], online: [b], unmatched: [c], total: 4, returned: 3, hasMore: true, nextOffset: 3 }),
    );
    const store = makeStore();
    await store.dispatch(loadNearby());
    expect(store.getState().browse.nextOffset).toBe(3);

    store.dispatch(setFilters({ ...emptyFilters(), offerTypes: ['coupon_code'] }));
    expect(store.getState().browse.nextOffset).toBe(0);

    mockedFetchNearby.mockRejectedValueOnce(new Error('network down'));
    await store.dispatch(loadNearby());

    const state = store.getState().browse;
    expect(state.loading).toBe(false);
    expect(state.error).toBe('network down');
    expect(state.nearby).toEqual([a]);
    expect(state.online).toEqual([b]);
    expect(state.unmatched).toEqual([c]);
  });

  it('loadNearby serializes active taxonomy filters and default Riyadh centre', async () => {
    mockedFetchTaxonomy.mockResolvedValueOnce(taxonomyTerms);
    mockedFetchNearby.mockResolvedValueOnce(page({ total: 0, returned: 0 }));
    const store = makeStore();

    await store.dispatch(loadTaxonomy());
    expect(store.getState().browse.taxonomyTerms).toEqual(taxonomyTerms);

    store.dispatch(toggleDomainSelection('food_drink'));
    store.dispatch(toggleOfferTypeSelection('coupon_code'));
    await store.dispatch(loadNearby());

    expect(mockedFetchNearby).toHaveBeenLastCalledWith(
      expect.objectContaining({
        lat: 24.7136,
        lon: 46.6753,
        radius: 10000,
        limit: 50,
        offset: 0,
        category: ['food_drink', 'food_drink.grocery'],
        offerTypes: ['coupon_code'],
      }),
      expect.objectContaining({ signal: expect.any(AbortSignal) }),
    );
  });

  it('loadTaxonomy leaves an empty list when the taxonomy request fails', async () => {
    mockedFetchTaxonomy.mockRejectedValueOnce(new Error('taxonomy disabled'));
    const store = makeStore();

    await store.dispatch(loadTaxonomy());

    expect(store.getState().browse.taxonomyTerms).toEqual([]);
  });

  it('setFallbackLocation uses Riyadh centre with approximate notice and setGeolocationCoords persists last location', () => {
    const store = makeStore();

    store.dispatch(setGeolocationCoords({ lat: 24.69, lon: 46.72 }));

    let state = store.getState().browse;
    expect(state.coords).toEqual({ lat: 24.69, lon: 46.72 });
    expect(state.locationSource).toBe('geolocation');
    expect(state.approximate).toBe(false);
    expect(JSON.parse(localStorage.getItem(LAST_LOCATION_STORAGE_KEY) as string)).toEqual({ lat: 24.69, lon: 46.72 });

    store.dispatch(setFallbackLocation());
    state = store.getState().browse;
    expect(state.coords).toEqual({ lat: 24.7136, lon: 46.6753 });
    expect(state.locationSource).toBe('default');
    expect(state.approximate).toBe(true);

    store.dispatch(setRadiusMetres(500));
    expect(store.getState().browse.radiusMetres).toBe(1000);
    store.dispatch(setRadiusMetres(60000));
    expect(store.getState().browse.radiusMetres).toBe(50000);
  });

  it('loadInsights hides section on error and loadOfferDetail forwards active context', async () => {
    const store = makeStore();
    mockedFetchInsights.mockRejectedValueOnce(new Error('404'));
    await store.dispatch(loadInsights());
    expect(store.getState().browse.insightsUnavailable).toBe(true);
    expect(store.getState().browse.insights).toBeNull();

    mockedFetchInsights.mockResolvedValueOnce(insights);
    await store.dispatch(loadInsights('SA'));
    expect(mockedFetchInsights).toHaveBeenLastCalledWith('SA');
    expect(store.getState().browse.insights).toEqual(insights);
    expect(store.getState().browse.insightsUnavailable).toBe(false);

    const detail = {
      id: 7,
      offerKey: 'offer-7',
      titleEn: 'Offer 7',
      category: 'DINING',
      channel: 'IN_STORE',
      sourceUrl: 'https://example.test/7',
      lastVerifiedAt: '2026-12-29T00:00:00Z',
      eligibility: [],
      windows: [],
    } as OfferDetail;
    store.dispatch(setGeolocationCoords({ lat: 24.5, lon: 46.5 }));
    store.dispatch(setRadiusMetres(5000));
    mockedFetchOfferDetail.mockResolvedValueOnce(detail);

    await store.dispatch(loadOfferDetail(7));

    expect(mockedFetchOfferDetail).toHaveBeenCalledWith(7, { lat: 24.5, lon: 46.5, radius: 5000 });
    expect(store.getState().browse.detail).toEqual(detail);

    mockedFetchOfferDetail.mockResolvedValueOnce({ ...detail, id: 8 });
    await store.dispatch(loadOfferDetail({ id: 8, context: { lat: 1, lon: 2, radius: 3000 } }));
    expect(mockedFetchOfferDetail).toHaveBeenLastCalledWith(8, { lat: 1, lon: 2, radius: 3000 });

    mockedFetchOfferDetail.mockRejectedValueOnce({ message: 'Not Found', response: { status: 404 } });
    await store.dispatch(loadOfferDetail(9));
    expect(store.getState().browse.detail).toBeNull();
    expect(store.getState().browse.detailNotFound).toBe(true);
    expect(store.getState().browse.error).toBe('Not Found');
  });
});
