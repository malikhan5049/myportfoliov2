import React from 'react';
import { configureStore } from '@reduxjs/toolkit';
import axios from 'axios';
import { Provider } from 'react-redux';
import { TranslatorContext, translate } from 'react-jhipster';
import { MemoryRouter, Route, Routes, useParams } from 'react-router';
import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import authenticationReducer, { initialState as authenticationInitialState } from 'app/shared/reducers/authentication';
import localeReducer from 'app/shared/reducers/locale';

import arLyBrowse from '../../../../i18n/ar-ly/mfgBrowse.json';
import arLyHome from '../../../../i18n/ar-ly/home.json';
import enBrowse from '../../../../i18n/en/mfgBrowse.json';
import enHome from '../../../../i18n/en/home.json';
import type { NearbySearchResponse, OfferSummary } from '../../browse/api/types';
import { UserHome } from './UserHome';

vi.mock('../../browse/components/OfferMap', async () => {
  const ReactModule = await import('react');
  const OfferMapMock = ({
    offers,
    centre,
    radiusMetres,
  }: {
    offers: unknown[];
    centre: { lat: number; lon: number };
    radiusMetres?: number;
  }) =>
    ReactModule.createElement('div', {
      'data-cy': 'offer-map-mock',
      'data-offers': offers.length,
      'data-lat': centre.lat,
      'data-lon': centre.lon,
      'data-radius': radiusMetres,
    });
  return { default: OfferMapMock };
});

type GeolocationSuccess = (position: { coords: { latitude: number; longitude: number } }) => void;
type GeolocationError = (reason: unknown) => void;
type GeolocationImpl = (success: GeolocationSuccess, error?: GeolocationError, options?: PositionOptions) => void;

const installGeolocation = (impl?: GeolocationImpl) => {
  const defaultImpl: GeolocationImpl = success => success({ coords: { latitude: 24.69, longitude: 46.72 } });
  const getCurrentPosition = vi.fn(impl ?? defaultImpl);
  Object.defineProperty(navigator, 'geolocation', { value: { getCurrentPosition }, configurable: true });
  return getCurrentPosition;
};

const removeGeolocation = () => {
  Object.defineProperty(navigator, 'geolocation', { value: undefined, configurable: true });
};

const makeOffer = (overrides: Partial<OfferSummary> = {}): OfferSummary => ({
  id: 1,
  offerKey: 'offer-1',
  titleEn: 'Coffee deal',
  titleAr: '??? ????',
  category: 'DINING',
  channel: 'IN_STORE',
  sourceUrl: 'https://example.test/offer-1',
  lastVerifiedAt: '2026-12-01T00:00:00Z',
  ...overrides,
});

const makeResponse = (overrides: Partial<NearbySearchResponse> = {}): NearbySearchResponse => ({
  nearby: [],
  online: [],
  centreLatitude: 24.69,
  centreLongitude: 46.72,
  radiusMetres: 10000,
  ...overrides,
});

const nearbyParams = (spy: { mock: { calls: readonly (readonly unknown[])[] } }): Record<string, unknown>[] =>
  spy.mock.calls
    .filter(call => call[0] === '/services/mfg/api/offers/nearby')
    .map(call => {
      const config = call[1] as { params?: Record<string, unknown> } | undefined;
      return config?.params ?? {};
    });

const lastNearbyParams = (spy: { mock: { calls: readonly (readonly unknown[])[] } }): Record<string, unknown> | undefined => {
  const params = nearbyParams(spy);
  return params[params.length - 1];
};

const byCy = (cy: string): HTMLElement => {
  const element = document.querySelector(`[data-cy="${cy}"]`);
  if (!element) {
    throw new Error(`Missing element with data-cy="${cy}"`);
  }
  return element as HTMLElement;
};

const OfferDetailStub = () => {
  const { id } = useParams();
  return <div data-testid="offer-detail-stub">Offer {id}</div>;
};

