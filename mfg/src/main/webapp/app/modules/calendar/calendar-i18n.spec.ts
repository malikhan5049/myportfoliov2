import { describe, expect, it } from 'vitest';

import arCalendar from '../../../i18n/ar-ly/mfgCalendar.json';
import arHome from '../../../i18n/ar-ly/home.json';
import arLanding from '../../../i18n/ar-ly/landing.json';
import enCalendar from '../../../i18n/en/mfgCalendar.json';
import enHome from '../../../i18n/en/home.json';
import enLanding from '../../../i18n/en/landing.json';

const flattenKeys = (node: unknown, prefix = ''): string[] => {
  if (typeof node !== 'object' || node === null || Array.isArray(node)) {
    return [prefix];
  }
  return Object.entries(node as Record<string, unknown>).flatMap(([key, value]) => flattenKeys(value, prefix ? `${prefix}.${key}` : key));
};

const resolveKey = (node: unknown, key: string): unknown =>
  key.split('.').reduce<unknown>((current, segment) => (current as Record<string, unknown> | undefined)?.[segment], node);

const REQUIRED_CALENDAR_KEYS = [
  'mfgCalendar.title',
  'mfgCalendar.loading',
  'mfgCalendar.error',
  'mfgCalendar.retry',
  'mfgCalendar.previousMonth',
  'mfgCalendar.nextMonth',
  'mfgCalendar.today',
  'mfgCalendar.weekdays.sun',
  'mfgCalendar.weekdays.mon',
  'mfgCalendar.weekdays.tue',
  'mfgCalendar.weekdays.wed',
  'mfgCalendar.weekdays.thu',
  'mfgCalendar.weekdays.fri',
  'mfgCalendar.weekdays.sat',
  'mfgCalendar.filters.radiusLabel',
  'mfgCalendar.filters.radiusKm',
  'mfgCalendar.location.locating',
  'mfgCalendar.location.needed',
  'mfgCalendar.location.hint',
  'mfgCalendar.location.retry',
  'mfgCalendar.seasons.title',
  'mfgCalendar.seasons.source',
  'mfgCalendar.seasons.verified',
  'mfgCalendar.seasons.unsourced',
  'mfgCalendar.seasons.empty',
  'mfgCalendar.offers.title',
  'mfgCalendar.offers.recurring',
  'mfgCalendar.offers.empty',
  'mfgCalendar.occasions.title',
  'mfgCalendar.occasions.add',
  'mfgCalendar.occasions.edit',
  'mfgCalendar.occasions.delete',
  'mfgCalendar.occasions.confirmDelete',
  'mfgCalendar.occasions.empty',
  'mfgCalendar.occasions.date',
  'mfgCalendar.occasions.city',
  'mfgCalendar.occasions.budget',
  'mfgCalendar.occasions.form.title',
  'mfgCalendar.occasions.form.date',
  'mfgCalendar.occasions.form.city',
  'mfgCalendar.occasions.form.budget',
  'mfgCalendar.occasions.form.save',
  'mfgCalendar.occasions.form.cancel',
  'mfgCalendar.occasions.form.titleRequired',
  'mfgCalendar.occasions.form.titleTooLong',
  'mfgCalendar.occasions.form.budgetInvalid',
  'mfgCalendar.timing.answer.buyNow',
  'mfgCalendar.timing.answer.waitUntil',
  'mfgCalendar.timing.answer.unknown',
  'mfgCalendar.timing.reason.SALE_SEASON_ACTIVE',
  'mfgCalendar.timing.reason.SALE_SEASON_UPCOMING',
  'mfgCalendar.timing.reason.OFFER_WINDOW_CURRENT',
  'mfgCalendar.timing.reason.OFFER_WINDOW_NEXT',
  'mfgCalendar.timing.reason.NO_SIGNAL',
  'mfgCalendar.timing.confidence.HIGH',
  'mfgCalendar.timing.confidence.MEDIUM',
  'mfgCalendar.timing.confidence.LOW',
];

describe('calendar i18n bundles', () => {
  it('has identical key sets in en and ar-ly for mfgCalendar', () => {
    const enKeys = flattenKeys(enCalendar).sort();
    const arKeys = flattenKeys(arCalendar).sort();

    expect(enKeys.length).toBeGreaterThan(0);
    expect(arKeys).toEqual(enKeys);
    expect(enKeys.every(key => key.startsWith('mfgCalendar.'))).toBe(true);
  });

  it('contains every required mfgCalendar key in both locales with non-empty, translated values', () => {
    for (const key of REQUIRED_CALENDAR_KEYS) {
      const enValue = resolveKey(enCalendar, key);
      const arValue = resolveKey(arCalendar, key);
      expect(typeof enValue, `${key} is missing from i18n/en/mfgCalendar.json`).toBe('string');
      expect((enValue as string).trim().length, `${key} is empty in i18n/en/mfgCalendar.json`).toBeGreaterThan(0);
      expect(typeof arValue, `${key} is missing from i18n/ar-ly/mfgCalendar.json`).toBe('string');
      expect((arValue as string).trim().length, `${key} is empty in i18n/ar-ly/mfgCalendar.json`).toBeGreaterThan(0);
      expect(arValue, `${key} is not translated in i18n/ar-ly/mfgCalendar.json`).not.toBe(enValue);
    }
  });

  it('has no empty leaf translations in either mfgCalendar bundle', () => {
    for (const [locale, bundle] of [
      ['en', enCalendar],
      ['ar-ly', arCalendar],
    ] as const) {
      for (const key of flattenKeys(bundle)) {
        const value = resolveKey(bundle, key);
        expect(typeof value, `${locale}.${key} is not a string leaf`).toBe('string');
        expect((value as string).trim().length, `${locale}.${key} is empty`).toBeGreaterThan(0);
      }
    }
  });

  it('exposes the home.user.calendar keys in en and ar-ly with translated values', () => {
    for (const key of ['home.user.calendar.title', 'home.user.calendar.empty', 'home.user.calendar.why']) {
      const enValue = resolveKey(enHome, key);
      const arValue = resolveKey(arHome, key);
      expect(typeof enValue, `${key} is missing from i18n/en/home.json`).toBe('string');
      expect((enValue as string).trim().length, `${key} is empty in i18n/en/home.json`).toBeGreaterThan(0);
      expect(typeof arValue, `${key} is missing from i18n/ar-ly/home.json`).toBe('string');
      expect((arValue as string).trim().length, `${key} is empty in i18n/ar-ly/home.json`).toBeGreaterThan(0);
      expect(arValue, `${key} is not translated in i18n/ar-ly/home.json`).not.toBe(enValue);
    }
  });

  it('exposes the calendar landing menu label in en and ar-ly', () => {
    const enValue = resolveKey(enLanding, 'mfgLanding.menu.calendar');
    const arValue = resolveKey(arLanding, 'mfgLanding.menu.calendar');

    expect(typeof enValue).toBe('string');
    expect((enValue as string).trim().length).toBeGreaterThan(0);
    expect(typeof arValue).toBe('string');
    expect((arValue as string).trim().length).toBeGreaterThan(0);
    expect(arValue).not.toBe(enValue);
  });
});
