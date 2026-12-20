import type { OfferWindowView } from './api/types';

export interface DisplayLocalizedResult {
  text: string;
  englishOnlyBadge: boolean;
}

export type TranslateFn = (key: string, params?: Record<string, unknown>) => string;

const clean = (value: string | null | undefined): string => (typeof value === 'string' ? value.trim() : '');

/**
 * Picks the localized text of an offer field and flags when the Arabic surface has to
 * fall back to the English source (shown with the `mfgBrowse.englishOnly` badge).
 */
export const displayLocalized = (en: string | null | undefined, ar: string | null | undefined, locale: string): DisplayLocalizedResult => {
  const english = clean(en);
  const arabic = clean(ar);
  const isArabic = (locale ?? '').toLowerCase().startsWith('ar');

  if (isArabic) {
    if (arabic) {
      return { text: arabic, englishOnlyBadge: false };
    }
    return { text: english, englishOnlyBadge: true };
  }

  return { text: english || arabic, englishOnlyBadge: false };
};

const parseTimestamp = (value: string): Date => {
  const trimmed = value.trim();
  const hasTime = trimmed.includes('T');
  const hasZone = /(Z|[+-]\d{2}:?\d{2})$/i.test(trimmed);
  return new Date(hasTime && !hasZone ? `${trimmed}Z` : trimmed);
};

/**
 * Formats how long ago the offer was verified, using the `mfgBrowse.detail.verifiedToday`
 * and `mfgBrowse.detail.verifiedDaysAgo` translation keys.
 */
export const formatVerifiedAge = (lastVerifiedAt: string, now: Date, t: TranslateFn): string => {
  if (!lastVerifiedAt || !lastVerifiedAt.trim()) {
    return '';
  }
  const verified = parseTimestamp(lastVerifiedAt);
  if (Number.isNaN(verified.getTime())) {
    return '';
  }
  const ageMs = now.getTime() - verified.getTime();
  const days = Math.floor(ageMs / 86400000);
  if (days <= 0) {
    return t('mfgBrowse.detail.verifiedToday');
  }
  return t('mfgBrowse.detail.verifiedDaysAgo', { days });
};

/**
 * Formats an offer validity window (date range, optional days, time range and timezone).
 * An unbounded window renders the `mfgBrowse.offer.unbounded` label for the missing end date.
 */
export const formatWindow = (win: OfferWindowView, t: TranslateFn): string => {
  const parts: string[] = [];
  const validFrom = clean(win.validFrom);
  const validTo = clean(win.validTo);

  if (validFrom) {
    parts.push(t('mfgBrowse.offer.validFrom', { date: validFrom.slice(0, 10) }));
  }
  parts.push(validTo ? t('mfgBrowse.offer.validTo', { date: validTo.slice(0, 10) }) : t('mfgBrowse.offer.unbounded'));

  const daysOfWeek = clean(win.daysOfWeek);
  if (daysOfWeek) {
    parts.push(t('mfgBrowse.detail.windowDays', { days: daysOfWeek }));
  }

  const startTime = clean(win.startTime);
  const endTime = clean(win.endTime);
  if (startTime || endTime) {
    parts.push(t('mfgBrowse.detail.windowTime', { start: startTime, end: endTime }));
  }

  const timezone = clean(win.timezone);
  if (timezone) {
    parts.push(t('mfgBrowse.detail.windowTimezone', { timezone }));
  }

  return parts.join(t('mfgBrowse.detail.separator'));
};

export default displayLocalized;
