import React from 'react';
import { TranslatorContext, translate } from 'react-jhipster';
import { fireEvent, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import arBrowse from '../../../../i18n/ar-ly/mfgBrowse.json';
import enBrowse from '../../../../i18n/en/mfgBrowse.json';
import { OfferViewToggle } from './OfferViewToggle';

const byCy = (cy: string): HTMLElement => {
  const element = document.querySelector(`[data-cy="${cy}"]`);
  if (!element) {
    throw new Error(`Missing element with data-cy="${cy}"`);
  }
  return element as HTMLElement;
};

const flattenKeys = (value: unknown, prefix = ''): string[] => {
  if (typeof value !== 'object' || value === null) {
    return [prefix];
  }
  return Object.entries(value as Record<string, unknown>).flatMap(([key, child]) => flattenKeys(child, prefix ? `${prefix}.${key}` : key));
};

const REQUIRED_KEYS = [
  'view.label',
  'view.cards',
  'view.map',
  'map.loading',
  'map.unavailable',
  'map.recenter',
  'map.vehicle',
  'map.offerPin',
  'map.close',
];

beforeEach(() => {
  TranslatorContext.registerTranslations('en', enBrowse);
  TranslatorContext.registerTranslations('ar-ly', arBrowse);
  TranslatorContext.setLocale('en');
});

afterEach(() => {
  vi.restoreAllMocks();
  TranslatorContext.setLocale('en');
});

describe('OfferViewToggle', () => {
  it('renders_en_labels_with_initial_cards_state', () => {
    render(<OfferViewToggle view="cards" onChange={vi.fn()} />);

    const group = screen.getByRole('group', { name: 'Offer view' });
    expect(group).toBeTruthy();
    expect(group).toBe(byCy('offer-view-toggle'));
    expect(group.getAttribute('aria-label')).toBe(translate('mfgBrowse.view.label'));

    expect(byCy('offer-view-cards').getAttribute('type')).toBe('button');
    expect(byCy('offer-view-cards').textContent).toBe('Cards');
    expect(byCy('offer-view-cards').getAttribute('aria-pressed')).toBe('true');
    expect(byCy('offer-view-map').getAttribute('type')).toBe('button');
    expect(byCy('offer-view-map').textContent).toBe('Map');
    expect(byCy('offer-view-map').getAttribute('aria-pressed')).toBe('false');
  });

  it('calls_onChange_with_map_and_cards_when_buttons_clicked', () => {
    const onChange = vi.fn();
    render(<OfferViewToggle view="cards" onChange={onChange} />);

    fireEvent.click(byCy('offer-view-map'));
    expect(onChange).toHaveBeenCalledWith('map');

    fireEvent.click(byCy('offer-view-cards'));
    expect(onChange).toHaveBeenCalledWith('cards');
    expect(onChange).toHaveBeenCalledTimes(2);
  });

  it('reflects_active_map_view_in_aria_pressed', () => {
    render(<OfferViewToggle view="map" onChange={vi.fn()} />);

    expect(byCy('offer-view-cards').getAttribute('aria-pressed')).toBe('false');
    expect(byCy('offer-view-map').getAttribute('aria-pressed')).toBe('true');
  });

  it('renders_ar_ly_labels', () => {
    TranslatorContext.setLocale('ar-ly');

    render(<OfferViewToggle view="cards" onChange={vi.fn()} />);

    expect(screen.getByRole('group', { name: 'طريقة العرض' })).toBeTruthy();
    expect(byCy('offer-view-cards').textContent).toBe('بطاقات');
    expect(byCy('offer-view-map').textContent).toBe('خريطة');
  });
});

describe('mfgBrowse translations for view and map', () => {
  it('keeps_en_and_ar_ly_key_parity_including_new_keys', () => {
    const enKeys = flattenKeys(enBrowse.mfgBrowse).sort();
    const arKeys = flattenKeys(arBrowse.mfgBrowse).sort();

    expect(arKeys).toEqual(enKeys);
    for (const key of REQUIRED_KEYS) {
      expect(enKeys).toContain(key);
      expect(arKeys).toContain(key);
    }
  });

  it('provides_the_required_en_and_ar_ly_values', () => {
    expect(enBrowse.mfgBrowse.view).toEqual({
      label: 'Offer view',
      cards: 'Cards',
      map: 'Map',
    });
    expect(enBrowse.mfgBrowse.map).toEqual({
      loading: 'Loading map…',
      unavailable: 'Map unavailable',
      recenter: 'Recentre map',
      vehicle: 'Your location',
      offerPin: 'Offer: {{title}}',
      close: 'Close',
      quotaExhausted: 'Your map sessions for this month are used up — showing the list instead.',
      sessionsRemaining: 'Map sessions remaining this month: {{remaining}}',
    });
    expect(arBrowse.mfgBrowse.view).toEqual({
      label: 'طريقة العرض',
      cards: 'بطاقات',
      map: 'خريطة',
    });
    expect(arBrowse.mfgBrowse.map).toEqual({
      loading: 'جارٍ تحميل الخريطة…',
      unavailable: 'الخريطة غير متاحة',
      recenter: 'إعادة تمركز الخريطة',
      vehicle: 'موقعك',
      offerPin: 'عرض: {{title}}',
      close: 'إغلاق',
      quotaExhausted: 'انتهت جلسات الخريطة لهذا الشهر — نعرض القائمة بدلاً منها.',
      sessionsRemaining: 'جلسات الخريطة المتبقية هذا الشهر: {{remaining}}',
    });
  });
});
