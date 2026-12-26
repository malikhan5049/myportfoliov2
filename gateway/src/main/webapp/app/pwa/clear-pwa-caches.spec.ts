import { afterEach, describe, expect, it, vi } from 'vitest';

import { clearPwaCaches } from './clear-pwa-caches';

describe('clearPwaCaches', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it('deletes every cache key returned by caches.keys()', async () => {
    const deleteMock = vi.fn().mockResolvedValue(true);
    const keysMock = vi.fn().mockResolvedValue(['mfg-public-offers-v1', 'map-tiles-v1', 'workbox-precache']);
    vi.stubGlobal('caches', { keys: keysMock, delete: deleteMock });

    await clearPwaCaches();

    expect(keysMock).toHaveBeenCalledTimes(1);
    expect(deleteMock).toHaveBeenCalledWith('mfg-public-offers-v1');
    expect(deleteMock).toHaveBeenCalledWith('map-tiles-v1');
    expect(deleteMock).toHaveBeenCalledWith('workbox-precache');
  });

  it('is a no-op when caches is unavailable', async () => {
    vi.stubGlobal('caches', undefined);

    await expect(clearPwaCaches()).resolves.toBeUndefined();
  });

  it('keeps deleting the other caches when one delete fails', async () => {
    const deleteMock = vi.fn((key: string) => (key === 'locked' ? Promise.reject(new Error('locked')) : Promise.resolve(true)));
    vi.stubGlobal('caches', { keys: vi.fn().mockResolvedValue(['locked', 'map-tiles-v1']), delete: deleteMock });

    await expect(clearPwaCaches()).resolves.toBeUndefined();
    expect(deleteMock).toHaveBeenCalledWith('map-tiles-v1');
  });

  it('never throws when listing caches fails', async () => {
    vi.stubGlobal('caches', { keys: vi.fn().mockRejectedValue(new Error('denied')), delete: vi.fn() });

    await expect(clearPwaCaches()).resolves.toBeUndefined();
  });
});
