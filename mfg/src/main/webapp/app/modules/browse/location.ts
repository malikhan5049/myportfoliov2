import type { Coordinates } from './api/types';
import { CITY_REGISTRY, isCityKey } from './cities';
import type { CityKey } from './cities';

export type { CityKey };
export { isCityKey };

export type LocationSource = 'default' | 'manual' | 'geolocation';

export const CITY_CENTRES = CITY_REGISTRY.reduce(
  (centres, city) => {
    centres[city.key] = { lat: city.latitude, lon: city.longitude };
    return centres;
  },
  {} as Record<CityKey, { lat: number; lon: number }>,
);

export const DEFAULT_CITY: CityKey = 'RIYADH';
export const DEFAULT_RADIUS_M = 10000;
export const MIN_RADIUS_M = 1000;
export const MIN_RADIUS_KM = 1;
export const MAX_RADIUS_KM = 50;
export const DEFAULT_RADIUS_KM = DEFAULT_RADIUS_M / 1000;
export const RADIUS_STEP_KM = 1;
export const MAX_RADIUS_M = MAX_RADIUS_KM * 1000;
export const LAST_CITY_STORAGE_KEY = 'mfg.browse.city';
export const LAST_LOCATION_STORAGE_KEY = 'mfg.browse.location';

export const getLocalStorage = (): Storage | null => {
  try {
    return typeof localStorage === 'undefined' ? null : localStorage;
  } catch {
    return null;
  }
};

export const radiusKmToMetres = (km: number): number => Math.round(km * 1000);

export const clampRadiusKm = (km: number): number => {
  if (!Number.isFinite(km)) {
    return DEFAULT_RADIUS_KM;
  }
  return Math.min(MAX_RADIUS_KM, Math.max(MIN_RADIUS_KM, km));
};

const isValidCoordinates = (value: unknown): value is Coordinates => {
  if (typeof value !== 'object' || value === null) {
    return false;
  }
  const { lat, lon } = value as { lat?: unknown; lon?: unknown };
  return (
    typeof lat === 'number' &&
    Number.isFinite(lat) &&
    lat >= -90 &&
    lat <= 90 &&
    typeof lon === 'number' &&
    Number.isFinite(lon) &&
    lon >= -180 &&
    lon <= 180
  );
};

export const readLastLocation = (storage: Storage | null | undefined): Coordinates | null => {
  if (!storage) {
    return null;
  }
  try {
    const stored = storage.getItem(LAST_LOCATION_STORAGE_KEY);
    if (!stored) {
      return null;
    }
    const parsed: unknown = JSON.parse(stored);
    return isValidCoordinates(parsed) ? { lat: parsed.lat, lon: parsed.lon } : null;
  } catch {
    // storage unavailable or corrupt entry - fall back to no remembered location
    return null;
  }
};

export const writeLastLocation = (storage: Storage | null | undefined, coords: Coordinates): void => {
  if (!storage || !isValidCoordinates(coords)) {
    return;
  }
  try {
    storage.setItem(LAST_LOCATION_STORAGE_KEY, JSON.stringify({ lat: coords.lat, lon: coords.lon }));
  } catch {
    // storage unavailable - location stays in memory only
  }
};

export const readLastCity = (storage: Storage | null | undefined): CityKey => {
  if (!storage) {
    return DEFAULT_CITY;
  }
  try {
    const stored = storage.getItem(LAST_CITY_STORAGE_KEY);
    if (stored) {
      const normalized = stored.trim().toUpperCase();
      if (isCityKey(normalized)) {
        return normalized;
      }
    }
  } catch {
    // storage unavailable - fall back to the default city
  }
  return DEFAULT_CITY;
};

export const writeLastCity = (storage: Storage | null | undefined, city: CityKey): void => {
  if (!storage) {
    return;
  }
  try {
    storage.setItem(LAST_CITY_STORAGE_KEY, city);
  } catch {
    // storage unavailable - city stays in memory only
  }
};
