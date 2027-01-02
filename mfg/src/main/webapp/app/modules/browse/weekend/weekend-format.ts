import { displayLocalized, type TranslateFn } from '../display-text';
import type { WeekendPlan, WeekendPlanStop } from './api/weekend-api';

export type WeekendWindowPreset = 'default' | 'fridayAfternoon' | 'saturdayEvening';

export const WEEKEND_WINDOW_PRESETS: WeekendWindowPreset[] = ['default', 'fridayAfternoon', 'saturdayEvening'];

export interface WeekendWindow {
  windowStart?: string;
  windowEnd?: string;
}

const HOUR_MS = 3600000;
const DAY_MS = 24 * HOUR_MS;

/**
 * Computes the Friday/Saturday preset windows in UTC. `default` leaves the window to the backend
 * (upcoming/current Friday 00:00 UTC to Sunday 00:00 UTC).
 */
export const computeWeekendWindow = (preset: WeekendWindowPreset, now: Date = new Date()): WeekendWindow => {
  if (preset === 'default') {
    return {};
  }
  const day = now.getUTCDay();
  let offsetToFriday: number;
  if (day === 0) {
    offsetToFriday = -2;
  } else if (day === 6) {
    offsetToFriday = -1;
  } else {
    offsetToFriday = (5 - day + 7) % 7;
  }
  const midnight = Date.UTC(now.getUTCFullYear(), now.getUTCMonth(), now.getUTCDate());
  const fridayStart = midnight + offsetToFriday * DAY_MS;
  if (preset === 'fridayAfternoon') {
    return {
      windowStart: new Date(fridayStart + 12 * HOUR_MS).toISOString(),
      windowEnd: new Date(fridayStart + 18 * HOUR_MS).toISOString(),
    };
  }
  return {
    windowStart: new Date(fridayStart + DAY_MS + 16 * HOUR_MS).toISOString(),
    windowEnd: new Date(fridayStart + DAY_MS + 22 * HOUR_MS).toISOString(),
  };
};

export const weekendCategoryLabelKey = (category: string): string => `mfgWeekend.category.${category}`;

export const kidsAgeBandLabelKey = (band: string): string => `mfgWeekend.ageBand.${band}`;

export const formatMoney = (amount: number | null | undefined, currency: string | null | undefined, locale: string): string | null => {
  if (amount === null || amount === undefined || !Number.isFinite(amount)) {
    return null;
  }
  return new Intl.NumberFormat(locale || 'en', {
    style: 'currency',
    currency: currency || 'SAR',
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  }).format(amount);
};

export const formatDistance = (metres: number | null | undefined, t: TranslateFn): string | null => {
  if (metres === null || metres === undefined || !Number.isFinite(metres) || metres < 0) {
    return null;
  }
  if (metres >= 1000) {
    return t('mfgWeekend.distance.km', { km: (metres / 1000).toFixed(1) });
  }
  return t('mfgWeekend.distance.metres', { metres: Math.round(metres) });
};

export const stopStackingKey = (stop: WeekendPlanStop): { key: string; params?: Record<string, unknown> } => {
  const stackedCount = stop.stackedOfferKeys?.length ?? 0;
  if (stackedCount > 0) {
    return { key: 'mfgWeekend.stop.stacked', params: { count: stackedCount } };
  }
  if (stop.stackable) {
    return { key: 'mfgWeekend.stop.stackable' };
  }
  return { key: 'mfgWeekend.stop.notStackable' };
};

export const orderedStops = (plan: WeekendPlan): WeekendPlanStop[] => [...(plan.stops ?? [])].sort((a, b) => a.order - b.order);

export const buildPlanShareText = (plan: WeekendPlan, locale: string, t: TranslateFn): string => {
  const lines = [t('mfgWeekend.plan.shareTitle', { number: plan.planNumber })];
  for (const stop of orderedStops(plan)) {
    const title = displayLocalized(stop.titleEn, stop.titleAr, locale).text;
    lines.push(
      t('mfgWeekend.plan.shareStop', {
        order: stop.order,
        title,
        category: t(weekendCategoryLabelKey(stop.category)),
      }),
    );
  }
  const cost = formatMoney(plan.totalEstimatedCost, plan.currency, locale);
  if (cost) {
    lines.push(t('mfgWeekend.plan.totalCost', { amount: cost }));
  }
  const saving = formatMoney(plan.totalEstimatedSaving, plan.currency, locale);
  if (saving) {
    lines.push(t('mfgWeekend.plan.totalSaving', { amount: saving }));
  }
  const distance = formatDistance(plan.totalDistanceMetres, t);
  if (distance) {
    lines.push(t('mfgWeekend.plan.totalDistance', { distance }));
  }
  return lines.join('\n');
};
