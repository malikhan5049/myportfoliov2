import React from 'react';
import { configureStore } from '@reduxjs/toolkit';
import axios from 'axios';
import { Provider } from 'react-redux';
import { TranslatorContext } from 'react-jhipster';
import { MemoryRouter, Route, Routes } from 'react-router';
import { cleanup, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import localeReducer from 'app/shared/reducers/locale';

import arBrowse from '../../../i18n/ar-ly/mfgBrowse.json';
import arPlan from '../../../i18n/ar-ly/mfgPlan.json';
import enBrowse from '../../../i18n/en/mfgBrowse.json';
import enPlan from '../../../i18n/en/mfgPlan.json';
import { summarizeAxeViolations, runAxe } from '../../test-utils/axe';
import type {
  OfferDetail as OfferDetailModel,
  OfferInsights,
  NearbySearchResponse,
  OfferSummary,
  SocialProof,
  TaxonomyTerm,
} from './api/types';
import browseReducer from './store/browse-slice';
import BrowseResults from './components/BrowseResults';
import OfferDetail from './components/OfferDetail';

const makeOffer = (overrides: Partial<OfferSummary> = {}): OfferSummary => ({
  id: 1,
  offerKey: 'offer-1',
  titleEn: 'Coffee deal',
  titleAr: 'عرض قهوة',
  category: 'DINING',
  channel: 'IN_STORE',
  sourceUrl: 'https://example.test/offer-1',
  lastVerifiedAt: '2026-12-01T00:00:00Z',
  ...overrides,
});

const makeResponse = (overrides: Partial<NearbySearchResponse> = {}): NearbySearchResponse => ({
  nearby: [
    makeOffer({
      id: 1,
      titleEn: 'Coffee deal',
      distanceMetres: 800,
      merchantNameEn: 'Cafe',
      price: 25,
      originalPrice: 40,
      currency: 'SAR',
      condition: 'NEW',
      eligibilityKind: 'CARD',
      eligibilityTextEn: 'Visa card required',
      validFrom: '2026-01-01T00:00:00',
      validTo: '2026-12-31T00:00:00',
    }),
  ],
  online: [makeOffer({ id: 2, titleEn: 'Online flight', channel: 'ONLINE', distanceMetres: null, anchorType: 'NONE' })],
  unmatched: [],
  centreLatitude: 24.7136,
  centreLongitude: 46.6753,
  radiusMetres: 10000,
  total: 2,
  returned: 2,
  hasMore: false,
  nextOffset: 2,
  marketResolved: true,
  resolvedCountry: 'SA',
  taxonomyVersion: 1,
  applied: { category: [], offerTypes: [], merchantIds: [], issuers: [] },
  facets: { domain: [], offerType: [] },
  ...overrides,
});

const makeDetail = (overrides: Partial<OfferDetailModel> = {}): OfferDetailModel => ({
  id: 42,
  offerKey: 'offer-42',
  titleEn: 'Coffee deal',
  titleAr: 'عرض القهوة',
  summaryEn: 'Save 25% on coffee',
  summaryAr: 'وفر 25% على القهوة',
  category: 'DINING',
  channel: 'IN_STORE',
  condition: 'NEW',
  price: 25,
  originalPrice: 40,
  currency: 'SAR',
  flyerUrl: 'https://example.test/flyer.pdf',
  flyerPages: 3,
  sourceUrl: 'https://example.test/offer-42',
  lastVerifiedAt: new Date().toISOString(),
  deepLink: 'myapp://offers/42',
  merchantId: 1,
  merchantSlug: 'cafe',
  merchantNameEn: 'Cafe',
  merchantNameAr: 'مقهى',
  merchantWebsite: 'https://cafe.example.test',
  merchantPhone: '+966500000000',
  merchantAppUrl: 'https://app.example.test/cafe',
  branchId: 5,
  branchCity: 'RIYADH',
  branchAddressEn: '123 Main St',
  branchAddressAr: 'شارع الرئيسي',
  branchHours: '09:00-23:00',
  branchLatitude: 24.7136,
  branchLongitude: 46.6753,
  eligibility: [
    {
      id: 1,
      kind: 'CARD',
      cardProductNameEn: 'Platinum Card',
      cardIssuer: 'Al Rajhi Bank',
      cardNetwork: 'Visa',
      cardType: 'CREDIT',
      textEn: 'Valid with any Al Rajhi Visa credit card',
      textAr: 'صالح مع أي بطاقة ائتمانية من الراجحي فيزا',
    },
    {
      id: 2,
      kind: 'PROGRAMME',
      programmeName: 'Loyalty Club',
      textEn: 'Join Loyalty Club',
      textAr: 'انضم إلى نادي الولاء',
    },
  ],
  windows: [
    {
      id: 1,
      validFrom: '2026-01-01T00:00:00Z',
      validTo: '2026-12-31T00:00:00Z',
      daysOfWeek: 'MON,TUE',
      startTime: '09:00',
      endTime: '12:00',
      timezone: 'Asia/Riyadh',
    },
    { id: 2, validFrom: '2026-06-01T00:00:00Z', validTo: null },
  ],
  ...overrides,
});

const installGeolocation = () => {
  Object.defineProperty(navigator, 'geolocation', { value: undefined, configurable: true });
};

const makeStore = (isAuthenticated: boolean) => {
  const authentication = (state = { isAuthenticated }, action: { type: string; payload?: unknown }) =>
    action.type === 'test/setAuthenticated' ? { isAuthenticated: Boolean(action.payload) } : state;
  return configureStore({
    reducer: { browse: browseReducer, locale: localeReducer, authentication },
  });
};

const renderResults = (isAuthenticated = true) => {
  const store = makeStore(isAuthenticated);
  return render(
    <Provider store={store}>
      <MemoryRouter initialEntries={['/mfg/browse']}>
        <Routes>
          <Route path="/mfg/browse/*" element={<BrowseResults />} />
        </Routes>
      </MemoryRouter>
    </Provider>,
  );
};

const renderDetail = (offerId = 42) => {
  const store = makeStore(true);
  return render(
    <Provider store={store}>
      <MemoryRouter initialEntries={[`/mfg/browse/offers/${offerId}`]}>
        <Routes>
          <Route path="/mfg/browse">
            <Route path="offers/:id" element={<OfferDetail offerId={offerId} />} />
          </Route>
        </Routes>
      </MemoryRouter>
    </Provider>,
  );
};

const byCy = (cy: string): HTMLElement => {
  const element = document.querySelector(`[data-cy="${cy}"]`);
  if (!element) {
    throw new Error(`Missing element with data-cy="${cy}"`);
  }
  return element as HTMLElement;
};

const setupBrowseApi = (
  nearbyResponse: NearbySearchResponse = makeResponse(),
  taxonomyTerms: TaxonomyTerm[] = [],
  insights: OfferInsights | null = null,
) => {
  vi.spyOn(axios, 'get').mockImplementation(async (url: string) => {
    await Promise.resolve();
    if (url === '/services/mfg/api/offers/nearby') {
      return { data: nearbyResponse } as never;
    }
    if (url === '/services/mfg/api/public/offers/taxonomy') {
      return { data: taxonomyTerms } as never;
    }
    if (url === '/services/mfg/api/offers/insights') {
      return { data: insights } as never;
    }
    if (url === '/services/mfg/api/public/offers/42') {
      return { data: makeDetail() } as never;
    }
    if (url === '/services/mfg/api/public/offers/42/social-proof') {
      const proof: SocialProof = { offerId: 42, distinctSavers: 50, threshold: 10, visible: true, demoData: true };
      return { data: proof } as never;
    }
    throw new Error(`unexpected GET ${url}`);
  });
  vi.spyOn(axios, 'post').mockImplementation(async (url: string, body?: unknown) => {
    await Promise.resolve();
    if (url === '/services/mfg/api/identity/anonymous') {
      return { data: { userKey: 'anon:test' } } as never;
    }
    const feature = (body as { feature?: string } | undefined)?.feature ?? 'map_session';
    return {
      data: {
        allowed: true,
        feature,
        costUnits: 1,
        used: 1,
        limit: 120,
        earnedCredits: 0,
        remaining: 119,
        periodStart: '2026-12-01T00:00:00Z',
        periodEnd: '2027-01-01T00:00:00Z',
      },
    } as never;
  });
};

beforeEach(() => {
  localStorage.clear();
  installGeolocation();
  TranslatorContext.registerTranslations('en', { ...enBrowse, ...enPlan });
  TranslatorContext.registerTranslations('ar-ly', { ...arBrowse, ...arPlan });
  TranslatorContext.setLocale('en');
});

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
  vi.unstubAllGlobals();
  localStorage.clear();
  TranslatorContext.setLocale('en');
});

