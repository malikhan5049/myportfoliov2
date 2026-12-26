import React from 'react';
import { configureStore } from '@reduxjs/toolkit';
import axios from 'axios';
import { Provider } from 'react-redux';
import { TranslatorContext, translate } from 'react-jhipster';
import { MemoryRouter, Route, Routes } from 'react-router';
import { cleanup, render, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import localeReducer from 'app/shared/reducers/locale';

import arCalendar from '../../../../i18n/ar-ly/mfgCalendar.json';
import arPlan from '../../../../i18n/ar-ly/mfgPlan.json';
import arBrowse from '../../../../i18n/ar-ly/mfgBrowse.json';
import enCalendar from '../../../../i18n/en/mfgCalendar.json';
import enPlan from '../../../../i18n/en/mfgPlan.json';
import enBrowse from '../../../../i18n/en/mfgBrowse.json';
import type { OfferDetail as OfferDetailModel, TimingAnswerView } from '../api/types';
import browseReducer from '../store/browse-slice';
import OfferDetail from './OfferDetail';

const OFFER_ID = 42;
const API = '/services/mfg/api';

const makeOffer = (): OfferDetailModel => ({
  id: OFFER_ID,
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
  flyerUrl: null,
  flyerPages: null,
  sourceUrl: 'https://example.test/offer-42',
  lastVerifiedAt: new Date().toISOString(),
  deepLink: null,
  merchantId: 1,
  merchantSlug: 'cafe',
  merchantNameEn: 'Cafe',
  merchantNameAr: 'مقهى',
  merchantWebsite: null,
  merchantPhone: null,
  merchantAppUrl: null,
  branchId: 5,
  branchCity: 'RIYADH',
  branchAddressEn: '123 Main St',
  branchAddressAr: 'شارع 123',
  branchHours: null,
  branchLatitude: 24.7136,
  branchLongitude: 46.6753,
  eligibility: [],
  windows: [],
});

const waitTiming: TimingAnswerView = {
  offerId: OFFER_ID,
  answer: 'WAIT_UNTIL',
  waitUntil: '2027-02-05',
  reasonCode: 'SALE_SEASON_UPCOMING',
  seasonKey: 'ramadan',
  seasonNameEn: 'Ramadan',
  seasonNameAr: 'رمضان',
  confidence: 'MEDIUM',
  evaluatedOn: '2026-12-25',
};

const socialProof = { offerId: OFFER_ID, distinctSavers: null, threshold: 10, visible: false, demoData: false };

const mockOfferApi = (timingOutcome: 'resolve' | 'reject') =>
  vi.spyOn(axios, 'get').mockImplementation(async (url: string) => {
    await Promise.resolve();
    if (url === `${API}/public/offers/${OFFER_ID}`) {
      return { data: makeOffer() } as never;
    }
    if (url === `${API}/public/offers/${OFFER_ID}/social-proof`) {
      return { data: socialProof } as never;
    }
    if (url === `${API}/public/offers/${OFFER_ID}/timing`) {
      if (timingOutcome === 'reject') {
        throw new Error('timing unavailable');
      }
      return { data: waitTiming } as never;
    }
    throw new Error(`unexpected GET ${url}`);
  });

const renderDetail = () => {
  const store = configureStore({
    reducer: {
      browse: browseReducer,
      locale: localeReducer,
      authentication: (state: { isAuthenticated: boolean } = { isAuthenticated: false }) => state,
    },
  });
  return render(
    <Provider store={store}>
      <MemoryRouter initialEntries={[`/browse/offers/${OFFER_ID}`]}>
        <Routes>
          <Route path="/browse">
            <Route path="offers/:id" element={<OfferDetail offerId={OFFER_ID} />} />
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

beforeEach(() => {
  localStorage.clear();
  TranslatorContext.registerTranslations('en', { ...enCalendar, ...enBrowse, ...enPlan });
  TranslatorContext.registerTranslations('ar-ly', { ...arCalendar, ...arBrowse, ...arPlan });
  TranslatorContext.setLocale('en');
});

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
  localStorage.clear();
  TranslatorContext.setLocale('en');
});

describe('OfferDetail timing badge', () => {
  it('fetches and renders the timing badge for a loaded offer', async () => {
    const getSpy = mockOfferApi('resolve');

    renderDetail();

    await waitFor(() => expect(byCy('offer-title')).toBeTruthy());
    await waitFor(() => expect(byCy('offer-timing')).toBeTruthy());
    expect(getSpy).toHaveBeenCalledWith(`${API}/public/offers/${OFFER_ID}/timing`);

    const timing = byCy('offer-timing');
    expect(timing.querySelector('[data-cy="timing-badge"]')).toBeTruthy();
    expect(timing.textContent).toContain(translate('mfgCalendar.timing.answer.waitUntil', { date: '2027-02-05' }));
    expect(timing.textContent).toContain(translate('mfgCalendar.timing.reason.SALE_SEASON_UPCOMING', { season: 'Ramadan' }));
    expect(timing.textContent).toContain(translate('mfgCalendar.timing.confidence.MEDIUM'));
    expect(byCy('offer-title').textContent).toBe('Coffee deal');
  });

  it('hides the timing badge without breaking the offer detail when the timing request fails', async () => {
    const getSpy = mockOfferApi('reject');

    renderDetail();

    await waitFor(() => expect(byCy('offer-title')).toBeTruthy());
    await waitFor(() => expect(getSpy).toHaveBeenCalledWith(`${API}/public/offers/${OFFER_ID}/timing`));
    await Promise.resolve();

    expect(byCy('offer-title').textContent).toBe('Coffee deal');
    expect(document.querySelector('[data-cy="offer-timing"]')).toBeNull();
    expect(document.querySelector('[data-cy="timing-badge"]')).toBeNull();
    expect(document.querySelector('[data-cy="offer-error"]')).toBeNull();
  });
});
