import { afterEach, beforeEach, describe, expect, it } from 'vitest';

import {
  POST_LOGIN_SCOPE_KEY,
  POST_LOGIN_TARGET_KEY,
  consumePostLoginScope,
  consumePostLoginTarget,
  isSafePostLoginTarget,
  peekPostLoginScope,
  peekPostLoginTarget,
  resolvePostLoginTarget,
  storePostLoginScope,
  storePostLoginTarget,
} from './post-login-target';

describe('post-login-target', () => {
  beforeEach(() => {
    sessionStorage.clear();
  });

  afterEach(() => {
    sessionStorage.clear();
  });

  describe('resolvePostLoginTarget', () => {
    it.each([
      ['/blog', '/blog'],
      ['/blog/post', '/blog/post'],
      ['/store', '/store'],
      ['/store/products/3', '/store/products/3'],
      ['/orders', '/orders'],
      ['/orders/order', '/orders/order'],
      ['/orders/3', '/orders/3'],
      ['/payments', '/payments'],
      ['/payments/7', '/payments/7'],
    ])('keeps the exact microfrontend route %s as %s', (pathname, expected) => {
      expect(resolvePostLoginTarget({ pathname })).toBe(expected);
    });

    it('preserves the query string of the route', () => {
      expect(resolvePostLoginTarget({ pathname: '/admin/docs', search: '?service=orders' })).toBe('/admin/docs?service=orders');
    });

    it('returns the pathname alone when the route has no query string', () => {
      expect(resolvePostLoginTarget({ pathname: '/admin/docs' })).toBe('/admin/docs');
      expect(resolvePostLoginTarget({ pathname: '/admin/docs', search: '' })).toBe('/admin/docs');
    });

    it.each(['/admin/metrics', '/authority/user', '/', '/blogger'])('keeps the non-microfrontend path %s as-is', pathname => {
      expect(resolvePostLoginTarget({ pathname })).toBe(pathname);
    });
  });

  describe('isSafePostLoginTarget', () => {
    it.each(['/payments', '/', '/admin/metrics'])('accepts the root-relative target %s', target => {
      expect(isSafePostLoginTarget(target)).toBe(true);
    });

    it.each(['//evil.example', 'https://evil.example/x', 'http://evil.example', 'evil.example', ''])(
      'rejects the unsafe target %s',
      target => {
        expect(isSafePostLoginTarget(target)).toBe(false);
      },
    );

    it('rejects a missing target', () => {
      expect(isSafePostLoginTarget(null)).toBe(false);
    });
  });

  describe('post login target storage', () => {
    it('stores and peeks the target without consuming it', () => {
      storePostLoginTarget('/payments');

      expect(peekPostLoginTarget()).toBe('/payments');
      expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBe('/payments');
    });

    it('returns null when nothing is stored', () => {
      expect(peekPostLoginTarget()).toBeNull();
      expect(consumePostLoginTarget()).toBeNull();
    });

    it('consumes a stored target and clears the key', () => {
      storePostLoginTarget('/orders');

      expect(consumePostLoginTarget()).toBe('/orders');
      expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBeNull();
      expect(peekPostLoginTarget()).toBeNull();
    });

    it('clears an unsafe target without returning it', () => {
      sessionStorage.setItem(POST_LOGIN_TARGET_KEY, '//evil.example');

      expect(consumePostLoginTarget()).toBeNull();
      expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBeNull();
    });
  });

  describe('post login scope storage', () => {
    it('uses the documented sessionStorage key', () => {
      expect(POST_LOGIN_SCOPE_KEY).toBe('postLoginScope');
    });

    it.each(['gateway', 'blog', 'store', 'orders', 'payments'] as const)('stores and peeks the %s scope without consuming it', scope => {
      storePostLoginScope(scope);

      expect(peekPostLoginScope()).toBe(scope);
      expect(sessionStorage.getItem(POST_LOGIN_SCOPE_KEY)).toBe(scope);
    });

    it('returns null when no scope is stored', () => {
      expect(peekPostLoginScope()).toBeNull();
      expect(consumePostLoginScope()).toBeNull();
    });

    it('consumes a stored scope and clears the key', () => {
      storePostLoginScope('gateway');

      expect(consumePostLoginScope()).toBe('gateway');
      expect(sessionStorage.getItem(POST_LOGIN_SCOPE_KEY)).toBeNull();
      expect(peekPostLoginScope()).toBeNull();
    });

    it.each(['', 'admin', 'orderss', 'GATEWAY', 'constructor'])('reports the invalid stored scope %j as null', value => {
      sessionStorage.setItem(POST_LOGIN_SCOPE_KEY, value);

      expect(peekPostLoginScope()).toBeNull();
    });

    it.each(['', 'admin', 'orderss', 'GATEWAY', 'constructor'])('clears the invalid stored scope %j without returning it', value => {
      sessionStorage.setItem(POST_LOGIN_SCOPE_KEY, value);

      expect(consumePostLoginScope()).toBeNull();
      expect(sessionStorage.getItem(POST_LOGIN_SCOPE_KEY)).toBeNull();
    });
  });
});
