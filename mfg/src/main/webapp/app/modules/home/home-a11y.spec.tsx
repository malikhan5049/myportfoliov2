import React from 'react';
import { configureStore } from '@reduxjs/toolkit';
import axios from 'axios';
import { Provider } from 'react-redux';
import { TranslatorContext } from 'react-jhipster';
import { MemoryRouter, Route, Routes } from 'react-router';
import { cleanup, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import authenticationReducer, { initialState as authenticationInitialState } from 'app/shared/reducers/authentication';
import localeReducer from 'app/shared/reducers/locale';

import arLyBrowse from '../../../i18n/ar-ly/mfgBrowse.json';
import arLyHome from '../../../i18n/ar-ly/home.json';
import arLyLanding from '../../../i18n/ar-ly/landing.json';
import arLyMfgHome from '../../../i18n/ar-ly/mfgHome.json';
import enBrowse from '../../../i18n/en/mfgBrowse.json';
import enHome from '../../../i18n/en/home.json';
import enLanding from '../../../i18n/en/landing.json';
import enMfgHome from '../../../i18n/en/mfgHome.json';
import type { NearbySearchResponse, OfferSummary } from '../browse/api/types';
import { summarizeAxeViolations, runAxe } from '../../test-utils/axe';
import { AdminHome } from './components/AdminHome';
import { UserHome } from './components/UserHome';

vi.mock('../browse/components/OfferMap', async () => {
  const ReactModule = await import('react');
  const OfferMapMock = ({
    offers,
    centre,
    radiusMetres,
  }: {
    offers: { id: number }[];
    centre: { lat: number; lon: number };
    radiusMetres?: number;
  }) =>
    ReactModule.createElement('div', {
      'data-cy': 'offer-map-mock',
      'data-offers': offers.length,
      'data-offer-ids': offers.map(offer => offer.id).join(','),
      'data-lat': centre.lat,
      'data-lon': centre.lon,
      'data-radius': radiusMetres,
    });
  return { default: OfferMapMock };
});

const makeOffer = (overrides: Partial<OfferSummary> = {}): OfferSummary => ({
  id: 1,
  offerKey: 'offer-1',
  titleEn: 'Coffee deal',
  titleAr: 'عرض القهوة',
  category: 'DINING',
  channel: 'IN_STORE',
  sourceUrl: 'https://example.test/offer-1',
  lastVerifiedAt: '2026-12-01T00:00:00Z',
  ...overrides,
});

const makeResponse = (overrides: Partial<NearbySearchResponse> = {}): NearbySearchResponse => ({
  nearby: [makeOffer()],
  online: [],
  centreLatitude: 24.69,
  centreLongitude: 46.72,
  radiusMetres: 10000,
  ...overrides,
});

const installGeolocation = (impl?: (success: (p: { coords: { latitude: number; longitude: number } }) => void) => void) => {
  const getCurrentPosition = vi.fn(
    impl ??
      ((success: (p: { coords: { latitude: number; longitude: number } }) => void) =>
        success({ coords: { latitude: 24.69, longitude: 46.72 } })),
  );
  Object.defineProperty(navigator, 'geolocation', { value: { getCurrentPosition }, configurable: true });
};

const removeGeolocation = () => {
  Object.defineProperty(navigator, 'geolocation', { value: undefined, configurable: true });
};

const renderUserHome = () => {
  const store = configureStore({
    reducer: { authentication: authenticationReducer, locale: localeReducer },
    preloadedState: {
      authentication: {
        ...authenticationInitialState,
        isAuthenticated: true,
        sessionHasBeenFetched: true,
        account: { login: 'sara', firstName: 'Sara', authorities: ['ROLE_USER'] },
      },
      locale: localeReducer(undefined, { type: '@@INIT' }),
    },
  });
  return render(
    <Provider store={store}>
      <MemoryRouter initialEntries={['/mfg']}>
        <Routes>
          <Route path="/mfg" element={<UserHome />} />
          <Route path="/mfg/browse" element={<div>browse</div>} />
          <Route path="/mfg/browse/offers/:id" element={<div>offer</div>} />
        </Routes>
      </MemoryRouter>
    </Provider>,
  );
};

const renderAdminHome = () =>
  render(
    <MemoryRouter initialEntries={['/mfg']}>
      <Routes>
        <Route path="/mfg" element={<AdminHome />} />
      </Routes>
    </MemoryRouter>,
  );

beforeEach(() => {
  localStorage.clear();
  installGeolocation();
  TranslatorContext.registerTranslations('en', { ...enHome, ...enBrowse, ...enLanding, ...enMfgHome });
  TranslatorContext.registerTranslations('ar-ly', { ...arLyHome, ...arLyBrowse, ...arLyLanding, ...arLyMfgHome });
  TranslatorContext.setLocale('en');
});

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
  vi.unstubAllGlobals();
  removeGeolocation();
  localStorage.clear();
  TranslatorContext.setLocale('en');
});

