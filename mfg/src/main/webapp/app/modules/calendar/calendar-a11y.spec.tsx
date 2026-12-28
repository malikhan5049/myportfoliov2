import 'app/config/dayjs';

import React from 'react';
import { configureStore } from '@reduxjs/toolkit';
import axios from 'axios';
import { Provider } from 'react-redux';
import { TranslatorContext } from 'react-jhipster';
import { cleanup, fireEvent, render, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import localeReducer from 'app/shared/reducers/locale';

import arBrowse from '../../../i18n/ar-ly/mfgBrowse.json';
import arCalendar from '../../../i18n/ar-ly/mfgCalendar.json';
import enBrowse from '../../../i18n/en/mfgBrowse.json';
import enCalendar from '../../../i18n/en/mfgCalendar.json';
import { summarizeAxeViolations, runAxe } from '../../test-utils/axe';
import { API_BASE } from './api/calendar-api';
import type { CalendarMonthView, CalendarOfferView, CalendarSeasonView, OccasionView } from './api/types';
import { CalendarPage } from './components/CalendarPage';
import calendarReducer, { setMonth } from './store/calendar-slice';

const makeSeason = (overrides: Partial<CalendarSeasonView> = {}): CalendarSeasonView => ({
  id: 1,
  key: 'ramadan',
  nameEn: 'Ramadan',
  nameAr: 'رمضان',
  startDate: '2027-02-05',
  endDate: '2027-03-05',
  region: 'SA',
  confidence: 'HIGH',
  sourceUrl: 'https://example.test/ramadan',
  lastVerifiedAt: '2026-12-01T10:00:00Z',
  ...overrides,
});

const makeOffer = (overrides: Partial<CalendarOfferView> = {}): CalendarOfferView => ({
  id: 7,
  offerKey: 'offer-7',
  titleEn: 'Coffee deal',
  titleAr: 'عرض القهوة',
  summaryEn: 'Half price',
  summaryAr: 'نصف السعر',
  category: 'DINING',
  channel: 'IN_STORE',
  price: 10,
  originalPrice: 20,
  currency: 'SAR',
  merchantNameEn: 'Cafe',
  merchantNameAr: 'مقهى',
  branchCity: 'Riyadh',
  eligibilityTextEn: 'Card holders',
  eligibilityTextAr: 'حاملو البطاقة',
  sourceUrl: 'https://example.test/offer/7',
  lastVerifiedAt: '2026-12-01T10:00:00Z',
  confidence: 'HIGH',
  branchId: 3,
  distanceMetres: 1200,
  occurrences: [
    { date: '2027-02-10', startTime: '09:00:00', endTime: '17:00:00' },
    { date: '2027-02-11', startTime: '09:00:00', endTime: '17:00:00' },
  ],
  timing: {
    offerId: 7,
    answer: 'BUY_NOW',
    waitUntil: null,
    reasonCode: 'OFFER_WINDOW_CURRENT',
    seasonKey: null,
    seasonNameEn: null,
    seasonNameAr: null,
    confidence: 'HIGH',
    evaluatedOn: '2027-02-01',
  },
  ...overrides,
});

const makeOccasion = (overrides: Partial<OccasionView> = {}): OccasionView => ({
  id: 11,
  title: 'Birthday',
  date: '2027-02-12',
  city: 'Riyadh',
  budgetAmount: 300,
  ...overrides,
});

const makeView = (month: string): CalendarMonthView => ({
  month,
  seasons: [makeSeason()],
  offers: [makeOffer()],
  occasions: [makeOccasion()],
});

const makeStore = () => {
  const store = configureStore({
    reducer: {
      calendar: calendarReducer,
      authentication: (state: { isAuthenticated: boolean } = { isAuthenticated: false }) => state,
      locale: localeReducer,
    },
  });
  store.dispatch(setMonth('2027-02'));
  return store;
};

const renderPage = (store: ReturnType<typeof makeStore>) =>
  render(
    <Provider store={store}>
      <CalendarPage />
    </Provider>,
  );

type GeolocationSuccess = (position: { coords: { latitude: number; longitude: number } }) => void;

const installGeolocation = (impl?: (success: GeolocationSuccess) => void) => {
  const getCurrentPosition = vi.fn(
    impl ?? ((success: GeolocationSuccess) => success({ coords: { latitude: 24.7136, longitude: 46.6753 } })),
  );
  Object.defineProperty(navigator, 'geolocation', { value: { getCurrentPosition }, configurable: true });
};

const removeGeolocation = () => {
  Object.defineProperty(navigator, 'geolocation', { value: undefined, configurable: true });
};

const setupApi = () => {
  vi.spyOn(axios, 'post').mockResolvedValue({ data: { userKey: 'anon:existing' } } as never);
  vi.spyOn(axios, 'get').mockImplementation(async (url: string, config?: { params?: Record<string, unknown> }) => {
    await Promise.resolve();
    if (url === `${API_BASE}/me/calendar`) {
      const monthParam = config?.params?.month;
      const month = typeof monthParam === 'string' ? monthParam : '2027-02';
      return { data: makeView(month) } as never;
    }
    throw new Error(`unexpected GET ${url}`);
  });
};

beforeEach(() => {
  localStorage.clear();
  TranslatorContext.registerTranslations('en', { ...enCalendar, ...enBrowse });
  TranslatorContext.registerTranslations('ar-ly', { ...arCalendar, ...arBrowse });
  TranslatorContext.setLocale('en');
  installGeolocation();
});

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
  vi.unstubAllGlobals();
  removeGeolocation();
  localStorage.clear();
  TranslatorContext.setLocale('en');
});

describe('CalendarPage accessibility', () => {
  it('renders the loaded calendar page with zero axe violations', async () => {
    const store = makeStore();
    setupApi();

    const { container } = renderPage(store);

    await waitFor(() => expect(document.querySelector('[data-cy="calendar-grid"]')).toBeTruthy());

    const violations = await runAxe(container);

    expect(summarizeAxeViolations(violations)).toEqual([]);
  });

  it('renders the open occasion form with zero axe violations', async () => {
    const store = makeStore();
    setupApi();

    const { container } = renderPage(store);
    await waitFor(() => expect(document.querySelector('[data-cy="calendar-grid"]')).toBeTruthy());

    const addButton = document.querySelector('[data-cy="occasion-add"]') as HTMLElement;
    fireEvent.click(addButton);
    await waitFor(() => expect(document.querySelector('[data-cy="occasion-form"]')).toBeTruthy());

    const violations = await runAxe(container);

    expect(summarizeAxeViolations(violations)).toEqual([]);
  });

  it('renders the location-needed state with zero axe violations', async () => {
    const store = makeStore();
    removeGeolocation();
    setupApi();

    const { container } = renderPage(store);

    await waitFor(() => expect(document.querySelector('[data-cy="calendar-location-needed"]')).toBeTruthy());

    const violations = await runAxe(container);

    expect(summarizeAxeViolations(violations)).toEqual([]);
  });
});
