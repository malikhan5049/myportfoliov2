/**
 * Deletes every Cache Storage entry owned by the application (precached shell, public offers and
 * map tiles). Best-effort: missing APIs or individual delete failures never throw.
 */
export const clearPwaCaches = async (): Promise<void> => {
  try {
    const cacheStorage = typeof globalThis.caches === 'undefined' ? undefined : globalThis.caches;
    if (!cacheStorage || typeof cacheStorage.keys !== 'function') {
      return;
    }
    const keys = await cacheStorage.keys();
    await Promise.all(
      keys.map(async key => {
        try {
          await cacheStorage.delete(key);
        } catch {
          // Keep clearing the remaining caches.
        }
      }),
    );
  } catch {
    // Cache Storage can be unavailable or restricted; logout must still proceed.
  }
};
