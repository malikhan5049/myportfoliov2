import React from 'react';
import { TranslatorContext } from 'react-jhipster';
import { cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import arBrowse from '../../../../i18n/ar-ly/mfgBrowse.json';
import arTaxonomy from '../../../../i18n/ar-ly/mfg-offerTaxonomy.json';
import enBrowse from '../../../../i18n/en/mfgBrowse.json';
import enTaxonomy from '../../../../i18n/en/mfg-offerTaxonomy.json';
import type { OfferInsights as OfferInsightsModel, TaxonomyTerm } from '../api/types';
import OfferInsights from './OfferInsights';

const TERMS: TaxonomyTerm[] = [
  { code: 'food_drink.grocery', dimension: 'DOMAIN', parentCode: 'food_drink', labelEn: 'Groceries', labelAr: 'بقالة', sortOrder: 1 },
  { code: 'shopping.fashion', dimension: 'DOMAIN', parentCode: 'shopping', labelEn: 'Fashion', labelAr: 'أزياء', sortOrder: 2 },
  { code: 'coupon_code', dimension: 'OFFER_TYPE', parentCode: null, labelEn: 'Coupon code', labelAr: 'كود', sortOrder: 10 },
  { code: 'cashback', dimension: 'OFFER_TYPE', parentCode: null, labelEn: 'Cashback', labelAr: 'استرداد', sortOrder: 11 },
];

const INSIGHTS: OfferInsightsModel = {
  scope: 'ALL_ACTIVE',
  asOf: '2026-12-29T00:00:00Z',
  totalOffers: 120,
  totalStores: 3,
  totalIssuers: 2,
  banks: [
    { issuer: 'SAIB', offerCount: 50, cardCount: 4 },
    { issuer: 'Al Rajhi', offerCount: 25, cardCount: 2 },
  ],
  stores: [
    {
      merchantId: 42,
      merchantSlug: 'lulu-slug',
      brandKey: 'lulu',
      nameEn: 'Lulu Hypermarket',
      nameAr: 'لولو',
      offerCount: 30,
    },
    {
      merchantId: 9,
      merchantSlug: 'slug-fallback',
      brandKey: 'canonical-brand',
      nameEn: null,
      nameAr: null,
      offerCount: 5,
    },
    {
      merchantId: 7,
      merchantSlug: 'corner-store',
      brandKey: null,
      nameEn: null,
      nameAr: null,
      offerCount: 10,
    },
  ],
  categories: [
    { code: 'food_drink.grocery', offerCount: 40 },
    { code: 'shopping.fashion', offerCount: 20 },
  ],
  offerTypes: [
    { code: 'coupon_code', offerCount: 35 },
    { code: 'cashback', offerCount: 15 },
  ],
};

const manyBanks = (): OfferInsightsModel => ({
  ...INSIGHTS,
  banks: Array.from({ length: 10 }, (_, index) => ({
    issuer: `Bank ${index + 1}`,
    offerCount: 100 - index * 10,
    cardCount: 1,
  })),
});

beforeEach(() => {
  TranslatorContext.registerTranslations('en', { ...enBrowse, ...enTaxonomy });
  TranslatorContext.registerTranslations('ar-ly', { ...arBrowse, ...arTaxonomy });
  TranslatorContext.setLocale('en');
});

afterEach(() => {
  cleanup();
  TranslatorContext.setLocale('en');
});

describe('OfferInsights', () => {
  it('renders four charts banks stores categories offer types with title and total', () => {
    render(<OfferInsights insights={INSIGHTS} locale="en" terms={TERMS} onApplyFilter={vi.fn()} />);

    expect(screen.getByRole('heading', { level: 2, name: 'Offer insights' })).toBeTruthy();
    expect(screen.getByTestId('offer-insights-total').textContent).toBe('120 offers');
    expect(screen.getByTestId('offer-insights-scope').textContent).toBe('Across all offers in the catalogue');
    expect(screen.getAllByRole('group')).toHaveLength(4);
    expect(screen.getByRole('group', { name: 'Banks by offer count' })).toBeTruthy();
    expect(screen.getByRole('group', { name: 'Stores by offer count' })).toBeTruthy();
    expect(screen.getByRole('group', { name: 'Categories by offer count' })).toBeTruthy();
    expect(screen.getByRole('group', { name: 'Offer types by offer count' })).toBeTruthy();

    expect(screen.getByRole('heading', { level: 3, name: 'Banks' })).toBeTruthy();
    expect(screen.getByRole('heading', { level: 3, name: 'Stores' })).toBeTruthy();
    expect(screen.getByRole('heading', { level: 3, name: 'Categories' })).toBeTruthy();
    expect(screen.getByRole('heading', { level: 3, name: 'Offer types' })).toBeTruthy();

    expect(screen.getAllByText('SAIB').length).toBeGreaterThan(0);
    expect(screen.getAllByText('Lulu Hypermarket').length).toBeGreaterThan(0);
    expect(screen.getAllByText('canonical-brand').length).toBeGreaterThan(0);
    expect(screen.getAllByText('corner-store').length).toBeGreaterThan(0);
    expect(screen.getAllByText('Groceries').length).toBeGreaterThan(0);
    expect(screen.getAllByText('Fashion').length).toBeGreaterThan(0);
    expect(screen.getAllByText('Coupon code').length).toBeGreaterThan(0);
    expect(screen.getAllByText('Cashback').length).toBeGreaterThan(0);
  });

  it('is collapsible and returns null without insights', () => {
    const { container } = render(<OfferInsights insights={INSIGHTS} locale="en" terms={TERMS} onApplyFilter={vi.fn()} />);

    const collapse = screen.getByRole('button', { name: 'Hide offer insights' });
    expect(collapse.getAttribute('aria-expanded')).toBe('true');
    expect(screen.getAllByRole('group')).toHaveLength(4);

    fireEvent.click(collapse);

    const expand = screen.getByRole('button', { name: 'Show offer insights' });
    expect(expand.getAttribute('aria-expanded')).toBe('false');
    expect(screen.queryAllByRole('group')).toHaveLength(0);
    expect(screen.queryByRole('table')).toBeNull();
    expect(container.querySelector('.offer-insights__grid')).toBeNull();

    fireEvent.click(expand);
    expect(screen.getAllByRole('group')).toHaveLength(4);
    expect(screen.getByRole('button', { name: 'Hide offer insights' }).getAttribute('aria-expanded')).toBe('true');

    cleanup();
    const { container: emptyContainer } = render(<OfferInsights insights={null} locale="en" onApplyFilter={vi.fn()} />);
    expect(emptyContainer.firstChild).toBeNull();
  });

  it('applies click-through filters for bank store category and offer type', () => {
    const onApplyFilter = vi.fn();
    render(<OfferInsights insights={INSIGHTS} locale="en" terms={TERMS} onApplyFilter={onApplyFilter} />);

    fireEvent.click(screen.getByRole('button', { name: /SAIB/ }));
    expect(onApplyFilter).toHaveBeenLastCalledWith('bank', { issuer: 'SAIB' });

    fireEvent.click(screen.getByRole('button', { name: /Lulu Hypermarket/ }));
    expect(onApplyFilter).toHaveBeenLastCalledWith('store', { brandKey: 'lulu', merchantId: 42 });

    fireEvent.click(screen.getByRole('button', { name: /canonical-brand/ }));
    expect(onApplyFilter).toHaveBeenLastCalledWith('store', { brandKey: 'canonical-brand', merchantId: 9 });

    fireEvent.click(screen.getByRole('button', { name: /corner-store/ }));
    expect(onApplyFilter).toHaveBeenLastCalledWith('store', { brandKey: null, merchantId: 7 });

    fireEvent.click(screen.getByRole('button', { name: /Groceries/ }));
    expect(onApplyFilter).toHaveBeenLastCalledWith('category', { code: 'food_drink.grocery' });

    fireEvent.click(screen.getByRole('button', { name: /Coupon code/ }));
    expect(onApplyFilter).toHaveBeenLastCalledWith('offerType', { code: 'coupon_code' });

    expect(onApplyFilter).toHaveBeenCalledTimes(6);
  });

  it('aggregates banks beyond the top 8 into a non-clickable Other entry', () => {
    const onApplyFilter = vi.fn();
    render(<OfferInsights insights={manyBanks()} locale="en" terms={TERMS} onApplyFilter={onApplyFilter} />);

    const banks = screen.getByRole('group', { name: 'Banks by offer count' });
    const bars = within(banks).getAllByTestId('insight-bar');
    expect(bars).toHaveLength(9);
    expect(bars[8].tagName).toBe('DIV');
    expect(bars[8].textContent).toContain('Other');
    expect(within(bars[8]).getByTestId('insight-bar-value').textContent).toBe('30');
    fireEvent.click(bars[8]);
    expect(onApplyFilter).not.toHaveBeenCalled();
    expect(within(banks).getByRole('table', { name: 'Banks data table' })).toBeTruthy();
  });

  it('renders Arabic labels in ar-ly locale', () => {
    TranslatorContext.setLocale('ar-ly');
    render(<OfferInsights insights={INSIGHTS} locale="ar-ly" terms={TERMS} onApplyFilter={vi.fn()} />);

    expect(screen.getByRole('heading', { level: 2, name: 'رؤى العروض' })).toBeTruthy();
    expect(screen.getByRole('button', { name: 'إخفاء رؤى العروض' })).toBeTruthy();
    expect(screen.getByRole('group', { name: 'البنوك حسب عدد العروض' })).toBeTruthy();
    expect(screen.getByTestId('offer-insights-total').textContent).toBe('120 عرض');
    expect(screen.getByTestId('offer-insights-scope').textContent).toBe('عبر جميع العروض في الكتالوج');
  });
});
