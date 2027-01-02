import React from 'react';
import { configureStore } from '@reduxjs/toolkit';
import axios from 'axios';
import { Provider } from 'react-redux';
import { TranslatorContext, translate } from 'react-jhipster';
import { MemoryRouter, Route, Routes } from 'react-router';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import localeReducer from 'app/shared/reducers/locale';

import arBrowse from '../../../../i18n/ar-ly/mfgBrowse.json';
import arWeekend from '../../../../i18n/ar-ly/mfgWeekend.json';
import enBrowse from '../../../../i18n/en/mfgBrowse.json';
import enWeekend from '../../../../i18n/en/mfgWeekend.json';
import type { WeekendPlan, WeekendPlanStop, WeekendPlansResponse } from './api/weekend-api';
import { formatMoney } from './weekend-format';
import { WEEKEND_PROFILE_STORAGE_KEY } from './weekend-profile';
import WeekendPage from './components/WeekendPage';

type GeolocationSuccess = (position: { coords: { latitude: number; longitude: number } }) => void;
type GeolocationImpl = (success: GeolocationSuccess, error?: (reason: unknown) => void, options?: PositionOptions) => void;

const installGeolocation = (impl?: GeolocationImpl) => {
  const defaultImpl: GeolocationImpl = success => success({ coords: { latitude: 24.69, longitude: 46.72 } });
  const getCurrentPosition = vi.fn(impl ?? defaultImpl);
  Object.defineProperty(navigator, 'geolocation', { value: { getCurrentPosition }, configurable: true });
  return getCurrentPosition;
};

const makeStop = (overrides: Partial<WeekendPlanStop> = {}): WeekendPlanStop => ({
  order: 1,
  category: 'DINING',
  offerId: 1,
  offerKey: 'offer-1',
  titleEn: 'Pizza night',
  titleAr: 'ليلة البيتزا',
  summaryEn: 'Family dinner',
  summaryAr: 'عشاء عائلي',
  merchantSlug: 'pizza-co',
  merchantNameEn: 'Pizza Co',
  merchantNameAr: 'بيتزا كو',
  branchAddressEn: 'Olaya St',
  branchCity: 'Riyadh',
  distanceFromUserMetres: 450,
  distanceFromPreviousStopMetres: null,
  validFrom: '2027-01-02T00:00:00Z',
  validTo: '2027-01-03T23:59:59Z',
  expiresDuringWindow: false,
  lastVerifiedAt: '2026-12-31T00:00:00Z',
  sourceUrl: 'https://example.test/offer-1',
  deepLink: null,
  estimatedCost: 80,
  estimatedSaving: 20,
  currency: 'SAR',
  eligibilityKind: 'NONE',
  eligibilityTextEn: null,
  eligibilityTextAr: null,
  stackable: false,
  stackingNote: 'One offer per stop unless stacking is explicit',
  stackingNoteCode: 'SINGLE_OFFER',
  stackedOfferKeys: [],
  ...overrides,
});

const makePlan = (overrides: Partial<WeekendPlan> = {}): WeekendPlan => ({
  planNumber: 1,
  stops: [makeStop()],
  totalEstimatedCost: 80,
  totalEstimatedSaving: 20,
  totalDistanceMetres: 2500,
  costComplete: true,
  savingComplete: true,
  withinBudget: null,
  currency: 'SAR',
  ...overrides,
});

const makeResponse = (plans: WeekendPlan[] = [makePlan()], overrides: Partial<WeekendPlansResponse> = {}): WeekendPlansResponse => ({
  generatedAt: '2027-01-02T08:00:00Z',
  windowStart: '2027-01-02T00:00:00Z',
  windowEnd: '2027-01-04T00:00:00Z',
  radiusKm: 10,
  categories: ['DINING', 'KIDS', 'CINEMA', 'SHOPPING', 'PARKS'],
  missingCategories: [],
  budget: null,
  withinBudget: null,
  familySize: null,
  kidsAgeBands: [],
  plans,
  ...overrides,
});

