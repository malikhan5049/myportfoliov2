import { existsSync, readFileSync } from 'node:fs';
import { resolve as resolvePath } from 'node:path';

import { configureStore } from '@reduxjs/toolkit';
import axios from 'axios';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { API_BASE, fetchCardProducts, fetchNearby, fetchOfferDetail, fetchSocialProof, serializeNearbyParams } from './api/browse-api';
import type { CardProductView, NearbyQueryParams, NearbySearchResponse, OfferDetail, OfferSummary, SocialProof } from './api/types';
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
  locationLabelKey,
  readLastCity,
  writeLastCity,
} from './location';
import browseReducer, {
  clearIntent,
  loadNearby,
  loadOfferDetail,
  loadSocialProof,
  selectNearby,
  selectOnline,
  selectShowSetLocationLabel,
  setCity,
  setGeolocationCoords,
  setQueryText,
  toggleChip,
} from './store/browse-slice';

const memoryStorage = (): Storage => {
  let data: Record<string, string> = {};
  return {
    get length() {
      return Object.keys(data).length;
    },
    clear() {
      data = {};
    },
    getItem(key: string) {
      return key in data ? data[key] : null;
    },
    key(index: number) {
      return Object.keys(data)[index] ?? null;
    },
    removeItem(key: string) {
      delete data[key];
    },
    setItem(key: string, value: string) {
      data[key] = value;
    },
  } as Storage;
};

const makeStore = () => configureStore({ reducer: { browse: browseReducer } });
type TestState = ReturnType<ReturnType<typeof makeStore>['getState']>;

const makeSummary = (id: number, distanceMetres: number | null): OfferSummary => ({ id, distanceMetres }) as unknown as OfferSummary;

const makeResponse = (): NearbySearchResponse => ({
  nearby: [makeSummary(1, 1200)],
  online: [makeSummary(2, null)],
  centreLatitude: 24.7136,
  centreLongitude: 46.6753,
  radiusMetres: 10000,
});

afterEach(() => {
  vi.restoreAllMocks();
});

