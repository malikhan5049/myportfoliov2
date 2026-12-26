import 'app/config/dayjs';

import React from 'react';
import { configureStore } from '@reduxjs/toolkit';
import axios from 'axios';
import dayjs from 'dayjs';
import { Provider } from 'react-redux';
import { TranslatorContext, translate } from 'react-jhipster';
import { act, cleanup, fireEvent, render, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import localeReducer, { updateLocale } from 'app/shared/reducers/locale';

import arBrowse from '../../../../i18n/ar-ly/mfgBrowse.json';
import arCalendar from '../../../../i18n/ar-ly/mfgCalendar.json';
import enBrowse from '../../../../i18n/en/mfgBrowse.json';
import enCalendar from '../../../../i18n/en/mfgCalendar.json';
import { API_BASE } from '../api/calendar-api';
import type { CalendarMonthView, CalendarOfferView, CalendarSeasonView, OccasionView } from '../api/types';
import { CALENDAR_DEFAULT_RADIUS_KM, currentMonthKey } from '../calendar-utils';
import calendarReducer, { setMonth } from '../store/calendar-slice';
import { CalendarPage } from './CalendarPage';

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

const makeView = (month: string, overrides: Partial<CalendarMonthView> = {}): CalendarMonthView => ({
  month,
  seasons: [makeSeason()],
  offers: [makeOffer()],
  occasions: [makeOccasion()],
  ...overrides,
});

const makeStore = (isAuthenticated = false) => {
  const store = configureStore({
    reducer: {
      calendar: calendarReducer,
      authentication: (state: { isAuthenticated: boolean } = { isAuthenticated }) => state,
      locale: localeReducer,
    },
  });
  store.dispatch(setMonth('2027-02'));
  return store;
};

type TestStore = ReturnType<typeof makeStore>;

const renderPage = (store: TestStore) =>
  render(
    <Provider store={store}>
      <CalendarPage />
    </Provider>,
  );

const byCy = (cy: string): HTMLElement => {
  const element = document.querySelector(`[data-cy="${cy}"]`);
  if (!element) {
    throw new Error(`Missing element with data-cy="${cy}"`);
  }
  return element as HTMLElement;
};

const calendarParams = (getSpy: ReturnType<typeof vi.spyOn>) =>
  getSpy.mock.calls
    .filter(call => call[0] === `${API_BASE}/me/calendar`)
    .map(call => (call[1] as { params?: Record<string, unknown> } | undefined)?.params ?? {});

const calendarReloads = (getSpy: ReturnType<typeof vi.spyOn>) =>
  getSpy.mock.calls.filter(call => call[0] === `${API_BASE}/me/calendar`).length;

const monthParam = (params?: Record<string, unknown>): string => (typeof params?.month === 'string' ? params.month : '');

type GeolocationSuccess = (position: { coords: { latitude: number; longitude: number } }) => void;
type GeolocationError = (reason: unknown) => void;
type GeolocationImpl = (success: GeolocationSuccess, error?: GeolocationError, options?: PositionOptions) => void;

const RIYADH_COORDS = { latitude: 24.7136, longitude: 46.6753 };

const installGeolocation = (impl?: GeolocationImpl) => {
  const defaultImpl: GeolocationImpl = success => success({ coords: RIYADH_COORDS });
  const getCurrentPosition = vi.fn(impl ?? defaultImpl);
  Object.defineProperty(navigator, 'geolocation', { value: { getCurrentPosition }, configurable: true });
  return getCurrentPosition;
};

const removeGeolocation = () => {
  Object.defineProperty(navigator, 'geolocation', { value: undefined, configurable: true });
};

const setupApi = (viewFor: (params: Record<string, unknown>) => CalendarMonthView) => {
  const postSpy = vi.spyOn(axios, 'post').mockImplementation(async (url: string, body?: unknown) => {
    await Promise.resolve();
    if (url === `${API_BASE}/identity/anonymous`) {
      return { data: { userKey: 'anon:existing' } } as never;
    }
    if (url === `${API_BASE}/me/occasions`) {
      return { data: { id: 12, ...(body as object) } } as never;
    }
    throw new Error(`unexpected POST ${url}`);
  });
  const getSpy = vi.spyOn(axios, 'get').mockImplementation(async (url: string, config?: { params?: Record<string, unknown> }) => {
    await Promise.resolve();
    if (url === `${API_BASE}/me/calendar`) {
      return { data: viewFor(config?.params ?? {}) } as never;
    }
    throw new Error(`unexpected GET ${url}`);
  });
  const putSpy = vi.spyOn(axios, 'put').mockImplementation(async (url: string, body?: unknown) => {
    await Promise.resolve();
    if (url === `${API_BASE}/me/occasions/11`) {
      return { data: { id: 11, ...(body as object) } } as never;
    }
    throw new Error(`unexpected PUT ${url}`);
  });
  const deleteSpy = vi.spyOn(axios, 'delete').mockImplementation(async (url: string) => {
    await Promise.resolve();
    if (url === `${API_BASE}/me/occasions/11`) {
      return { data: undefined } as never;
    }
    throw new Error(`unexpected DELETE ${url}`);
  });
  return { postSpy, getSpy, putSpy, deleteSpy };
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
  dayjs.locale('en');
});

