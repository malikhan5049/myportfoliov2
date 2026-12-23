import React from 'react';
import { configureStore } from '@reduxjs/toolkit';
import axios from 'axios';
import { Provider } from 'react-redux';
import { TranslatorContext, translate } from 'react-jhipster';
import { MemoryRouter, Route, Routes, useParams } from 'react-router';
import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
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
  titleAr: 'عرض قهوة',
  category: 'DINING',
  channel: 'IN_STORE',
  sourceUrl: 'https://example.test/offer-1',
  lastVerifiedAt: '2026-12-01T00:00:00Z',
  ...overrides,
});

const makeResponse = (overrides: Partial<NearbySearchResponse> = {}): NearbySearchResponse => ({
  nearby: [],
  online: [],
  centreLatitude: 24.7136,
  centreLongitude: 46.6753,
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
  'home.user.savings.title',
  'home.user.savings.empty',
  'home.user.savings.why',
  'home.user.cityNote',
];

const originalLocalStorageDescriptor = Object.getOwnPropertyDescriptor(window, 'localStorage');

beforeEach(() => {
  localStorage.clear();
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
  it('fetches nearby offers immediately on mount for the default city before any intent interaction', async () => {
    const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse() } as never);

    renderUserHome();

    await waitFor(() => expect(nearbyParams(getSpy).length).toBeGreaterThanOrEqual(1));
    expect(nearbyParams(getSpy)[0]).toEqual(expect.objectContaining({ lat: 24.7136, lon: 46.6753, radius: 10000, limit: 6 }));
  });

  it('renders offers via ResultCard, the browse-all link and the finance spine empty states', async () => {
    vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse({ nearby: [makeOffer({ id: 11, titleEn: 'Coffee deal' })] }) } as never);

    renderUserHome();

    await waitFor(() => expect(byCy('offer-title').textContent).toBe('Coffee deal'));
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
    expect(spineLinks).toHaveLength(1);
    expect(spineLinks[0].getAttribute('data-cy')).toBe('spine-savings-link');
    expect(spineLinks[0].getAttribute('href')).toBe('/mfg/plan');
    expect(byCy('spine-savings').textContent).toContain('Savings ledger');
  });

  it('renders online offers when the nearby list is empty and does not show the empty state', async () => {
    vi.spyOn(axios, 'get').mockResolvedValue({
      data: makeResponse({ nearby: [], online: [makeOffer({ id: 31, titleEn: 'Online deal', channel: 'ONLINE' })] }),
    } as never);

    renderUserHome();

    await waitFor(() => expect(screen.getByText('Online deal')).toBeTruthy());
    expect(screen.getByRole('heading', { name: translate('mfgBrowse.results.online') as string })).toBeTruthy();
    expect(byCy('result-card')).toBeTruthy();
    expect(screen.queryByText(translate('mfgBrowse.results.empty') as string)).toBeNull();
    expect(document.querySelector('[data-cy="landing-offers-empty"]')).toBeNull();
  });

  it('hides the cards/map toggle and shows a no-nearby message when nearby is empty but online offers exist', async () => {
    localStorage.setItem('mfg.browse.view', 'map');
    vi.spyOn(axios, 'get').mockResolvedValue({
      data: makeResponse({ nearby: [], online: [makeOffer({ id: 32, titleEn: 'Online deal', channel: 'ONLINE' })] }),
    } as never);

    renderUserHome();

    await waitFor(() => expect(screen.getByText('Online deal')).toBeTruthy());
    expect(document.querySelector('[data-cy="offer-view-toggle"]')).toBeNull();
    expect(document.querySelector('[data-cy="offer-view-map"]')).toBeNull();
    expect(document.querySelector('[data-cy="offer-view-cards"]')).toBeNull();
    expect(document.querySelector('[data-cy="landing-map"]')).toBeNull();
    expect(byCy('landing-nearby-empty').textContent).toBe(translate('mfgBrowse.results.nearbyEmpty') as string);
  });

  it('shows the empty state only when both nearby and online offers are empty', async () => {
    vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse({ nearby: [], online: [] }) } as never);

    renderUserHome();

    await waitFor(() => expect(byCy('landing-offers-empty')).toBeTruthy());
    expect(byCy('landing-offers-empty').textContent).toBe(translate('mfgBrowse.results.empty') as string);
  });

  it('uses the saved city on mount and refetches plus persists when the city changes', async () => {
    localStorage.setItem('mfg.browse.city', 'KHOBAR');
    const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse() } as never);

    renderUserHome();

    await waitFor(() => expect(nearbyParams(getSpy).length).toBeGreaterThanOrEqual(1));
    expect(nearbyParams(getSpy)[0]).toEqual(expect.objectContaining({ lat: 26.2172, lon: 50.1971 }));

    fireEvent.click(byCy('city-option-riyadh'));

    await waitFor(() => {
      expect(nearbyParams(getSpy).length).toBeGreaterThanOrEqual(2);
      expect(lastNearbyParams(getSpy)).toEqual(expect.objectContaining({ lat: 24.7136, lon: 46.6753 }));
    });
    expect(localStorage.getItem('mfg.browse.city')).toBe('RIYADH');
  });

  it('updates the city note with the translated label for a registry city', async () => {
    const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse() } as never);

    renderUserHome();
    await waitFor(() => expect(nearbyParams(getSpy).length).toBeGreaterThanOrEqual(1));

    fireEvent.change(byCy('city-search'), { target: { value: 'taif' } });
    fireEvent.click(byCy('city-option-taif'));

    await waitFor(() => {
      expect(byCy('landing-city-note').textContent).toContain(
        translate('home.user.cityNote', { city: translate('mfgBrowse.city.taif') }) as string,
      );
    });
    expect(localStorage.getItem('mfg.browse.city')).toBe('TAIF');
  });

  it('opens the intent panel and narrows offers by chips and free text, then clear restores the query', async () => {
    const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse({ nearby: [makeOffer()] }) } as never);

    renderUserHome();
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
  });

  it('navigates to the offer detail route when a result card is clicked', async () => {
    vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse({ nearby: [makeOffer({ id: 42, titleEn: 'Coffee deal' })] }) } as never);

    renderUserHome();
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
    fireEvent.click(byCy('landing-offers-retry'));

    await waitFor(() => expect(screen.getByText('Coffee deal')).toBeTruthy());
    expect(nearbyParams(getSpy).length).toBe(2);
  });

  it('defaults to the cards view with the map hidden', async () => {
    vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse({ nearby: [makeOffer({ id: 51 })] }) } as never);

    renderUserHome();

    await waitFor(() => expect(byCy('landing-offers')).toBeTruthy());
    expect(byCy('offer-view-cards').getAttribute('aria-pressed')).toBe('true');
    expect(byCy('offer-view-map').getAttribute('aria-pressed')).toBe('false');
    expect(document.querySelector('[data-cy="offer-map-mock"]')).toBeNull();
  });

  it('toggles to map with nearby offers and the city centre, persists the choice, and keeps online offers', async () => {
    vi.spyOn(axios, 'get').mockResolvedValue({
      data: makeResponse({
        nearby: [makeOffer({ id: 61, titleEn: 'Nearby coffee' }), makeOffer({ id: 62, titleEn: 'Nearby brunch' })],
        online: [makeOffer({ id: 63, titleEn: 'Online deal', channel: 'ONLINE' })],
      }),
    } as never);

    renderUserHome();
    await waitFor(() => expect(byCy('landing-offers')).toBeTruthy());

    fireEvent.click(byCy('offer-view-map'));

    await waitFor(() => expect(byCy('offer-map-mock')).toBeTruthy());
    expect(localStorage.getItem('mfg.browse.view')).toBe('map');
    expect(byCy('offer-map-mock').getAttribute('data-offers')).toBe('2');
    expect(byCy('offer-map-mock').getAttribute('data-lat')).toBe('24.7136');
    expect(byCy('offer-map-mock').getAttribute('data-lon')).toBe('46.6753');
    expect(document.querySelector('[data-cy="landing-offers"]')).toBeNull();
    expect(byCy('offer-view-map').getAttribute('aria-pressed')).toBe('true');
    expect(byCy('landing-offers-online').textContent).toContain('Online deal');

    fireEvent.click(byCy('offer-view-cards'));

    await waitFor(() => expect(byCy('landing-offers')).toBeTruthy());
    expect(localStorage.getItem('mfg.browse.view')).toBe('cards');
    expect(document.querySelector('[data-cy="offer-map-mock"]')).toBeNull();
    expect(byCy('offer-view-cards').getAttribute('aria-pressed')).toBe('true');
  });

  it('renders the map initially when the remembered view is map', async () => {
    localStorage.setItem('mfg.browse.view', 'map');
    vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse({ nearby: [makeOffer({ id: 71 })] }) } as never);

    renderUserHome();

    await waitFor(() => expect(byCy('offer-map-mock')).toBeTruthy());
    expect(byCy('offer-map-mock').getAttribute('data-offers')).toBe('1');
    expect(byCy('offer-map-mock').getAttribute('data-lat')).toBe('24.7136');
    expect(byCy('offer-map-mock').getAttribute('data-lon')).toBe('46.6753');
    expect(document.querySelector('[data-cy="landing-offers"]')).toBeNull();
  });

  it('defaults to cards and toggles without crashing when accessing window.localStorage throws', async () => {
    vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse({ nearby: [makeOffer({ id: 88 })] }) } as never);
    Object.defineProperty(window, 'localStorage', {
      configurable: true,
      get() {
        throw new Error('storage blocked');
      },
    });

    renderUserHome();

    await waitFor(() => expect(byCy('landing-offers')).toBeTruthy());
    expect(byCy('offer-view-cards').getAttribute('aria-pressed')).toBe('true');
    expect(byCy('offer-view-map').getAttribute('aria-pressed')).toBe('false');

    fireEvent.click(byCy('offer-view-map'));
    await waitFor(() => expect(byCy('offer-map-mock')).toBeTruthy());

    fireEvent.click(byCy('offer-view-cards'));
    await waitFor(() => expect(byCy('landing-offers')).toBeTruthy());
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
