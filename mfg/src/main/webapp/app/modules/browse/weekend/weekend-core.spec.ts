import { describe, expect, it, vi } from 'vitest';

import { computeWeekendWindow, formatDistance, stopStackingKey } from './weekend-format';
import {
  DEFAULT_WEEKEND_PROFILE,
  readWeekendProfile,
  WEEKEND_PROFILE_STORAGE_KEY,
  writeWeekendProfile,
  type WeekendProfile,
} from './weekend-profile';
import type { WeekendPlanStop } from './api/weekend-api';

const makeStorage = (initial: Record<string, string> = {}): Storage => {
  const data = { ...initial };
  return {
    get length() {
      return Object.keys(data).length;
    },
    clear() {
      for (const key of Object.keys(data)) delete data[key];
    },
    getItem(key) {
      return key in data ? data[key] : null;
    },
    key(index) {
      return Object.keys(data)[index] ?? null;
    },
    removeItem(key) {
      delete data[key];
    },
    setItem(key, value) {
      data[key] = value;
    },
  } as Storage;
};

const baseStop = (overrides: Partial<WeekendPlanStop> = {}): WeekendPlanStop => ({
  order: 1,
  category: 'DINING',
  offerId: 1,
  offerKey: 'offer-1',
  titleEn: 'Offer',
  expiresDuringWindow: false,
  sourceUrl: 'https://example.test/offer-1',
  stackable: false,
  ...overrides,
});

describe('weekend profile storage', () => {
  it('returns defaults for missing, corrupt or unavailable storage', () => {
    expect(readWeekendProfile(null)).toEqual(DEFAULT_WEEKEND_PROFILE);
    expect(readWeekendProfile(makeStorage())).toEqual(DEFAULT_WEEKEND_PROFILE);
    expect(readWeekendProfile(makeStorage({ [WEEKEND_PROFILE_STORAGE_KEY]: '{not json' }))).toEqual(DEFAULT_WEEKEND_PROFILE);
  });

  it('round-trips valid values and clamps invalid ones', () => {
    const storage = makeStorage();
    const profile: WeekendProfile = {
      familySize: 5,
      kidsAgeBands: ['AGE_0_3', 'AGE_13_PLUS'],
      budget: 220.5,
      radiusKm: 25,
      categories: ['DINING', 'PARKS'],
    };

    writeWeekendProfile(storage, profile);

    expect(readWeekendProfile(storage)).toEqual(profile);
  });

  it('sanitizes stored categories, age bands and radius', () => {
    const storage = makeStorage({
      [WEEKEND_PROFILE_STORAGE_KEY]: JSON.stringify({
        familySize: -1,
        kidsAgeBands: ['AGE_4_7', 'BAD', 'AGE_4_7'],
        budget: -10,
        radiusKm: 999,
        categories: ['DINING', 'CAR_WASH', 'SHOPPING'],
      }),
    });

    expect(readWeekendProfile(storage)).toEqual({
      familySize: null,
      kidsAgeBands: ['AGE_4_7'],
      budget: null,
      radiusKm: 50,
      categories: ['DINING', 'SHOPPING'],
    });
  });

  it('ignores storage write failures', () => {
    const storage = makeStorage();
    vi.spyOn(storage, 'setItem').mockImplementation(() => {
      throw new Error('blocked');
    });
    expect(() => writeWeekendProfile(storage, DEFAULT_WEEKEND_PROFILE)).not.toThrow();
  });
});

describe('weekend format helpers', () => {
  it('computes Friday afternoon and Saturday evening windows on the current weekend', () => {
    const saturday = new Date('2027-01-02T10:00:00.000Z');

    expect(computeWeekendWindow('default', saturday)).toEqual({});
    expect(computeWeekendWindow('fridayAfternoon', saturday)).toEqual({
      windowStart: '2027-01-01T12:00:00.000Z',
      windowEnd: '2027-01-01T18:00:00.000Z',
    });
    expect(computeWeekendWindow('saturdayEvening', saturday)).toEqual({
      windowStart: '2027-01-02T16:00:00.000Z',
      windowEnd: '2027-01-02T22:00:00.000Z',
    });
  });

  it('formats distances and markup-free stacking labels', () => {
    const t = (key: string, params?: Record<string, unknown>) => `${key}:${JSON.stringify(params ?? {})}`;
    expect(formatDistance(450, t)).toBe('mfgWeekend.distance.metres:{"metres":450}');
    expect(formatDistance(2500, t)).toBe('mfgWeekend.distance.km:{"km":"2.5"}');
    expect(formatDistance(null, t)).toBeNull();
    expect(stopStackingKey(baseStop())).toEqual({ key: 'mfgWeekend.stop.notStackable' });
    expect(stopStackingKey(baseStop({ stackable: true }))).toEqual({ key: 'mfgWeekend.stop.stackable' });
    expect(stopStackingKey(baseStop({ stackable: true, stackedOfferKeys: ['a', 'b'] }))).toEqual({
      key: 'mfgWeekend.stop.stacked',
      params: { count: 2 },
    });
  });
});
