import { existsSync, readFileSync } from 'node:fs';
import { resolve as resolvePath } from 'node:path';

import { configureStore } from '@reduxjs/toolkit';
import axios from 'axios';
import { afterEach, describe, expect, it, vi } from 'vitest';

import {
  API_BASE,
  fetchCardProducts,
  fetchInsights,
  fetchNearby,
  fetchOfferDetail,
  fetchSocialProof,
  fetchTaxonomy,
  serializeNearbyParams,
} from './api/browse-api';
import type {
  CardProductView,
  NearbyQueryParams,
  NearbySearchResponse,
  OfferDetail,
  OfferInsights,
  OfferSummary,
  SocialProof,
  TaxonomyTerm,
} from './api/types';
import { INTENT_CHIPS, categoriesForChips } from './intent';
import {
  CITY_CENTRES,
  clampRadiusKm,
  DEFAULT_CITY,
  DEFAULT_RADIUS_KM,
  DEFAULT_RADIUS_M,
  MAX_RADIUS_KM,
  MAX_RADIUS_M,
  MIN_RADIUS_KM,
  RADIUS_STEP_KM,
  radiusKmToMetres,
} from './location';
import browseReducer, { loadNearby, selectNearby, selectOnline } from './store/browse-slice';

const makeStore = () => configureStore({ reducer: { browse: browseReducer } });

const makeSummary = (id: number, distanceMetres: number | null): OfferSummary =>
  ({
    id,
    offerKey: `offer-${id}`,
    titleEn: `Offer ${id}`,
    category: 'DINING',
    channel: 'IN_STORE',
    distanceMetres,
    sourceUrl: `https://example.test/${id}`,
    lastVerifiedAt: '2026-12-29T00:00:00Z',
  }) as OfferSummary;

const makeResponse = (): NearbySearchResponse => ({
  nearby: [makeSummary(1, 1200)],
  online: [makeSummary(2, null)],
  unmatched: [makeSummary(3, null)],
  centreLatitude: 24.7136,
  centreLongitude: 46.6753,
  radiusMetres: 10000,
  total: 3,
  returned: 3,
  hasMore: false,
  nextOffset: 3,
  marketResolved: true,
  resolvedCountry: 'SA',
  taxonomyVersion: 2,
  applied: { category: [], offerTypes: [], merchantIds: [], issuers: [] },
  facets: { domain: [], offerType: [] },
});

afterEach(() => {
  vi.restoreAllMocks();
});