describe('browse API client', () => {
  it('exposes the gateway-relative API base', () => {
    expect(API_BASE).toBe('/services/mfg/api');
  });

  describe('serializeNearbyParams', () => {
    it('sends lat, lon and the default radius, and omits categories, q and cardProductIds', () => {
      const params = serializeNearbyParams({ lat: 24.7136, lon: 46.6753 });

      expect(params).toEqual({ lat: 24.7136, lon: 46.6753, radius: 10000 });
      expect(Object.keys(params).sort()).toEqual(['lat', 'lon', 'radius']);
    });

    it('sends chips as comma-joined categories enum values', () => {
      const params = serializeNearbyParams({ lat: 24.7136, lon: 46.6753, categories: ['DINING', 'GROCERY'] });

      expect(params.categories).toBe('DINING,GROCERY');
    });

    it('sends cardProductIds as comma-joined numeric ids and omits the key when empty', () => {
      expect(serializeNearbyParams({ lat: 1, lon: 2, cardProductIds: [1, 2] }).cardProductIds).toBe('1,2');
      expect('cardProductIds' in serializeNearbyParams({ lat: 1, lon: 2, cardProductIds: [] })).toBe(false);
    });

    it('omits a blank q and trims a non-blank q', () => {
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

      const result = await fetchNearby({ lat: 24.7136, lon: 46.6753 });

      expect(getSpy).toHaveBeenCalledWith('/services/mfg/api/offers/nearby', {
        params: { lat: 24.7136, lon: 46.6753, radius: 10000 },
      });
      expect(result).toEqual(payload);
    });

    it('fetches an offer detail from /services/mfg/api/public/offers/{id}', async () => {
      const payload = { id: 7 } as unknown as OfferDetail;
      const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: payload } as never);

      const result = await fetchOfferDetail(7);

      expect(getSpy).toHaveBeenCalledWith('/services/mfg/api/public/offers/7');
      expect(result).toEqual(payload);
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
    expect(MAX_RADIUS_M).toBe(100000);
    expect(MIN_RADIUS_KM).toBe(1);
    expect(MAX_RADIUS_KM).toBe(100);
    expect(DEFAULT_RADIUS_KM).toBe(10);
    expect(RADIUS_STEP_KM).toBe(1);
  });

  it('converts radius kilometres to metres and clamps to the slider bounds', () => {
    expect(radiusKmToMetres(10)).toBe(10000);
    expect(radiusKmToMetres(1)).toBe(1000);
    expect(radiusKmToMetres(100)).toBe(100000);
    expect(clampRadiusKm(0)).toBe(1);
    expect(clampRadiusKm(150)).toBe(100);
    expect(clampRadiusKm(Number.NaN)).toBe(10);
    expect(clampRadiusKm(25)).toBe(25);
  });

  it('defaults to Riyadh when no city is stored or the stored value is unknown, and normalises stored city keys', () => {
    const storage = memoryStorage();
    expect(readLastCity(storage)).toBe('RIYADH');

    storage.setItem('mfg.browse.city', 'UNKNOWN');
    expect(readLastCity(storage)).toBe('RIYADH');

    storage.setItem('mfg.browse.city', 'LEGACY_CITY');
    expect(readLastCity(storage)).toBe('RIYADH');

    storage.setItem('mfg.browse.city', 'mecca');
    expect(readLastCity(storage)).toBe('MECCA');

    storage.setItem('mfg.browse.city', 'khobar');
    expect(readLastCity(storage)).toBe('KHOBAR');
  });

  it('writes the last city only into localStorage key mfg.browse.city', () => {
    const storage = memoryStorage();
    const setSpy = vi.spyOn(storage, 'setItem');

    writeLastCity(storage, 'KHOBAR');

    expect(setSpy).toHaveBeenCalledWith('mfg.browse.city', 'KHOBAR');
    expect(readLastCity(storage)).toBe('KHOBAR');
  });

  it('returns the near-city label key for the default source and the city key otherwise', () => {
    expect(locationLabelKey('RIYADH', 'default')).toBe('mfgBrowse.nearCitySetLocation');
    expect(locationLabelKey('KHOBAR', 'default')).toBe('mfgBrowse.nearCitySetLocation');
    expect(locationLabelKey('RIYADH', 'manual')).toBe('mfgBrowse.city.riyadh');
    expect(locationLabelKey('KHOBAR', 'manual')).toBe('mfgBrowse.city.khobar');
    expect(locationLabelKey('MECCA', 'manual')).toBe('mfgBrowse.city.mecca');
    expect(locationLabelKey('KHOBAR', 'geolocation')).toBe('mfgBrowse.city.khobar');
  });
});

describe('intent helpers', () => {
  it('maps intent chips to offer categories', () => {
    expect(INTENT_CHIPS).toEqual({
      EAT: ['DINING', 'GROCERY'],
      FUN: ['ENTERTAINMENT'],
      SHOP: ['SHOPPING'],
    });
    expect(categoriesForChips(['EAT'])).toEqual(['DINING', 'GROCERY']);
    expect(categoriesForChips(['FUN', 'SHOP'])).toEqual(['ENTERTAINMENT', 'SHOPPING']);
    expect(categoriesForChips([])).toEqual([]);
  });

  it('dedupes categories while keeping chip order', () => {
    expect(categoriesForChips(['FUN', 'EAT', 'FUN', 'SHOP'])).toEqual(['ENTERTAINMENT', 'DINING', 'GROCERY', 'SHOPPING']);
  });
});

