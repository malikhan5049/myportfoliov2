import type { CityKey } from './api/types';

export type { CityKey };

export type LocationSource = 'default' | 'manual' | 'geolocation';

export const CITY_CENTRES: Record<CityKey, { lat: number; lon: number }> = {
  RIYADH: { lat: 24.7136, lon: 46.6753 },
  KHOBAR: { lat: 26.2172, lon: 50.1971 },
};

export const DEFAULT_CITY: CityKey = 'RIYADH';
export const DEFAULT_RADIUS_M = 10000;
export const MAX_RADIUS_M = 50000;
export const LAST_CITY_STORAGE_KEY = 'mfg.browse.city';

const isCityKey = (value: string): value is CityKey => value === 'RIYADH' || value === 'KHOBAR';

export const readLastCity = (storage: Storage): CityKey => {
  try {
    const stored = storage.getItem(LAST_CITY_STORAGE_KEY);
    if (stored) {
      const normalized = stored.trim().toUpperCase();
      if (isCityKey(normalized)) {
        return normalized;
      }
    }
  } catch {
    // storage unavailable — fall back to the default city
  }
  return DEFAULT_CITY;
};

export const writeLastCity = (storage: Storage, city: CityKey): void => {
  try {
    storage.setItem(LAST_CITY_STORAGE_KEY, city);
  } catch {
    // storage unavailable — city stays in memory only
  }
};

export const locationLabelKey = (city: CityKey, source: LocationSource): string => {
  if (source === 'default') {
    return 'mfgBrowse.nearCitySetLocation';
  }
  return city === 'KHOBAR' ? 'mfgBrowse.city.khobar' : 'mfgBrowse.city.riyadh';
};