const renderUserHome = (
  account: { login?: string; firstName?: string; authorities?: string[] } = {
    login: 'sara',
    firstName: 'Sara',
    authorities: ['ROLE_USER'],
  },
) => {
  const store = configureStore({
    reducer: { authentication: authenticationReducer, locale: localeReducer },
    preloadedState: {
      authentication: {
        ...authenticationInitialState,
        isAuthenticated: true,
        sessionHasBeenFetched: true,
        account,
      },
      locale: localeReducer(undefined, { type: '@@INIT' }),
    },
  });

  return render(
    <Provider store={store}>
      <MemoryRouter initialEntries={['/mfg']}>
        <Routes>
          <Route path="/mfg" element={<UserHome />} />
          <Route path="/mfg/browse" element={<div data-testid="browse-stub">Browse</div>} />
          <Route path="/mfg/browse/offers/:id" element={<OfferDetailStub />} />
        </Routes>
      </MemoryRouter>
    </Provider>,
  );
};

const resolveKey = (translations: unknown, key: string): unknown =>
  key.split('.').reduce<unknown>((node, segment) => (node as Record<string, unknown> | undefined)?.[segment], translations);

const USER_HOME_KEYS = [
  'home.user.eyebrow',
  'home.user.greeting',
  'home.user.greetingPlain',
  'home.user.subtitle',
  'home.user.whatDoYouWant',
  'home.user.intentHint',
  'home.user.nearbyOffers',
  'home.user.browseAll',
  'home.user.financeTitle',
  'home.user.comingSoon',
  'home.user.cards.title',
  'home.user.cards.empty',
  'home.user.cards.why',
  'home.user.plan.title',
  'home.user.plan.empty',
  'home.user.plan.why',
  'home.user.calendar.title',
  'home.user.calendar.empty',
  'home.user.calendar.why',
  'home.user.savings.title',
  'home.user.savings.empty',
  'home.user.savings.why',
];

const LANDING_BROWSE_KEYS = [
  'mfgBrowse.location.geolocationNeeded',
  'mfgBrowse.location.geolocationHint',
  'mfgBrowse.location.retry',
  'mfgBrowse.radius.label',
  'mfgBrowse.radius.value',
  'mfgBrowse.results.noOffersNearby',
  'mfgBrowse.results.widenRadiusHint',
];

const originalLocalStorageDescriptor = Object.getOwnPropertyDescriptor(window, 'localStorage');

beforeEach(() => {
  localStorage.clear();
  installGeolocation();
  TranslatorContext.registerTranslations('en', enHome);
  TranslatorContext.registerTranslations('en', enBrowse);
  TranslatorContext.registerTranslations('ar-ly', arLyHome);
  TranslatorContext.registerTranslations('ar-ly', arLyBrowse);
  TranslatorContext.setLocale('en');
});

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
  if (originalLocalStorageDescriptor) {
    Object.defineProperty(window, 'localStorage', originalLocalStorageDescriptor);
  } else {
    Reflect.deleteProperty(window, 'localStorage');
  }
  localStorage.clear();
  TranslatorContext.setLocale('en');
});

