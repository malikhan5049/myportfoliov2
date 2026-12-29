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
import type { OfferDetail as OfferDetailModel, NearbySearchResponse, OfferSummary, SocialProof } from './api/types';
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

const setupBrowseApi = (nearbyResponse: NearbySearchResponse = makeResponse()) => {
  vi.spyOn(axios, 'get').mockImplementation(async (url: string) => {
    await Promise.resolve();
    if (url === '/services/mfg/api/offers/nearby') {
      return { data: nearbyResponse } as never;
    }
    if (url === '/services/mfg/api/public/offers/taxonomy') {
      return { data: [] } as never;
    }
    if (url === '/services/mfg/api/offers/insights') {
      return { data: null } as never;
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
