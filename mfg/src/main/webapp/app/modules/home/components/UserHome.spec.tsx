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
import arLyMfgHome from '../../../../i18n/ar-ly/mfgHome.json';
import enBrowse from '../../../../i18n/en/mfgBrowse.json';
import enHome from '../../../../i18n/en/home.json';
import enMfgHome from '../../../../i18n/en/mfgHome.json';
import type { NearbySearchResponse, OfferSummary } from '../../browse/api/types';
import { CITY_CENTRES, DEFAULT_CITY } from '../../browse/location';
import { UserHome } from './UserHome';

vi.mock('../../browse/components/OfferMap', async () => {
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
  titleAr: 'عرض القهوة',
  category: 'DINING',
  channel: 'IN_STORE',
  sourceUrl: 'https://example.test/offer-1',
  lastVerifiedAt: '2026-12-01T00:00:00Z',
  ...overrides,
});

const makeAnchoredOnlineOffer = (id = 102, titleEn = 'Matched online offer'): OfferSummary =>
  makeOffer({
    id,
    titleEn,
    channel: 'ONLINE',
    distanceMetres: 820,
    match: {
      method: 'BRAND',
      reasonCode: 'BRAND_NEARBY',
      confidence: 0.9,
      restriction: 'NONE',
      anchor: {
        type: 'BUSINESS',
        businessPlaceId: 700,
        nameEn: 'LuLu',
        nameAr: 'لولو',
        latitude: 24.8,
        longitude: 46.7,
        source: 'OSM',
      },
    },
  });

