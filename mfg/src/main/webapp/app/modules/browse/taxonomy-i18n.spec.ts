import { describe, expect, it } from 'vitest';

import arTaxonomy from '../../../i18n/ar-ly/mfg-offerTaxonomy.json';
import enTaxonomy from '../../../i18n/en/mfg-offerTaxonomy.json';
import { taxonomyLabelKey } from './taxonomy';

const flattenKeys = (node: unknown, prefix = ''): string[] => {
  if (typeof node !== 'object' || node === null || Array.isArray(node)) {
    return [prefix];
  }
  return Object.entries(node as Record<string, unknown>).flatMap(([key, value]) => flattenKeys(value, prefix ? `${prefix}.${key}` : key));
};

const resolveKey = (node: unknown, key: string): unknown =>
  key.split('.').reduce<unknown>((current, segment) => (current as Record<string, unknown> | undefined)?.[segment], node);

const DOMAIN_CODES = [
  'food_drink',
  'food_drink.dining',
  'food_drink.cafe',
  'food_drink.bakery',
  'food_drink.grocery',
  'shopping',
  'shopping.fashion',
  'shopping.electronics',
  'shopping.marketplace',
  'shopping.home_goods',
  'shopping.kids_products',
  'shopping.general',
  'education_family',
  'education_family.schools',
  'education_family.classes',
  'education_family.kids_activities',
  'education_family.family_services',
  'automotive',
  'automotive.car_deals',
  'automotive.maintenance',
  'automotive.fuel',
  'automotive.general',
  'travel',
  'travel.flights',
  'travel.hotels',
  'travel.experiences',
  'travel.general',
  'health_beauty',
  'health_beauty.pharmacy',
  'health_beauty.fitness',
  'health_beauty.personal_care',
  'health_beauty.general',
  'entertainment',
  'entertainment.cinema',
  'entertainment.events',
  'entertainment.attractions',
  'entertainment.general',
  'telecom',
  'telecom.mobile',
  'telecom.internet',
  'telecom.bundles',
  'telecom.general',
  'finance',
  'finance.banking',
  'finance.cards',
  'finance.payments',
  'finance.general',
  'home_services',
  'home_services.home',
  'home_services.maintenance',
  'home_services.cleaning',
  'home_services.utilities',
  'home_services.general',
  'other',
  'other.general',
];

const OFFER_TYPE_CODES = [
  'card_offer',
  'membership',
  'coupon_code',
  'discount',
  'cashback',
  'free_delivery',
  'bogo',
  'free_item',
  'bundle',
  'upgrade',
  'trial',
  'points',
  'other_offer',
];

const expectedKeys = [
  ...DOMAIN_CODES.map(code => taxonomyLabelKey(code, 'DOMAIN')),
  ...OFFER_TYPE_CODES.map(code => taxonomyLabelKey(code, 'OFFER_TYPE')),
];

const PINNED_KEYS = [
  'mfgApp.OfferTaxonomy.food_drink.label',
  'mfgApp.OfferTaxonomy.food_drink.grocery',
  'mfgApp.OfferTaxonomy.card_offer',
  'mfgApp.OfferTaxonomy.coupon_code',
];

const assertBilingualLabel = (code: string, dimension: 'DOMAIN' | 'OFFER_TYPE') => {
  const key = taxonomyLabelKey(code, dimension);
  const enValue = resolveKey(enTaxonomy, key);
  const arValue = resolveKey(arTaxonomy, key);
  expect(typeof enValue, `${key} is missing from i18n/en/mfg-offerTaxonomy.json`).toBe('string');
  expect((enValue as string).trim().length, `${key} is empty in i18n/en/mfg-offerTaxonomy.json`).toBeGreaterThan(0);
  expect(typeof arValue, `${key} is missing from i18n/ar-ly/mfg-offerTaxonomy.json`).toBe('string');
  expect((arValue as string).trim().length, `${key} is empty in i18n/ar-ly/mfg-offerTaxonomy.json`).toBeGreaterThan(0);
  expect(arValue, `${key} is untranslated in i18n/ar-ly/mfg-offerTaxonomy.json`).not.toBe(enValue);
};

describe('taxonomy i18n bundles', () => {
  it('has identical key sets in en and ar-ly covering all 68 taxonomy codes', () => {
    const enKeys = flattenKeys(enTaxonomy).sort();
    const arKeys = flattenKeys(arTaxonomy).sort();

    expect(DOMAIN_CODES).toHaveLength(55);
    expect(OFFER_TYPE_CODES).toHaveLength(13);
    expect(enKeys).toEqual(arKeys);
    expect(enKeys).toEqual([...expectedKeys].sort());
    expect(enKeys).toHaveLength(68);
    expect(enKeys).toEqual(expect.arrayContaining(PINNED_KEYS));
  });

  it('has a non-blank bilingual label for every taxonomy code', () => {
    for (const code of DOMAIN_CODES) {
      assertBilingualLabel(code, 'DOMAIN');
    }
    for (const code of OFFER_TYPE_CODES) {
      assertBilingualLabel(code, 'OFFER_TYPE');
    }
  });

  it('maps taxonomy codes to i18n keys by dimension', () => {
    expect(taxonomyLabelKey('food_drink', 'DOMAIN')).toBe('mfgApp.OfferTaxonomy.food_drink.label');
    expect(taxonomyLabelKey('food_drink.grocery', 'DOMAIN')).toBe('mfgApp.OfferTaxonomy.food_drink.grocery');
    expect(taxonomyLabelKey('card_offer', 'OFFER_TYPE')).toBe('mfgApp.OfferTaxonomy.card_offer');
    expect(taxonomyLabelKey('coupon_code', 'OFFER_TYPE')).toBe('mfgApp.OfferTaxonomy.coupon_code');
    expect(taxonomyLabelKey('other', 'DOMAIN')).toBe('mfgApp.OfferTaxonomy.other.label');
    expect(taxonomyLabelKey('other.general', 'DOMAIN')).toBe('mfgApp.OfferTaxonomy.other.general');
    expect(taxonomyLabelKey('other_offer', 'OFFER_TYPE')).toBe('mfgApp.OfferTaxonomy.other_offer');
  });

  it('is included in the locale translation bundles loaded by registerTranslations', async () => {
    const enBundle = (await import('../../../i18n/en/en.js')).default as Record<string, unknown>;
    const arBundle = (await import('../../../i18n/ar-ly/ar-ly.js')).default as Record<string, unknown>;

    for (const key of PINNED_KEYS) {
      expect(resolveKey(enBundle, key), `en bundle missing ${key}`).toBe(resolveKey(enTaxonomy, key));
      expect(resolveKey(arBundle, key), `ar-ly bundle missing ${key}`).toBe(resolveKey(arTaxonomy, key));
      expect(resolveKey(enBundle, key)).toBeTruthy();
    }
  });
});
