import { existsSync, readFileSync } from 'node:fs';
import { resolve as resolvePath } from 'node:path';

import { describe, expect, it } from 'vitest';

import type { NearbySearchResponse, OfferDetail, OfferInsights, OfferMatch, OfferSummary, TaxonomyTerm } from './api/types';

const FIXTURE_FILES = [
  'nearby-matched.json',
  'nearby-restricted.json',
  'nearby-page2.json',
  'taxonomy.json',
  'insights.json',
  'offer-detail-matched.json',
] as const;

const CATEGORIES: readonly OfferSummary['category'][] = ['DINING', 'GROCERY', 'ENTERTAINMENT', 'SHOPPING'];
const CHANNELS = ['IN_STORE', 'ONLINE', 'BOTH'];
const METHODS: readonly OfferMatch['method'][] = [
  'BRANCH',
  'CITY',
  'BRAND',
  'PRODUCT_EXACT',
  'WEBSITE',
  'PRODUCT_CATEGORY',
  'KEYWORD',
  'NONE',
];
const RESTRICTIONS: readonly OfferMatch['restriction'][] = ['NONE', 'BRANCH', 'CITY', 'BRANCH_AND_CITY'];
const ANCHOR_TYPES: readonly NonNullable<OfferMatch['anchor']>['type'][] = ['BRANCH', 'BUSINESS', 'CITY'];
const ANCHOR_SOURCES: readonly NonNullable<OfferMatch['anchor']>['source'][] = ['INTERNAL', 'OSM', 'CITY'];
const ANCHOR_TYPE_FIELDS = ['BRANCH', 'BUSINESS', 'CITY', 'NONE'];
const ELIGIBILITY_KINDS = ['CARD', 'PROGRAMME', 'NONE'];

const locateFixture = (file: string): string => {
  const candidates = [
    resolvePath(process.cwd(), 'src/test/javascript/cypress/fixtures', file),
    resolvePath(process.cwd(), 'mfg/src/test/javascript/cypress/fixtures', file),
    resolvePath(process.cwd(), '../src/test/javascript/cypress/fixtures', file),
  ];
  const found = candidates.find(candidate => existsSync(candidate));
  if (!found) {
    throw new Error(`cypress fixture ${file} not found`);
  }
  return found;
};

const readFixture = <T>(file: string): T => JSON.parse(readFileSync(locateFixture(file), 'utf8')) as T;

const expectNonBlank = (value: unknown, where: string): void => {
  expect(typeof value, `${where} must be a string`).toBe('string');
  expect((value as string).trim().length, `${where} must not be blank`).toBeGreaterThan(0);
};

const expectCategoryPaths = (paths: unknown, where: string): void => {
  if (paths === undefined) {
    return;
  }
  expect(Array.isArray(paths), `${where}.categoryPaths must be an array`).toBe(true);
  for (const [index, path] of (paths as unknown[]).entries()) {
    expect(Array.isArray(path), `${where}.categoryPaths[${index}] must be an array`).toBe(true);
    for (const segment of path as unknown[]) {
      expectNonBlank(segment, `${where}.categoryPaths[${index}] segment`);
    }
  }
};

const expectMatch = (match: OfferMatch | null | undefined, where: string): void => {
  if (match === undefined || match === null) {
    return;
  }
  expect(METHODS, `${where}.match.method`).toContain(match.method);
  expect(typeof match.confidence, `${where}.match.confidence`).toBe('number');
  expect(RESTRICTIONS, `${where}.match.restriction`).toContain(match.restriction);
  if (match.anchor !== undefined && match.anchor !== null) {
    expect(ANCHOR_TYPES, `${where}.match.anchor.type`).toContain(match.anchor.type);
    expect(ANCHOR_SOURCES, `${where}.match.anchor.source`).toContain(match.anchor.source);
    for (const key of ['latitude', 'longitude'] as const) {
      const value = match.anchor[key];
      if (value !== undefined && value !== null) {
        expect(typeof value, `${where}.match.anchor.${key}`).toBe('number');
      }
    }
  }
};

const expectOffer = (offer: OfferSummary | OfferDetail, where: string): void => {
  expect(typeof offer.id, `${where}.id`).toBe('number');
  expectNonBlank(offer.offerKey, `${where}.offerKey`);
  expectNonBlank(offer.titleEn, `${where}.titleEn`);
  expect(CATEGORIES, `${where}.category`).toContain(offer.category);
  expect(CHANNELS, `${where}.channel`).toContain(offer.channel);
  expectNonBlank(offer.sourceUrl, `${where}.sourceUrl`);
  expectNonBlank(offer.lastVerifiedAt, `${where}.lastVerifiedAt`);
  expectCategoryPaths(offer.categoryPaths, where);
  expectMatch(offer.match, where);
  if (offer.anchorType !== undefined) {
    expect(ANCHOR_TYPE_FIELDS, `${where}.anchorType`).toContain(offer.anchorType);
  }
};