describe('browse API client', () => {
  it('exposes the gateway-relative API base', () => {
    expect(API_BASE).toBe('/services/mfg/api');
  });

  describe('serializeNearbyParams', () => {
    it('sends lat, lon and the default radius, and omits absent filters', () => {
      const params = serializeNearbyParams({ lat: 24.7136, lon: 46.6753 });

      expect(params).toEqual({ lat: 24.7136, lon: 46.6753, radius: 10000 });
      expect(Object.keys(params).sort()).toEqual(['lat', 'lon', 'radius']);
    });

    it('sends taxonomy category codes instead of legacy categories', () => {
      const params = serializeNearbyParams({ lat: 24.7136, lon: 46.6753, category: ['food_drink', 'shopping.fashion'] });
      expect(params.category).toBe('food_drink,shopping.fashion');
      expect('categories' in params).toBe(false);

      const legacy = serializeNearbyParams({ lat: 1, lon: 2, categories: ['DINING'] } as unknown as NearbyQueryParams);
      expect('categories' in legacy).toBe(false);
    });

    it('supports offerTypes, merchantIds, brandKeys, issuers and offset', () => {
      const params = serializeNearbyParams({
        lat: 1,
        lon: 2,
        limit: 50,
        offset: 25,
        category: ['food_drink'],
        offerTypes: ['coupon_code', 'cashback'],
        merchantIds: [42, 43],
        brandKeys: ['lulu'],
        issuers: ['SAIB'],
        countryCode: 'SA',
      });

      expect(params).toEqual({
        lat: 1,
        lon: 2,
        radius: 10000,
        limit: 50,
        offset: 25,
        category: 'food_drink',
        offerTypes: 'coupon_code,cashback',
        merchantIds: '42,43',
        brandKeys: 'lulu',
        issuers: 'SAIB',
        countryCode: 'SA',
      });
    });

    it('omits empty lists, offset 0 and blank values', () => {
      const params = serializeNearbyParams({
        lat: 1,
        lon: 2,
        offset: 0,
        category: [],
        offerTypes: [],
        merchantIds: [],
        brandKeys: [],
        issuers: [],
        q: '   ',
      });

      expect(params).toEqual({ lat: 1, lon: 2, radius: 10000 });
      for (const key of ['category', 'offerTypes', 'merchantIds', 'brandKeys', 'issuers', 'q', 'offset', 'countryCode']) {
        expect(key in params, key).toBe(false);
      }
    });

    it('sends cardProductIds as comma-joined numeric ids and trims a non-blank q', () => {
      expect(serializeNearbyParams({ lat: 1, lon: 2, cardProductIds: [1, 2] }).cardProductIds).toBe('1,2');
      expect('cardProductIds' in serializeNearbyParams({ lat: 1, lon: 2, cardProductIds: [] })).toBe(false);
      expect('q' in serializeNearbyParams({ lat: 1, lon: 2, q: '   ' })).toBe(false);
      expect(serializeNearbyParams({ lat: 1, lon: 2, q: '  coffee  ' }).q).toBe('coffee');
    });

    it('passes explicit radius and limit through and never forwards envelope, amount or key fields', () => {
      const unsafe = { lat: 1, lon: 2, radius: 5000, limit: 20, envelope: 100, amount: 50, key: 'secret' } as unknown as NearbyQueryParams;

      const params = serializeNearbyParams(unsafe);

      expect(params).toEqual({ lat: 1, lon: 2, radius: 5000, limit: 20 });
      expect(Object.keys(params)).not.toContain('envelope');
      expect(Object.keys(params)).not.toContain('amount');
      expect(Object.keys(params)).not.toContain('key');
    });
  });

  describe('http calls', () => {
    it('fetches nearby offers from /services/mfg/api/offers/nearby with serialized params', async () => {
      const payload = makeResponse();
      const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: payload } as never);

      const result = await fetchNearby({ lat: 24.7136, lon: 46.6753, category: ['food_drink'], offset: 50 });

      expect(getSpy).toHaveBeenCalledWith('/services/mfg/api/offers/nearby', {
        params: { lat: 24.7136, lon: 46.6753, radius: 10000, offset: 50, category: 'food_drink' },
      });
      expect(result).toEqual(payload);
    });

    it('fetches taxonomy terms from /services/mfg/api/public/offers/taxonomy', async () => {
      const payload: TaxonomyTerm[] = [
        { code: 'food_drink', dimension: 'DOMAIN', parentCode: null, labelEn: 'Food & drink', labelAr: 'طعام وشراب', sortOrder: 1 },
      ];
      const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: payload } as never);

      const result = await fetchTaxonomy();

      expect(getSpy).toHaveBeenCalledWith('/services/mfg/api/public/offers/taxonomy');
      expect(result).toEqual(payload);
    });

    it('fetches insights from /services/mfg/api/offers/insights with optional countryCode', async () => {
      const payload: OfferInsights = {
        scope: 'ALL_ACTIVE',
        asOf: '2026-12-29T00:00:00Z',
        totalOffers: 1,
        totalStores: 1,
        totalIssuers: 1,
        banks: [],
        stores: [],
        categories: [],
        offerTypes: [],
      };
      const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: payload } as never);

      await fetchInsights();
      expect(getSpy).toHaveBeenLastCalledWith('/services/mfg/api/offers/insights');

      await fetchInsights('SA');
      expect(getSpy).toHaveBeenLastCalledWith('/services/mfg/api/offers/insights', { params: { countryCode: 'SA' } });
    });

    it('fetches an offer detail from /services/mfg/api/public/offers/{id} without params and with location context', async () => {
      const payload = { id: 7 } as unknown as OfferDetail;
      const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: payload } as never);

      await fetchOfferDetail(7);
      expect(getSpy).toHaveBeenLastCalledWith('/services/mfg/api/public/offers/7');

      await fetchOfferDetail(7, { lat: 24.7136, lon: 46.6753, radius: 5000 });
      expect(getSpy).toHaveBeenLastCalledWith('/services/mfg/api/public/offers/7', {
        params: { lat: 24.7136, lon: 46.6753, radius: 5000 },
      });

      await fetchOfferDetail(7, { lat: 24.7136, lon: 46.6753 });
      expect(getSpy).toHaveBeenLastCalledWith('/services/mfg/api/public/offers/7', {
        params: { lat: 24.7136, lon: 46.6753, radius: 10000 },
      });
    });

    it('fetches social proof from /services/mfg/api/public/offers/{id}/social-proof', async () => {
      const payload: SocialProof = { offerId: 7, distinctSavers: 12, threshold: 10, visible: true, demoData: false };
      const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: payload } as never);

      const result = await fetchSocialProof(7);

      expect(getSpy).toHaveBeenCalledWith('/services/mfg/api/public/offers/7/social-proof');
      expect(result).toEqual(payload);
    });

    it('fetches the card product catalogue from /services/mfg/api/public/card-products', async () => {
      const payload = [{ id: 1 }] as unknown as CardProductView[];
      const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: payload } as never);

      const result = await fetchCardProducts();

      expect(getSpy).toHaveBeenCalledWith('/services/mfg/api/public/card-products');
      expect(result).toEqual(payload);
    });
  });
});

