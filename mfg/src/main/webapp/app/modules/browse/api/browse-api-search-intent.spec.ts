import axios from 'axios';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { fetchSearchIntent, serializeSearchIntentParams } from './browse-api';

const payload = {
  query: 'coffee under 50 riyals',
  intent: {
    categories: ['DINING'],
    keywords: 'coffee',
    latitude: 24.7136,
    longitude: 46.6753,
    radiusMetres: 5000,
    minPrice: null,
    maxPrice: 50,
    countryCode: 'SA',
  },
  results: {
    nearby: [],
    online: [],
    unmatched: [],
    centreLatitude: 24.7136,
    centreLongitude: 46.6753,
    radiusMetres: 5000,
    total: 0,
    returned: 0,
    hasMore: false,
    nextOffset: 0,
    marketResolved: true,
    taxonomyVersion: 1,
    applied: { category: [], offerTypes: [], merchantIds: [], issuers: [] },
    facets: { domain: [], offerType: [] },
  },
};

const params = { q: 'coffee under 50 riyals', lat: 24.7136, lon: 46.6753, radius: 5000, limit: 6 };

const throttled = (headers?: Record<string, string>) => ({
  response: { status: 429, headers: headers ?? {} },
});

describe('search-intent API', () => {
  afterEach(() => {
    vi.useRealTimers();
    vi.restoreAllMocks();
  });

  it('serializes q, optional location, radius, limit and optional fields', () => {
    expect(serializeSearchIntentParams(params)).toEqual({
      q: 'coffee under 50 riyals',
      lat: 24.7136,
      lon: 46.6753,
      radius: 5000,
      limit: 6,
    });
    expect(serializeSearchIntentParams({ q: '  riyadh coffee  ' })).toEqual({ q: 'riyadh coffee' });
    expect(serializeSearchIntentParams({ q: 'coffee', lat: 24.7, lon: 46.6, offset: 0, countryCode: ' SA ' })).toEqual({
      q: 'coffee',
      lat: 24.7,
      lon: 46.6,
      countryCode: 'SA',
    });
    expect(serializeSearchIntentParams({ q: 'coffee', lat: 24.7, lon: 46.6, offset: 20 })).toEqual({
      q: 'coffee',
      lat: 24.7,
      lon: 46.6,
      offset: 20,
    });
  });

  it('requests the search-intent endpoint with serialized params', async () => {
    const getSpy = vi.spyOn(axios, 'get').mockResolvedValueOnce({ data: payload } as never);

    await expect(fetchSearchIntent(params)).resolves.toEqual(payload);
    expect(getSpy).toHaveBeenCalledTimes(1);
    expect(getSpy).toHaveBeenCalledWith('/services/mfg/api/public/offers/search-intent', {
      params: {
        q: 'coffee under 50 riyals',
        lat: 24.7136,
        lon: 46.6753,
        radius: 5000,
        limit: 6,
      },
    });
  });

  it('waits Retry-After seconds and retries once on 429', async () => {
    vi.useFakeTimers();
    const getSpy = vi
      .spyOn(axios, 'get')
      .mockRejectedValueOnce(throttled({ 'retry-after': '2' }))
      .mockResolvedValueOnce({ data: payload } as never);

    const pending = fetchSearchIntent(params);
    await vi.advanceTimersByTimeAsync(1999);
    expect(getSpy).toHaveBeenCalledTimes(1);

    await vi.advanceTimersByTimeAsync(1);
    await expect(pending).resolves.toEqual(payload);
    expect(getSpy).toHaveBeenCalledTimes(2);
  });

  it('does not retry non-429 errors such as a 400 location error', async () => {
    const error = { response: { status: 400, headers: {} } };
    const getSpy = vi.spyOn(axios, 'get').mockRejectedValue(error);

    await expect(fetchSearchIntent(params)).rejects.toBe(error);
    expect(getSpy).toHaveBeenCalledTimes(1);
  });
});
