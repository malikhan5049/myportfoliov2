/// <reference lib="webworker" />
import { CacheableResponsePlugin } from 'workbox-cacheable-response';
import { ExpirationPlugin } from 'workbox-expiration';
import { cleanupOutdatedCaches, createHandlerBoundToURL, precacheAndRoute } from 'workbox-precaching';
import { NavigationRoute, registerRoute } from 'workbox-routing';
import { CacheFirst, NetworkFirst } from 'workbox-strategies';

import { isCacheableOfferSearch, isTileUrl } from './app/pwa/cache-policy';

declare let self: ServiceWorkerGlobalScope & {
  __WB_MANIFEST: Array<{ url: string; revision: string | null }>;
};

precacheAndRoute(self.__WB_MANIFEST);
cleanupOutdatedCaches();

// Serve the precached application shell for navigation requests only; API, auth, management and
// documentation navigations always stay on the network.
registerRoute(
  new NavigationRoute(createHandlerBoundToURL('index.html'), {
    denylist: [/^\/(services|api|management|v3\/api-docs|oauth2|login)(\/|$)/],
  }),
);

// Anonymous public offer-search GETs only. Authenticated requests never reach this cache.
registerRoute(
  ({ url, request }) =>
    url.origin === self.location.origin && isCacheableOfferSearch(url, request.method, request.headers.has('Authorization')),
  new NetworkFirst({
    cacheName: 'mfg-public-offers-v1',
    networkTimeoutSeconds: 3,
    plugins: [
      new CacheableResponsePlugin({ statuses: [0, 200] }),
      new ExpirationPlugin({ maxEntries: 50, maxAgeSeconds: 86400, purgeOnQuotaError: true }),
    ],
  }),
);

// Known map tile hosts only.
registerRoute(
  ({ url, request }) => request.method === 'GET' && isTileUrl(url),
  new CacheFirst({
    cacheName: 'map-tiles-v1',
    plugins: [
      new CacheableResponsePlugin({ statuses: [0, 200] }),
      new ExpirationPlugin({ maxEntries: 400, maxAgeSeconds: 2592000, purgeOnQuotaError: true }),
    ],
  }),
);

// The update prompt explicitly activates a waiting worker instead of calling skipWaiting() on install.
self.addEventListener('message', event => {
  const message = (event as ExtendableMessageEvent).data as { type?: string } | undefined;
  if (message?.type === 'SKIP_WAITING') {
    self.skipWaiting();
  }
});

self.addEventListener('activate', event => {
  event.waitUntil(self.clients.claim());
});
