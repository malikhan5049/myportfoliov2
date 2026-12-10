import { describe, expect, it } from 'vitest';

import { ActiveService, getActiveService, isMicroserviceName } from './active-service';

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

describe('isMicroserviceName', () => {
  it.each(['blog', 'store', 'orders', 'payments'])('accepts %s', name => {
    expect(isMicroserviceName(name)).toBe(true);
  });

  it.each(['gateway', '', 'consul', '/store', 'store ', null, undefined])('rejects %s', value => {
    expect(isMicroserviceName(value)).toBe(false);
  });
});
