import { describe, expect, it } from 'vitest';

import { getLocalStorage, LAST_VIEW_STORAGE_KEY, readLastCity, readLastView, writeLastCity, writeLastView } from './location';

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

describe('offer view preference', () => {
  it('defaults to map when storage is empty', () => {
    expect(readLastView(memoryStorage())).toBe('map');
  });

  it('defaults to map when the stored value is not cards', () => {
    const storage = memoryStorage();
    storage.setItem(LAST_VIEW_STORAGE_KEY, 'list');
    expect(readLastView(storage)).toBe('map');
  });

  it('reads map after writing map', () => {
    const storage = memoryStorage();
    writeLastView(storage, 'map');
    expect(storage.getItem(LAST_VIEW_STORAGE_KEY)).toBe('map');
    expect(readLastView(storage)).toBe('map');
  });

  it('reads cards after writing cards', () => {
    const storage = memoryStorage();
    writeLastView(storage, 'cards');
    expect(storage.getItem(LAST_VIEW_STORAGE_KEY)).toBe('cards');
    expect(readLastView(storage)).toBe('cards');
  });

  it('does not throw when storage fails and defaults to map', () => {
    const storage = throwingStorage();
    expect(() => writeLastView(storage, 'cards')).not.toThrow();
    expect(readLastView(storage)).toBe('map');
  });

  it('handles null and undefined storage for view and city preferences', () => {
    expect(readLastView(null)).toBe('map');
    expect(readLastView(undefined)).toBe('map');
    expect(() => writeLastView(null, 'cards')).not.toThrow();
    expect(readLastCity(null)).toBe('RIYADH');
    expect(() => writeLastCity(undefined, 'KHOBAR')).not.toThrow();
  });

  it('round-trips a city key such as TAIF through localStorage', () => {
    const storage = memoryStorage();
    writeLastCity(storage, 'TAIF');
    expect(storage.getItem('mfg.browse.city')).toBe('TAIF');
    expect(readLastCity(storage)).toBe('TAIF');
  });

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
