import { CITY_REGISTRY, cityLabelKey, isCityKey } from './cities';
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
export const MIN_RADIUS_KM = 1;
export const MAX_RADIUS_KM = 100;
export const DEFAULT_RADIUS_KM = DEFAULT_RADIUS_M / 1000;
export const RADIUS_STEP_KM = 1;
export const MAX_RADIUS_M = MAX_RADIUS_KM * 1000;
export const LAST_CITY_STORAGE_KEY = 'mfg.browse.city';
export const LAST_VIEW_STORAGE_KEY = 'mfg.browse.view';

export type OfferView = 'cards' | 'map';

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

export const readLastView = (storage: Storage | null | undefined): OfferView => {
  if (!storage) {
    return 'map';
  }
  try {
    if (storage.getItem(LAST_VIEW_STORAGE_KEY) === 'cards') {
      return 'cards';
    }
  } catch {
    // storage unavailable - fall back to the default map view
  }
  return 'map';
};

export const writeLastView = (storage: Storage | null | undefined, view: OfferView): void => {
  if (!storage) {
    return;
  }
  try {
    storage.setItem(LAST_VIEW_STORAGE_KEY, view);
  } catch {
    // storage unavailable — view stays in memory only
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
    // storage unavailable — fall back to the default city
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
    // storage unavailable — city stays in memory only
  }
};

export const locationLabelKey = (city: CityKey, source: LocationSource): string => {
  if (source === 'default') {
    return 'mfgBrowse.nearCitySetLocation';
  }
  return cityLabelKey(city);
};
