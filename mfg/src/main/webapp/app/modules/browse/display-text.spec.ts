import { TranslatorContext, translate } from 'react-jhipster';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';

import arBrowse from '../../../i18n/ar-ly/mfgBrowse.json';
import enBrowse from '../../../i18n/en/mfgBrowse.json';
import { displayLocalized, formatVerifiedAge, formatWindow, type TranslateFn } from './display-text';

const t: TranslateFn = (key, params) => translate(key, params) as string;

beforeEach(() => {
  TranslatorContext.registerTranslations('en', enBrowse);
  TranslatorContext.registerTranslations('ar-ly', arBrowse);
  TranslatorContext.setLocale('en');
});

afterEach(() => {
  TranslatorContext.setLocale('en');
});

describe('displayLocalized', () => {
  it('ar_ly_falls_back_to_english_with_badge_when_arabic_title_is_null', () => {
    const result = displayLocalized('Coffee deal', null, 'ar-ly');
    expect(result).toEqual({ text: 'Coffee deal', englishOnlyBadge: true });
  });

  it('ar_ly_falls_back_to_english_with_badge_when_arabic_title_is_empty_or_whitespace', () => {
    expect(displayLocalized('Coffee deal', '', 'ar-ly')).toEqual({ text: 'Coffee deal', englishOnlyBadge: true });
    expect(displayLocalized('Coffee deal', '   ', 'ar-ly')).toEqual({ text: 'Coffee deal', englishOnlyBadge: true });
  });

  it('ar_ly_shows_arabic_without_badge_when_present', () => {
    const result = displayLocalized('25% off', 'خصم 25%', 'ar-ly');
    expect(result).toEqual({ text: 'خصم 25%', englishOnlyBadge: false });
  });

  it('en_returns_english_without_badge', () => {
    expect(displayLocalized('Coffee deal', 'عرض القهوة', 'en')).toEqual({ text: 'Coffee deal', englishOnlyBadge: false });
    expect(displayLocalized('Coffee deal', null, 'en')).toEqual({ text: 'Coffee deal', englishOnlyBadge: false });
  });

  it('never_returns_empty_text_when_english_title_exists', () => {
    expect(displayLocalized('Coffee deal', '   ', 'ar-ly').text).toBe('Coffee deal');
    expect(displayLocalized('Coffee deal', '   ', 'ar-ly').text.trim().length).toBeGreaterThan(0);
    expect(displayLocalized(null, 'عرض القهوة', 'en')).toEqual({ text: 'عرض القهوة', englishOnlyBadge: false });
  });
});

describe('formatVerifiedAge', () => {
  const now = new Date('2026-12-18T12:00:00Z');

  it('reports_today_for_a_same_day_verification', () => {
    expect(formatVerifiedAge('2026-12-18T08:00:00Z', now, t)).toBe(translate('mfgBrowse.detail.verifiedToday'));
  });

  it('reports_days_ago_for_older_verification', () => {
    expect(formatVerifiedAge('2026-12-16T12:00:00Z', now, t)).toBe(translate('mfgBrowse.detail.verifiedDaysAgo', { days: 2 }));
  });

  it('treats_naive_utc_timestamps_as_utc', () => {
    expect(formatVerifiedAge('2026-12-16T12:00:00', now, t)).toBe(translate('mfgBrowse.detail.verifiedDaysAgo', { days: 2 }));
  });

  it('handles_future_or_missing_timestamps_safely', () => {
    expect(formatVerifiedAge('2026-12-19T12:00:00Z', now, t)).toBe(translate('mfgBrowse.detail.verifiedToday'));
    expect(formatVerifiedAge('', now, t)).toBe('');
  });
});

describe('formatWindow', () => {
  it('formats_unbounded_window_with_days_time_and_timezone', () => {
    const text = formatWindow(
      {
        id: 1,
        validFrom: '2026-01-01T00:00:00Z',
        validTo: null,
        daysOfWeek: 'MON,TUE',
        startTime: '09:00',
        endTime: '12:00',
        timezone: 'Asia/Riyadh',
      },
      t,
    );
    expect(text).toContain(translate('mfgBrowse.offer.validFrom', { date: '2026-01-01' }));
    expect(text).toContain(translate('mfgBrowse.offer.unbounded'));
    expect(text).toContain(translate('mfgBrowse.detail.windowDays', { days: 'MON,TUE' }));
    expect(text).toContain(translate('mfgBrowse.detail.windowTime', { start: '09:00', end: '12:00' }));
    expect(text).toContain(translate('mfgBrowse.detail.windowTimezone', { timezone: 'Asia/Riyadh' }));
  });

  it('formats_bounded_window_with_end_date', () => {
    const text = formatWindow({ id: 2, validFrom: '2026-01-01T00:00:00Z', validTo: '2026-12-31T00:00:00Z' }, t);
    expect(text).toContain(translate('mfgBrowse.offer.validFrom', { date: '2026-01-01' }));
    expect(text).toContain(translate('mfgBrowse.offer.validTo', { date: '2026-12-31' }));
    expect(text).not.toContain(translate('mfgBrowse.offer.unbounded'));
  });
});
