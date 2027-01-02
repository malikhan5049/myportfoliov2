import axios from 'axios';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { fetchWeekendPlans, serializeWeekendParams } from './api/weekend-api';

describe('weekend api', () => {
  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('serializes all supported query parameters with defaults', () => {
    const serialized = serializeWeekendParams({
      lat: 24.69,
      lon: 46.72,
      radiusKm: 25,
      windowStart: '2027-01-02T12:00:00.000Z',
      windowEnd: '2027-01-02T18:00:00.000Z',
      categories: ['DINING', 'CINEMA', 'PARKS'],
      planCount: 2,
      stopsPerPlan: 4,
      budget: 300,
      familySize: 4,
      kidsAgeBands: ['AGE_4_7', 'AGE_8_12'],
    });

    expect(serialized).toEqual({
      lat: 24.69,
      lon: 46.72,
      radiusKm: 25,
      windowStart: '2027-01-02T12:00:00.000Z',
      windowEnd: '2027-01-02T18:00:00.000Z',
      categories: 'DINING,CINEMA,PARKS',
      planCount: 2,
      stopsPerPlan: 4,
      budget: 300,
      familySize: 4,
      kidsAgeBands: 'AGE_4_7,AGE_8_12',
    });
  });

  it('defaults radius to 10 km and omits optional parameters when absent', () => {
    const serialized = serializeWeekendParams({
      lat: 24.69,
      lon: 46.72,
      budget: null as unknown as number,
      familySize: Number.NaN,
    });

    expect(serialized).toEqual({ lat: 24.69, lon: 46.72, radiusKm: 10 });
    expect(serialized).not.toHaveProperty('windowStart');
    expect(serialized).not.toHaveProperty('windowEnd');
    expect(serialized).not.toHaveProperty('categories');
    expect(serialized).not.toHaveProperty('budget');
    expect(serialized).not.toHaveProperty('familySize');
    expect(serialized).not.toHaveProperty('kidsAgeBands');
  });

  it('calls the weekend plans endpoint under /services/mfg/api with serialized params', async () => {
    const payload = { plans: [], missingCategories: [] };
    const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: payload } as never);

    const result = await fetchWeekendPlans({
      lat: 24.69,
      lon: 46.72,
      categories: ['DINING', 'KIDS'],
      budget: 150,
    });

    expect(getSpy).toHaveBeenCalledWith('/services/mfg/api/offers/weekend-plans', {
      params: {
        lat: 24.69,
        lon: 46.72,
        radiusKm: 10,
        categories: 'DINING,KIDS',
        budget: 150,
      },
    });
    expect(result).toBe(payload);
  });
});