describe('Home accessibility', () => {
  it('renders the user landing with labelled slider, matched/More sections and zero axe violations', async () => {
    vi.spyOn(axios, 'get').mockResolvedValue({
      data: makeResponse({ online: [makeOffer({ id: 2, titleEn: 'Online deal', channel: 'ONLINE' })] }),
    } as never);

    const { container } = renderUserHome();

    await waitFor(() => expect(document.querySelector('[data-cy="offer-map-mock"]')).toBeTruthy());
    const slider = screen.getByRole('slider') as HTMLInputElement;
    expect(slider.min).toBe('1');
    expect(slider.max).toBe('50');
    expect(slider.step).toBe('1');
    expect(slider.value).toBe('10');
    expect(slider.getAttribute('aria-label')).toBe('Search radius in kilometres');
    expect(slider.classList.contains('mfg-radius-slider__input')).toBe(true);
    expect(document.querySelector('[data-cy="radius-value"]')?.textContent).toBe('10 km');
    expect(document.querySelector('.mfg-radius-slider__scale')?.textContent).toContain('1 km');
    expect(document.querySelector('.mfg-radius-slider__scale')?.textContent).toContain('50 km');
    expect(screen.getByRole('heading', { level: 3, name: 'Matched offers' })).toBeTruthy();
    expect(screen.getByRole('heading', { level: 3, name: 'More offers' })).toBeTruthy();
    expect(document.querySelector('[data-cy="landing-more-offers"]')?.textContent).toContain('Online deal');
    expect(document.querySelector('[data-testid="location-fallback-notice"]')).toBeNull();
    expect(document.querySelector('[data-cy="landing-location-needed"]')).toBeNull();

    const violations = await runAxe(container);

    expect(summarizeAxeViolations(violations)).toEqual([]);
  });

  it('renders the user landing geolocation-denied fallback state with zero axe violations', async () => {
    Object.defineProperty(navigator, 'geolocation', {
      value: {
        getCurrentPosition: (_success: PositionCallback, error?: PositionErrorCallback) =>
          error?.({ code: 1, message: 'Permission denied' } as GeolocationPositionError),
      },
      configurable: true,
    });
    vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse() } as never);

    const { container } = renderUserHome();

    await waitFor(() => expect(document.querySelector('[data-testid="location-fallback-notice"]')).toBeTruthy());
    expect(document.querySelector('[data-cy="location-fallback-retry"]')?.textContent).toBe('Use my location');
    expect(document.querySelector('[data-cy="offer-map-mock"]')).toBeTruthy();
    expect(screen.getByRole('slider')).toBeTruthy();
    expect(document.querySelector('[data-cy="landing-location-needed"]')).toBeNull();
    expect(document.querySelector('[data-cy="offer-map-mock"]')?.getAttribute('data-lat')).toBe('24.7136');

    const violations = await runAxe(container);

    expect(summarizeAxeViolations(violations)).toEqual([]);
  });

  it('renders the admin home with zero axe violations', async () => {
    const { container } = renderAdminHome();

    const violations = await runAxe(container);

    expect(summarizeAxeViolations(violations)).toEqual([]);
  });
});
