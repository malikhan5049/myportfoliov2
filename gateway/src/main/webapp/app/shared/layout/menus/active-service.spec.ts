import { describe, expect, it } from 'vitest';

import { ActiveService, getActiveService, getServiceFromSearch, isMicroserviceName } from './active-service';

describe('getActiveService', () => {
  it.each<[string, ActiveService]>([
    ['/', 'gateway'],
    ['/payments', 'payments'],
    ['/payments/', 'payments'],
    ['/payments/payment', 'payments'],
    ['/blog/post/5', 'blog'],
    ['/store', 'store'],
    ['/orders/x', 'orders'],
    ['/app-card', 'gateway'],
    ['/admin/metrics', 'gateway'],
    ['/foo', 'gateway'],
  ])('maps %s to %s', (pathname, expected) => {
    expect(getActiveService(pathname)).toBe(expected);
  });

  it('does not treat a prefix of the service name as the service', () => {
    expect(getActiveService('/paymentsx')).toBe('gateway');
    expect(getActiveService('/blogger')).toBe('gateway');
    expect(getActiveService('/storefront')).toBe('gateway');
    expect(getActiveService('/orders2')).toBe('gateway');
  });

  it('is case-sensitive like the routes', () => {
    expect(getActiveService('/Payments')).toBe('gateway');
  });
});

describe('getActiveService with a docs service query param', () => {
  it('resolves the docs service from the query string', () => {
    expect(getActiveService('/admin/docs', '?service=blog')).toBe('blog');
  });

  it('falls back to the gateway without a service query param', () => {
    expect(getActiveService('/admin/docs')).toBe('gateway');
    expect(getActiveService('/admin/docs', '')).toBe('gateway');
    expect(getActiveService('/admin/docs', null)).toBe('gateway');
  });

  it('ignores an unknown or empty service query param', () => {
    expect(getActiveService('/admin/docs', '?service=unknown')).toBe('gateway');
    expect(getActiveService('/admin/docs', '?service=')).toBe('gateway');
    expect(getActiveService('/admin/docs', '?service=gateway')).toBe('gateway');
  });

  it('prefers the pathname service over the query param', () => {
    expect(getActiveService('/blog', '?service=store')).toBe('blog');
    expect(getActiveService('/', '?service=store')).toBe('store');
  });
});

describe('getServiceFromSearch', () => {
  it.each([
    ['?service=blog', 'blog'],
    ['?service=store&foo=bar', 'store'],
    ['?foo=bar&service=payments', 'payments'],
  ])('reads the service from %s', (search, expected) => {
    expect(getServiceFromSearch(search)).toBe(expected);
  });

  it.each(['', '?', '?service=', '?service=unknown', '?service=gateway', '?service=%20blog%20', '?other=blog', null, undefined])(
    'rejects %s',
    search => {
      expect(getServiceFromSearch(search)).toBeUndefined();
    },
  );
});

describe('isMicroserviceName', () => {
  it.each(['blog', 'store', 'orders', 'payments'])('accepts %s', name => {
    expect(isMicroserviceName(name)).toBe(true);
  });

  it.each(['gateway', '', 'consul', '/store', 'store ', null, undefined])('rejects %s', value => {
    expect(isMicroserviceName(value)).toBe(false);
  });
});