describe('location helpers', () => {
  it('pins city centres, default city and radius bounds', () => {
    expect(CITY_CENTRES.RIYADH).toEqual({ lat: 24.7136, lon: 46.6753 });
    expect(CITY_CENTRES.KHOBAR).toEqual({ lat: 26.2172, lon: 50.1971 });
    expect(CITY_CENTRES.MECCA).toEqual({ lat: 21.3891, lon: 39.8579 });
    expect(Object.keys(CITY_CENTRES)).toHaveLength(23);
    expect(DEFAULT_CITY).toBe('RIYADH');
    expect(DEFAULT_RADIUS_M).toBe(10000);
    expect(MAX_RADIUS_M).toBe(50000);
    expect(MIN_RADIUS_KM).toBe(1);
    expect(MAX_RADIUS_KM).toBe(50);
    expect(DEFAULT_RADIUS_KM).toBe(10);
    expect(RADIUS_STEP_KM).toBe(1);
  });

  it('converts radius kilometres to metres and clamps to the slider bounds', () => {
    expect(radiusKmToMetres(10)).toBe(10000);
    expect(radiusKmToMetres(1)).toBe(1000);
    expect(radiusKmToMetres(50)).toBe(50000);
    expect(clampRadiusKm(0)).toBe(1);
    expect(clampRadiusKm(60)).toBe(50);
    expect(clampRadiusKm(Number.NaN)).toBe(10);
    expect(clampRadiusKm(25)).toBe(25);
  });
});

describe('intent helpers', () => {
  it('maps intent chips to taxonomy domain codes', () => {
    expect(INTENT_CHIPS).toEqual({
      EAT: ['food_drink'],
      FUN: ['entertainment'],
      SHOP: ['shopping'],
    });
    expect(categoriesForChips(['EAT'])).toEqual(['food_drink']);
    expect(categoriesForChips(['FUN', 'SHOP'])).toEqual(['entertainment', 'shopping']);
    expect(categoriesForChips([])).toEqual([]);
  });

  it('dedupes categories while keeping chip order', () => {
    expect(categoriesForChips(['FUN', 'EAT', 'FUN', 'SHOP'])).toEqual(['entertainment', 'food_drink', 'shopping']);
  });
});

