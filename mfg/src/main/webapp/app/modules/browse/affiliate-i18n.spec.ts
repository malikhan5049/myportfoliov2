import { describe, expect, it } from 'vitest';

import arBrowse from '../../../i18n/ar-ly/mfgBrowse.json';
import enBrowse from '../../../i18n/en/mfgBrowse.json';

const flattenKeys = (node: unknown, prefix = ''): string[] => {
  if (typeof node !== 'object' || node === null || Array.isArray(node)) {
    return [prefix];
  }
  return Object.entries(node as Record<string, unknown>).flatMap(([key, value]) => flattenKeys(value, prefix ? `${prefix}.${key}` : key));
};

const resolveKey = (node: unknown, key: string): unknown =>
  key.split('.').reduce<unknown>((current, segment) => (current as Record<string, unknown> | undefined)?.[segment], node);

const AFFILIATE_KEYS = ['mfgBrowse.offer.affiliateDisclosure', 'mfgBrowse.offer.viewAtMerchant', 'mfgBrowse.detail.affiliateDisclosure'];

describe('browse affiliate i18n bundles', () => {
  it('has identical key sets in en and ar-ly mfgBrowse bundles', () => {
    const enKeys = flattenKeys(enBrowse).sort();
    const arKeys = flattenKeys(arBrowse).sort();

    expect(enKeys).toEqual(arKeys);
    expect(enKeys).toEqual(expect.arrayContaining(AFFILIATE_KEYS));
  });

  it('has a non-blank translated value for every affiliate key in both locales', () => {
    for (const key of AFFILIATE_KEYS) {
      const enValue = resolveKey(enBrowse, key);
      const arValue = resolveKey(arBrowse, key);
      expect(typeof enValue, `${key} is missing from i18n/en/mfgBrowse.json`).toBe('string');
      expect((enValue as string).trim().length, `${key} is empty in i18n/en/mfgBrowse.json`).toBeGreaterThan(0);
      expect(typeof arValue, `${key} is missing from i18n/ar-ly/mfgBrowse.json`).toBe('string');
      expect((arValue as string).trim().length, `${key} is empty in i18n/ar-ly/mfgBrowse.json`).toBeGreaterThan(0);
      expect(arValue, `${key} is untranslated in i18n/ar-ly/mfgBrowse.json`).not.toBe(enValue);
    }
  });

  it('falls back to a distinct English value for each affiliate label', () => {
    const enDisclosure = resolveKey(enBrowse, 'mfgBrowse.offer.affiliateDisclosure');
    const enCta = resolveKey(enBrowse, 'mfgBrowse.offer.viewAtMerchant');
    const enDetailDisclosure = resolveKey(enBrowse, 'mfgBrowse.detail.affiliateDisclosure');

    expect(enDisclosure).not.toBe(enCta);
    expect(enDisclosure).not.toBe(enDetailDisclosure);
  });

  it('is included in the locale translation bundles loaded by registerTranslations', async () => {
    const enBundle = (await import('../../../i18n/en/en.js')).default as Record<string, unknown>;
    const arBundle = (await import('../../../i18n/ar-ly/ar-ly.js')).default as Record<string, unknown>;

    for (const key of AFFILIATE_KEYS) {
      expect(resolveKey(enBundle, key), `en bundle missing ${key}`).toBe(resolveKey(enBrowse, key));
      expect(resolveKey(arBundle, key), `ar-ly bundle missing ${key}`).toBe(resolveKey(arBrowse, key));
      expect(resolveKey(enBundle, key)).toBeTruthy();
    }
  });
});
