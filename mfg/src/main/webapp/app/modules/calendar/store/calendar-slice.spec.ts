import { configureStore } from '@reduxjs/toolkit';
import axios from 'axios';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { CITY_CENTRES } from '../../browse/location';
import { API_BASE } from '../api/calendar-api';
import type { CalendarMonthView, OccasionRequest, OccasionView } from '../api/types';
import { CALENDAR_DEFAULT_RADIUS_KM, currentMonthKey } from '../calendar-utils';
import calendarReducer, {
  loadCalendar,
  removeOccasion,
  saveOccasion,
  selectCalendar,
  selectCalendarData,
  selectCalendarError,
  selectCalendarLoading,
  setCity,
  setMonth,
  setRadiusKm,
} from './calendar-slice';

const makeStore = (isAuthenticated?: boolean) =>
  configureStore({
    reducer: {
      calendar: calendarReducer,
      authentication: (state: { isAuthenticated?: boolean } = { isAuthenticated }) => state,
    },
  });

type TestState = ReturnType<ReturnType<typeof makeStore>['getState']>;

const makeCalendarView = (month = '2027-02', overrides: Partial<CalendarMonthView> = {}): CalendarMonthView => ({
  month,
  seasons: [
    {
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
    },
  ],
  offers: [
    {
      id: 7,
      offerKey: 'offer-7',
      titleEn: 'Coffee',
      titleAr: 'قهوة',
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
      occurrences: [{ date: '2027-02-10', startTime: '09:00:00', endTime: '17:00:00' }],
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
    },
  ],
  occasions: [{ id: 11, title: 'Birthday', date: '2027-02-12', city: 'Riyadh', budgetAmount: 300 }],
  ...overrides,
});

const mergeResponse = { status: 'MERGED', userKey: 'user-1', merged: true };

const calendarGetParams = (month: string, city: 'RIYADH' | 'JEDDAH' = 'RIYADH', radius = 50000) => ({
  params: { month, lat: CITY_CENTRES[city].lat, lon: CITY_CENTRES[city].lon, radius },
});

afterEach(() => {
  vi.restoreAllMocks();
  localStorage.clear();
});