describe('Browse accessibility', () => {
  it('renders the cards-only browse results with zero axe violations', async () => {
    setupBrowseApi();

    const { container } = renderResults();

    await waitFor(() => expect(byCy('results-nearby')).toBeTruthy());
    expect(byCy('results-online')).toBeTruthy();
    expect(document.querySelector('[data-cy="offer-view-toggle"]')).toBeNull();
    expect(document.querySelector('[data-cy="location-picker"]')).toBeNull();
    expect(screen.getByRole('slider')).toBeTruthy();
    expect(screen.getByTestId('browse-filter-rail')).toBeTruthy();

    const violations = await runAxe(container);

    expect(summarizeAxeViolations(violations)).toEqual([]);
  });

  it('exposes the live count, styled labelled radius control, enabled zero-count facets, insights table and OSM attribution', async () => {
    const taxonomyTerms: TaxonomyTerm[] = [
      {
        code: 'food_drink',
        dimension: 'DOMAIN',
        parentCode: null,
        labelEn: 'Food & drink',
        labelAr: 'الأغذية والمشروبات',
        sortOrder: 1,
        active: true,
      },
      { code: 'travel', dimension: 'DOMAIN', parentCode: null, labelEn: 'Travel', labelAr: 'السفر', sortOrder: 2, active: true },
      {
        code: 'coupon_code',
        dimension: 'OFFER_TYPE',
        parentCode: null,
        labelEn: 'Coupon code',
        labelAr: 'رمز قسيمة',
        sortOrder: 1,
        active: true,
      },
      {
        code: 'cashback',
        dimension: 'OFFER_TYPE',
        parentCode: null,
        labelEn: 'Cashback',
        labelAr: 'استرداد نقدي',
        sortOrder: 2,
        active: true,
      },
    ];
    const insights: OfferInsights = {
      scope: 'ALL_ACTIVE',
      asOf: '2026-12-29T08:00:00Z',
      totalOffers: 12,
      totalStores: 2,
      totalIssuers: 1,
      banks: [{ issuer: 'Al Rajhi Bank', offerCount: 5, cardCount: 2 }],
      stores: [{ merchantId: 1, brandKey: 'lulu', nameEn: 'LuLu Hypermarket', nameAr: 'لولو هايبرماركت', offerCount: 3 }],
      categories: [{ code: 'food_drink', offerCount: 6 }],
      offerTypes: [{ code: 'coupon_code', offerCount: 4 }],
    };
    const response = makeResponse({
      nearby: [
        makeOffer({
          id: 1,
          titleEn: 'Coffee deal',
          distanceMetres: 820,
          match: {
            method: 'BRAND',
            reasonCode: 'BRAND_NEARBY_BUSINESS',
            confidence: 0.92,
            restriction: 'NONE',
            anchor: {
              type: 'BUSINESS',
              businessPlaceId: 9001,
              nameEn: 'LuLu Hypermarket',
              nameAr: 'لولو هايبرماركت',
              latitude: 24.7136,
              longitude: 46.6753,
              source: 'OSM',
            },
            distanceMetres: 820,
          },
        }),
      ],
      online: [],
      total: 1,
      returned: 1,
      facets: {
        domain: [
          { code: 'food_drink', count: 1 },
          { code: 'travel', count: 0 },
        ],
        offerType: [
          { code: 'coupon_code', count: 1 },
          { code: 'cashback', count: 0 },
        ],
      },
    });
    setupBrowseApi(response, taxonomyTerms, insights);

    const { container } = renderResults();

    await waitFor(() => expect(byCy('results-nearby')).toBeTruthy());

    const count = byCy('results-count');
    expect(count.getAttribute('aria-live')).toBe('polite');
    expect(count.getAttribute('aria-atomic')).toBe('true');
    expect(count.textContent).toBe('Showing 1 of 1 offers');

    const slider = byCy('radius-slider') as HTMLInputElement;
    expect(slider.type).toBe('range');
    expect(slider.min).toBe('1');
    expect(slider.max).toBe('50');
    expect(slider.step).toBe('1');
    expect(slider.value).toBe('10');
    expect(slider.getAttribute('aria-label')).toBe('Search radius in kilometres');
    expect(slider.getAttribute('aria-valuetext')).toBe('Within 10 km');
    expect(slider.classList.contains('mfg-radius-slider__input')).toBe(true);
    expect(slider.style.getPropertyValue('--mfg-radius-progress')).toBe(`${((10 - 1) / (50 - 1)) * 100}%`);
    expect(byCy('radius-value').textContent).toBe('10 km');
    const radiusScale = document.querySelector('.mfg-radius-slider__scale');
    expect(radiusScale?.textContent).toContain('1 km');
    expect(radiusScale?.textContent).toContain('50 km');

    expect((byCy('facet-domain-travel') as HTMLInputElement).disabled).toBe(false);
    expect((byCy('facet-domain-food_drink') as HTMLInputElement).disabled).toBe(false);
    expect((byCy('facet-offer-type-cashback') as HTMLInputElement).disabled).toBe(false);
    expect((byCy('facet-offer-type-coupon_code') as HTMLInputElement).disabled).toBe(false);
    expect(byCy('facet-count-domain-travel').textContent).toBe('0');
    expect(byCy('facet-count-offer-type-cashback').textContent).toBe('0');

    expect(screen.getByTestId('offer-insights')).toBeTruthy();
    const tables = screen.getAllByTestId('insight-table');
    expect(tables).toHaveLength(4);
    expect(tables[0].tagName).toBe('TABLE');
    expect(tables[0].textContent).toContain('Al Rajhi Bank');

    const osm = screen.getByTestId('osm-attribution');
    expect(osm.getAttribute('href')).toBe('https://www.openstreetmap.org/copyright');
    expect(osm.getAttribute('rel')).toContain('noopener');

    const violations = await runAxe(container);

    expect(summarizeAxeViolations(violations)).toEqual([]);
  });

  it('renders the browse screen in an RTL document with Arabic translations and no raw keys', async () => {
    document.documentElement.setAttribute('dir', 'rtl');
    try {
      TranslatorContext.setLocale('ar-ly');
      setupBrowseApi();

      renderResults();

      await waitFor(() => expect(byCy('results-nearby')).toBeTruthy());
      expect(document.documentElement.getAttribute('dir')).toBe('rtl');
      expect(screen.getByRole('heading', { level: 1 }).textContent).toBe(arBrowse.mfgBrowse.title);
      expect(byCy('browse-results').textContent).not.toMatch(/mfgBrowse\.|\[translation-not-found/);
    } finally {
      document.documentElement.removeAttribute('dir');
    }
  });

  it('renders the empty browse state with zero axe violations', async () => {
    setupBrowseApi(makeResponse({ nearby: [], online: [], total: 0, returned: 0, nextOffset: 0 }));

    const { container } = renderResults();

    await waitFor(() => expect(document.querySelector('[data-cy="results-empty"]')).not.toBeNull());
    expect(document.querySelector('[data-cy="results-nearby"]')).toBeNull();

    const violations = await runAxe(container);

    expect(summarizeAxeViolations(violations)).toEqual([]);
  });

  it('renders the offer detail page with zero axe violations', async () => {
    setupBrowseApi();

    const { container } = renderDetail(42);

    await waitFor(() => expect(byCy('offer-title')).toBeTruthy());

    const violations = await runAxe(container);

    expect(summarizeAxeViolations(violations)).toEqual([]);
  });
});