describe('CalendarPage', () => {
  it('renders the month grid with season pills, offer occurrences, timing badges and occasions', async () => {
    const store = makeStore();
    const { getSpy } = setupApi(params => makeView(String(params.month)));

    renderPage(store);

    await waitFor(() => expect(byCy('calendar-grid')).toBeTruthy());
    const month = store.getState().calendar.month;

    expect(byCy('calendar-month-title').textContent).toBe(dayjs(`${month}-01`).locale('en').format('MMMM YYYY'));
    expect(byCy('calendar-title').textContent).toContain(translate('mfgCalendar.title'));
    for (const weekdayKey of ['sun', 'mon', 'tue', 'wed', 'thu', 'fri', 'sat']) {
      expect(byCy('calendar-grid').textContent).toContain(translate(`mfgCalendar.weekdays.${weekdayKey}`));
    }

    // Season summary carries name, source link and verified date.
    const season = byCy('season-ramadan');
    expect(season.textContent).toContain('Ramadan');
    const sourceLink = byCy('season-source-ramadan') as HTMLAnchorElement;
    expect(sourceLink.getAttribute('href')).toBe('https://example.test/ramadan');
    expect(sourceLink.getAttribute('target')).toBe('_blank');
    expect(sourceLink.getAttribute('rel')).toContain('noopener');
    expect(season.textContent).toContain(translate('mfgCalendar.seasons.source'));
    expect(byCy('season-verified-ramadan').textContent).toBe(translate('mfgCalendar.seasons.verified', { date: '2026-12-01' }));

    // Day cell on the season window shows the season pill.
    expect(byCy('day-season-2027-02-05-ramadan').textContent).toBe('Ramadan');

    // Offer occurrence cell shows the offer title, recurring marker and timing badge.
    const offerDay = byCy('calendar-day-2027-02-10');
    expect(offerDay.textContent).toContain('Coffee deal');
    expect(byCy('offer-recurring-2027-02-10-7').textContent).toBe(translate('mfgCalendar.offers.recurring'));
    const badge = offerDay.querySelector('[data-cy="timing-badge"]') as HTMLElement;
    expect(badge).toBeTruthy();
    expect(badge.textContent).toContain(translate('mfgCalendar.timing.answer.buyNow'));
    expect(badge.textContent).toContain(translate('mfgCalendar.timing.confidence.HIGH'));
    expect(byCy('calendar-day-2027-02-11').querySelector('[data-cy="timing-badge"]')).toBeTruthy();
    expect(byCy('calendar-day-2027-02-12').querySelector('[data-cy="timing-badge"]')).toBeNull();

    // Occasion entries show title, city, budget and edit/delete controls.
    const occasionDay = byCy('calendar-day-2027-02-12');
    expect(occasionDay.textContent).toContain('Birthday');
    expect(occasionDay.textContent).toContain('Riyadh');
    expect(occasionDay.textContent).toContain(String(300));
    expect(byCy('occasion-edit-11')).toBeTruthy();
    expect(byCy('occasion-delete-11')).toBeTruthy();
    expect(byCy('occasion-add')).toBeTruthy();

    // Day grid exposes accessible labels and the 7-column rows.
    const dayCell = byCy('calendar-day-2027-02-10');
    expect(dayCell.getAttribute('role')).toBe('gridcell');
    expect(dayCell.getAttribute('aria-label')).toBe(translate('mfgCalendar.dayAriaLabel', { date: '2027-02-10' }));
    expect(document.querySelectorAll('[data-cy="calendar-grid"] [role="row"]').length).toBe(7);

    // Geolocation defaults to Riyadh and radius defaults to 50 km.
    expect(calendarParams(getSpy)).toEqual([{ month, lat: 24.7136, lon: 46.6753, radius: 50000 }]);
    expect((byCy('calendar-radius') as HTMLInputElement).value).toBe(String(CALENDAR_DEFAULT_RADIUS_KM));
    // Out-of-month grid days are flagged.
    expect(byCy('calendar-day-2027-01-31').getAttribute('data-in-month')).toBe('false');
    expect(byCy('calendar-day-2027-02-01').getAttribute('data-in-month')).toBe('true');
  });

  it('shows the loading state while the calendar request is pending', async () => {
    const store = makeStore();
    let resolveCalendar: (value: unknown) => void = () => undefined;
    let requestedMonth = '';
    vi.spyOn(axios, 'post').mockResolvedValue({ data: { userKey: 'anon:existing' } } as never);
    const getSpy = vi.spyOn(axios, 'get').mockImplementation((_url: string, config?: { params?: Record<string, unknown> }) => {
      requestedMonth = monthParam(config?.params);
      return new Promise(resolve => {
        resolveCalendar = resolve;
      }) as never;
    });

    renderPage(store);

    await waitFor(() => expect(byCy('calendar-loading')).toBeTruthy());
    expect(byCy('calendar-loading').textContent).toBe(translate('mfgCalendar.loading'));
    expect(byCy('calendar-loading').getAttribute('role')).toBe('status');
    expect(calendarParams(getSpy)).toHaveLength(1);

    resolveCalendar({ data: makeView(requestedMonth) });

    await waitFor(() => expect(byCy('calendar-grid')).toBeTruthy());
    expect(document.querySelector('[data-cy="calendar-loading"]')).toBeNull();
  });

  it('reloads the calendar when navigating months with previous, next and today', async () => {
    const store = makeStore();
    const { getSpy } = setupApi(params => makeView(String(params.month)));
    const initialMonth = store.getState().calendar.month;
    const nextMonth = dayjs(`${initialMonth}-01`).add(1, 'month').format('YYYY-MM');
    const previousMonth = dayjs(`${initialMonth}-01`).subtract(1, 'month').format('YYYY-MM');

    renderPage(store);

    await waitFor(() => expect(byCy('calendar-grid')).toBeTruthy());
    expect(byCy('calendar-prev').getAttribute('aria-label')).toBe(translate('mfgCalendar.previousMonth'));
    expect(byCy('calendar-next').getAttribute('aria-label')).toBe(translate('mfgCalendar.nextMonth'));
    expect(byCy('calendar-today').getAttribute('aria-label')).toBe(translate('mfgCalendar.today'));

    fireEvent.click(byCy('calendar-next'));
    await waitFor(() => expect(store.getState().calendar.month).toBe(nextMonth));
    await waitFor(() => expect(calendarParams(getSpy).some(params => params.month === nextMonth)).toBe(true));
    await waitFor(() => expect(byCy('calendar-month-title').textContent).toBe(dayjs(`${nextMonth}-01`).locale('en').format('MMMM YYYY')));

    fireEvent.click(byCy('calendar-prev'));
    await waitFor(() => expect(store.getState().calendar.month).toBe(initialMonth));
    await waitFor(() => expect(calendarParams(getSpy).filter(params => params.month === initialMonth).length).toBeGreaterThanOrEqual(2));

    fireEvent.click(byCy('calendar-prev'));
    await waitFor(() => expect(store.getState().calendar.month).toBe(previousMonth));
    await waitFor(() => expect(calendarParams(getSpy).some(params => params.month === previousMonth)).toBe(true));

    fireEvent.click(byCy('calendar-today'));
    await waitFor(() => expect(store.getState().calendar.month).toBe(currentMonthKey()));
    await waitFor(() => expect(calendarParams(getSpy).some(params => params.month === currentMonthKey())).toBe(true));
    expect(calendarReloads(getSpy)).toBeGreaterThanOrEqual(4);
    expect(
      getSpy.mock.calls
        .filter(call => call[0] === `${API_BASE}/me/calendar`)
        .every(call => (call[1] as { params?: { radius?: number } }).params?.radius === 50000),
    ).toBe(true);
  });

  it('requests the user geolocation on mount and fetches the calendar with the geolocated coordinates', async () => {
    const store = makeStore();
    const getCurrentPosition = installGeolocation(success => success({ coords: { latitude: 24.5202, longitude: 46.6742 } }));
    const { getSpy } = setupApi(params => makeView(String(params.month)));
    const month = store.getState().calendar.month;

    renderPage(store);

    await waitFor(() => expect(byCy('calendar-grid')).toBeTruthy());
    expect(getCurrentPosition).toHaveBeenCalledTimes(1);
    expect(getCurrentPosition).toHaveBeenCalledWith(expect.any(Function), expect.any(Function), {
      timeout: 10000,
      maximumAge: 300000,
    });
    expect(store.getState().calendar.coords).toEqual({ lat: 24.5202, lon: 46.6742 });
    expect(calendarParams(getSpy)).toEqual([{ month, lat: 24.5202, lon: 46.6742, radius: 50000 }]);
  });

  it('shows the location loading state while geolocation is pending and does not fetch the calendar', async () => {
    const store = makeStore();
    let resolvePosition: GeolocationSuccess | undefined;
    const getCurrentPosition = installGeolocation(success => {
      resolvePosition = success;
    });
    const { postSpy, getSpy } = setupApi(params => makeView(String(params.month)));
    const month = store.getState().calendar.month;

    renderPage(store);

    expect(byCy('calendar-location-loading')).toBeTruthy();
    expect(byCy('calendar-location-loading').getAttribute('role')).toBe('status');
    expect(byCy('calendar-location-loading').textContent).toBe(translate('mfgCalendar.location.locating'));
    expect(byCy('calendar-title')).toBeTruthy();
    expect(byCy('calendar-prev').getAttribute('aria-label')).toBe(translate('mfgCalendar.previousMonth'));
    expect(document.querySelector('[data-cy="calendar-filters"]')).toBeNull();
    expect(document.querySelector('[data-cy="calendar-grid"]')).toBeNull();
    expect(getCurrentPosition).toHaveBeenCalledTimes(1);
    expect(calendarParams(getSpy)).toHaveLength(0);
    expect(postSpy).not.toHaveBeenCalled();

    act(() => {
      resolvePosition?.({ coords: { latitude: 24.5, longitude: 46.55 } });
    });

    await waitFor(() => expect(byCy('calendar-grid')).toBeTruthy());
    expect(calendarParams(getSpy)).toEqual([{ month, lat: 24.5, lon: 46.55, radius: 50000 }]);
    expect(document.querySelector('[data-cy="calendar-location-loading"]')).toBeNull();
    expect(byCy('calendar-filters')).toBeTruthy();
  });

  it('shows the location-needed state when geolocation is denied and fetches nothing', async () => {
    const store = makeStore();
    const getCurrentPosition = installGeolocation((_success, error) => error?.(new Error('denied')));
    const { postSpy, getSpy } = setupApi(params => makeView(String(params.month)));

    renderPage(store);

    await waitFor(() => expect(byCy('calendar-location-needed')).toBeTruthy());
    const needed = byCy('calendar-location-needed');
    expect(needed.getAttribute('role')).toBeNull();
    const liveRegion = needed.querySelector('[role="status"]') as HTMLElement;
    expect(liveRegion).toBeTruthy();
    expect(liveRegion.textContent).toContain(translate('mfgCalendar.location.needed'));
    expect(liveRegion.textContent).toContain(translate('mfgCalendar.location.hint'));
    expect(liveRegion.contains(byCy('calendar-location-retry'))).toBe(false);
    expect(byCy('calendar-location-retry').textContent).toBe(translate('mfgCalendar.location.retry'));
    expect(byCy('calendar-title')).toBeTruthy();
    expect(getCurrentPosition).toHaveBeenCalledTimes(1);
    expect(calendarParams(getSpy)).toHaveLength(0);
    expect(postSpy).not.toHaveBeenCalled();
    expect(document.querySelector('[data-cy="calendar-filters"]')).toBeNull();
    expect(document.querySelector('[data-cy="calendar-grid"]')).toBeNull();
    expect(store.getState().calendar.coords).toBeNull();
  });

  it('shows the location-needed state when geolocation is unavailable', async () => {
    const store = makeStore();
    removeGeolocation();
    const { postSpy, getSpy } = setupApi(params => makeView(String(params.month)));

    renderPage(store);

    await waitFor(() => expect(byCy('calendar-location-needed')).toBeTruthy());
    expect(calendarParams(getSpy)).toHaveLength(0);
    expect(postSpy).not.toHaveBeenCalled();
    expect(document.querySelector('[data-cy="calendar-filters"]')).toBeNull();
    expect(document.querySelector('[data-cy="calendar-grid"]')).toBeNull();
  });

  it('retries geolocation from the location-needed state and fetches once granted', async () => {
    const store = makeStore();
    let attempt = 0;
    const getCurrentPosition = installGeolocation((success, error) => {
      attempt += 1;
      if (attempt === 1) {
        error?.(new Error('denied'));
        return;
      }
      success({ coords: { latitude: 24.5, longitude: 46.55 } });
    });
    const { getSpy } = setupApi(params => makeView(String(params.month)));
    const month = store.getState().calendar.month;

    renderPage(store);

    await waitFor(() => expect(byCy('calendar-location-needed')).toBeTruthy());
    expect(calendarParams(getSpy)).toHaveLength(0);

    fireEvent.click(byCy('calendar-location-retry'));

    await waitFor(() => expect(byCy('calendar-grid')).toBeTruthy());
    expect(getCurrentPosition).toHaveBeenCalledTimes(2);
    expect(calendarParams(getSpy)).toEqual([{ month, lat: 24.5, lon: 46.55, radius: 50000 }]);
    expect(document.querySelector('[data-cy="calendar-location-needed"]')).toBeNull();
    expect(store.getState().calendar.coords).toEqual({ lat: 24.5, lon: 46.55 });
  });

  it('ignores a stale geolocation response from an earlier attempt after retry', async () => {
    const store = makeStore();
    const calls: GeolocationSuccess[] = [];
    const errors: GeolocationError[] = [];
    const getCurrentPosition = installGeolocation((success, error) => {
      calls.push(success);
      if (error) {
        errors.push(error);
      }
    });
    const { getSpy } = setupApi(params => makeView(String(params.month)));
    const month = store.getState().calendar.month;

    renderPage(store);

    expect(byCy('calendar-location-loading')).toBeTruthy();
    expect(calls).toHaveLength(1);
    expect(calendarParams(getSpy)).toHaveLength(0);

    act(() => {
      errors[0]?.(new Error('denied'));
    });
    await waitFor(() => expect(byCy('calendar-location-needed')).toBeTruthy());

    fireEvent.click(byCy('calendar-location-retry'));
    expect(calls).toHaveLength(2);
    expect(byCy('calendar-location-loading')).toBeTruthy();
    expect(calendarParams(getSpy)).toHaveLength(0);

    act(() => {
      calls[0]?.({ coords: { latitude: 24.1, longitude: 46.1 } });
    });
    expect(calendarParams(getSpy)).toHaveLength(0);
    expect(store.getState().calendar.coords).toBeNull();
    expect(byCy('calendar-location-loading')).toBeTruthy();

    act(() => {
      calls[1]?.({ coords: { latitude: 24.5, longitude: 46.55 } });
    });

    await waitFor(() => expect(byCy('calendar-grid')).toBeTruthy());
    expect(getCurrentPosition).toHaveBeenCalledTimes(2);
    expect(calendarParams(getSpy)).toEqual([{ month, lat: 24.5, lon: 46.55, radius: 50000 }]);
    expect(store.getState().calendar.coords).toEqual({ lat: 24.5, lon: 46.55 });
    expect(document.querySelector('[data-cy="calendar-location-needed"]')).toBeNull();
  });

  it('shows the location-needed state when getCurrentPosition throws synchronously', async () => {
    const store = makeStore();
    const getCurrentPosition = installGeolocation(() => {
      throw new Error('geolocation failed');
    });
    const { postSpy, getSpy } = setupApi(params => makeView(String(params.month)));

    renderPage(store);

    await waitFor(() => expect(byCy('calendar-location-needed')).toBeTruthy());
    expect(getCurrentPosition).toHaveBeenCalledTimes(1);
    expect(byCy('calendar-location-retry')).toBeTruthy();
    expect(calendarParams(getSpy)).toHaveLength(0);
    expect(postSpy).not.toHaveBeenCalled();
    expect(document.querySelector('[data-cy="calendar-filters"]')).toBeNull();
    expect(document.querySelector('[data-cy="calendar-grid"]')).toBeNull();
    expect(store.getState().calendar.coords).toBeNull();
  });

  it('ignores a late geolocation response after unmount', () => {
    const store = makeStore();
    let resolvePosition: GeolocationSuccess | undefined;
    installGeolocation(success => {
      resolvePosition = success;
    });
    const { postSpy, getSpy } = setupApi(params => makeView(String(params.month)));

    const { unmount } = renderPage(store);
    unmount();
    act(() => {
      resolvePosition?.({ coords: { latitude: 24.5, longitude: 46.5 } });
    });

    expect(calendarParams(getSpy)).toHaveLength(0);
    expect(postSpy).not.toHaveBeenCalled();
    expect(store.getState().calendar.coords).toBeNull();
  });

  it('renders the radius slider with 1-50 km bounds, 50 km default, step 1, scale labels and progress style', async () => {
    const store = makeStore();
    setupApi(params => makeView(String(params.month)));

    renderPage(store);
    await waitFor(() => expect(byCy('calendar-grid')).toBeTruthy());

    const slider = byCy('calendar-radius') as HTMLInputElement;
    expect(slider.getAttribute('type')).toBe('range');
    expect(slider.id).toBe('mfg-calendar-radius');
    expect(slider.className).toContain('form-range');
    expect(slider.className).toContain('calendar-filters__radius-slider');
    expect(slider.min).toBe('1');
    expect(slider.max).toBe('50');
    expect(slider.step).toBe('1');
    expect(slider.value).toBe('50');
    expect(slider.getAttribute('aria-valuetext')).toBe(translate('mfgCalendar.filters.radiusKm', { km: 50 }));
    expect(byCy('calendar-radius-value').textContent).toBe(translate('mfgCalendar.filters.radiusKm', { km: 50 }));
    expect(byCy('calendar-radius-value').getAttribute('for')).toBe('mfg-calendar-radius');
    const filters = byCy('calendar-filters');
    expect(filters.textContent).toContain(translate('mfgCalendar.filters.radiusLabel'));
    expect(filters.textContent).toContain(translate('mfgCalendar.filters.radiusKm', { km: 1 }));
    expect(filters.textContent).toContain(translate('mfgCalendar.filters.radiusKm', { km: 50 }));
    expect(document.querySelector('[data-cy="city-option-mecca"]')).toBeNull();
    expect(document.querySelector('[data-cy="location-picker"]')).toBeNull();
    expect(slider.getAttribute('style')).toContain('--calendar-radius-progress');
    expect(slider.getAttribute('style')).toContain('100%');

    fireEvent.change(slider, { target: { value: '25' } });

    await waitFor(() => expect(store.getState().calendar.radiusKm).toBe(25));
    expect(slider.value).toBe('25');
    expect(byCy('calendar-radius-value').textContent).toBe(translate('mfgCalendar.filters.radiusKm', { km: 25 }));
    expect(slider.getAttribute('style')).toContain('--calendar-radius-progress');
    expect(slider.getAttribute('style')).not.toContain('100%');
  });

  it('reloads with the 50 km default and when the radius slider changes', async () => {
    const store = makeStore();
    const { getSpy } = setupApi(params => makeView(String(params.month)));
    const month = store.getState().calendar.month;

    renderPage(store);

    await waitFor(() => expect(byCy('calendar-grid')).toBeTruthy());
    expect(calendarParams(getSpy)).toEqual([{ month, lat: 24.7136, lon: 46.6753, radius: 50000 }]);
    expect((byCy('calendar-radius') as HTMLInputElement).value).toBe('50');
    expect(byCy('calendar-radius-value').textContent).toBe(translate('mfgCalendar.filters.radiusKm', { km: 50 }));

    fireEvent.change(byCy('calendar-radius'), { target: { value: '20' } });

    await waitFor(() => expect(store.getState().calendar.radiusKm).toBe(20));
    await waitFor(() => expect(calendarParams(getSpy)).toContainEqual({ month, lat: 24.7136, lon: 46.6753, radius: 20000 }));
    expect(byCy('calendar-radius-value').textContent).toBe(translate('mfgCalendar.filters.radiusKm', { km: 20 }));
    expect(calendarReloads(getSpy)).toBeGreaterThanOrEqual(2);

    fireEvent.change(byCy('calendar-radius'), { target: { value: '1' } });

    await waitFor(() => expect(store.getState().calendar.radiusKm).toBe(1));
    await waitFor(() => expect(calendarParams(getSpy)).toContainEqual({ month, lat: 24.7136, lon: 46.6753, radius: 1000 }));
    expect(byCy('calendar-radius-value').textContent).toBe(translate('mfgCalendar.filters.radiusKm', { km: 1 }));
    expect(calendarReloads(getSpy)).toBeGreaterThanOrEqual(3);
  });

  it('validates and creates an occasion, then reloads the calendar', async () => {
    const store = makeStore();
    let calendarReads = 0;
    const { postSpy, getSpy } = setupApi(params => {
      calendarReads += 1;
      const base = makeView(String(params.month));
      if (calendarReads === 1) {
        return base;
      }
      return { ...base, occasions: [...base.occasions, makeOccasion({ id: 12, title: 'Eid', date: '2027-02-20', budgetAmount: 500 })] };
    });

    renderPage(store);
    await waitFor(() => expect(byCy('calendar-grid')).toBeTruthy());

    fireEvent.click(byCy('occasion-add'));
    expect(byCy('occasion-form')).toBeTruthy();

    // Blank title.
    fireEvent.click(byCy('occasion-save'));
    await waitFor(() => expect(byCy('occasion-form-error')).toBeTruthy());
    expect(byCy('occasion-form-error').textContent).toBe(translate('mfgCalendar.occasions.form.titleRequired'));

    // Title too long.
    fireEvent.change(byCy('occasion-title-input'), { target: { value: 'x'.repeat(161) } });
    fireEvent.change(byCy('occasion-date-input'), { target: { value: '2027-02-20' } });
    fireEvent.click(byCy('occasion-save'));
    await waitFor(() => expect(byCy('occasion-form-error').textContent).toBe(translate('mfgCalendar.occasions.form.titleTooLong')));

    // Invalid date.
    fireEvent.change(byCy('occasion-title-input'), { target: { value: 'Eid' } });
    fireEvent.change(byCy('occasion-date-input'), { target: { value: '2027-02-30' } });
    fireEvent.click(byCy('occasion-save'));
    await waitFor(() => expect(byCy('occasion-form-error').textContent).toBe(translate('mfgCalendar.occasions.form.dateInvalid')));

    // Negative budget.
    fireEvent.change(byCy('occasion-date-input'), { target: { value: '2027-02-20' } });
    fireEvent.change(byCy('occasion-budget-input'), { target: { value: '-5' } });
    fireEvent.click(byCy('occasion-save'));
    await waitFor(() => expect(byCy('occasion-form-error').textContent).toBe(translate('mfgCalendar.occasions.form.budgetInvalid')));
    expect(postSpy).not.toHaveBeenCalledWith(`${API_BASE}/me/occasions`, expect.anything());

    // Valid submit.
    fireEvent.change(byCy('occasion-title-input'), { target: { value: '  Eid  ' } });
    fireEvent.change(byCy('occasion-budget-input'), { target: { value: '500' } });
    fireEvent.change(byCy('occasion-city-select'), { target: { value: 'Riyadh' } });
    fireEvent.click(byCy('occasion-save'));

    await waitFor(() =>
      expect(postSpy).toHaveBeenCalledWith(`${API_BASE}/me/occasions`, {
        title: 'Eid',
        date: '2027-02-20',
        city: 'Riyadh',
        budgetAmount: 500,
      }),
    );
    await waitFor(() => expect(document.querySelector('[data-cy="occasion-form"]')).toBeNull());
    await waitFor(() => expect(calendarReloads(getSpy)).toBe(2));
    expect(byCy('calendar-day-2027-02-20').textContent).toContain('Eid');
  });

  it('edits an existing occasion and reloads the calendar', async () => {
    const store = makeStore();
    let calendarReads = 0;
    const { putSpy, getSpy } = setupApi(params => {
      calendarReads += 1;
      const base = makeView(String(params.month));
      if (calendarReads === 1) {
        return base;
      }
      return { ...base, occasions: [makeOccasion({ title: 'Big Birthday', date: '2027-02-13', budgetAmount: 500 })] };
    });

    renderPage(store);
    await waitFor(() => expect(byCy('calendar-grid')).toBeTruthy());

    fireEvent.click(byCy('occasion-edit-11'));

    expect((byCy('occasion-title-input') as HTMLInputElement).value).toBe('Birthday');
    expect((byCy('occasion-date-input') as HTMLInputElement).value).toBe('2027-02-12');
    expect((byCy('occasion-city-select') as HTMLSelectElement).value).toBe('Riyadh');
    expect((byCy('occasion-budget-input') as HTMLInputElement).value).toBe('300');
    expect(byCy('occasion-save').textContent).toBe(translate('mfgCalendar.occasions.form.save'));
    expect(byCy('occasion-cancel').textContent).toBe(translate('mfgCalendar.occasions.form.cancel'));

    fireEvent.change(byCy('occasion-title-input'), { target: { value: 'Big Birthday' } });
    fireEvent.change(byCy('occasion-date-input'), { target: { value: '2027-02-13' } });
    fireEvent.change(byCy('occasion-budget-input'), { target: { value: '500' } });
    fireEvent.click(byCy('occasion-save'));

    await waitFor(() =>
      expect(putSpy).toHaveBeenCalledWith(`${API_BASE}/me/occasions/11`, {
        title: 'Big Birthday',
        date: '2027-02-13',
        city: 'Riyadh',
        budgetAmount: 500,
      }),
    );
    await waitFor(() => expect(document.querySelector('[data-cy="occasion-form"]')).toBeNull());
    await waitFor(() => expect(calendarReloads(getSpy)).toBe(2));
    expect(byCy('calendar-day-2027-02-13').textContent).toContain('Big Birthday');
    expect(byCy('calendar-day-2027-02-13').textContent).toContain('500');
  });

  it('cancels an occasion form without saving and confirms before deleting', async () => {
    const store = makeStore();
    let calendarReads = 0;
    const { deleteSpy, getSpy } = setupApi(params => {
      calendarReads += 1;
      const base = makeView(String(params.month));
      return calendarReads === 1 ? base : { ...base, occasions: [] };
    });
    const confirmSpy = vi.fn().mockReturnValueOnce(false).mockReturnValueOnce(true);
    vi.stubGlobal('confirm', confirmSpy);

    renderPage(store);
    await waitFor(() => expect(byCy('calendar-grid')).toBeTruthy());

    fireEvent.click(byCy('occasion-add'));
    expect(byCy('occasion-form')).toBeTruthy();
    fireEvent.change(byCy('occasion-title-input'), { target: { value: 'Draft' } });
    fireEvent.click(byCy('occasion-cancel'));
    expect(document.querySelector('[data-cy="occasion-form"]')).toBeNull();
    expect(deleteSpy).not.toHaveBeenCalled();

    fireEvent.click(byCy('occasion-delete-11'));
    expect(confirmSpy).toHaveBeenCalledWith(translate('mfgCalendar.occasions.confirmDelete', { title: 'Birthday' }));
    expect(deleteSpy).not.toHaveBeenCalled();
    expect(byCy('calendar-day-2027-02-12').textContent).toContain('Birthday');

    fireEvent.click(byCy('occasion-delete-11'));
    await waitFor(() => expect(deleteSpy).toHaveBeenCalledWith(`${API_BASE}/me/occasions/11`));
    await waitFor(() => expect(calendarReloads(getSpy)).toBe(2));
    await waitFor(() => expect(byCy('calendar-day-2027-02-12').textContent).not.toContain('Birthday'));
    expect(confirmSpy).toHaveBeenCalledTimes(2);
  });

  it('shows a page-level occasion error and keeps the form open when saving fails', async () => {
    const store = makeStore();
    const { postSpy } = setupApi(params => makeView(String(params.month)));
    postSpy.mockImplementation(async (url: string) => {
      await Promise.resolve();
      if (url === `${API_BASE}/identity/anonymous`) {
        return { data: { userKey: 'anon:existing' } } as never;
      }
      if (url === `${API_BASE}/me/occasions`) {
        throw new Error('Request failed with status code 400');
      }
      throw new Error(`unexpected POST ${url}`);
    });

    renderPage(store);
    await waitFor(() => expect(byCy('calendar-grid')).toBeTruthy());

    fireEvent.click(byCy('occasion-add'));
    fireEvent.change(byCy('occasion-title-input'), { target: { value: 'Eid' } });
    fireEvent.change(byCy('occasion-date-input'), { target: { value: '2027-02-20' } });
    fireEvent.click(byCy('occasion-save'));

    await waitFor(() => expect(byCy('occasion-error')).toBeTruthy());
    expect(byCy('occasion-error').getAttribute('role')).toBe('alert');
    expect(byCy('occasion-error').textContent).toContain(translate('mfgCalendar.occasions.saveFailed'));
    expect(byCy('occasion-error').textContent).not.toContain('Request failed');
    expect(byCy('occasion-error').textContent).not.toContain('400');
    expect(byCy('occasion-form')).toBeTruthy();
    expect(byCy('calendar-grid')).toBeTruthy();
  });

  it('shows only the translated occasion failure message under ar-ly', async () => {
    const store = makeStore();
    store.dispatch(updateLocale('ar-ly'));
    const { postSpy } = setupApi(params => makeView(String(params.month)));
    postSpy.mockImplementation(async (url: string) => {
      await Promise.resolve();
      if (url === `${API_BASE}/identity/anonymous`) {
        return { data: { userKey: 'anon:existing' } } as never;
      }
      if (url === `${API_BASE}/me/occasions`) {
        throw new Error('Request failed with status code 404');
      }
      throw new Error(`unexpected POST ${url}`);
    });

    renderPage(store);
    await waitFor(() => expect(byCy('calendar-grid')).toBeTruthy());

    fireEvent.click(byCy('occasion-add'));
    fireEvent.change(byCy('occasion-title-input'), { target: { value: 'Eid' } });
    fireEvent.change(byCy('occasion-date-input'), { target: { value: '2027-02-20' } });
    fireEvent.click(byCy('occasion-save'));

    await waitFor(() => expect(byCy('occasion-error')).toBeTruthy());
    const errorText = byCy('occasion-error').textContent ?? '';
    expect(errorText).toContain(translate('mfgCalendar.occasions.saveFailed'));
    expect(errorText).not.toContain('Request failed');
    expect(errorText).not.toContain('404');
    expect(errorText).not.toContain('mfgCalendar.');
    expect(errorText).not.toContain('Could not save your occasion change');
    expect(byCy('occasion-form')).toBeTruthy();
  });

  it('shows the translated error with a retry button that reloads the calendar', async () => {
    const store = makeStore();
    let fail = true;
    vi.spyOn(axios, 'post').mockResolvedValue({ data: { userKey: 'anon:existing' } } as never);
    const getSpy = vi.spyOn(axios, 'get').mockImplementation(async (url: string, config?: { params?: Record<string, unknown> }) => {
      await Promise.resolve();
      if (url === `${API_BASE}/me/calendar`) {
        if (fail) {
          fail = false;
          throw new Error('network down');
        }
        return { data: makeView(monthParam(config?.params) || currentMonthKey()) } as never;
      }
      throw new Error(`unexpected GET ${url}`);
    });

    renderPage(store);

    await waitFor(() => expect(byCy('calendar-error')).toBeTruthy());
    expect(byCy('calendar-error').getAttribute('role')).toBe('alert');
    expect(byCy('calendar-error').textContent).toContain(translate('mfgCalendar.error'));
    expect(byCy('calendar-retry').textContent).toBe(translate('mfgCalendar.retry'));
    expect(document.querySelector('[data-cy="calendar-grid"]')).toBeNull();
    expect(calendarParams(getSpy)).toHaveLength(1);

    fireEvent.click(byCy('calendar-retry'));

    await waitFor(() => expect(byCy('calendar-grid')).toBeTruthy());
    expect(document.querySelector('[data-cy="calendar-error"]')).toBeNull();
    expect(calendarParams(getSpy)).toHaveLength(2);
  });

  it('renders the empty states and hides absent season, offer and occasion entries', async () => {
    const store = makeStore();
    setupApi(params => makeView(String(params.month), { seasons: [], offers: [], occasions: [] }));

    renderPage(store);
    await waitFor(() => expect(byCy('calendar-grid')).toBeTruthy());

    expect(byCy('seasons-empty').textContent).toBe(translate('mfgCalendar.seasons.empty'));
    expect(byCy('offers-empty').textContent).toBe(translate('mfgCalendar.offers.empty'));
    expect(byCy('occasions-empty').textContent).toBe(translate('mfgCalendar.occasions.empty'));
    expect(byCy('occasion-add')).toBeTruthy();
    expect(document.querySelector('[data-cy^="season-"]')).toBeNull();
    expect(document.querySelector('[data-cy^="day-offer-"]')).toBeNull();
    expect(document.querySelector('[data-cy^="day-occasion-"]')).toBeNull();
  });

  it('renders translated arabic labels under ar-ly with no untranslated keys or english chrome', async () => {
    const store = makeStore();
    store.dispatch(updateLocale('ar-ly'));
    const month = store.getState().calendar.month;
    setupApi(params => makeView(String(params.month)));

    const { container } = renderPage(store);

    await waitFor(() => expect(byCy('calendar-grid')).toBeTruthy());
    const arabicMonthTitle = dayjs(`${month}-01`).locale('ar-ly').format('MMMM YYYY');
    const englishMonthTitle = dayjs(`${month}-01`).locale('en').format('MMMM YYYY');

    expect(byCy('calendar-month-title').textContent).toBe(arabicMonthTitle);
    expect(arabicMonthTitle).not.toBe(englishMonthTitle);
    expect(byCy('calendar-title').textContent).toContain(translate('mfgCalendar.title'));
    expect(byCy('calendar-prev').getAttribute('aria-label')).toBe(translate('mfgCalendar.previousMonth'));
    expect(byCy('calendar-next').getAttribute('aria-label')).toBe(translate('mfgCalendar.nextMonth'));
    expect(byCy('calendar-today').getAttribute('aria-label')).toBe(translate('mfgCalendar.today'));
    expect(byCy('calendar-grid').textContent).toContain(translate('mfgCalendar.weekdays.sun'));
    expect(byCy('day-season-2027-02-05-ramadan').textContent).toBe('رمضان');
    expect(byCy('calendar-day-2027-02-10').textContent).toContain('عرض القهوة');
    const badge = byCy('calendar-day-2027-02-10').querySelector('[data-cy="timing-badge"]') as HTMLElement;
    expect(badge.textContent).toContain(translate('mfgCalendar.timing.answer.buyNow'));
    expect(byCy('occasion-add').textContent).toBe(translate('mfgCalendar.occasions.add'));

    const text = container.textContent ?? '';
    expect(text).not.toContain('mfgCalendar.');
    expect(text).not.toContain('mfgBrowse.');
    expect(text).not.toContain('Offer calendar');
    expect(text).not.toContain('Previous month');
    expect(text).not.toContain('Ramadan');
    expect(text).not.toContain('Coffee deal');
  });
});
