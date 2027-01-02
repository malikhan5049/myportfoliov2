import { describe, expect, it } from 'vitest';

import arHome from '../../../../i18n/ar-ly/home.json';
import arWeekend from '../../../../i18n/ar-ly/mfgWeekend.json';
import enHome from '../../../../i18n/en/home.json';
import enWeekend from '../../../../i18n/en/mfgWeekend.json';

const flattenKeys = (node: unknown, prefix = ''): string[] => {
  if (typeof node !== 'object' || node === null || Array.isArray(node)) {
    return [prefix];
  }
  return Object.entries(node as Record<string, unknown>).flatMap(([key, value]) => flattenKeys(value, prefix ? `${prefix}.${key}` : key));
};

const resolveKey = (node: unknown, key: string): unknown =>
  key.split('.').reduce<unknown>((current, segment) => (current as Record<string, unknown> | undefined)?.[segment], node);

describe('weekend i18n bundles', () => {
  it('has identical key sets in en and ar-ly for mfgWeekend', () => {
    const enKeys = flattenKeys(enWeekend).sort();
    const arKeys = flattenKeys(arWeekend).sort();

    expect(enKeys.length).toBeGreaterThan(0);
    expect(arKeys).toEqual(enKeys);
    expect(enKeys.every(key => key.startsWith('mfgWeekend.'))).toBe(true);
  });

  it('translates every mfgWeekend key in ar-ly with non-empty values', () => {
    for (const key of flattenKeys(enWeekend)) {
      const enValue = resolveKey(enWeekend, key);
      const arValue = resolveKey(arWeekend, key);
      expect(typeof enValue, `${key} is missing from i18n/en/mfgWeekend.json`).toBe('string');
      expect((enValue as string).trim().length, `${key} is empty in i18n/en/mfgWeekend.json`).toBeGreaterThan(0);
      expect(typeof arValue, `${key} is missing from i18n/ar-ly/mfgWeekend.json`).toBe('string');
      expect((arValue as string).trim().length, `${key} is empty in i18n/ar-ly/mfgWeekend.json`).toBeGreaterThan(0);
      expect(arValue, `${key} is not translated in i18n/ar-ly/mfgWeekend.json`).not.toBe(enValue);
    }
  });

  it('includes mfgWeekend in the locale bundles loaded by registerTranslations', async () => {
    const enBundle = (await import('../../../../i18n/en/en.js')).default as Record<string, unknown>;
    const arBundle = (await import('../../../../i18n/ar-ly/ar-ly.js')).default as Record<string, unknown>;

    for (const key of ['mfgWeekend.title', 'mfgWeekend.form.window-fridayAfternoon', 'mfgWeekend.category.PARKS']) {
      expect(resolveKey(enBundle, key), `en bundle missing ${key}`).toBe(resolveKey(enWeekend, key));
      expect(resolveKey(arBundle, key), `ar-ly bundle missing ${key}`).toBe(resolveKey(arWeekend, key));
    }
  });

  it('exposes the home entry point key in both locales', () => {
    const enValue = resolveKey(enHome, 'home.user.weekendFamily');
    const arValue = resolveKey(arHome, 'home.user.weekendFamily');

    expect(typeof enValue).toBe('string');
    expect((enValue as string).trim().length).toBeGreaterThan(0);
    expect(typeof arValue).toBe('string');
    expect((arValue as string).trim().length).toBeGreaterThan(0);
    expect(arValue).not.toBe(enValue);
  });
});
