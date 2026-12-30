import React from 'react';
import { TranslatorContext, translate } from 'react-jhipster';
import { cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import arBrowse from '../../../../i18n/ar-ly/mfgBrowse.json';
import arTaxonomy from '../../../../i18n/ar-ly/mfg-offerTaxonomy.json';
import enBrowse from '../../../../i18n/en/mfgBrowse.json';
import enTaxonomy from '../../../../i18n/en/mfg-offerTaxonomy.json';
import type { FacetCounts, TaxonomyTerm } from '../api/types';
import { emptyFilters, type BrowseFilters } from '../browse-filters';
import FacetFilterPanel from './FacetFilterPanel';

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
  { code: 'coupon_code', dimension: 'OFFER_TYPE', parentCode: null, labelEn: 'Coupon code', labelAr: 'كود', sortOrder: 10 },
];

const FACETS: FacetCounts = {
  domain: [
    { code: 'food_drink', count: 5 },
    { code: 'food_drink.grocery', count: 3 },
  ],
  offerType: [{ code: 'coupon_code', count: 4 }],
};

const ACTIVE_FILTERS: BrowseFilters = {
  category: ['food_drink.grocery'],
  offerTypes: ['coupon_code'],
  merchantIds: [42],
  issuers: ['SAIB'],
  brandKeys: ['lulu'],
  q: 'coffee',
};

const makeProps = (overrides: Partial<React.ComponentProps<typeof FacetFilterPanel>> = {}) => ({
  terms: TERMS,
  facets: FACETS,
  filters: ACTIVE_FILTERS,
  onToggleCategory: vi.fn(),
  onToggleOfferType: vi.fn(),
  onRemoveFilter: vi.fn(),
  onClearAll: vi.fn(),
  locale: 'en',
  ...overrides,
});

const FOCUSABLE_SELECTOR =
  'button:not([disabled]), [href], input:not([disabled]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])';

beforeEach(() => {
  TranslatorContext.registerTranslations('en', { ...enBrowse, ...enTaxonomy });
  TranslatorContext.registerTranslations('ar-ly', { ...arBrowse, ...arTaxonomy });
  TranslatorContext.setLocale('en');
});

afterEach(() => {
  cleanup();
  TranslatorContext.setLocale('en');
});

describe('FacetFilterPanel', () => {
  it('shows domain and offer-type groups, active chips and clear all, invoking callbacks', () => {
    const props = makeProps();
    const { container, rerender } = render(<FacetFilterPanel {...props} />);

    expect(screen.getByRole('group', { name: translate('mfgBrowse.filters.domain') as string })).toBeTruthy();
    expect(screen.getByRole('group', { name: translate('mfgBrowse.filters.offerType') as string })).toBeTruthy();

    const grocery = screen.getByRole('checkbox', { name: 'Groceries' }) as HTMLInputElement;
    const coupon = screen.getByRole('checkbox', { name: 'Coupon code' }) as HTMLInputElement;
    expect(grocery.checked).toBe(true);
    expect(coupon.checked).toBe(true);
    expect(grocery.id).toBe('domain-food_drink.grocery');
    expect(coupon.id).toBe('offer-type-coupon_code');

    fireEvent.click(grocery);
    expect(props.onToggleCategory).toHaveBeenCalledWith('food_drink.grocery');
    fireEvent.click(coupon);
    expect(props.onToggleOfferType).toHaveBeenCalledWith('coupon_code');

    const chips = within(screen.getByTestId('active-filter-chips'));
    expect(chips.getByText('Groceries')).toBeTruthy();
    expect(chips.getByText('Coupon code')).toBeTruthy();
    fireEvent.click(chips.getByRole('button', { name: 'Remove Groceries' }));
    expect(props.onRemoveFilter).toHaveBeenCalledWith('category', 'food_drink.grocery');

    const clearAll = container.querySelector('[data-cy="filters-clear-all"]') as HTMLButtonElement;
    expect(clearAll.disabled).toBe(false);
    fireEvent.click(clearAll);
    expect(props.onClearAll).toHaveBeenCalledTimes(1);

    rerender(<FacetFilterPanel {...props} filters={emptyFilters()} />);
    const clearAllEmpty = container.querySelector('[data-cy="filters-clear-all"]') as HTMLButtonElement;
    expect(clearAllEmpty.disabled).toBe(true);
    expect(screen.queryByTestId('active-filter-chips')).toBeNull();
  });

  it('opens as an accessible modal drawer on mobile with Escape close and focus', () => {
    const props = makeProps();
    const onClose = vi.fn();
    const trigger = document.createElement('button');
    trigger.textContent = 'Open filters';
    document.body.appendChild(trigger);
    trigger.focus();

    const { unmount, rerender } = render(<FacetFilterPanel {...props} open={false} onClose={onClose} />);
    expect(screen.queryByRole('dialog')).toBeNull();

    rerender(<FacetFilterPanel {...props} open onClose={onClose} />);

    const dialog = screen.getByRole('dialog', { name: translate('mfgBrowse.filters.title') as string });
    expect(dialog.getAttribute('aria-modal')).toBe('true');
    const closeButton = screen.getByRole('button', { name: translate('mfgBrowse.filters.close') as string });
    expect(document.activeElement).toBe(closeButton);

    fireEvent.keyDown(dialog, { key: 'Escape' });
    expect(onClose).toHaveBeenCalledTimes(1);
    fireEvent.click(closeButton);
    expect(onClose).toHaveBeenCalledTimes(2);

    closeButton.focus();
    const focusables = Array.from(dialog.querySelectorAll<HTMLElement>(FOCUSABLE_SELECTOR));
    fireEvent.keyDown(dialog, { key: 'Tab', shiftKey: true });
    expect(document.activeElement).toBe(focusables[focusables.length - 1]);

    unmount();
    expect(document.activeElement).toBe(trigger);
    trigger.remove();
  });
});
