import React from 'react';
import { TranslatorContext, translate } from 'react-jhipster';
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import arBrowse from '../../../../i18n/ar-ly/mfgBrowse.json';
import arTaxonomy from '../../../../i18n/ar-ly/mfg-offerTaxonomy.json';
import enBrowse from '../../../../i18n/en/mfgBrowse.json';
import enTaxonomy from '../../../../i18n/en/mfg-offerTaxonomy.json';
import type { AppliedFilters, TaxonomyTerm } from '../api/types';
import { emptyFilters, type BrowseFilters } from '../browse-filters';
import ActiveFilterChips from './ActiveFilterChips';

const TERMS: TaxonomyTerm[] = [
  { code: 'food_drink', dimension: 'DOMAIN', parentCode: null, labelEn: 'Food & drink', labelAr: 'طعام', sortOrder: 0 },
  {
    code: 'food_drink.grocery',
    dimension: 'DOMAIN',
    parentCode: 'food_drink',
    labelEn: 'Groceries',
    labelAr: 'بقالة',
    sortOrder: 1,
  },
  {
    code: 'shopping.fashion',
    dimension: 'DOMAIN',
    parentCode: 'shopping',
    labelEn: 'Fashion',
    labelAr: 'أزياء',
    sortOrder: 2,
  },
  { code: 'coupon_code', dimension: 'OFFER_TYPE', parentCode: null, labelEn: 'Coupon code', labelAr: 'كود', sortOrder: 10 },
];

const FULL_FILTERS: BrowseFilters = {
  category: ['food_drink.grocery', 'shopping.fashion'],
  offerTypes: ['coupon_code'],
  merchantIds: [42],
  issuers: ['SAIB'],
  brandKeys: ['lulu'],
  q: 'coffee',
};

const APPLIED: AppliedFilters = {
  category: ['food_drink.grocery', 'shopping.fashion'],
  offerTypes: ['coupon_code'],
  merchantIds: [42],
  issuers: ['SAIB'],
};

const EMPTY_APPLIED: AppliedFilters = { category: [], offerTypes: [], merchantIds: [], issuers: [] };

beforeEach(() => {
  TranslatorContext.registerTranslations('en', { ...enBrowse, ...enTaxonomy });
  TranslatorContext.registerTranslations('ar-ly', { ...arBrowse, ...arTaxonomy });
  TranslatorContext.setLocale('en');
});

afterEach(() => {
  cleanup();
  TranslatorContext.setLocale('en');
});

describe('ActiveFilterChips', () => {
  it('renders one removable chip per active filter value with localized taxonomy labels and removes individual chips', () => {
    const onRemove = vi.fn();
    const onClearAll = vi.fn();
    render(
      <ActiveFilterChips filters={FULL_FILTERS} terms={TERMS} applied={APPLIED} locale="en" onRemove={onRemove} onClearAll={onClearAll} />,
    );

    expect(screen.getByRole('group', { name: translate('mfgBrowse.filters.active') as string })).toBeTruthy();
    expect(screen.getByText('Groceries')).toBeTruthy();
    expect(screen.getByText('Fashion')).toBeTruthy();
    expect(screen.getByText('Coupon code')).toBeTruthy();
    expect(screen.getByText('Merchant: 42')).toBeTruthy();
    expect(screen.getByText('Issuer: SAIB')).toBeTruthy();
    expect(screen.getByText('Brand: lulu')).toBeTruthy();
    expect(screen.getByText('Search: coffee')).toBeTruthy();
    expect(screen.getAllByRole('listitem')).toHaveLength(7);

    fireEvent.click(screen.getByRole('button', { name: 'Remove Groceries' }));
    expect(onRemove).toHaveBeenLastCalledWith('category', 'food_drink.grocery');

    fireEvent.click(screen.getByRole('button', { name: 'Remove Merchant: 42' }));
    expect(onRemove).toHaveBeenLastCalledWith('merchantIds', 42);

    fireEvent.click(screen.getByRole('button', { name: 'Remove Search: coffee' }));
    expect(onRemove).toHaveBeenLastCalledWith('q', undefined);

    fireEvent.click(screen.getByRole('button', { name: translate('mfgBrowse.filters.clearAll') as string }));
    expect(onClearAll).toHaveBeenCalledTimes(1);
  });

  it('uses the Arabic term label for a category chip and localizes the remove aria-label', () => {
    TranslatorContext.setLocale('ar-ly');
    const term: TaxonomyTerm = {
      code: 'custom.child',
      dimension: 'DOMAIN',
      parentCode: 'custom',
      labelEn: 'Custom',
      labelAr: 'عربي',
      sortOrder: 0,
    };
    render(
      <ActiveFilterChips
        filters={{ ...emptyFilters(), category: ['custom.child'] }}
        terms={[term]}
        applied={{ ...EMPTY_APPLIED, category: ['custom.child'] }}
        locale="ar-ly"
        onRemove={vi.fn()}
        onClearAll={vi.fn()}
      />,
    );

    expect(screen.getByText('عربي')).toBeTruthy();
    expect(screen.getByRole('button', { name: translate('mfgBrowse.filters.remove', { name: 'عربي' }) as string })).toBeTruthy();
  });

  it('renders nothing when there are no active filters and ignores blank query text', () => {
    const { container } = render(
      <ActiveFilterChips
        filters={emptyFilters()}
        terms={TERMS}
        applied={EMPTY_APPLIED}
        locale="en"
        onRemove={vi.fn()}
        onClearAll={vi.fn()}
      />,
    );
    expect(container.firstChild).toBeNull();

    const { container: blankQuery } = render(
      <ActiveFilterChips
        filters={{ ...emptyFilters(), q: '   ' }}
        terms={TERMS}
        applied={EMPTY_APPLIED}
        locale="en"
        onRemove={vi.fn()}
        onClearAll={vi.fn()}
      />,
    );
    expect(blankQuery.firstChild).toBeNull();
  });
});
