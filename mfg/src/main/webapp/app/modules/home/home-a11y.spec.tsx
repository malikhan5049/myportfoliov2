import React from 'react';
import { configureStore } from '@reduxjs/toolkit';
import axios from 'axios';
import { Provider } from 'react-redux';
import { TranslatorContext } from 'react-jhipster';
import { MemoryRouter, Route, Routes } from 'react-router';
import { cleanup, render, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import authenticationReducer, { initialState as authenticationInitialState } from 'app/shared/reducers/authentication';
import localeReducer from 'app/shared/reducers/locale';

import arLyBrowse from '../../../i18n/ar-ly/mfgBrowse.json';
import arLyHome from '../../../i18n/ar-ly/home.json';
import arLyLanding from '../../../i18n/ar-ly/landing.json';
import enBrowse from '../../../i18n/en/mfgBrowse.json';
import enHome from '../../../i18n/en/home.json';
import enLanding from '../../../i18n/en/landing.json';
import type { NearbySearchResponse, OfferSummary } from '../browse/api/types';
import { summarizeAxeViolations, runAxe } from '../../test-utils/axe';
import { AdminHome } from './components/AdminHome';
import { UserHome } from './components/UserHome';

vi.mock('../browse/components/OfferMap', async () => {
  const ReactModule = await import('react');
  const OfferMapMock = ({ offers, centre }: { offers: unknown[]; centre: { lat: number; lon: number } }) =>
    ReactModule.createElement('div', {
      'data-cy': 'offer-map-mock',
      'data-offers': offers.length,
      'data-lat': centre.lat,
      'data-lon': centre.lon,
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
  TranslatorContext.registerTranslations('en', { ...enHome, ...enBrowse, ...enLanding });
  TranslatorContext.registerTranslations('ar-ly', { ...arLyHome, ...arLyBrowse, ...arLyLanding });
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
  it('renders the user landing with zero axe violations', async () => {
    vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse() } as never);

    const { container } = renderUserHome();

    await waitFor(() => expect(document.querySelector('[data-cy="offer-map-mock"]')).toBeTruthy());

    const violations = await runAxe(container);

    expect(summarizeAxeViolations(violations)).toEqual([]);
  });

  it('renders the user landing location-needed state with zero axe violations', async () => {
    removeGeolocation();
    vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse() } as never);

    const { container } = renderUserHome();

    await waitFor(() => expect(document.querySelector('[data-cy="landing-location-needed"]')).toBeTruthy());

    const violations = await runAxe(container);

    expect(summarizeAxeViolations(violations)).toEqual([]);
  });

  it('renders the admin home with zero axe violations', async () => {
    const { container } = renderAdminHome();

    const violations = await runAxe(container);

    expect(summarizeAxeViolations(violations)).toEqual([]);
  });
});