const makeResponse = (overrides: Partial<NearbySearchResponse> = {}): NearbySearchResponse => ({
  nearby: [],
  online: [],
  unmatched: [],
  centreLatitude: 24.69,
  centreLongitude: 46.72,
  radiusMetres: 10000,
  total: 0,
  returned: 0,
  hasMore: false,
  nextOffset: 0,
  marketResolved: true,
  resolvedCountry: 'SA',
  taxonomyVersion: 1,
  applied: { category: [], offerTypes: [], merchantIds: [], issuers: [] },
  facets: { domain: [], offerType: [] },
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

const SEARCH_INTENT_URL = '/services/mfg/api/public/offers/search-intent';

const searchIntentParams = (spy: { mock: { calls: readonly (readonly unknown[])[] } }): Record<string, unknown>[] =>
  spy.mock.calls
    .filter(call => call[0] === SEARCH_INTENT_URL)
    .map(call => {
      const config = call[1] as { params?: Record<string, unknown> } | undefined;
      return config?.params ?? {};
    });

const lastSearchIntentParams = (spy: { mock: { calls: readonly (readonly unknown[])[] } }): Record<string, unknown> | undefined => {
  const params = searchIntentParams(spy);
  return params[params.length - 1];
};

const makeIntentResponse = (overrides: Partial<NearbySearchResponse> = {}) => ({
  query: 'coffee',
  intent: {
    categories: [],
    keywords: 'coffee',
    latitude: 24.69,
    longitude: 46.72,
    radiusMetres: 10000,
    minPrice: null,
    maxPrice: null,
    countryCode: 'SA',
  },
  results: makeResponse(overrides),
});

const byCy = (cy: string): HTMLElement => {
  const element = document.querySelector(`[data-cy="${cy}"]`);
  if (!element) {
    throw new Error(`Missing element with data-cy="${cy}"`);
  }
  return element as HTMLElement;
};

const fallbackNotice = (): HTMLElement | null => document.querySelector('[data-testid="location-fallback-notice"]');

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

const MFG_HOME_KEYS = [
  'mfgHome.matchedOffers',
  'mfgHome.moreOffers',
  'mfgHome.offlineHint',
  'mfgHome.noMatchedTitle',
  'mfgHome.noMatchedHint',
  'mfgHome.clusterPopupMore',
  'mfgHome.clusterCount',
];

const LANDING_BROWSE_KEYS = [
  'mfgBrowse.location.fallback',
  'mfgBrowse.location.useMyLocation',
  'mfgBrowse.radius.label',
  'mfgBrowse.radius.ariaLabel',
  'mfgBrowse.radius.value',
  'mfgBrowse.results.widenRadiusHint',
  'mfgBrowse.results.loading',
  'mfgBrowse.results.error',
  'mfgBrowse.results.retry',
  'mfgBrowse.map.loading',
  'mfgBrowse.map.offerPin',
  'mfgBrowse.map.close',
  'mfgBrowse.attribution.osm',
  'mfgBrowse.offer.sourceCredit',
];

const expectLocaleKeys = (keys: string[], enBundle: unknown, arBundle: unknown, enFile: string, arFile: string) => {
  for (const key of keys) {
    const enValue = resolveKey(enBundle, key);
    const arValue = resolveKey(arBundle, key);
    expect(typeof enValue, `${key} is missing from ${enFile}`).toBe('string');
    expect((enValue as string).trim().length, `${key} is empty in ${enFile}`).toBeGreaterThan(0);
    expect(typeof arValue, `${key} is missing from ${arFile}`).toBe('string');
    expect((arValue as string).trim().length, `${key} is empty in ${arFile}`).toBeGreaterThan(0);
    expect(arValue, `${key} is not translated in ${arFile}`).not.toBe(enValue);
  }
};

const originalLocalStorageDescriptor = Object.getOwnPropertyDescriptor(window, 'localStorage');

beforeEach(() => {
  localStorage.clear();
  installGeolocation();
  TranslatorContext.registerTranslations('en', { ...enHome, ...enBrowse, ...enMfgHome });
  TranslatorContext.registerTranslations('ar-ly', { ...arLyHome, ...arLyBrowse, ...arLyMfgHome });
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

  it('does not render the all-cities picker, the view toggle or the footer city note on the landing page', async () => {
    vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse({ nearby: [makeOffer({ id: 11, titleEn: 'Coffee deal' })] }) } as never);

    renderUserHome();

    await waitFor(() => expect(byCy('offer-map-mock')).toBeTruthy());
    expect(document.querySelector('[data-cy="city-search"]')).toBeNull();
    expect(document.querySelector('[data-cy="location-picker"]')).toBeNull();
    expect(document.querySelector('[data-cy="offer-view-toggle"]')).toBeNull();
    expect(document.querySelector('[data-cy="offer-view-cards"]')).toBeNull();
    expect(document.querySelector('[data-cy="offer-view-map"]')).toBeNull();
    expect(document.querySelector('[data-cy="landing-city-note"]')).toBeNull();
    expect(screen.queryByRole('button', { name: translate('mfgBrowse.city.riyadh') as string })).toBeNull();
    expect(screen.queryByRole('button', { name: translate('mfgBrowse.city.khobar') as string })).toBeNull();
    expect(screen.queryByRole('button', { name: translate('mfgBrowse.location.useMyLocation') as string })).toBeNull();
  });

  it('renders offers, the browse-all link, matched cards and the finance spine empty states', async () => {
    vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse({ nearby: [makeOffer({ id: 11, titleEn: 'Coffee deal' })] }) } as never);

    renderUserHome();

    await waitFor(() => expect(byCy('offer-map-mock')).toBeTruthy());
    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe('Welcome back, Sara');
    expect(screen.getByRole('heading', { level: 2, name: 'Nearby offers' })).toBeTruthy();
    const browseAll = screen.getByRole('link', { name: /Browse all offers/ });
    expect(browseAll.getAttribute('href')).toBe('/mfg/browse');

    expect(screen.getByRole('heading', { level: 3, name: 'Matched offers' })).toBeTruthy();
    expect(within(byCy('landing-matched-offers')).getByText('Coffee deal')).toBeTruthy();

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

  it('keeps the map as the only home view with a 1-50 km radius slider, 10 km default and preview limit 6', async () => {
    const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse({ nearby: [makeOffer({ id: 71 })] }) } as never);

    renderUserHome();

    await waitFor(() => expect(byCy('offer-map-mock')).toBeTruthy());
    expect(nearbyParams(getSpy)[0]).toEqual(expect.objectContaining({ radius: 10000, limit: 6 }));

    const slider = byCy('radius-slider') as HTMLInputElement;
    expect(slider.getAttribute('type')).toBe('range');
    expect(slider.min).toBe('1');
    expect(slider.max).toBe('50');
    expect(slider.step).toBe('1');
    expect(slider.value).toBe('10');
    expect(slider.getAttribute('aria-label')).toBe(translate('mfgBrowse.radius.ariaLabel'));
    expect(slider.getAttribute('aria-valuetext')).toBe(translate('mfgBrowse.radius.label', { km: 10 }));
    expect(byCy('landing-radius-control').textContent).toContain(translate('mfgBrowse.radius.label', { km: 10 }));
    const control = byCy('landing-radius-control');
    expect(control.querySelector('.mfg-radius-slider')).toBeTruthy();
    expect(byCy('radius-value').textContent).toBe(translate('mfgBrowse.radius.value', { km: 10 }));
    expect(control.querySelector('.mfg-radius-slider__scale')?.textContent).toContain(translate('mfgBrowse.radius.value', { km: 1 }));
    expect(control.querySelector('.mfg-radius-slider__scale')?.textContent).toContain(translate('mfgBrowse.radius.value', { km: 50 }));
    expect(slider.classList.contains('mfg-radius-slider__input')).toBe(true);
    expect(slider.style.getPropertyValue('--mfg-radius-progress')).toBe(`${((10 - 1) / (50 - 1)) * 100}%`);
    expect(byCy('offer-map-mock').getAttribute('data-radius')).toBe('10000');
    expect(document.querySelector('[data-cy="offer-view-toggle"]')).toBeNull();
    expect(document.querySelector('[data-cy="offer-view-map"]')).toBeNull();
    expect(document.querySelector('[data-cy="offer-view-cards"]')).toBeNull();

    fireEvent.change(slider, { target: { value: '50' } });

    await waitFor(() => expect(lastNearbyParams(getSpy)).toEqual(expect.objectContaining({ radius: 50000, limit: 6 })));
    expect(slider.value).toBe('50');
    expect(slider.getAttribute('aria-valuetext')).toBe(translate('mfgBrowse.radius.label', { km: 50 }));
    expect(byCy('radius-value').textContent).toBe(translate('mfgBrowse.radius.value', { km: 50 }));
    expect(slider.style.getPropertyValue('--mfg-radius-progress')).toBe('100%');
    await waitFor(() => expect(byCy('offer-map-mock').getAttribute('data-radius')).toBe('50000'));
    expect(nearbyParams(getSpy)[0]).toEqual(expect.objectContaining({ lat: 24.69, lon: 46.72, limit: 6 }));

    fireEvent.change(slider, { target: { value: '1' } });
    await waitFor(() => expect(lastNearbyParams(getSpy)).toEqual(expect.objectContaining({ radius: 1000, limit: 6 })));
    await waitFor(() => expect(byCy('offer-map-mock').getAttribute('data-radius')).toBe('1000'));
  });

  it('renders nearby matched offers (including matched online) on the map and cards below, and online/unmatched only under More offers', async () => {
    vi.spyOn(axios, 'get').mockResolvedValue({
      data: makeResponse({
        nearby: [makeOffer({ id: 101, titleEn: 'Matched store offer' }), makeAnchoredOnlineOffer(102, 'Matched online offer')],
        online: [makeOffer({ id: 201, titleEn: 'Online only deal', channel: 'ONLINE', anchorType: 'NONE' })],
        unmatched: [makeOffer({ id: 301, titleEn: 'Unmatched other deal', anchorType: 'NONE' })],
      }),
    } as never);

    renderUserHome();

    await waitFor(() => expect(byCy('offer-map-mock')).toBeTruthy());
    const map = byCy('offer-map-mock');
    expect(map.getAttribute('data-offers')).toBe('2');
    expect(map.getAttribute('data-offer-ids')).toBe('101,102');

    const matchedSection = byCy('landing-matched-offers');
    expect(screen.getByRole('heading', { level: 3, name: 'Matched offers' })).toBeTruthy();
    expect(within(matchedSection).getByText('Matched store offer')).toBeTruthy();
    expect(within(matchedSection).getByText('Matched online offer')).toBeTruthy();
    expect(within(matchedSection).queryByText('Online only deal')).toBeNull();
    expect(within(matchedSection).queryByText('Unmatched other deal')).toBeNull();

    const moreSection = byCy('landing-more-offers');
    expect(screen.getByRole('heading', { level: 3, name: 'More offers' })).toBeTruthy();
    expect(byCy('landing-offline-hint').textContent).toBe(translate('mfgHome.offlineHint') as string);
    expect(within(moreSection).getByText('Online only deal')).toBeTruthy();
    expect(within(moreSection).getByText('Unmatched other deal')).toBeTruthy();
    expect(within(moreSection).queryByText('Matched store offer')).toBeNull();
    expect(within(moreSection).queryByText('Matched online offer')).toBeNull();
    expect(map.getAttribute('data-offer-ids')).not.toContain('201');
    expect(map.getAttribute('data-offer-ids')).not.toContain('301');
  });

  it('falls back to Riyadh with the approximate notice when geolocation is denied and retries on demand', async () => {
    let attempt = 0;
    const getCurrentPosition = installGeolocation((success, error) => {
      attempt += 1;
      if (attempt === 1) {
        error?.(new Error('denied'));
        return;
      }
      success({ coords: { latitude: 24.5, longitude: 46.55 } });
    });
    const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse() } as never);

    renderUserHome();

    await waitFor(() => expect(byCy('offer-map-mock')).toBeTruthy());
    expect(fallbackNotice()).toBeTruthy();
    expect(fallbackNotice()?.textContent).toContain(translate('mfgBrowse.location.fallback') as string);
    expect(document.querySelector('[data-cy="landing-location-needed"]')).toBeNull();
    const riyadh = CITY_CENTRES[DEFAULT_CITY];
    expect(lastNearbyParams(getSpy)).toEqual(expect.objectContaining({ lat: riyadh.lat, lon: riyadh.lon, radius: 10000, limit: 6 }));
    expect(byCy('offer-map-mock').getAttribute('data-lat')).toBe(String(riyadh.lat));
    expect(byCy('offer-map-mock').getAttribute('data-lon')).toBe(String(riyadh.lon));

    fireEvent.click(byCy('location-fallback-retry'));

    await waitFor(() => expect(lastNearbyParams(getSpy)).toEqual(expect.objectContaining({ lat: 24.5, lon: 46.55, radius: 10000 })));
    expect(getCurrentPosition).toHaveBeenCalledTimes(2);
    await waitFor(() => expect(fallbackNotice()).toBeNull());
    await waitFor(() => expect(byCy('offer-map-mock').getAttribute('data-lat')).toBe('24.5'));
    expect(byCy('offer-map-mock').getAttribute('data-lon')).toBe('46.55');
  });

  it('falls back to Riyadh with the approximate notice when geolocation is unavailable', async () => {
    removeGeolocation();
    const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse() } as never);

    renderUserHome();

    await waitFor(() => expect(byCy('offer-map-mock')).toBeTruthy());
    expect(fallbackNotice()).toBeTruthy();
    expect(byCy('location-fallback-retry').textContent).toBe(translate('mfgBrowse.location.useMyLocation'));
    const riyadh = CITY_CENTRES[DEFAULT_CITY];
    expect(lastNearbyParams(getSpy)).toEqual(expect.objectContaining({ lat: riyadh.lat, lon: riyadh.lon }));
    expect(document.querySelector('[data-cy="landing-location-needed"]')).toBeNull();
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

  it('renders the map even when no offers exist, with a compact empty overlay and no view toggle', async () => {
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
    expect(emptyBanner.textContent).toContain(translate('mfgHome.noMatchedTitle'));
    expect(emptyBanner.textContent).toContain(translate('mfgHome.noMatchedHint'));
    expect(byCy('landing-widen-hint').textContent).toBe(translate('mfgBrowse.results.widenRadiusHint'));
    expect(byCy('radius-slider')).toBeTruthy();
    expect(document.querySelector('[data-cy="offer-view-toggle"]')).toBeNull();
    expect(document.querySelector('[data-cy="offer-view-map"]')).toBeNull();
    expect(document.querySelector('[data-cy="offer-view-cards"]')).toBeNull();
    expect(document.querySelector('[data-cy="landing-matched-offers"]')).toBeNull();
    expect(document.querySelector('[data-cy="landing-more-offers"]')).toBeNull();
  });

  it('shows an explanatory empty map state without fabricated pins when no business matches exist', async () => {
    vi.spyOn(axios, 'get').mockResolvedValue({
      data: makeResponse({ nearby: [], online: [makeOffer({ id: 31, titleEn: 'Online deal', channel: 'ONLINE' })] }),
    } as never);

    renderUserHome();

    await waitFor(() => expect(screen.getByText('Online deal')).toBeTruthy());
    expect(byCy('offer-map-mock').getAttribute('data-offers')).toBe('0');
    expect(byCy('offer-map-mock').getAttribute('data-offer-ids')).toBe('');
    expect(byCy('offer-map-mock').getAttribute('data-radius')).toBe('10000');
    const emptyBanner = byCy('landing-offers-empty');
    expect(emptyBanner.textContent).toContain(translate('mfgHome.noMatchedTitle'));
    expect(emptyBanner.textContent).toContain(translate('mfgHome.noMatchedHint'));
    expect(byCy('landing-widen-hint').textContent).toBe(translate('mfgBrowse.results.widenRadiusHint'));
    expect(document.querySelector('[data-cy="landing-matched-offers"]')).toBeNull();

    const moreSection = byCy('landing-more-offers');
    expect(within(moreSection).getByText('Online deal')).toBeTruthy();
    expect(screen.getByRole('heading', { level: 3, name: 'More offers' })).toBeTruthy();
    expect(document.querySelector('[data-cy="offer-view-toggle"]')).toBeNull();
    expect(document.querySelector('[data-cy="landing-nearby-empty"]')).toBeNull();
  });

  it('renders the map centred on the user coordinates and matched cards below even when a cards view preference was stored', async () => {
    localStorage.setItem('mfg.browse.view', 'cards');
    vi.spyOn(axios, 'get').mockResolvedValue({
      data: makeResponse({ nearby: [makeOffer({ id: 51, titleEn: 'Nearby coffee' })] }),
    } as never);

    renderUserHome();

    await waitFor(() => expect(byCy('offer-map-mock')).toBeTruthy());
    expect(document.querySelector('[data-cy="offer-view-toggle"]')).toBeNull();
    expect(byCy('offer-map-mock').getAttribute('data-lat')).toBe('24.69');
    expect(byCy('offer-map-mock').getAttribute('data-lon')).toBe('46.72');
    expect(byCy('offer-map-mock').getAttribute('data-offers')).toBe('1');
    expect(within(byCy('landing-matched-offers')).getByText('Nearby coffee')).toBeTruthy();
    expect(localStorage.getItem('mfg.browse.view')).toBe('cards');
  });

  it('renders the map without touching localStorage and exposes no view toggle', async () => {
    vi.spyOn(axios, 'get').mockResolvedValue({
      data: makeResponse({
        nearby: [makeOffer({ id: 61, titleEn: 'Nearby coffee' }), makeOffer({ id: 62, titleEn: 'Nearby brunch' })],
        online: [makeOffer({ id: 63, titleEn: 'Online deal', channel: 'ONLINE' })],
      }),
    } as never);

    renderUserHome();
    await waitFor(() => expect(byCy('offer-map-mock')).toBeTruthy());
    expect(localStorage.getItem('mfg.browse.view')).toBeNull();
    expect(document.querySelector('[data-cy="offer-view-toggle"]')).toBeNull();
    expect(byCy('offer-map-mock').getAttribute('data-offers')).toBe('2');
    expect(byCy('offer-map-mock').getAttribute('data-lat')).toBe('24.69');
    expect(byCy('offer-map-mock').getAttribute('data-lon')).toBe('46.72');
    const matchedSection = byCy('landing-matched-offers');
    expect(within(matchedSection).getByText('Nearby coffee')).toBeTruthy();
    expect(within(matchedSection).getByText('Nearby brunch')).toBeTruthy();
    expect(within(matchedSection).queryByText('Online deal')).toBeNull();
    const moreSection = byCy('landing-more-offers');
    expect(within(moreSection).getByText('Online deal')).toBeTruthy();
    expect(localStorage.getItem('mfg.browse.view')).toBeNull();
  });

  it('renders the map without crashing when accessing window.localStorage throws', async () => {
    vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse({ nearby: [makeOffer({ id: 88 })] }) } as never);
    Object.defineProperty(window, 'localStorage', {
      configurable: true,
      get() {
        throw new Error('storage blocked');
      },
    });

    renderUserHome();

    await waitFor(() => expect(byCy('offer-map-mock')).toBeTruthy());
    expect(byCy('offer-map-mock').getAttribute('data-offers')).toBe('1');
    expect(within(byCy('landing-matched-offers')).getByText('Coffee deal')).toBeTruthy();
    expect(document.querySelector('[data-cy="offer-view-toggle"]')).toBeNull();
    expect(document.querySelector('[data-cy="offer-view-map"]')).toBeNull();
    expect(document.querySelector('[data-cy="offer-view-cards"]')).toBeNull();
  });

  it('opens the intent panel, narrows nearby offers by chips, uses search intent for free text, and clear restores the query', async () => {
    const getSpy = vi.spyOn(axios, 'get').mockImplementation((url: string) =>
      Promise.resolve({
        data:
          url === SEARCH_INTENT_URL
            ? makeIntentResponse({ nearby: [makeOffer({ id: 9, titleEn: 'Intent coffee deal' })] })
            : makeResponse({ nearby: [makeOffer()] }),
      } as never),
    );

    renderUserHome();
    await waitFor(() => expect(byCy('offer-map-mock')).toBeTruthy());

    fireEvent.click(byCy('landing-intent-button'));
    expect(byCy('intent-panel')).toBeTruthy();
    expect(byCy('landing-intent-button').getAttribute('aria-expanded')).toBe('true');

    fireEvent.click(byCy('intent-chip-eat'));
    await waitFor(() => expect(lastNearbyParams(getSpy)?.category).toBe('food_drink'));

    const input = byCy('intent-text') as HTMLInputElement;
    fireEvent.change(input, { target: { value: 'coffee' } });
    fireEvent.click(byCy('intent-text-apply'));
    await waitFor(() =>
      expect(lastSearchIntentParams(getSpy)).toEqual({
        q: 'coffee',
        lat: 24.69,
        lon: 46.72,
        radius: 10000,
        limit: 6,
      }),
    );
    await waitFor(() => expect(within(byCy('landing-matched-offers')).getByText('Intent coffee deal')).toBeTruthy());

    fireEvent.click(within(byCy('intent-panel')).getByRole('button', { name: translate('mfgBrowse.intent.clear') as string }));
    await waitFor(() => {
      const last = lastNearbyParams(getSpy);
      expect(last?.category).toBeUndefined();
      expect(last?.q).toBeUndefined();
    });
    expect(lastNearbyParams(getSpy)).toEqual(expect.objectContaining({ lat: 24.69, lon: 46.72, radius: 10000 }));
    expect(byCy('offer-map-mock')).toBeTruthy();
  });

  it('sends natural-language search text unchanged to the search-intent endpoint and renders nearby, online and unmatched results', async () => {
    const getSpy = vi.spyOn(axios, 'get').mockImplementation((url: string) =>
      Promise.resolve({
        data:
          url === SEARCH_INTENT_URL
            ? makeIntentResponse({
                nearby: [makeOffer({ id: 401, titleEn: 'Intent nearby deal' })],
                online: [makeOffer({ id: 402, titleEn: 'Intent online deal', channel: 'ONLINE', anchorType: 'NONE' })],
                unmatched: [makeOffer({ id: 403, titleEn: 'Intent unmatched deal', anchorType: 'NONE' })],
              })
            : makeResponse({ nearby: [makeOffer({ id: 400, titleEn: 'Default nearby deal' })] }),
      } as never),
    );

    renderUserHome();
    await waitFor(() => expect(byCy('offer-map-mock')).toBeTruthy());
    const nearbyCallsBefore = nearbyParams(getSpy).length;

    fireEvent.click(byCy('landing-intent-button'));
    fireEvent.change(byCy('intent-text') as HTMLInputElement, { target: { value: 'coffee under 50 riyals' } });
    fireEvent.click(byCy('intent-text-apply'));

    await waitFor(() =>
      expect(lastSearchIntentParams(getSpy)).toEqual({
        q: 'coffee under 50 riyals',
        lat: 24.69,
        lon: 46.72,
        radius: 10000,
        limit: 6,
      }),
    );
    expect(searchIntentParams(getSpy)).toHaveLength(1);
    expect(nearbyParams(getSpy)).toHaveLength(nearbyCallsBefore);

    await waitFor(() => expect(byCy('offer-map-mock').getAttribute('data-offer-ids')).toBe('401'));
    const matchedSection = byCy('landing-matched-offers');
    expect(within(matchedSection).getByText('Intent nearby deal')).toBeTruthy();
    expect(within(matchedSection).queryByText('Default nearby deal')).toBeNull();
    const moreSection = byCy('landing-more-offers');
    expect(within(moreSection).getByText('Intent online deal')).toBeTruthy();
    expect(within(moreSection).getByText('Intent unmatched deal')).toBeTruthy();
  });

  it('shows the error alert when the search-intent endpoint rejects the request', async () => {
    vi.spyOn(axios, 'get').mockImplementation((url: string) =>
      url === SEARCH_INTENT_URL
        ? Promise.reject(new Error('search intent bad request'))
        : Promise.resolve({ data: makeResponse() } as never),
    );

    renderUserHome();
    await waitFor(() => expect(byCy('offer-map-mock')).toBeTruthy());

    fireEvent.click(byCy('landing-intent-button'));
    fireEvent.change(byCy('intent-text') as HTMLInputElement, { target: { value: 'coffee' } });
    fireEvent.click(byCy('intent-text-apply'));

    await waitFor(() => expect(screen.getByRole('alert').textContent).toContain(translate('mfgBrowse.results.error') as string));
  });

  it('shows an error alert on failure and retries the fetch when the retry button is clicked', async () => {
    const getSpy = vi
      .spyOn(axios, 'get')
      .mockRejectedValueOnce(new Error('network down'))
      .mockResolvedValueOnce({ data: makeResponse({ nearby: [makeOffer({ id: 21, titleEn: 'Coffee deal' })] }) } as never);

    renderUserHome();

    await waitFor(() => expect(screen.getByRole('alert').textContent).toContain(translate('mfgBrowse.results.error') as string));
    expect(byCy('radius-slider')).toBeTruthy();
    expect(document.querySelector('[data-cy="offer-view-toggle"]')).toBeNull();
    fireEvent.click(byCy('landing-offers-retry'));

    await waitFor(() => expect(byCy('offer-map-mock').getAttribute('data-offers')).toBe('1'));
    expect(nearbyParams(getSpy).length).toBe(2);
  });

  it('resolves every mfgHome and mfgBrowse key in both en and ar-ly locales', () => {
    expectLocaleKeys(MFG_HOME_KEYS, enMfgHome, arLyMfgHome, 'i18n/en/mfgHome.json', 'i18n/ar-ly/mfgHome.json');
    expectLocaleKeys(LANDING_BROWSE_KEYS, enBrowse, arLyBrowse, 'i18n/en/mfgBrowse.json', 'i18n/ar-ly/mfgBrowse.json');
  });

  it('resolves every home.user key in both en and ar-ly locales', () => {
    expectLocaleKeys(USER_HOME_KEYS, enHome, arLyHome, 'i18n/en/home.json', 'i18n/ar-ly/home.json');
  });
});