describe('browse slice', () => {
  beforeEach(() => {
    localStorage.clear();
  });

  it('starts with Riyadh, default location source, radius 10000, empty intent and lists', () => {
    const store = makeStore();
    const state = store.getState().browse;

    expect(state).toEqual({
      city: 'RIYADH',
      locationSource: 'default',
      coords: null,
      radiusMetres: 10000,
      selectedChips: [],
      queryText: '',
      nearby: [],
      online: [],
      loading: false,
      error: null,
      detail: null,
      detailNotFound: false,
      socialProof: null,
    });
    expect(selectNearby(store.getState() as TestState)).toEqual([]);
    expect(selectOnline(store.getState() as TestState)).toEqual([]);
    expect(selectShowSetLocationLabel(store.getState() as TestState)).toBe(true);
  });

  it('setCity selects a manual city, clears geolocation coords and persists to localStorage', () => {
    const store = makeStore();

    store.dispatch(setGeolocationCoords({ lat: 1, lon: 2 }));
    store.dispatch(setCity('KHOBAR'));

    const state = store.getState().browse;
    expect(state.city).toBe('KHOBAR');
    expect(state.locationSource).toBe('manual');
    expect(state.coords).toBeNull();
    expect(localStorage.getItem('mfg.browse.city')).toBe('KHOBAR');
    expect(selectShowSetLocationLabel(store.getState() as TestState)).toBe(false);
  });

  it('setGeolocationCoords stores coords and marks the source as geolocation', () => {
    const store = makeStore();

    store.dispatch(setGeolocationCoords({ lat: 26.2, lon: 50.1, city: 'KHOBAR' }));

    const state = store.getState().browse;
    expect(state.coords).toEqual({ lat: 26.2, lon: 50.1 });
    expect(state.locationSource).toBe('geolocation');
    expect(state.city).toBe('KHOBAR');
    expect(selectShowSetLocationLabel(store.getState() as TestState)).toBe(false);
  });

  it('toggleChip adds and removes chips, setQueryText stores the query, clearIntent clears both', () => {
    const store = makeStore();

    store.dispatch(toggleChip('EAT'));
    store.dispatch(toggleChip('SHOP'));
    expect(store.getState().browse.selectedChips).toEqual(['EAT', 'SHOP']);

    store.dispatch(toggleChip('EAT'));
    expect(store.getState().browse.selectedChips).toEqual(['SHOP']);

    store.dispatch(setQueryText('coffee'));
    expect(store.getState().browse.queryText).toBe('coffee');

    store.dispatch(clearIntent());
    expect(store.getState().browse.selectedChips).toEqual([]);
    expect(store.getState().browse.queryText).toBe('');
  });

  it('loadNearby sends the default Riyadh centre and stores nearby and online separately without mapping distance', async () => {
    const payload = makeResponse();
    const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: payload } as never);
    const store = makeStore();

    await store.dispatch(loadNearby());

    expect(getSpy).toHaveBeenCalledWith('/services/mfg/api/offers/nearby', {
      params: expect.objectContaining({ lat: 24.7136, lon: 46.6753, radius: 10000 }),
    });
    const state = store.getState().browse;
    expect(state.loading).toBe(false);
    expect(state.error).toBeNull();
    expect(state.nearby).toEqual(payload.nearby);
    expect(state.online).toEqual(payload.online);
    expect(state.online[0]).toBe(payload.online[0]);
    expect(selectNearby(store.getState() as TestState)).toEqual(payload.nearby);
    expect(selectOnline(store.getState() as TestState)).toEqual(payload.online);
  });

  it('loadNearby uses the selected city centre, chips, trimmed query and radius', async () => {
    const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse() } as never);
    const store = makeStore();

    store.dispatch(setCity('KHOBAR'));
    store.dispatch(toggleChip('EAT'));
    store.dispatch(setQueryText('  coffee '));
    await store.dispatch(loadNearby());

    expect(getSpy).toHaveBeenCalledWith('/services/mfg/api/offers/nearby', {
      params: expect.objectContaining({
        lat: 26.2172,
        lon: 50.1971,
        radius: 10000,
        categories: 'DINING,GROCERY',
        q: 'coffee',
      }),
    });
  });

  it('loadNearby prefers geolocation coords and accepts overrides', async () => {
    const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse() } as never);
    const store = makeStore();

    store.dispatch(setGeolocationCoords({ lat: 24.5, lon: 46.5 }));
    await store.dispatch(loadNearby());
    expect(getSpy).toHaveBeenLastCalledWith('/services/mfg/api/offers/nearby', {
      params: expect.objectContaining({ lat: 24.5, lon: 46.5 }),
    });

    await store.dispatch(loadNearby({ lat: 10, lon: 20, radius: 5000, cardProductIds: [3] }));
    expect(getSpy).toHaveBeenLastCalledWith('/services/mfg/api/offers/nearby', {
      params: expect.objectContaining({ lat: 10, lon: 20, radius: 5000, cardProductIds: '3' }),
    });
  });

  it('loadNearby keeps the previous lists while refetching and records an error on rejection', async () => {
    const payload = makeResponse();
    const getSpy = vi.spyOn(axios, 'get').mockResolvedValueOnce({ data: payload } as never);
    const store = makeStore();
    await store.dispatch(loadNearby());

    let resolvePending: (value: { data: NearbySearchResponse }) => void = () => undefined;
    getSpy.mockImplementationOnce(
      () =>
        new Promise<{ data: NearbySearchResponse }>(resolve => {
          resolvePending = resolve;
        }) as never,
    );
    const pending = store.dispatch(loadNearby());
    expect(store.getState().browse.loading).toBe(true);
    expect(store.getState().browse.nearby).toEqual(payload.nearby);
    expect(store.getState().browse.online).toEqual(payload.online);

    resolvePending({ data: payload });
    await pending;

    getSpy.mockRejectedValueOnce(new Error('network down'));
    await store.dispatch(loadNearby());
    const state = store.getState().browse;
    expect(state.loading).toBe(false);
    expect(state.error).toBeTruthy();
    expect(state.nearby).toEqual(payload.nearby);
    expect(state.online).toEqual(payload.online);
  });

  it('loadOfferDetail fetches by id and stores detail; rejection records an error and clears detail', async () => {
    const detail = { id: 7 } as unknown as OfferDetail;
    const getSpy = vi.spyOn(axios, 'get').mockResolvedValueOnce({ data: detail } as never);
    const store = makeStore();

    await store.dispatch(loadOfferDetail(7));

    expect(getSpy).toHaveBeenCalledWith('/services/mfg/api/public/offers/7');
    expect(store.getState().browse.detail).toEqual(detail);
    expect(store.getState().browse.loading).toBe(false);
    expect(store.getState().browse.error).toBeNull();

    getSpy.mockRejectedValueOnce(new Error('404'));
    await store.dispatch(loadOfferDetail(99));
    expect(store.getState().browse.detail).toBeNull();
    expect(store.getState().browse.error).toBeTruthy();
    expect(store.getState().browse.loading).toBe(false);
  });

  it('loadSocialProof stores the proof, and a failed social-proof request leaves detail usable without an error', async () => {
    const detail = { id: 7 } as unknown as OfferDetail;
    const proof: SocialProof = { offerId: 7, distinctSavers: 12, threshold: 10, visible: true, demoData: false };
    const getSpy = vi.spyOn(axios, 'get').mockResolvedValueOnce({ data: detail } as never);
    const store = makeStore();

    await store.dispatch(loadOfferDetail(7));
    getSpy.mockResolvedValueOnce({ data: proof } as never);
    await store.dispatch(loadSocialProof(7));

    expect(getSpy).toHaveBeenLastCalledWith('/services/mfg/api/public/offers/7/social-proof');
    expect(store.getState().browse.detail).toEqual(detail);
    expect(store.getState().browse.socialProof).toEqual(proof);
    expect(store.getState().browse.error).toBeNull();

    getSpy.mockRejectedValueOnce(new Error('social proof down'));
    await store.dispatch(loadSocialProof(7));

    expect(store.getState().browse.detail).toEqual(detail);
    expect(store.getState().browse.socialProof).toBeNull();
    expect(store.getState().browse.error).toBeNull();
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
    'mfgBrowse.city.riyadh',
    'mfgBrowse.city.khobar',
    'mfgBrowse.results.nearby',
    'mfgBrowse.results.online',
    'mfgBrowse.results.loading',
    'mfgBrowse.results.empty',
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
