import axios from 'axios';
import dayjs from 'dayjs';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { fetchOfferTiming } from '../browse/api/browse-api';
import type { TimingAnswerView } from '../browse/api/types';
import { API_BASE, createOccasion, deleteOccasion, fetchCalendar, updateOccasion } from './api/calendar-api';
import type { CalendarMonthView, OccasionRequest, OccasionView } from './api/types';
import {
  CALENDAR_DEFAULT_RADIUS_KM,
  CALENDAR_MAX_RADIUS_KM,
  CALENDAR_MIN_RADIUS_KM,
  buildMonthGrid,
  clampCalendarRadiusKm,
  currentMonthKey,
  formatMonthKey,
  monthIsoRange,
} from './calendar-utils';

const makeMonthView = (): CalendarMonthView => ({
  month: '2027-02',
  seasons: [],
  offers: [],
  occasions: [{ id: 5, title: 'Eid', date: '2027-02-20', city: 'Riyadh', budgetAmount: 500 }],
});

afterEach(() => {
  vi.restoreAllMocks();
});

describe('calendar API client', () => {
  it('exposes the gateway-relative API base', () => {
    expect(API_BASE).toBe('/services/mfg/api');
  });

  it('fetchCalendar requests the month with lat, lon and radius in metres', async () => {
    const view = makeMonthView();
    const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: view } as never);

    const result = await fetchCalendar('2027-02', 24.7136, 46.6753, 50000);

    expect(getSpy).toHaveBeenCalledWith('/services/mfg/api/me/calendar', {
      params: { month: '2027-02', lat: 24.7136, lon: 46.6753, radius: 50000 },
    });
    expect(result).toEqual(view);
  });

  it('createOccasion posts the request body to /me/occasions', async () => {
    const created: OccasionView = { id: 5, title: 'Eid', date: '2027-02-20', city: 'Riyadh', budgetAmount: 500 };
    const postSpy = vi.spyOn(axios, 'post').mockResolvedValue({ data: created } as never);
    const request: OccasionRequest = { title: 'Eid', date: '2027-02-20', city: 'Riyadh', budgetAmount: 500 };

    const result = await createOccasion(request);

    expect(postSpy).toHaveBeenCalledWith('/services/mfg/api/me/occasions', request);
    expect(result).toEqual(created);
  });

  it('updateOccasion puts the request body to /me/occasions/{id}', async () => {
    const updated: OccasionView = { id: 5, title: 'Eid Al Fitr', date: '2027-02-21', city: 'Riyadh', budgetAmount: 750 };
    const putSpy = vi.spyOn(axios, 'put').mockResolvedValue({ data: updated } as never);
    const request: OccasionRequest = { title: 'Eid Al Fitr', date: '2027-02-21', city: 'Riyadh', budgetAmount: 750 };

    const result = await updateOccasion(5, request);

    expect(putSpy).toHaveBeenCalledWith('/services/mfg/api/me/occasions/5', request);
    expect(result).toEqual(updated);
  });

  it('deleteOccasion deletes /me/occasions/{id}', async () => {
    const deleteSpy = vi.spyOn(axios, 'delete').mockResolvedValue({ data: undefined } as never);

    await deleteOccasion(5);

    expect(deleteSpy).toHaveBeenCalledWith('/services/mfg/api/me/occasions/5');
  });
});

describe('offer timing API client', () => {
  it('fetchOfferTiming gets /public/offers/{id}/timing', async () => {
    const timing: TimingAnswerView = {
      offerId: 7,
      answer: 'WAIT_UNTIL',
      waitUntil: '2027-02-05',
      reasonCode: 'SALE_SEASON_UPCOMING',
      seasonKey: 'ramadan',
      seasonNameEn: 'Ramadan',
      seasonNameAr: 'رمضان',
      confidence: 'MEDIUM',
      evaluatedOn: '2027-01-20',
    };
    const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: timing } as never);

    const result = await fetchOfferTiming(7);

    expect(getSpy).toHaveBeenCalledWith('/services/mfg/api/public/offers/7/timing');
    expect(result).toEqual(timing);
  });
});

describe('calendar grid helpers', () => {
  it('exposes the calendar radius constants', () => {
    expect(CALENDAR_DEFAULT_RADIUS_KM).toBe(50);
    expect(CALENDAR_MIN_RADIUS_KM).toBe(1);
    expect(CALENDAR_MAX_RADIUS_KM).toBe(50);
  });

  it('formatMonthKey formats a dayjs date as YYYY-MM', () => {
    expect(formatMonthKey(dayjs('2027-02-15'))).toBe('2027-02');
  });

  it('currentMonthKey resolves the current month in Asia/Riyadh', () => {
    expect(currentMonthKey(new Date('2026-12-31T20:59:00Z'))).toBe('2026-12');
    expect(currentMonthKey(new Date('2026-12-31T21:00:00Z'))).toBe('2027-01');
    expect(currentMonthKey()).toMatch(/^\d{4}-\d{2}$/);
  });

  it('monthIsoRange returns the first and last ISO dates of the month', () => {
    expect(monthIsoRange('2027-02')).toEqual({ from: '2027-02-01', to: '2027-02-28' });
    expect(monthIsoRange('2028-02')).toEqual({ from: '2028-02-01', to: '2028-02-29' });
    expect(monthIsoRange('2026-12')).toEqual({ from: '2026-12-01', to: '2026-12-31' });
  });

  it('clampCalendarRadiusKm keeps radii within 1-50 km', () => {
    expect(clampCalendarRadiusKm(25)).toBe(25);
    expect(clampCalendarRadiusKm(0)).toBe(1);
    expect(clampCalendarRadiusKm(75)).toBe(50);
    expect(clampCalendarRadiusKm(Number.NaN)).toBe(50);
  });

  it('buildMonthGrid returns six Sunday-first weeks with out-of-month days flagged', () => {
    const grid = buildMonthGrid('2027-02');

    expect(grid).toHaveLength(6);
    expect(grid.every(week => week.length === 7)).toBe(true);
    expect(grid.every(week => new Date(`${week[0].date}T00:00:00Z`).getUTCDay() === 0)).toBe(true);

    expect(grid[0][0]).toEqual({ date: '2027-01-31', dayOfMonth: 31, inMonth: false });
    expect(grid[0][1]).toEqual({ date: '2027-02-01', dayOfMonth: 1, inMonth: true });

    const days = grid.flat();
    const februaryDays = days.filter(day => day.inMonth);
    expect(februaryDays).toHaveLength(28);
    expect(februaryDays[0].date).toBe('2027-02-01');
    expect(februaryDays[februaryDays.length - 1].date).toBe('2027-02-28');
    expect(days.find(day => day.date === '2027-03-01')).toEqual({ date: '2027-03-01', dayOfMonth: 1, inMonth: false });
    expect(days[days.length - 1].inMonth).toBe(false);
  });

  it('buildMonthGrid starts the first week on the 1st when the month begins on Sunday', () => {
    const grid = buildMonthGrid('2027-08');

    expect(grid).toHaveLength(6);
    expect(grid[0][0]).toEqual({ date: '2027-08-01', dayOfMonth: 1, inMonth: true });
    expect(grid[0][6]).toEqual({ date: '2027-08-07', dayOfMonth: 7, inMonth: true });
    const days = grid.flat();
    expect(days.filter(day => day.inMonth)).toHaveLength(31);
    expect(days.find(day => day.date === '2027-09-01')).toEqual({ date: '2027-09-01', dayOfMonth: 1, inMonth: false });
  });
});
