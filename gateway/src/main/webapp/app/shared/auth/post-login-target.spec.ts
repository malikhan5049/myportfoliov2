import { afterEach, beforeEach, describe, expect, it } from 'vitest';

import {
  MFE_LANDING_PREFIXES,
  POST_LOGIN_TARGET_KEY,
  consumePostLoginTarget,
  isSafePostLoginTarget,
  peekPostLoginTarget,
  resolvePostLoginTarget,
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
    it('exposes every microfrontend landing prefix', () => {
      expect(MFE_LANDING_PREFIXES).toEqual(['blog', 'store', 'orders', 'payments']);
    });

    it.each([
      ['/blog', '/blog'],
      ['/blog/post', '/blog'],
      ['/store', '/store'],
      ['/store/products/3', '/store'],
      ['/orders', '/orders'],
      ['/orders/3', '/orders'],
      ['/payments', '/payments'],
      ['/payments/7', '/payments'],
    ])('normalises %s to its microfrontend landing page', (pathname, expected) => {
      expect(resolvePostLoginTarget(pathname)).toBe(expected);
    });

    it.each(['/admin/metrics', '/authority/user', '/', '/blogger'])('keeps the non-microfrontend path %s as-is', pathname => {
      expect(resolvePostLoginTarget(pathname)).toBe(pathname);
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
});
