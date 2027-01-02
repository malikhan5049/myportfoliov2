import { clampRadiusKm, DEFAULT_RADIUS_KM, getLocalStorage } from '../location';
import { KIDS_AGE_BANDS, WEEKEND_CATEGORIES } from './api/weekend-api';
import type { KidsAgeBand, WeekendCategory } from './api/weekend-api';

export const WEEKEND_PROFILE_STORAGE_KEY = 'mfg.weekend.profile';

export interface WeekendProfile {
  familySize: number | null;
  kidsAgeBands: KidsAgeBand[];
  budget: number | null;
  radiusKm: number;
  categories: WeekendCategory[];
}

export const DEFAULT_WEEKEND_PROFILE: WeekendProfile = {
  familySize: null,
  kidsAgeBands: [],
  budget: null,
  radiusKm: DEFAULT_RADIUS_KM,
  categories: [...WEEKEND_CATEGORIES],
};

const isWeekendCategory = (value: unknown): value is WeekendCategory =>
  typeof value === 'string' && (WEEKEND_CATEGORIES as readonly string[]).includes(value);

const isKidsAgeBand = (value: unknown): value is KidsAgeBand =>
  typeof value === 'string' && (KIDS_AGE_BANDS as readonly string[]).includes(value);

const positiveIntegerOrNull = (value: unknown): number | null =>
  typeof value === 'number' && Number.isFinite(value) && value > 0 ? Math.round(value) : null;

const nonNegativeOrNull = (value: unknown): number | null =>
  typeof value === 'number' && Number.isFinite(value) && value >= 0 ? value : null;

const isValidProfile = (value: unknown): value is Partial<WeekendProfile> => typeof value === 'object' && value !== null;

export const readWeekendProfile = (storage: Storage | null | undefined = getLocalStorage()): WeekendProfile => {
  if (!storage) {
    return { ...DEFAULT_WEEKEND_PROFILE, categories: [...DEFAULT_WEEKEND_PROFILE.categories], kidsAgeBands: [] };
  }
  try {
    const stored = storage.getItem(WEEKEND_PROFILE_STORAGE_KEY);
    if (!stored) {
      return { ...DEFAULT_WEEKEND_PROFILE, categories: [...DEFAULT_WEEKEND_PROFILE.categories], kidsAgeBands: [] };
    }
    const parsed: unknown = JSON.parse(stored);
    if (!isValidProfile(parsed)) {
      return { ...DEFAULT_WEEKEND_PROFILE, categories: [...DEFAULT_WEEKEND_PROFILE.categories], kidsAgeBands: [] };
    }
    const categories = Array.isArray(parsed.categories) ? parsed.categories.filter(isWeekendCategory) : [...WEEKEND_CATEGORIES];
    const kidsAgeBands = Array.isArray(parsed.kidsAgeBands) ? parsed.kidsAgeBands.filter(isKidsAgeBand) : [];
    return {
      familySize: positiveIntegerOrNull(parsed.familySize),
      kidsAgeBands: kidsAgeBands.filter((band, index) => kidsAgeBands.indexOf(band) === index),
      budget: nonNegativeOrNull(parsed.budget),
      radiusKm: clampRadiusKm(typeof parsed.radiusKm === 'number' ? parsed.radiusKm : DEFAULT_RADIUS_KM),
      categories: categories.filter((category, index) => categories.indexOf(category) === index),
    };
  } catch {
    return { ...DEFAULT_WEEKEND_PROFILE, categories: [...DEFAULT_WEEKEND_PROFILE.categories], kidsAgeBands: [] };
  }
};

export const writeWeekendProfile = (storage: Storage | null | undefined = getLocalStorage(), profile: WeekendProfile): void => {
  if (!storage) {
    return;
  }
  try {
    storage.setItem(
      WEEKEND_PROFILE_STORAGE_KEY,
      JSON.stringify({
        familySize: profile.familySize,
        kidsAgeBands: profile.kidsAgeBands,
        budget: profile.budget,
        radiusKm: profile.radiusKm,
        categories: profile.categories,
      }),
    );
  } catch {
    // storage unavailable - profile stays in memory only
  }
};