const renderWeekendPage = (locale = 'en') => {
  const store = configureStore({
    reducer: { locale: localeReducer },
    preloadedState: {
      locale: { ...localeReducer(undefined, { type: '@@INIT' }), currentLocale: locale },
    },
  });
  return render(
    <Provider store={store}>
      <MemoryRouter initialEntries={['/browse/weekend']}>
        <Routes>
          <Route path="/browse/weekend" element={<WeekendPage />} />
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

const weekendParams = (spy: { mock: { calls: readonly (readonly unknown[])[] } }): Record<string, unknown>[] =>
  spy.mock.calls
    .filter(call => call[0] === '/services/mfg/api/offers/weekend-plans')
    .map(call => {
      const config = call[1] as { params?: Record<string, unknown> } | undefined;
      return config?.params ?? {};
    });

const lastWeekendParams = (spy: { mock: { calls: readonly (readonly unknown[])[] } }): Record<string, unknown> | undefined => {
  const params = weekendParams(spy);
  return params[params.length - 1];
};

beforeEach(() => {
  localStorage.clear();
  installGeolocation();
  TranslatorContext.registerTranslations('en', { ...enBrowse, ...enWeekend });
  TranslatorContext.registerTranslations('ar-ly', { ...arBrowse, ...arWeekend });
  TranslatorContext.setLocale('en');
});

afterEach(() => {
  vi.restoreAllMocks();
  localStorage.clear();
  TranslatorContext.setLocale('en');
});

describe('WeekendPage', () => {
  it('defaults to 10 km, all five categories and only weekend categories, and fetches the weekend endpoint', async () => {
    const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse([makePlan()]) } as never);

    renderWeekendPage();

    await waitFor(() => expect(byCy('weekend-plan-1')).toBeTruthy());
    const slider = byCy('radius-slider') as HTMLInputElement;
    expect(slider.getAttribute('type')).toBe('range');
    expect(slider.min).toBe('1');
    expect(slider.max).toBe('50');
    expect(slider.value).toBe('10');

    for (const category of ['DINING', 'KIDS', 'CINEMA', 'SHOPPING', 'PARKS']) {
      expect((byCy(`weekend-category-${category}`) as HTMLInputElement).checked).toBe(true);
    }
    expect(document.querySelector('[data-cy="weekend-category-CAR_WASH"]')).toBeNull();
    expect(document.querySelector('[data-cy="weekend-category-GROCERY"]')).toBeNull();
    expect(screen.queryByText(/car wash/i)).toBeNull();
    expect(screen.queryByText(/grocer/i)).toBeNull();

    const params = lastWeekendParams(getSpy);
    expect(params).toEqual(
      expect.objectContaining({
        lat: 24.69,
        lon: 46.72,
        radiusKm: 10,
        categories: 'DINING,KIDS,CINEMA,SHOPPING,PARKS',
      }),
    );
    expect(params).not.toHaveProperty('windowStart');
    expect(params).not.toHaveProperty('windowEnd');
    expect(params).not.toHaveProperty('budget');
    expect(params).not.toHaveProperty('familySize');
    expect(params).not.toHaveProperty('kidsAgeBands');
  });

  it('restores family profile inputs from localStorage, saves changes and sends them in the query', async () => {
    localStorage.setItem(
      WEEKEND_PROFILE_STORAGE_KEY,
      JSON.stringify({
        familySize: 5,
        kidsAgeBands: ['AGE_4_7', 'AGE_8_12'],
        budget: 250,
        radiusKm: 25,
        categories: ['DINING', 'PARKS'],
      }),
    );
    const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse([makePlan()]) } as never);

    renderWeekendPage();

    await waitFor(() => expect(byCy('weekend-plan-1')).toBeTruthy());
    expect((byCy('weekend-family-size') as HTMLInputElement).value).toBe('5');
    expect((byCy('weekend-budget') as HTMLInputElement).value).toBe('250');
    expect((byCy('radius-slider') as HTMLInputElement).value).toBe('25');
    expect((byCy('weekend-age-AGE_4_7') as HTMLInputElement).checked).toBe(true);
    expect((byCy('weekend-age-AGE_8_12') as HTMLInputElement).checked).toBe(true);
    expect((byCy('weekend-age-AGE_0_3') as HTMLInputElement).checked).toBe(false);
    expect((byCy('weekend-category-DINING') as HTMLInputElement).checked).toBe(true);
    expect((byCy('weekend-category-PARKS') as HTMLInputElement).checked).toBe(true);
    expect((byCy('weekend-category-KIDS') as HTMLInputElement).checked).toBe(false);

    expect(lastWeekendParams(getSpy)).toEqual(
      expect.objectContaining({
        radiusKm: 25,
        categories: 'DINING,PARKS',
        budget: 250,
        familySize: 5,
        kidsAgeBands: 'AGE_4_7,AGE_8_12',
      }),
    );

    fireEvent.change(byCy('weekend-family-size'), { target: { value: '4' } });
    fireEvent.click(byCy('weekend-category-CINEMA'));
    fireEvent.click(byCy('weekend-age-AGE_0_3'));

    await waitFor(() => {
      const stored = JSON.parse(localStorage.getItem(WEEKEND_PROFILE_STORAGE_KEY) ?? '{}');
      expect(stored.familySize).toBe(4);
      expect(stored.categories).toEqual(expect.arrayContaining(['CINEMA', 'DINING', 'PARKS']));
      expect(stored.kidsAgeBands).toEqual(expect.arrayContaining(['AGE_0_3', 'AGE_4_7', 'AGE_8_12']));
    });
    await waitFor(() =>
      expect(lastWeekendParams(getSpy)).toEqual(
        expect.objectContaining({
          familySize: 4,
          kidsAgeBands: 'AGE_4_7,AGE_8_12,AGE_0_3',
        }),
      ),
    );
    expect(lastWeekendParams(getSpy)?.categories).toContain('CINEMA');
  });

  it('renders plan cards with stops, expiry, stacking, distances, costs and totals without inventing missing prices', async () => {
    const plan1 = makePlan({
      planNumber: 1,
      stops: [
        makeStop({ order: 1, expiresDuringWindow: true, stackable: false, distanceFromUserMetres: 450 }),
        makeStop({
          order: 2,
          offerId: 2,
          offerKey: 'offer-2',
          category: 'KIDS',
          titleEn: 'Kids play area',
          titleAr: 'منطقة لعب الأطفال',
          estimatedCost: null,
          estimatedSaving: null,
          distanceFromPreviousStopMetres: 1200,
          validFrom: null,
          validTo: null,
          expiresDuringWindow: false,
          stackable: true,
          stackingNote: null,
          stackedOfferKeys: ['offer-1', 'offer-3'],
          sourceUrl: 'https://example.test/offer-2',
        }),
      ],
      totalEstimatedCost: 80,
      totalEstimatedSaving: 20,
      totalDistanceMetres: 2500,
      costComplete: false,
      savingComplete: true,
      withinBudget: false,
    });
    const plan2 = makePlan({
      planNumber: 2,
      stops: [makeStop({ order: 1, offerId: 3, offerKey: 'offer-3', category: 'CINEMA', titleEn: 'Movie night' })],
      totalEstimatedCost: null,
      totalEstimatedSaving: null,
      totalDistanceMetres: 800,
      costComplete: false,
      savingComplete: false,
      withinBudget: null,
      currency: null,
    });
    vi.spyOn(axios, 'get').mockResolvedValue({
      data: makeResponse([plan1, plan2], { missingCategories: ['PARKS'] }),
    } as never);

    renderWeekendPage();

    await waitFor(() => expect(byCy('weekend-plan-1')).toBeTruthy());
    expect(byCy('weekend-plan-2')).toBeTruthy();
    expect(screen.getByText('Pizza night')).toBeTruthy();
    expect(within(byCy('weekend-stop-1-1')).getByText('Pizza Co')).toBeTruthy();
    expect(within(byCy('weekend-stop-1-1')).getByText('Dining')).toBeTruthy();

    expect(byCy('weekend-stop-expiry-1-1').textContent).toBe(translate('mfgWeekend.stop.expiresDuringWindow'));
    expect(document.querySelector('[data-cy="weekend-stop-expiry-1-2"]')).toBeNull();

    expect(byCy('weekend-stop-stacking-1-1').textContent).toBe(translate('mfgWeekend.stop.notStackable'));
    expect(byCy('weekend-stop-stacking-note-1-1').textContent).toBe('One offer per stop unless stacking is explicit');
    expect(byCy('weekend-stop-stacking-1-2').textContent).toBe(translate('mfgWeekend.stop.stacked', { count: 2 }));

    expect(byCy('weekend-stop-distance-1-1').textContent).toContain('450 m');
    expect(byCy('weekend-stop-previous-distance-1-2').textContent).toContain('1.2 km');

    const expectedCost = formatMoney(80, 'SAR', 'en') as string;
    const expectedSaving = formatMoney(20, 'SAR', 'en') as string;
    expect(byCy('weekend-stop-cost-1-1').textContent).toContain(expectedCost);
    expect(byCy('weekend-stop-saving-1-1').textContent).toContain(expectedSaving);
    expect(byCy('weekend-stop-cost-1-2').textContent).toBe(translate('mfgWeekend.stop.costNotListed'));
    expect(document.querySelector('[data-cy="weekend-stop-saving-1-2"]')).toBeNull();

    const totals1 = byCy('weekend-plan-totals-1');
    expect(totals1.textContent).toContain(translate('mfgWeekend.plan.totalCost', { amount: expectedCost }));
    expect(totals1.textContent).toContain(translate('mfgWeekend.plan.totalSaving', { amount: expectedSaving }));
    expect(totals1.textContent).toContain(translate('mfgWeekend.plan.totalDistance', { distance: '2.5 km' }));
    expect(totals1.textContent).toContain(translate('mfgWeekend.plan.overBudget'));
    expect(totals1.textContent).toContain(translate('mfgWeekend.plan.costIncomplete'));
    expect(totals1.textContent).not.toContain(translate('mfgWeekend.plan.savingIncomplete'));

    const totals2 = byCy('weekend-plan-totals-2');
    expect(totals2.textContent).toContain(translate('mfgWeekend.stop.costNotListed'));
    expect(totals2.textContent).toContain(translate('mfgWeekend.plan.costIncomplete'));
    expect(totals2.textContent).toContain(translate('mfgWeekend.plan.savingIncomplete'));

    expect(byCy('weekend-missing-categories').textContent).toContain('Parks');
  });

  it('renders localized Arabic content when the host locale is ar-ly', async () => {
    vi.spyOn(axios, 'get').mockResolvedValue({
      data: makeResponse([
        makePlan({
          stops: [makeStop({ titleEn: 'Pizza night', titleAr: 'ليلة البيتزا', merchantNameAr: 'بيتزا كو' })],
        }),
      ]),
    } as never);

    TranslatorContext.setLocale('ar-ly');
    renderWeekendPage('ar-ly');

    await waitFor(() => expect(byCy('weekend-plan-1')).toBeTruthy());
    expect(screen.getByText('ليلة البيتزا')).toBeTruthy();
    expect(screen.getByText('بيتزا كو')).toBeTruthy();
    expect(screen.getAllByText('المطاعم').length).toBeGreaterThan(0);
  });

  it('renders the empty state when no plans are returned', async () => {
    vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse([]) } as never);

    renderWeekendPage();

    await waitFor(() => expect(byCy('weekend-empty')).toBeTruthy());
    expect(byCy('weekend-empty').textContent).toContain(translate('mfgWeekend.empty'));
    expect(byCy('weekend-empty').textContent).toContain(translate('mfgWeekend.emptyHint'));
    expect(document.querySelector('[data-cy="weekend-plan-1"]')).toBeNull();
  });

  it('shows the loading state until the request resolves', async () => {
    let resolveFirst: (value: unknown) => void = () => undefined;
    vi.spyOn(axios, 'get').mockImplementationOnce(
      () =>
        new Promise(resolve => {
          resolveFirst = resolve;
        }) as never,
    );

    renderWeekendPage();

    await waitFor(() => expect(byCy('weekend-loading')).toBeTruthy());
    expect(byCy('weekend-loading').textContent).toBe(translate('mfgWeekend.loading'));

    resolveFirst({ data: makeResponse([makePlan()]) });

    await waitFor(() => expect(byCy('weekend-plan-1')).toBeTruthy());
    expect(document.querySelector('[data-cy="weekend-loading"]')).toBeNull();
  });

  it('shows the error alert with a retry button that refetches', async () => {
    const getSpy = vi
      .spyOn(axios, 'get')
      .mockRejectedValueOnce(new Error('network down'))
      .mockResolvedValueOnce({ data: makeResponse([makePlan()]) } as never);

    renderWeekendPage();

    await waitFor(() => expect(byCy('weekend-error')).toBeTruthy());
    expect(screen.getByRole('alert').textContent).toContain(translate('mfgWeekend.error'));

    fireEvent.click(byCy('weekend-retry'));

    await waitFor(() => expect(byCy('weekend-plan-1')).toBeTruthy());
    expect(getSpy).toHaveBeenCalledTimes(2);
  });

  it('sends the selected weekend window preset and allows sharing a plan summary', async () => {
    const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse([makePlan()]) } as never);
    const writeText = vi.fn().mockResolvedValue(undefined);
    Object.defineProperty(navigator, 'share', { value: undefined, configurable: true });
    Object.defineProperty(navigator, 'clipboard', { value: { writeText }, configurable: true });

    renderWeekendPage();

    await waitFor(() => expect(byCy('weekend-plan-1')).toBeTruthy());
    fireEvent.click(byCy('weekend-window-fridayAfternoon'));

    await waitFor(() => {
      const params = lastWeekendParams(getSpy);
      expect(typeof params?.windowStart).toBe('string');
      expect(typeof params?.windowEnd).toBe('string');
    });
    const params = lastWeekendParams(getSpy);
    expect(String(params?.windowStart)).toMatch(/T12:00:00\.000Z$/);
    expect(String(params?.windowEnd)).toMatch(/T18:00:00\.000Z$/);

    await waitFor(() => expect(byCy('weekend-plan-1')).toBeTruthy());
    fireEvent.click(byCy('weekend-share-1'));

    await waitFor(() => expect(byCy('weekend-share-status-1').textContent).toBe(translate('mfgWeekend.plan.copied')));
    expect(writeText).toHaveBeenCalledTimes(1);
    expect(writeText.mock.calls[0][0]).toContain(translate('mfgWeekend.plan.shareTitle', { number: 1 }));
    expect(writeText.mock.calls[0][0]).toContain('Pizza night');
  });
});
