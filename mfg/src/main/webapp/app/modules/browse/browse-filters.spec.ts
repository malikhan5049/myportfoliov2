import { describe, expect, it } from 'vitest';

import type { TaxonomyTerm } from './api/types';
import {
  applyInsightFilter,
  clearAllFilters,
  emptyFilters,
  filtersFromSearchParams,
  filtersToSearchParams,
  hasActiveFilters,
  removeFilter,
  toggleCategory,
  toggleOfferType,
  toggleValue,
  withDescendants,
  type BrowseFilters,
} from './browse-filters';

const term = (code: string, dimension: TaxonomyTerm['dimension'] = 'DOMAIN', parentCode: string | null = null): TaxonomyTerm => ({
  code,
  dimension,
  parentCode,
  labelEn: code,
  labelAr: code,
  sortOrder: 0,
});

const TERMS: TaxonomyTerm[] = [
  term('food_drink'),
  term('food_drink.grocery', 'DOMAIN', 'food_drink'),
  term('food_drink.dining', 'DOMAIN', 'food_drink'),
  term('food_drink.grocery.bakery', 'DOMAIN', 'food_drink.grocery'),
  term('shopping'),
  term('shopping.fashion', 'DOMAIN', 'shopping'),
  term('coupon_code', 'OFFER_TYPE'),
];

const fullFilters = (): BrowseFilters => ({
  category: ['food_drink.grocery', 'shopping.fashion'],
  offerTypes: ['coupon_code'],
  merchantIds: [42],
  issuers: ['SAIB'],
  brandKeys: ['lulu'],
  q: 'coffee',
});

describe('browse filters', () => {
  it('serializes OR within a dimension as comma lists and AND across dimensions as separate params', () => {
    const params = filtersToSearchParams(fullFilters());

    expect(params.get('category')).toBe('food_drink.grocery,shopping.fashion');
    expect(params.get('offerTypes')).toBe('coupon_code');
    expect(params.get('merchantIds')).toBe('42');
    expect(params.get('issuers')).toBe('SAIB');
    expect(params.get('brandKeys')).toBe('lulu');
    expect(params.get('q')).toBe('coffee');
    expect(Array.from(params.keys()).sort()).toEqual(['brandKeys', 'category', 'issuers', 'merchantIds', 'offerTypes', 'q']);
  });

  it('round-trips filters through URLSearchParams and ignores empty values', () => {
    expect(filtersToSearchParams(emptyFilters()).toString()).toBe('');
    expect(filtersToSearchParams({ ...emptyFilters(), category: [], q: '   ' }).toString()).toBe('');

    const parsed = filtersFromSearchParams(
      new URLSearchParams(
        'category=food_drink.grocery,,shopping.fashion&offerTypes=&merchantIds=42,abc,7&issuers=SAIB&brandKeys=&q=coffee',
      ),
    );

    expect(parsed).toEqual({
      category: ['food_drink.grocery', 'shopping.fashion'],
      offerTypes: [],
      merchantIds: [42, 7],
      issuers: ['SAIB'],
      brandKeys: [],
      q: 'coffee',
    });
    expect(filtersFromSearchParams(filtersToSearchParams(fullFilters()))).toEqual(fullFilters());
    expect(filtersFromSearchParams(new URLSearchParams())).toEqual(emptyFilters());
  });

  it('expands a parent category to all descendants from taxonomy terms', () => {
    expect(withDescendants('food_drink', TERMS)).toEqual([
      'food_drink',
      'food_drink.grocery',
      'food_drink.dining',
      'food_drink.grocery.bakery',
    ]);
    expect(withDescendants('food_drink.grocery', TERMS)).toEqual(['food_drink.grocery', 'food_drink.grocery.bakery']);
    expect(withDescendants('food_drink.dining', TERMS)).toEqual(['food_drink.dining']);
    expect(withDescendants('missing', TERMS)).toEqual(['missing']);
  });

  it('toggles a parent category with descendants and removes them together', () => {
    const selected = toggleCategory(emptyFilters(), 'food_drink', TERMS);
    expect(selected.category).toEqual(['food_drink', 'food_drink.grocery', 'food_drink.dining', 'food_drink.grocery.bakery']);

    const removed = toggleCategory(selected, 'food_drink', TERMS);
    expect(removed.category).toEqual([]);
  });

  it('toggles offer types and individual filter values without mutating the source', () => {
    const original = emptyFilters();
    const toggled = toggleOfferType(original, 'coupon_code', TERMS);
    expect(toggled.offerTypes).toEqual(['coupon_code']);
    expect(toggleOfferType(toggled, 'coupon_code', TERMS).offerTypes).toEqual([]);
    expect(original.offerTypes).toEqual([]);
    expect(toggleValue(['a', 'b'], 'c')).toEqual(['a', 'b', 'c']);
    expect(toggleValue(['a', 'b'], 'a')).toEqual(['b']);
  });

  it('clear all resets category, offer type, merchant, issuer, brand and text filters', () => {
    expect(hasActiveFilters(fullFilters())).toBe(true);
    expect(hasActiveFilters({ ...fullFilters(), q: '  ' })).toBe(true);
    expect(hasActiveFilters({ ...emptyFilters(), q: 'coffee' })).toBe(true);
    expect(hasActiveFilters(clearAllFilters())).toBe(false);
    expect(removeFilter(fullFilters(), 'category')).toEqual({ ...fullFilters(), category: [] });
    expect(removeFilter(fullFilters(), 'issuers', 'SAIB')).toEqual({ ...fullFilters(), issuers: [] });
    expect(removeFilter(fullFilters(), 'merchantIds', 42)).toEqual({ ...fullFilters(), merchantIds: [] });
    expect(removeFilter(fullFilters(), 'q')).toEqual({ ...fullFilters(), q: '' });
  });

  it('applies insights click-through filters while keeping text and other dimensions', () => {
    const base = { ...emptyFilters(), category: ['food_drink'], issuers: ['OLD'], q: 'coffee' };

    const storeBase = { ...base, brandKeys: ['old-brand'], merchantIds: [99] };
    expect(applyInsightFilter(base, 'bank', { issuer: 'SAIB' })).toEqual({ ...base, issuers: ['SAIB'] });
    expect(applyInsightFilter(base, 'store', { merchantId: 42, brandKey: 'lulu' })).toEqual({
      ...base,
      brandKeys: ['lulu'],
      merchantIds: [],
    });
    expect(applyInsightFilter(storeBase, 'store', { merchantId: 42, brandKey: 'lulu' })).toEqual({
      ...storeBase,
      brandKeys: ['lulu'],
      merchantIds: [],
    });
    expect(applyInsightFilter(base, 'store', { merchantId: 42, brandKey: '  ' })).toEqual({ ...base, merchantIds: [42], brandKeys: [] });
    expect(applyInsightFilter(storeBase, 'store', { merchantId: 42, brandKey: '  ' })).toEqual({
      ...storeBase,
      merchantIds: [42],
      brandKeys: [],
    });
    expect(applyInsightFilter(base, 'store', { merchantId: 42, brandKey: null })).toEqual({ ...base, merchantIds: [42], brandKeys: [] });
    expect(applyInsightFilter(base, 'category', { code: 'shopping.fashion' })).toEqual({ ...base, category: ['shopping.fashion'] });
    expect(applyInsightFilter(base, 'offerType', { code: 'coupon_code' })).toEqual({ ...base, offerTypes: ['coupon_code'] });
  });
});