describe('UserHome', () => {
  it('requests the user geolocation on mount and fetches nearby offers with lat/lon, default radius and preview limit', async () => {
    const getCurrentPosition = installGeolocation();
    const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse() } as never);

    renderUserHome();

    await waitFor(() => expect(nearbyParams(getSpy).length).toBeGreaterThanOrEqual(1));
    expect(getCurrentPosition).toHaveBeenCalledTimes(1);
    expect(nearbyParams(getSpy)[0]).toEqual(expect.objectContaining({ lat: 24.69, lon: 46.72, radius: 10000, limit: 6 }));
  });

  it('shows a location loading state while geolocation is pending and fetches only after it resolves', async () => {
    let resolvePosition: GeolocationSuccess | undefined;
    installGeolocation(success => {
      resolvePosition = success;
    });
    const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse() } as never);

    renderUserHome();

    expect(byCy('landing-location-loading')).toBeTruthy();
    expect(nearbyParams(getSpy)).toHaveLength(0);
    expect(document.querySelector('[data-cy="radius-slider"]')).toBeNull();

    act(() => {
      resolvePosition?.({ coords: { latitude: 24.5, longitude: 46.5 } });
    });

    await waitFor(() => expect(lastNearbyParams(getSpy)).toEqual(expect.objectContaining({ lat: 24.5, lon: 46.5 })));
  });

  it('does not render the all-cities picker or the footer city note on the landing page', async () => {
    vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse({ nearby: [makeOffer({ id: 11, titleEn: 'Coffee deal' })] }) } as never);

    renderUserHome();

    await waitFor(() => expect(byCy('offer-map-mock')).toBeTruthy());
    expect(document.querySelector('[data-cy="city-search"]')).toBeNull();
    expect(document.querySelector('[data-cy="landing-city-note"]')).toBeNull();
    expect(screen.queryByRole('button', { name: translate('mfgBrowse.city.riyadh') as string })).toBeNull();
    expect(screen.queryByRole('button', { name: translate('mfgBrowse.city.khobar') as string })).toBeNull();
    expect(screen.queryByRole('button', { name: translate('mfgBrowse.location.useMyLocation') as string })).toBeNull();
  });

  it('renders offers, the browse-all link and the finance spine empty states', async () => {
    vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse({ nearby: [makeOffer({ id: 11, titleEn: 'Coffee deal' })] }) } as never);

    renderUserHome();

    await waitFor(() => expect(byCy('offer-map-mock')).toBeTruthy());
    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe('Welcome back, Sara');
    expect(screen.getByRole('heading', { level: 2, name: 'Nearby offers' })).toBeTruthy();
    const browseAll = screen.getByRole('link', { name: /Browse all offers/ });
    expect(browseAll.getAttribute('href')).toBe('/mfg/browse');

    expect(screen.getByRole('heading', { level: 2, name: 'Your money' })).toBeTruthy();
    expect(screen.getByRole('heading', { level: 3, name: 'Your cards' })).toBeTruthy();
    expect(screen.getByRole('heading', { level: 3, name: 'Monthly plan' })).toBeTruthy();
    expect(screen.getByRole('heading', { level: 3, name: 'Savings ledger' })).toBeTruthy();
    expect(screen.getByText('No cards linked yet')).toBeTruthy();
    expect(screen.getByText('No budget plan yet')).toBeTruthy();
    expect(screen.getByText('No savings recorded yet')).toBeTruthy();
    expect(screen.getAllByText('Coming soon')).toHaveLength(3);

    const spineSection = byCy('spine-cards').closest('section') as HTMLElement;
    const spineLinks = spineSection.querySelectorAll('a, button');
    expect(spineLinks).toHaveLength(2);
    expect(spineLinks[0].getAttribute('data-cy')).toBe('spine-calendar-link');
    expect(spineLinks[0].getAttribute('href')).toBe('/mfg/calendar');
    expect(spineLinks[0].textContent).toContain('Offer calendar');
    expect(spineLinks[1].getAttribute('data-cy')).toBe('spine-savings-link');
    expect(spineLinks[1].getAttribute('href')).toBe('/mfg/plan');
    expect(byCy('spine-savings').textContent).toContain('Savings ledger');
  });

  it('shows the location-needed state with a retry button when geolocation is denied and fetches nothing', async () => {
    const getCurrentPosition = installGeolocation((_success, error) => error?.(new Error('denied')));
    const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse() } as never);

    renderUserHome();

    await waitFor(() => expect(byCy('landing-location-needed')).toBeTruthy());
    expect(byCy('landing-location-needed').textContent).toContain(translate('mfgBrowse.location.geolocationNeeded'));
    expect(byCy('landing-location-needed').textContent).toContain(translate('mfgBrowse.location.geolocationHint'));
    expect(byCy('landing-location-retry').textContent).toBe(translate('mfgBrowse.location.retry'));
    expect(getCurrentPosition).toHaveBeenCalledTimes(1);
    expect(nearbyParams(getSpy)).toHaveLength(0);
    expect(document.querySelector('[data-cy="radius-slider"]')).toBeNull();
    expect(document.querySelector('[data-cy="offer-map-mock"]')).toBeNull();
    expect(document.querySelector('[data-cy="landing-offers"]')).toBeNull();
    expect(document.querySelector('[data-cy="landing-offers-empty"]')).toBeNull();
  });

  it('shows the location-needed state when geolocation is unavailable', async () => {
    removeGeolocation();
    const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse() } as never);

    renderUserHome();

    await waitFor(() => expect(byCy('landing-location-needed')).toBeTruthy());
    expect(nearbyParams(getSpy)).toHaveLength(0);
    expect(document.querySelector('[data-cy="radius-slider"]')).toBeNull();
  });

  it('retries geolocation from the location-needed state and fetches once granted', async () => {
    let attempt = 0;
    const getCurrentPosition = installGeolocation((success, error) => {
      attempt += 1;
      if (attempt === 1) {
        error?.(new Error('denied'));
        return;
      }
      success({ coords: { latitude: 24.5, longitude: 46.55 } });
    });
    const getSpy = vi
      .spyOn(axios, 'get')
      .mockResolvedValue({ data: makeResponse({ nearby: [makeOffer({ id: 12, titleEn: 'Coffee deal' })] }) } as never);

    renderUserHome();

    await waitFor(() => expect(byCy('landing-location-needed')).toBeTruthy());
    expect(nearbyParams(getSpy)).toHaveLength(0);

    fireEvent.click(byCy('landing-location-retry'));

    await waitFor(() => expect(byCy('offer-map-mock')).toBeTruthy());
    expect(getCurrentPosition).toHaveBeenCalledTimes(2);
    expect(lastNearbyParams(getSpy)).toEqual(expect.objectContaining({ lat: 24.5, lon: 46.55, radius: 10000 }));
    expect(document.querySelector('[data-cy="landing-location-needed"]')).toBeNull();
    expect(byCy('offer-map-mock').getAttribute('data-lat')).toBe('24.5');
    expect(byCy('offer-map-mock').getAttribute('data-lon')).toBe('46.55');
  });

  it('ignores a late geolocation response after unmount', () => {
    let resolvePosition: GeolocationSuccess | undefined;
    installGeolocation(success => {
      resolvePosition = success;
    });
    const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse({ nearby: [makeOffer()] }) } as never);

    const { unmount } = renderUserHome();
    unmount();
    act(() => {
      resolvePosition?.({ coords: { latitude: 24.5, longitude: 46.5 } });
    });

    expect(nearbyParams(getSpy)).toHaveLength(0);
  });

  it('renders the radius slider with 1-100 km bounds, 10 km default, step 1 km and re-queries in metres on change', async () => {
    const getSpy = vi
      .spyOn(axios, 'get')
      .mockResolvedValue({ data: makeResponse({ nearby: [makeOffer({ id: 13, titleEn: 'Coffee deal' })] }) } as never);

    renderUserHome();

    await waitFor(() => expect(byCy('offer-map-mock')).toBeTruthy());
    const slider = byCy('radius-slider') as HTMLInputElement;
    expect(slider.getAttribute('type')).toBe('range');
    expect(slider.min).toBe('1');
    expect(slider.max).toBe('100');
    expect(slider.step).toBe('1');
    expect(slider.value).toBe('10');
    expect(byCy('radius-value').textContent).toBe(translate('mfgBrowse.radius.value', { km: 10 }));
    const radiusControl = byCy('landing-radius-control');
    expect(radiusControl.textContent).toContain(translate('mfgBrowse.radius.label'));
    expect(radiusControl.textContent).toContain(translate('mfgBrowse.radius.value', { km: 1 }));
    expect(radiusControl.textContent).toContain(translate('mfgBrowse.radius.value', { km: 100 }));
    expect(slider.getAttribute('style')).toContain('--mfg-radius-progress');
    expect(byCy('offer-map-mock').getAttribute('data-radius')).toBe('10000');
    expect(nearbyParams(getSpy)[0]).toEqual(expect.objectContaining({ radius: 10000 }));

    fireEvent.change(slider, { target: { value: '25' } });

    await waitFor(() => expect(lastNearbyParams(getSpy)?.radius).toBe(25000));
    expect(slider.value).toBe('25');
    expect(byCy('radius-value').textContent).toBe(translate('mfgBrowse.radius.value', { km: 25 }));
    expect(byCy('offer-map-mock').getAttribute('data-radius')).toBe('25000');
    expect(nearbyParams(getSpy)[0]).toEqual(expect.objectContaining({ lat: 24.69, lon: 46.72, limit: 6 }));

    fireEvent.change(slider, { target: { value: '1' } });

    await waitFor(() => expect(lastNearbyParams(getSpy)?.radius).toBe(1000));
    expect(byCy('radius-value').textContent).toBe(translate('mfgBrowse.radius.value', { km: 1 }));
  });

  it('renders the map and toggle even when no offers exist, with a compact empty overlay on the map', async () => {
    vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse({ nearby: [], online: [] }) } as never);

    renderUserHome();

    await waitFor(() => expect(byCy('offer-map-mock')).toBeTruthy());
    const mapPanel = byCy('landing-map');
    const emptyBanner = byCy('landing-offers-empty');
    expect(mapPanel.contains(emptyBanner)).toBe(true);
    expect(byCy('offer-map-mock').getAttribute('data-offers')).toBe('0');
    expect(byCy('offer-map-mock').getAttribute('data-lat')).toBe('24.69');
    expect(byCy('offer-map-mock').getAttribute('data-lon')).toBe('46.72');
    expect(byCy('offer-map-mock').getAttribute('data-radius')).toBe('10000');
    expect(emptyBanner.textContent).toContain(translate('mfgBrowse.results.noOffersNearby'));
    expect(byCy('landing-widen-hint').textContent).toBe(translate('mfgBrowse.results.widenRadiusHint'));
    expect(byCy('radius-slider')).toBeTruthy();
    expect(byCy('offer-view-toggle')).toBeTruthy();
    expect(byCy('offer-view-map').getAttribute('aria-pressed')).toBe('true');
    expect(document.querySelector('[data-cy="landing-offers"]')).toBeNull();
  });

  it('renders online offers alongside the empty map overlay and keeps the toggle available', async () => {
    vi.spyOn(axios, 'get').mockResolvedValue({
      data: makeResponse({ nearby: [], online: [makeOffer({ id: 31, titleEn: 'Online deal', channel: 'ONLINE' })] }),
    } as never);

    renderUserHome();

    await waitFor(() => expect(screen.getByText('Online deal')).toBeTruthy());
    expect(screen.getByRole('heading', { name: translate('mfgBrowse.results.online') as string })).toBeTruthy();
    expect(byCy('offer-map-mock').getAttribute('data-offers')).toBe('0');
    expect(byCy('landing-offers-empty').textContent).toContain(translate('mfgBrowse.results.noOffersNearby'));
    expect(byCy('landing-widen-hint').textContent).toBe(translate('mfgBrowse.results.widenRadiusHint'));
    expect(byCy('offer-view-toggle')).toBeTruthy();
    expect(document.querySelector('[data-cy="landing-nearby-empty"]')).toBeNull();
  });

  it('defaults to the map view centred on the user coordinates even when cards were stored', async () => {
    localStorage.setItem('mfg.browse.view', 'cards');
    vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse({ nearby: [makeOffer({ id: 51 })] }) } as never);

    renderUserHome();

    await waitFor(() => expect(byCy('offer-map-mock')).toBeTruthy());
    expect(byCy('offer-view-map').getAttribute('aria-pressed')).toBe('true');
    expect(byCy('offer-view-cards').getAttribute('aria-pressed')).toBe('false');
    expect(byCy('offer-map-mock').getAttribute('data-lat')).toBe('24.69');
    expect(byCy('offer-map-mock').getAttribute('data-lon')).toBe('46.72');
    expect(byCy('offer-map-mock').getAttribute('data-offers')).toBe('1');
    expect(document.querySelector('[data-cy="landing-offers"]')).toBeNull();
    expect(localStorage.getItem('mfg.browse.view')).toBe('cards');
  });

  it('defaults to map without touching localStorage, then toggles to cards and persists each change', async () => {
    vi.spyOn(axios, 'get').mockResolvedValue({
      data: makeResponse({
        nearby: [makeOffer({ id: 61, titleEn: 'Nearby coffee' }), makeOffer({ id: 62, titleEn: 'Nearby brunch' })],
        online: [makeOffer({ id: 63, titleEn: 'Online deal', channel: 'ONLINE' })],
      }),
    } as never);

    renderUserHome();
    await waitFor(() => expect(byCy('offer-map-mock')).toBeTruthy());
    expect(localStorage.getItem('mfg.browse.view')).toBeNull();
    expect(byCy('offer-view-map').getAttribute('aria-pressed')).toBe('true');
    expect(byCy('offer-map-mock').getAttribute('data-offers')).toBe('2');
    expect(byCy('offer-map-mock').getAttribute('data-lat')).toBe('24.69');
    expect(byCy('offer-map-mock').getAttribute('data-lon')).toBe('46.72');
    expect(document.querySelector('[data-cy="landing-offers"]')).toBeNull();
    expect(byCy('landing-offers-online').textContent).toContain('Online deal');

    fireEvent.click(byCy('offer-view-cards'));

    await waitFor(() => expect(byCy('landing-offers')).toBeTruthy());
    expect(localStorage.getItem('mfg.browse.view')).toBe('cards');
    expect(byCy('offer-view-cards').getAttribute('aria-pressed')).toBe('true');
    expect(byCy('offer-title').textContent).toBe('Nearby coffee');
    expect(document.querySelector('[data-cy="offer-map-mock"]')).toBeNull();
    expect(byCy('landing-offers-online').textContent).toContain('Online deal');

    fireEvent.click(byCy('offer-view-map'));

    await waitFor(() => expect(byCy('offer-map-mock')).toBeTruthy());
    expect(localStorage.getItem('mfg.browse.view')).toBe('map');
    expect(byCy('offer-view-map').getAttribute('aria-pressed')).toBe('true');
    expect(byCy('offer-map-mock').getAttribute('data-offers')).toBe('2');
    expect(document.querySelector('[data-cy="landing-offers"]')).toBeNull();
    expect(byCy('landing-offers-online').textContent).toContain('Online deal');
  });

  it('shows a single compact empty banner when cards view has no nearby offers', async () => {
    vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse({ nearby: [], online: [] }) } as never);

    renderUserHome();
    await waitFor(() => expect(byCy('offer-map-mock')).toBeTruthy());

    fireEvent.click(byCy('offer-view-cards'));

    await waitFor(() => expect(byCy('offer-view-cards').getAttribute('aria-pressed')).toBe('true'));
    const banners = document.querySelectorAll('[data-cy="landing-offers-empty"]');
    expect(banners).toHaveLength(1);
    expect(banners[0].textContent).toContain(translate('mfgBrowse.results.noOffersNearby'));
    expect(byCy('landing-widen-hint').textContent).toBe(translate('mfgBrowse.results.widenRadiusHint'));
    expect(document.querySelector('[data-cy="landing-map"]')).toBeNull();
    expect(document.querySelector('[data-cy="offer-map-mock"]')).toBeNull();
    expect(document.querySelector('[data-cy="landing-offers"]')).toBeNull();
    expect(document.querySelector('[data-cy="landing-nearby-empty"]')).toBeNull();
    expect(byCy('radius-slider')).toBeTruthy();
  });

  it('defaults to map and toggles without crashing when accessing window.localStorage throws', async () => {
    vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse({ nearby: [makeOffer({ id: 88 })] }) } as never);
    Object.defineProperty(window, 'localStorage', {
      configurable: true,
      get() {
        throw new Error('storage blocked');
      },
    });

    renderUserHome();

    await waitFor(() => expect(byCy('offer-map-mock')).toBeTruthy());
    expect(byCy('offer-view-map').getAttribute('aria-pressed')).toBe('true');
    expect(byCy('offer-view-cards').getAttribute('aria-pressed')).toBe('false');

    fireEvent.click(byCy('offer-view-cards'));
    await waitFor(() => expect(byCy('landing-offers')).toBeTruthy());

    fireEvent.click(byCy('offer-view-map'));
    await waitFor(() => expect(byCy('offer-map-mock')).toBeTruthy());
  });

  it('opens the intent panel and narrows offers by chips and free text, then clear restores the query', async () => {
    const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse({ nearby: [makeOffer()] }) } as never);

    renderUserHome();
    await waitFor(() => expect(byCy('offer-view-cards')).toBeTruthy());
    fireEvent.click(byCy('offer-view-cards'));
    await waitFor(() => expect(byCy('offer-title').textContent).toBe('Coffee deal'));

    fireEvent.click(byCy('landing-intent-button'));
    expect(byCy('intent-panel')).toBeTruthy();
    expect(byCy('landing-intent-button').getAttribute('aria-expanded')).toBe('true');

    fireEvent.click(byCy('intent-chip-eat'));
    await waitFor(() => expect(lastNearbyParams(getSpy)?.categories).toBe('DINING,GROCERY'));

    const input = byCy('intent-text') as HTMLInputElement;
    fireEvent.change(input, { target: { value: 'coffee' } });
    fireEvent.click(byCy('intent-text-apply'));
    await waitFor(() => expect(lastNearbyParams(getSpy)?.q).toBe('coffee'));

    fireEvent.click(within(byCy('intent-panel')).getByRole('button', { name: translate('mfgBrowse.intent.clear') as string }));
    await waitFor(() => {
      const last = lastNearbyParams(getSpy);
      expect(last?.categories).toBeUndefined();
      expect(last?.q).toBeUndefined();
    });
    await waitFor(() => expect(byCy('offer-title')).toBeTruthy());
    expect(lastNearbyParams(getSpy)).toEqual(expect.objectContaining({ lat: 24.69, lon: 46.72, radius: 10000 }));
  });

  it('navigates to the offer detail route when a result card is clicked', async () => {
    vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse({ nearby: [makeOffer({ id: 42, titleEn: 'Coffee deal' })] }) } as never);

    renderUserHome();
    await waitFor(() => expect(byCy('offer-view-cards')).toBeTruthy());
    fireEvent.click(byCy('offer-view-cards'));
    await waitFor(() => expect(byCy('result-card')).toBeTruthy());

    fireEvent.click(byCy('result-card'));

    await waitFor(() => expect(screen.getByTestId('offer-detail-stub').textContent).toBe('Offer 42'));
  });

  it('shows an error alert on failure and retries the fetch when the retry button is clicked', async () => {
    const getSpy = vi
      .spyOn(axios, 'get')
      .mockRejectedValueOnce(new Error('network down'))
      .mockResolvedValueOnce({ data: makeResponse({ nearby: [makeOffer({ id: 21, titleEn: 'Coffee deal' })] }) } as never);

    renderUserHome();

    await waitFor(() => expect(screen.getByRole('alert').textContent).toContain(translate('mfgBrowse.results.error') as string));
    expect(byCy('radius-slider')).toBeTruthy();
    expect(byCy('offer-view-toggle')).toBeTruthy();
    fireEvent.click(byCy('landing-offers-retry'));

    await waitFor(() => expect(byCy('offer-map-mock')).toBeTruthy());
    fireEvent.click(byCy('offer-view-cards'));
    await waitFor(() => expect(screen.getByText('Coffee deal')).toBeTruthy());
    expect(nearbyParams(getSpy).length).toBe(2);
  });

  it('resolves every landing-browse key in both en and ar-ly locales', () => {
    for (const key of LANDING_BROWSE_KEYS) {
      const enValue = resolveKey(enBrowse, key);
      const arValue = resolveKey(arLyBrowse, key);
      expect(typeof enValue, `${key} is missing from i18n/en/mfgBrowse.json`).toBe('string');
      expect((enValue as string).trim().length, `${key} is empty in i18n/en/mfgBrowse.json`).toBeGreaterThan(0);
      expect(typeof arValue, `${key} is missing from i18n/ar-ly/mfgBrowse.json`).toBe('string');
      expect((arValue as string).trim().length, `${key} is empty in i18n/ar-ly/mfgBrowse.json`).toBeGreaterThan(0);
      expect(arValue, `${key} is not translated in i18n/ar-ly/mfgBrowse.json`).not.toBe(enValue);
    }
  });

  it('resolves every home.user key in both en and ar-ly locales', () => {
    for (const key of USER_HOME_KEYS) {
      const enValue = resolveKey(enHome, key);
      const arValue = resolveKey(arLyHome, key);
      expect(typeof enValue, `${key} is missing from i18n/en/home.json`).toBe('string');
      expect((enValue as string).trim().length, `${key} is empty in i18n/en/home.json`).toBeGreaterThan(0);
      expect(typeof arValue, `${key} is missing from i18n/ar-ly/home.json`).toBe('string');
      expect((arValue as string).trim().length, `${key} is empty in i18n/ar-ly/home.json`).toBeGreaterThan(0);
      expect(arValue, `${key} is not translated in i18n/ar-ly/home.json`).not.toBe(enValue);
    }
  });
});