describe('browse slice response mapping', () => {
  it('loadNearby maps the default Riyadh centre and stores nearby, online and unmatched separately', async () => {
    const payload = makeResponse();
    const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: payload } as never);
    const store = makeStore();

    await store.dispatch(loadNearby());

    expect(getSpy).toHaveBeenCalledWith('/services/mfg/api/offers/nearby', {
      params: expect.objectContaining({ lat: 24.7136, lon: 46.6753, radius: 10000, limit: 50 }),
      signal: expect.any(AbortSignal),
    });
    const state = store.getState().browse;
    expect(state.loading).toBe(false);
    expect(state.error).toBeNull();
    expect(state.nearby).toEqual(payload.nearby);
    expect(state.online).toEqual(payload.online);
    expect(state.unmatched).toEqual(payload.unmatched);
    expect(state.total).toBe(3);
    expect(state.returned).toBe(3);
    expect(state.nextOffset).toBe(3);
    expect(state.hasMore).toBe(false);
    expect(state.taxonomyVersion).toBe(2);
    expect(selectNearby(store.getState())).toEqual(payload.nearby);
    expect(selectOnline(store.getState())).toEqual(payload.online);
  });
});

describe('mfgBrowse i18n bundles', () => {
  const locateLocaleFile = (locale: string): string => {
    const candidates = [
      resolvePath(process.cwd(), 'src/main/webapp/i18n', locale, 'mfgBrowse.json'),
      resolvePath(process.cwd(), 'mfg/src/main/webapp/i18n', locale, 'mfgBrowse.json'),
      resolvePath(process.cwd(), 'i18n', locale, 'mfgBrowse.json'),
    ];
    const found = candidates.find(candidate => existsSync(candidate));
    if (!found) {
      throw new Error(`mfgBrowse.json for ${locale} not found`);
    }
    return found;
  };

  const readLocale = (locale: string): Record<string, unknown> =>
    JSON.parse(readFileSync(locateLocaleFile(locale), 'utf8')) as Record<string, unknown>;

  const flatten = (value: unknown, prefix = ''): Record<string, string> => {
    if (typeof value === 'string') {
      return { [prefix]: value };
    }
    if (value && typeof value === 'object') {
      return Object.entries(value as Record<string, unknown>).reduce<Record<string, string>>((acc, [key, child]) => {
        const path = prefix ? `${prefix}.${key}` : key;
        return { ...acc, ...flatten(child, path) };
      }, {});
    }
    return { [prefix]: '' };
  };

  const PINNED_KEYS = [
    'mfgBrowse.title',
    'mfgBrowse.nearCitySetLocation',
    'mfgBrowse.whatDoYouWant',
    'mfgBrowse.intent.eat',
    'mfgBrowse.intent.fun',
    'mfgBrowse.intent.shop',
    'mfgBrowse.intent.freeTextLabel',
    'mfgBrowse.intent.placeholder',
    'mfgBrowse.intent.apply',
    'mfgBrowse.intent.clear',
    'mfgBrowse.location.setLocation',
    'mfgBrowse.location.useMyLocation',
    'mfgBrowse.location.searchCitiesLabel',
    'mfgBrowse.location.searchCitiesPlaceholder',
    'mfgBrowse.location.noCitiesMatch',
    'mfgBrowse.location.fallback',
    'mfgBrowse.filters.title',
    'mfgBrowse.filters.domain',
    'mfgBrowse.filters.offerType',
    'mfgBrowse.filters.clearAll',
    'mfgBrowse.radius.label',
    'mfgBrowse.radius.ariaLabel',
    'mfgBrowse.radius.value',
    'mfgBrowse.city.riyadh',
    'mfgBrowse.city.khobar',
    'mfgBrowse.results.nearby',
    'mfgBrowse.results.online',
    'mfgBrowse.results.loading',
    'mfgBrowse.results.empty',
    'mfgBrowse.results.showing',
    'mfgBrowse.insights.title',
    'mfgBrowse.insights.banks',
    'mfgBrowse.insights.stores',
    'mfgBrowse.insights.categories',
    'mfgBrowse.insights.offerTypes',
    'mfgBrowse.insights.other',
    'mfgBrowse.insights.totalOffers',
    'mfgBrowse.insights.collapse',
    'mfgBrowse.insights.expand',
    'mfgBrowse.insights.chartAria',
    'mfgBrowse.insights.tableCaption',
    'mfgBrowse.insights.columnLabel',
    'mfgBrowse.insights.columnCount',
    'mfgBrowse.insights.empty',
    'mfgBrowse.intent.close',
    'mfgBrowse.location.active',
    'mfgBrowse.location.geolocationNeeded',
    'mfgBrowse.location.geolocationHint',
    'mfgBrowse.location.retry',
    'mfgBrowse.results.noOffersNearby',
    'mfgBrowse.results.widenRadiusHint',
    'mfgBrowse.results.clearFiltersHint',
    'mfgBrowse.results.clearFilters',
    'mfgBrowse.results.nearbyHeading',
    'mfgBrowse.results.onlineHeading',
    'mfgBrowse.results.unmatchedHeading',
    'mfgBrowse.results.loadMore',
    'mfgBrowse.results.summary',
    'mfgBrowse.results.nearbyEmpty',
    'mfgBrowse.results.error',
    'mfgBrowse.results.retry',
    'mfgBrowse.filters.apply',
    'mfgBrowse.filters.remove',
    'mfgBrowse.filters.active',
    'mfgBrowse.filters.disabledHint',
    'mfgBrowse.filters.merchant',
    'mfgBrowse.filters.issuer',
    'mfgBrowse.filters.brand',
    'mfgBrowse.filters.query',
    'mfgBrowse.filters.open',
    'mfgBrowse.filters.close',
    'mfgBrowse.view.label',
    'mfgBrowse.view.cards',
    'mfgBrowse.view.map',
    'mfgBrowse.map.loading',
    'mfgBrowse.map.unavailable',
    'mfgBrowse.map.recenter',
    'mfgBrowse.map.vehicle',
    'mfgBrowse.map.offerPin',
    'mfgBrowse.map.close',
    'mfgBrowse.map.quotaExhausted',
    'mfgBrowse.map.sessionsRemaining',
    'mfgBrowse.offer.distanceMetres',
    'mfgBrowse.offer.distanceKm',
    'mfgBrowse.offer.price',
    'mfgBrowse.offer.was',
    'mfgBrowse.offer.priceValue',
    'mfgBrowse.offer.validRange',
    'mfgBrowse.offer.condition.NEW',
    'mfgBrowse.offer.condition.REFURBISHED',
    'mfgBrowse.offer.condition.USED',
    'mfgBrowse.offer.condition.SERVICE',
    'mfgBrowse.offer.unlock.card',
    'mfgBrowse.offer.unlock.programme',
    'mfgBrowse.offer.unlock.none',
    'mfgBrowse.offer.validWindow',
    'mfgBrowse.offer.validFrom',
    'mfgBrowse.offer.validTo',
    'mfgBrowse.offer.unbounded',
    'mfgBrowse.offer.codeLabel',
    'mfgBrowse.offer.copyCode',
    'mfgBrowse.offer.copyCodeAria',
    'mfgBrowse.offer.copied',
    'mfgBrowse.offer.sourceCredit',
    'mfgBrowse.offer.typeBadge',
    'mfgBrowse.benefit.PERCENT',
    'mfgBrowse.benefit.FIXED_AMOUNT',
    'mfgBrowse.benefit.BOGO',
    'mfgBrowse.benefit.FREE_ITEM',
    'mfgBrowse.benefit.FREE_DELIVERY',
    'mfgBrowse.benefit.CASHBACK',
    'mfgBrowse.benefit.POINTS',
    'mfgBrowse.benefit.BUNDLE',
    'mfgBrowse.benefit.UPGRADE',
    'mfgBrowse.benefit.TRIAL',
    'mfgBrowse.benefit.PROMO_PRICE',
    'mfgBrowse.benefit.OTHER',
    'mfgBrowse.englishOnly',
    'mfgBrowse.detail.promoCode',
    'mfgBrowse.detail.copyCode',
    'mfgBrowse.detail.copyCodeAria',
    'mfgBrowse.detail.copied',
    'mfgBrowse.detail.benefit',
    'mfgBrowse.detail.region',
    'mfgBrowse.detail.sourceName',
    'mfgBrowse.detail.license',
    'mfgBrowse.detail.attribution',
    'mfgBrowse.detail.address',
    'mfgBrowse.detail.hours',
    'mfgBrowse.detail.map',
    'mfgBrowse.detail.website',
    'mfgBrowse.detail.phone',
    'mfgBrowse.detail.app',
    'mfgBrowse.detail.deepLink',
    'mfgBrowse.detail.eligibility',
    'mfgBrowse.detail.windows',
    'mfgBrowse.detail.verifiedToday',
    'mfgBrowse.detail.verifiedDaysAgo',
    'mfgBrowse.detail.source',
    'mfgBrowse.detail.flyer',
    'mfgBrowse.detail.pages',
    'mfgBrowse.detail.back',
    'mfgBrowse.detail.notFound',
    'mfgBrowse.detail.loadError',
    'mfgBrowse.detail.loading',
    'mfgBrowse.detail.pagesCount',
    'mfgBrowse.detail.windowDays',
    'mfgBrowse.detail.windowTime',
    'mfgBrowse.detail.windowTimezone',
    'mfgBrowse.detail.eligibilityFields.issuer',
    'mfgBrowse.detail.eligibilityFields.network',
    'mfgBrowse.detail.eligibilityFields.cardType',
    'mfgBrowse.detail.eligibilityFields.cardProduct',
    'mfgBrowse.detail.eligibilityFields.programme',
    'mfgBrowse.detail.eligibilityOr',
    'mfgBrowse.detail.separator',
    'mfgBrowse.detail.socialProof',
    'mfgBrowse.detail.demoBadge',
    'mfgBrowse.detail.categoryPath',
    'mfgBrowse.detail.offerTypes',
    'mfgBrowse.detail.brand',
    'mfgBrowse.match.nearbyBrand',
    'mfgBrowse.match.nearbyPlace',
    'mfgBrowse.match.nearbyProduct',
    'mfgBrowse.match.keyword',
    'mfgBrowse.match.cityOffer',
    'mfgBrowse.match.lowerConfidence',
    'mfgBrowse.match.distance',
    'mfgBrowse.match.none',
    'mfgBrowse.attribution.osm',
    'mfgBrowse.results.error',
    'mfgBrowse.offer.distanceMetres',
    'mfgBrowse.offer.distanceKm',
    'mfgBrowse.offer.price',
    'mfgBrowse.offer.was',
    'mfgBrowse.offer.unlock.card',
    'mfgBrowse.offer.unlock.programme',
    'mfgBrowse.offer.unlock.none',
    'mfgBrowse.offer.validWindow',
    'mfgBrowse.offer.validFrom',
    'mfgBrowse.offer.validTo',
    'mfgBrowse.offer.unbounded',
    'mfgBrowse.englishOnly',
    'mfgBrowse.detail.address',
    'mfgBrowse.detail.hours',
    'mfgBrowse.detail.map',
    'mfgBrowse.detail.website',
    'mfgBrowse.detail.phone',
    'mfgBrowse.detail.app',
    'mfgBrowse.detail.deepLink',
    'mfgBrowse.detail.eligibility',
    'mfgBrowse.detail.windows',
    'mfgBrowse.detail.verifiedToday',
    'mfgBrowse.detail.verifiedDaysAgo',
    'mfgBrowse.detail.source',
    'mfgBrowse.detail.flyer',
    'mfgBrowse.detail.pages',
    'mfgBrowse.detail.back',
    'mfgBrowse.detail.notFound',
    'mfgBrowse.detail.loadError',
    'mfgBrowse.detail.socialProof',
    'mfgBrowse.detail.demoBadge',
  ];

  const en = flatten(readLocale('en'));
  const ar = flatten(readLocale('ar-ly'));

  it('has deep-equal, non-empty key sets in en and ar-ly', () => {
    const enKeys = Object.keys(en).sort();
    const arKeys = Object.keys(ar).sort();

    expect(enKeys.length).toBeGreaterThan(0);
    expect(arKeys).toEqual(enKeys);
  });

  it('contains every pinned key', () => {
    const enKeys = new Set(Object.keys(en));
    const arKeys = new Set(Object.keys(ar));

    for (const key of PINNED_KEYS) {
      expect(enKeys.has(key), `en missing ${key}`).toBe(true);
      expect(arKeys.has(key), `ar-ly missing ${key}`).toBe(true);
    }
  });

  it('keeps en and ar-ly key parity across the mfg bundles used by the webapp', () => {
    const findBundle = (locale: string, file: string): string => {
      const candidates = [
        resolvePath(process.cwd(), 'src/main/webapp/i18n', locale, file),
        resolvePath(process.cwd(), 'mfg/src/main/webapp/i18n', locale, file),
        resolvePath(process.cwd(), 'i18n', locale, file),
      ];
      const found = candidates.find(candidate => existsSync(candidate));
      if (!found) {
        throw new Error(`${file} for ${locale} not found`);
      }
      return found;
    };
    const readFlattened = (locale: string, file: string): Record<string, string> =>
      flatten(JSON.parse(readFileSync(findBundle(locale, file), 'utf8')));

    for (const file of ['mfgBrowse.json', 'mfgHome.json', 'mfg-offerTaxonomy.json', 'home.json', 'landing.json']) {
      const enBundle = readFlattened('en', file);
      const arBundle = readFlattened('ar-ly', file);
      expect(Object.keys(enBundle).sort(), `${file} en key parity`).toEqual(Object.keys(arBundle).sort());
      for (const [key, value] of Object.entries(enBundle)) {
        expect(value.trim(), `${file} en ${key}`).not.toBe('');
      }
      for (const [key, value] of Object.entries(arBundle)) {
        expect(value.trim(), `${file} ar-ly ${key}`).not.toBe('');
      }
    }

    const enTaxonomy = readFlattened('en', 'mfg-offerTaxonomy.json');
    const arTaxonomy = readFlattened('ar-ly', 'mfg-offerTaxonomy.json');
    for (const key of [
      'mfgApp.OfferTaxonomy.food_drink.label',
      'mfgApp.OfferTaxonomy.food_drink.grocery',
      'mfgApp.OfferTaxonomy.coupon_code',
      'mfgApp.OfferTaxonomy.membership',
    ]) {
      expect(enTaxonomy[key]?.trim().length, `en taxonomy ${key}`).toBeGreaterThan(0);
      expect(arTaxonomy[key]?.trim().length, `ar-ly taxonomy ${key}`).toBeGreaterThan(0);
    }
  });

  it('has no blank values and keeps the pinned near-city label', () => {
    for (const [key, value] of Object.entries(en)) {
      expect(value.trim(), `en ${key}`).not.toBe('');
    }
    for (const [key, value] of Object.entries(ar)) {
      expect(value.trim(), `ar-ly ${key}`).not.toBe('');
    }
    expect(en['mfgBrowse.nearCitySetLocation']).toBe('Near {{city}} — set your location');
  });
});