const expectNearbyResponse = (response: NearbySearchResponse, file: string): void => {
  for (const group of ['nearby', 'online', 'unmatched'] as const) {
    expect(Array.isArray(response[group]), `${file}.${group} must be an array`).toBe(true);
    response[group].forEach((offer, index) => expectOffer(offer, `${file}.${group}[${index}]`));
  }
  for (const key of ['centreLatitude', 'centreLongitude', 'radiusMetres', 'total', 'returned', 'nextOffset', 'taxonomyVersion'] as const) {
    expect(typeof response[key], `${file}.${key} must be a number`).toBe('number');
  }
  expect(typeof response.hasMore, `${file}.hasMore must be a boolean`).toBe('boolean');
  for (const key of ['category', 'offerTypes', 'merchantIds', 'issuers'] as const) {
    expect(Array.isArray(response.applied[key]), `${file}.applied.${key} must be an array`).toBe(true);
  }
  for (const dimension of ['domain', 'offerType'] as const) {
    expect(Array.isArray(response.facets[dimension]), `${file}.facets.${dimension} must be an array`).toBe(true);
    for (const [index, entry] of response.facets[dimension].entries()) {
      expectNonBlank(entry.code, `${file}.facets.${dimension}[${index}].code`);
      expect(typeof entry.count, `${file}.facets.${dimension}[${index}].count`).toBe('number');
    }
  }
  expect(response.returned, `${file}.returned`).toBeLessThanOrEqual(response.total);
};

describe('cypress offer-matching fixtures', () => {
  it('ships every Task 27 fixture as parseable JSON', () => {
    for (const file of FIXTURE_FILES) {
      expect(() => readFixture<unknown>(file), file).not.toThrow();
    }
  });

  it.each(['nearby-matched.json', 'nearby-restricted.json', 'nearby-page2.json'])('matches NearbySearchResponse for %s', file => {
    const response = readFixture<NearbySearchResponse>(file);
    expectNearbyResponse(response, file);
  });

  it('validates the taxonomy terms fixture', () => {
    const terms = readFixture<TaxonomyTerm[]>('taxonomy.json');
    expect(Array.isArray(terms)).toBe(true);
    const sameDimensionCodes = new Set(terms.filter(term => term.dimension === 'DOMAIN').map(term => term.code));
    for (const term of terms) {
      expect(['DOMAIN', 'OFFER_TYPE'], `${term.code}.dimension`).toContain(term.dimension);
      expectNonBlank(term.code, 'taxonomy.code');
      expectNonBlank(term.labelEn, `${term.code}.labelEn`);
      expectNonBlank(term.labelAr, `${term.code}.labelAr`);
      expect(typeof term.sortOrder, `${term.code}.sortOrder`).toBe('number');
      if (term.dimension === 'DOMAIN' && term.parentCode !== undefined && term.parentCode !== null) {
        expect(sameDimensionCodes.has(term.parentCode), `${term.code}.parentCode ${term.parentCode}`).toBe(true);
      }
    }
    expect(terms.some(term => term.dimension === 'DOMAIN')).toBe(true);
    expect(terms.some(term => term.dimension === 'OFFER_TYPE')).toBe(true);
  });

  it('validates the insights fixture', () => {
    const insights = readFixture<OfferInsights>('insights.json');
    expect(insights.scope).toBe('ALL_ACTIVE');
    expectNonBlank(insights.asOf, 'insights.asOf');
    for (const key of ['totalOffers', 'totalStores', 'totalIssuers'] as const) {
      expect(typeof insights[key], `insights.${key}`).toBe('number');
    }
    expect(Array.isArray(insights.banks)).toBe(true);
    for (const bank of insights.banks) {
      expectNonBlank(bank.issuer, 'insights.banks.issuer');
      expect(typeof bank.offerCount, 'insights.banks.offerCount').toBe('number');
      expect(typeof bank.cardCount, 'insights.banks.cardCount').toBe('number');
    }
    expect(Array.isArray(insights.stores)).toBe(true);
    for (const store of insights.stores) {
      expect(typeof store.merchantId, 'insights.stores.merchantId').toBe('number');
      expect(typeof store.offerCount, 'insights.stores.offerCount').toBe('number');
    }
    for (const [group, entries] of [
      ['categories', insights.categories],
      ['offerTypes', insights.offerTypes],
    ] as const) {
      expect(Array.isArray(entries), `insights.${group}`).toBe(true);
      for (const entry of entries) {
        expectNonBlank(entry.code, `insights.${group}.code`);
        expect(typeof entry.offerCount, `insights.${group}.offerCount`).toBe('number');
      }
    }
  });

  it('validates the matched offer detail fixture', () => {
    const detail = readFixture<OfferDetail>('offer-detail-matched.json');
    expectOffer(detail, 'offer-detail-matched.json');
    expect(Array.isArray(detail.eligibility)).toBe(true);
    for (const rule of detail.eligibility) {
      expect(typeof rule.id, 'detail.eligibility.id').toBe('number');
      expect(ELIGIBILITY_KINDS, 'detail.eligibility.kind').toContain(rule.kind);
    }
    expect(Array.isArray(detail.windows)).toBe(true);
    for (const window of detail.windows) {
      expect(typeof window.id, 'detail.windows.id').toBe('number');
      expectNonBlank(window.validFrom, 'detail.windows.validFrom');
    }
    expect(detail.match?.method).toBe('BRAND');
    expect(detail.match?.anchor?.source).toBe('OSM');
    expect(detail.match?.anchor?.type).toBe('BUSINESS');
  });
});
