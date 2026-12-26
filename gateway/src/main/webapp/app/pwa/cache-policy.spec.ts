import { describe, expect, it } from 'vitest';

import { isCacheableOfferSearch, isNavigationFallbackBlocked, isPublicOfferSearchUrl, isTileUrl } from './cache-policy';

const url = (value: string) => new URL(value);

describe('isPublicOfferSearchUrl', () => {
  it('accepts the nearby offers path and public offer paths', () => {
    expect(isPublicOfferSearchUrl(url('https://host/services/mfg/api/offers/nearby?lat=24.7&lng=46.7'))).toBe(true);
    expect(isPublicOfferSearchUrl(url('https://host/services/mfg/api/public/offers/12'))).toBe(true);
    expect(isPublicOfferSearchUrl(url('https://host/services/mfg/api/public/offers/12/timing'))).toBe(true);
    expect(isPublicOfferSearchUrl(url('https://host/services/mfg/api/public/card-products'))).toBe(true);
    expect(isPublicOfferSearchUrl(url('https://host/services/mfg/api/public/sale-seasons'))).toBe(true);
  });

  it('rejects private, other-service and lookalike paths', () => {
    const blocked = [
      '/services/mfg/api/me/ledger',
      '/services/mfg/api/me/usage',
      '/services/mfg/api/me/entitlements',
      '/services/mfg/api/identity/anonymous',
      '/services/mfg/api/identity/merge',
      '/services/mfg/api/admin/offers/import',
      '/services/mfg/api/usage-events',
      '/services/mfg/api/offers/nearby-extra',
      '/services/mfg/api/offers/personal',
      '/services/mfg/api/public',
      '/services/blog/api/public/posts',
      '/api/offers',
      '/oauth2/authorization/oidc',
      '/login',
    ];
    for (const pathname of blocked) {
      expect(isPublicOfferSearchUrl(url(`https://host${pathname}`)), pathname).toBe(false);
    }
  });
});

describe('isCacheableOfferSearch', () => {
  it('caches anonymous GET offer searches', () => {
    expect(isCacheableOfferSearch(url('https://host/services/mfg/api/offers/nearby?lat=1&lng=2'), 'GET', false)).toBe(true);
    expect(isCacheableOfferSearch(url('https://host/services/mfg/api/public/offers/12'), 'GET', false)).toBe(true);
  });

  it('never caches authenticated, non-GET or private requests', () => {
    const publicUrl = url('https://host/services/mfg/api/public/offers/12');
    expect(isCacheableOfferSearch(publicUrl, 'GET', true)).toBe(false);
    expect(isCacheableOfferSearch(url('https://host/services/mfg/api/offers/nearby'), 'GET', true)).toBe(false);
    expect(isCacheableOfferSearch(publicUrl, 'POST', false)).toBe(false);
    expect(isCacheableOfferSearch(url('https://host/services/mfg/api/me/ledger'), 'GET', false)).toBe(false);
    expect(isCacheableOfferSearch(url('https://host/services/mfg/api/identity/anonymous'), 'POST', false)).toBe(false);
    expect(isCacheableOfferSearch(url('https://host/api/offers'), 'GET', false)).toBe(false);
  });
});

describe('isTileUrl', () => {
  it('accepts OpenStreetMap and MapTiler tile hosts', () => {
    expect(isTileUrl(url('https://tile.openstreetmap.org/12/1/2.png'))).toBe(true);
    expect(isTileUrl(url('https://a.tile.openstreetmap.org/12/1/2.png'))).toBe(true);
    expect(isTileUrl(url('https://api.maptiler.com/tiles/streets-v2/12/1/2.png?key=test'))).toBe(true);
    expect(isTileUrl(url('https://TILE.OPENSTREETMAP.ORG/12/1/2.png'))).toBe(true);
  });

  it('rejects other hosts', () => {
    expect(isTileUrl(url('https://assets.example.com/tile.png'))).toBe(false);
    expect(isTileUrl(url('https://tile.openstreetmap.org.evil.example/12/1/2.png'))).toBe(false);
    expect(isTileUrl(url('https://notapi.maptiler.com/tiles/1.png'))).toBe(false);
  });
});

describe('isNavigationFallbackBlocked', () => {
  it('blocks service, API, management, docs, auth and login paths', () => {
    const blocked = [
      '/services',
      '/services/mfg',
      '/services/mfg/api/public/offers/12',
      '/api',
      '/api/me',
      '/management/health',
      '/v3/api-docs',
      '/oauth2/authorization/oidc',
      '/login',
      '/login/oauth2/code/oidc',
    ];
    for (const pathname of blocked) {
      expect(isNavigationFallbackBlocked(pathname), pathname).toBe(true);
    }
  });

  it('allows shell routes', () => {
    const allowed = ['/', '/mfg', '/mfg/plan', '/mfg/browse', '/settings', '/services-report'];
    for (const pathname of allowed) {
      expect(isNavigationFallbackBlocked(pathname), pathname).toBe(false);
    }
  });
});
