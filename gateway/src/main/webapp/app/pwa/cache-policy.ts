const PUBLIC_OFFER_SEARCH_EXACT = '/services/mfg/api/offers/nearby';
const PUBLIC_OFFER_SEARCH_PREFIX = '/services/mfg/api/public/';
const BLOCKED_NAVIGATION_PREFIXES = ['/services', '/api', '/management', '/v3/api-docs', '/oauth2', '/login'];

/**
 * Public offer-search endpoints that may be cached for offline browsing.
 * Only the pathname is inspected here; the service worker additionally requires a same-origin
 * request before it routes an offer request to the cache.
 */
export const isPublicOfferSearchUrl = (url: URL): boolean => {
  const { pathname } = url;
  return pathname === PUBLIC_OFFER_SEARCH_EXACT || pathname.startsWith(PUBLIC_OFFER_SEARCH_PREFIX);
};

/**
 * Only anonymous GET offer searches are cacheable. Authenticated requests and any non-GET
 * request must always go straight to the network.
 */
export const isCacheableOfferSearch = (url: URL, method: string, hasAuthorization: boolean): boolean =>
  method.toUpperCase() === 'GET' && !hasAuthorization && isPublicOfferSearchUrl(url);

/**
 * Map tile hosts allowed to be cached by the service worker.
 */
export const isTileUrl = (url: URL): boolean => {
  const hostname = url.hostname.toLowerCase();
  return hostname === 'tile.openstreetmap.org' || hostname.endsWith('.tile.openstreetmap.org') || hostname === 'api.maptiler.com';
};

/**
 * Navigation requests under API, auth, management or documentation prefixes must never receive
 * the precached application shell.
 */
export const isNavigationFallbackBlocked = (pathname: string): boolean =>
  BLOCKED_NAVIGATION_PREFIXES.some(prefix => pathname === prefix || pathname.startsWith(`${prefix}/`));