describe('calendar slice', () => {
  it('starts with the current Riyadh month, RIYADH, default radius and no data', () => {
    const store = makeStore(false);
    const state = store.getState().calendar;

    expect(state.month).toBe(currentMonthKey());
    expect(state.month).toMatch(/^\d{4}-\d{2}$/);
    expect(state.city).toBe('RIYADH');
    expect(state.radiusKm).toBe(CALENDAR_DEFAULT_RADIUS_KM);
    expect(state.data).toBeNull();
    expect(state.loading).toBe(false);
    expect(state.error).toBeNull();
    expect(state.savingOccasion).toBe(false);
    expect(state.occasionError).toBeNull();
    expect(selectCalendar(store.getState() as TestState)).toEqual(state);
    expect(selectCalendarData(store.getState() as TestState)).toBeNull();
    expect(selectCalendarLoading(store.getState() as TestState)).toBe(false);
    expect(selectCalendarError(store.getState() as TestState)).toBeNull();
  });

  it('loadCalendar issues an anonymous identity then fetches the default month, city and radius', async () => {
    const view = makeCalendarView();
    const store = makeStore(false);
    const month = store.getState().calendar.month;
    const postSpy = vi.spyOn(axios, 'post').mockResolvedValue({ data: { userKey: 'anon:existing' } } as never);
    const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: view } as never);

    await store.dispatch(loadCalendar());

    expect(postSpy).toHaveBeenCalledTimes(1);
    expect(postSpy).toHaveBeenCalledWith(`${API_BASE}/identity/anonymous`);
    expect(postSpy).not.toHaveBeenCalledWith(`${API_BASE}/identity/merge`, {});
    expect(getSpy).toHaveBeenCalledWith(`${API_BASE}/me/calendar`, calendarGetParams(month));
    expect(postSpy.mock.invocationCallOrder[0]).toBeLessThan(getSpy.mock.invocationCallOrder[0]);
    const state = store.getState().calendar;
    expect(state.loading).toBe(false);
    expect(state.error).toBeNull();
    expect(state.data).toEqual(view);
    expect(selectCalendarData(store.getState() as TestState)).toEqual(view);
    expect(selectCalendarLoading(store.getState() as TestState)).toBe(false);
    expect(selectCalendarError(store.getState() as TestState)).toBeNull();
  });

  it('loadCalendar merges then fetches when authenticated', async () => {
    const view = makeCalendarView();
    const store = makeStore(true);
    const month = store.getState().calendar.month;
    const postSpy = vi.spyOn(axios, 'post').mockResolvedValue({ data: mergeResponse } as never);
    const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: view } as never);

    await store.dispatch(loadCalendar());

    expect(postSpy).toHaveBeenCalledTimes(1);
    expect(postSpy).toHaveBeenCalledWith(`${API_BASE}/identity/merge`, {});
    expect(postSpy).not.toHaveBeenCalledWith(`${API_BASE}/identity/anonymous`);
    expect(getSpy).toHaveBeenCalledWith(`${API_BASE}/me/calendar`, calendarGetParams(month));
    expect(postSpy.mock.invocationCallOrder[0]).toBeLessThan(getSpy.mock.invocationCallOrder[0]);
    expect(store.getState().calendar.data).toEqual(view);
  });

  it('setMonth, setCity and setRadiusKm update state and loadCalendar uses them', async () => {
    const view = makeCalendarView('2027-03');
    const store = makeStore(false);
    vi.spyOn(axios, 'post').mockResolvedValue({ data: { userKey: 'anon:existing' } } as never);
    const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: view } as never);

    store.dispatch(setMonth('2027-03'));
    store.dispatch(setCity('JEDDAH'));
    store.dispatch(setRadiusKm(25));

    expect(store.getState().calendar.month).toBe('2027-03');
    expect(store.getState().calendar.city).toBe('JEDDAH');
    expect(store.getState().calendar.radiusKm).toBe(25);

    await store.dispatch(loadCalendar());

    expect(getSpy).toHaveBeenCalledWith(`${API_BASE}/me/calendar`, calendarGetParams('2027-03', 'JEDDAH', 25000));
    expect(store.getState().calendar.data).toEqual(view);
  });

  it('setRadiusKm clamps the radius into the allowed range', () => {
    const store = makeStore(false);

    store.dispatch(setRadiusKm(200));
    expect(store.getState().calendar.radiusKm).toBe(50);

    store.dispatch(setRadiusKm(0));
    expect(store.getState().calendar.radiusKm).toBe(1);
  });

  it('loadCalendar records an error and clears loading on failure', async () => {
    vi.spyOn(axios, 'post').mockResolvedValue({ data: { userKey: 'anon:test' } } as never);
    vi.spyOn(axios, 'get').mockRejectedValueOnce(new Error('network down'));
    const store = makeStore(false);

    await store.dispatch(loadCalendar());

    const state = store.getState().calendar;
    expect(state.loading).toBe(false);
    expect(state.error).toBe('network down');
    expect(state.data).toBeNull();
    expect(selectCalendarError(store.getState() as TestState)).toBe('network down');
  });

  it('saveOccasion without id creates the occasion then reloads the calendar', async () => {
    const store = makeStore(true);
    const reloaded = makeCalendarView('2027-02', {
      occasions: [
        { id: 11, title: 'Birthday', date: '2027-02-12', city: 'Riyadh', budgetAmount: 300 },
        { id: 12, title: 'Eid', date: '2027-02-20', city: null, budgetAmount: null },
      ],
    });
    const request: OccasionRequest = { title: 'Eid', date: '2027-02-20', city: null, budgetAmount: null };
    const created: OccasionView = { id: 12, ...request };
    const month = store.getState().calendar.month;
    const postSpy = vi.spyOn(axios, 'post').mockResolvedValue({ data: created } as never);
    const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: reloaded } as never);

    await store.dispatch(saveOccasion({ request }));

    expect(postSpy).toHaveBeenCalledWith(`${API_BASE}/me/occasions`, request);
    expect(getSpy).toHaveBeenCalledWith(`${API_BASE}/me/calendar`, calendarGetParams(month));
    expect(postSpy.mock.invocationCallOrder[0]).toBeLessThan(getSpy.mock.invocationCallOrder[0]);
    const state = store.getState().calendar;
    expect(state.data).toEqual(reloaded);
    expect(state.savingOccasion).toBe(false);
    expect(state.occasionError).toBeNull();
  });

  it('saveOccasion with id updates the occasion then reloads the calendar', async () => {
    const store = makeStore(true);
    const request: OccasionRequest = { title: 'Big Birthday', date: '2027-02-13', city: 'Riyadh', budgetAmount: 500 };
    const updated: OccasionView = { id: 11, ...request };
    const reloaded = makeCalendarView('2027-02', { occasions: [updated] });
    const month = store.getState().calendar.month;
    const putSpy = vi.spyOn(axios, 'put').mockResolvedValue({ data: updated } as never);
    const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: reloaded } as never);

    await store.dispatch(saveOccasion({ id: 11, request }));

    expect(putSpy).toHaveBeenCalledWith(`${API_BASE}/me/occasions/11`, request);
    expect(getSpy).toHaveBeenCalledWith(`${API_BASE}/me/calendar`, calendarGetParams(month));
    expect(putSpy.mock.invocationCallOrder[0]).toBeLessThan(getSpy.mock.invocationCallOrder[0]);
    expect(store.getState().calendar.data).toEqual(reloaded);
    expect(store.getState().calendar.savingOccasion).toBe(false);
    expect(store.getState().calendar.occasionError).toBeNull();
  });

  it('saveOccasion tracks savingOccasion while pending and records occasionError on failure', async () => {
    const store = makeStore(true);
    const request: OccasionRequest = { title: 'Eid', date: '2027-02-20' };
    let rejectPost: (error: Error) => void = () => undefined;
    vi.spyOn(axios, 'post').mockImplementation(
      () =>
        new Promise((_resolve, reject) => {
          rejectPost = reject;
        }) as never,
    );

    const pending = store.dispatch(saveOccasion({ request }));
    expect(store.getState().calendar.savingOccasion).toBe(true);
    expect(store.getState().calendar.occasionError).toBeNull();

    rejectPost(new Error('save failed'));
    await pending;

    const state = store.getState().calendar;
    expect(state.savingOccasion).toBe(false);
    expect(state.occasionError).toBe('save failed');
    expect(state.error).toBeNull();
  });

  it('removeOccasion deletes the occasion then reloads the calendar', async () => {
    const store = makeStore(false);
    const reloaded = makeCalendarView('2027-02', { occasions: [] });
    const month = store.getState().calendar.month;
    const deleteSpy = vi.spyOn(axios, 'delete').mockResolvedValue({ data: undefined } as never);
    const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: reloaded } as never);

    await store.dispatch(removeOccasion(11));

    expect(deleteSpy).toHaveBeenCalledWith(`${API_BASE}/me/occasions/11`);
    expect(getSpy).toHaveBeenCalledWith(`${API_BASE}/me/calendar`, calendarGetParams(month));
    expect(deleteSpy.mock.invocationCallOrder[0]).toBeLessThan(getSpy.mock.invocationCallOrder[0]);
    const state = store.getState().calendar;
    expect(state.data).toEqual(reloaded);
    expect(state.savingOccasion).toBe(false);
    expect(state.occasionError).toBeNull();
  });

  it('removeOccasion records occasionError and clears savingOccasion on failure', async () => {
    const store = makeStore(false);
    vi.spyOn(axios, 'delete').mockRejectedValueOnce(new Error('delete failed'));

    await store.dispatch(removeOccasion(11));

    const state = store.getState().calendar;
    expect(state.savingOccasion).toBe(false);
    expect(state.occasionError).toBe('delete failed');
  });
});
