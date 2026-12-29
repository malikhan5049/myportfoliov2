import { describe, expect, it } from 'vitest';

import {
  clampRadiusKm,
  DEFAULT_RADIUS_KM,
  getLocalStorage,
  LAST_LOCATION_STORAGE_KEY,
  MAX_RADIUS_KM,
  MAX_RADIUS_M,
  readLastCity,
  readLastLocation,
  writeLastCity,
  writeLastLocation,
} from './location';

const memoryStorage = (): Storage => {
  const store = new Map<string, string>();
  return {
    get length() {
      return store.size;
    },
    clear: () => store.clear(),
    getItem: key => store.get(key) ?? null,
    key: index => Array.from(store.keys())[index] ?? null,
    removeItem(key) {
      store.delete(key);
    },
    setItem(key, value) {
      store.set(key, value);
    },
  };
};

const throwingStorage = (): Storage => {
  const storage = memoryStorage();
  return {
    ...storage,
    getItem() {
      throw new Error('storage unavailable');
    },
    setItem() {
      throw new Error('storage unavailable');
    },
  };
};

describe('location helpers', () => {
  it('max radius is 50000 metres and 50 km', () => {
    expect(MAX_RADIUS_M).toBe(50000);
    expect(MAX_RADIUS_KM).toBe(50);
    expect(DEFAULT_RADIUS_KM).toBe(10);
  });

  it('clampRadiusKm clamps 0 to 1 and 60 to 50', () => {
    expect(clampRadiusKm(0)).toBe(1);
    expect(clampRadiusKm(60)).toBe(50);
    expect(clampRadiusKm(Number.NaN)).toBe(10);
    expect(clampRadiusKm(25)).toBe(25);
  });
});

describe('last location preference', () => {
  it('readLastLocation/writeLastLocation round-trips valid coordinates and ignores corrupt or out-of-range entries', () => {
    const storage = memoryStorage();
    expect(readLastLocation(storage)).toBeNull();

    writeLastLocation(storage, { lat: 24.69, lon: 46.72 });
    expect(JSON.parse(storage.getItem(LAST_LOCATION_STORAGE_KEY) as string)).toEqual({ lat: 24.69, lon: 46.72 });
    expect(readLastLocation(storage)).toEqual({ lat: 24.69, lon: 46.72 });

    for (const corrupt of ['not json', 'null', '[]', '{"lat":"24.69","lon":46.72}', '{"lat":24.69}', '{}']) {
      storage.setItem(LAST_LOCATION_STORAGE_KEY, corrupt);
      expect(readLastLocation(storage), corrupt).toBeNull();
    }

    for (const outOfRange of [
      { lat: 91, lon: 0 },
      { lat: -91, lon: 0 },
      { lat: 0, lon: 181 },
      { lat: 0, lon: -181 },
      { lat: Number.NaN, lon: 46.72 },
      { lat: 24.69, lon: Number.POSITIVE_INFINITY },
    ]) {
      storage.setItem(LAST_LOCATION_STORAGE_KEY, JSON.stringify(outOfRange));
      expect(readLastLocation(storage), JSON.stringify(outOfRange)).toBeNull();
    }

    const cleaned = memoryStorage();
    writeLastLocation(cleaned, { lat: 91, lon: 46.72 });
    expect(cleaned.getItem(LAST_LOCATION_STORAGE_KEY)).toBeNull();
    expect(readLastLocation(cleaned)).toBeNull();
  });

  it('readLastLocation returns null when storage throws and writeLastLocation does not throw', () => {
    const storage = throwingStorage();
    expect(readLastLocation(storage)).toBeNull();
    expect(() => writeLastLocation(storage, { lat: 24.69, lon: 46.72 })).not.toThrow();
  });

  it('handles null and undefined storage for location and city preferences', () => {
    expect(readLastLocation(null)).toBeNull();
    expect(readLastLocation(undefined)).toBeNull();
    expect(() => writeLastLocation(null, { lat: 24.69, lon: 46.72 })).not.toThrow();
    expect(() => writeLastLocation(undefined, { lat: 24.69, lon: 46.72 })).not.toThrow();
    expect(readLastCity(null)).toBe('RIYADH');
    expect(() => writeLastCity(undefined, 'KHOBAR')).not.toThrow();
  });
});

describe('last city preference', () => {
  it('round-trips a city key such as TAIF through localStorage', () => {
    const storage = memoryStorage();
    writeLastCity(storage, 'TAIF');
    expect(storage.getItem('mfg.browse.city')).toBe('TAIF');
    expect(readLastCity(storage)).toBe('TAIF');
  });
});

describe('getLocalStorage', () => {
  it('returns the global localStorage when available', () => {
    expect(getLocalStorage()).toBe(localStorage);
  });

  it('returns null when reading the localStorage getter throws', () => {
    const original = Object.getOwnPropertyDescriptor(window, 'localStorage');
    Object.defineProperty(window, 'localStorage', {
      configurable: true,
      get() {
        throw new Error('storage blocked');
      },
    });
    try {
      expect(getLocalStorage()).toBeNull();
    } finally {
      if (original) {
        Object.defineProperty(window, 'localStorage', original);
      } else {
        Reflect.deleteProperty(window, 'localStorage');
      }
    }
  });
});
