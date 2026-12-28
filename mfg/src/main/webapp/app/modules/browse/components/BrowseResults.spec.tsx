import React from 'react';
import { configureStore } from '@reduxjs/toolkit';
import axios from 'axios';
import { Provider } from 'react-redux';
import { TranslatorContext, translate } from 'react-jhipster';
import { MemoryRouter, Route, Routes } from 'react-router';
import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import localeReducer from 'app/shared/reducers/locale';

import arBrowse from '../../../../i18n/ar-ly/mfgBrowse.json';
import enBrowse from '../../../../i18n/en/mfgBrowse.json';
import type { NearbySearchResponse, OfferSummary } from '../api/types';
import browseReducer from '../store/browse-slice';
import BrowseResults from './BrowseResults';
import ResultCard from './ResultCard';

vi.mock('./OfferMap', async () => {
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

const nearCityLabel = (city: 'riyadh' | 'khobar'): string =>
  translate('mfgBrowse.nearCitySetLocation', { city: translate(`mfgBrowse.city.${city}`) }) as string;

const installGeolocation = (
  getCurrentPosition?: (
    success: (position: { coords: { latitude: number; longitude: number } }) => void,
    error?: (reason: unknown) => void,
  ) => void,
) => {
  Object.defineProperty(navigator, 'geolocation', {
    value: getCurrentPosition ? { getCurrentPosition: vi.fn(getCurrentPosition) } : undefined,
    configurable: true,
  });
};

const renderResults = () => {
  const store = configureStore({ reducer: { browse: browseReducer, locale: localeReducer } });
  return render(
    <Provider store={store}>
      <MemoryRouter initialEntries={['/browse']}>
        <Routes>
          <Route path="/browse/*" element={<BrowseResults />} />
        </Routes>
      </MemoryRouter>
    </Provider>,
  );
};

const originalLocalStorageDescriptor = Object.getOwnPropertyDescriptor(window, 'localStorage');

beforeEach(() => {
  localStorage.clear();
  TranslatorContext.registerTranslations('en', enBrowse);
  TranslatorContext.registerTranslations('ar-ly', arBrowse);
  TranslatorContext.setLocale('en');
  installGeolocation(undefined);
  vi.spyOn(axios, 'post').mockImplementation((url: string, body?: unknown) => {
    if (url === '/services/mfg/api/identity/anonymous') {
      return Promise.resolve({ data: { userKey: 'anon:test' } } as never);
    }
    const feature = (body as { feature?: string } | undefined)?.feature ?? 'map_session';
    return Promise.resolve({
      data: {
        allowed: true,
        feature,
        costUnits: 1,
        used: 1,
        limit: 120,
        earnedCredits: 0,
        remaining: 119,
        periodStart: '2026-12-01T00:00:00Z',
        periodEnd: '2027-01-01T00:00:00Z',
      },
    } as never);
  });
});

afterEach(() => {
  vi.restoreAllMocks();
  if (originalLocalStorageDescriptor) {
    Object.defineProperty(window, 'localStorage', originalLocalStorageDescriptor);
  } else {
    Reflect.deleteProperty(window, 'localStorage');
  }
  localStorage.clear();
  TranslatorContext.setLocale('en');
});

describe('BrowseResults', () => {
  it('paints_results_without_a_gate_and_shows_default_city_label', async () => {
    const response = makeResponse({ nearby: [makeOffer({ id: 1, distanceMetres: 800 })] });
    const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: response } as never);

    renderResults();

    expect(byCy('browse-results')).toBeTruthy();
    expect(screen.getByRole('button', { name: translate('mfgBrowse.city.riyadh') })).toBeTruthy();
    expect(screen.getByRole('button', { name: translate('mfgBrowse.city.khobar') })).toBeTruthy();
    expect(screen.getByRole('button', { name: translate('mfgBrowse.location.useMyLocation') })).toBeTruthy();

    fireEvent.click(byCy('offer-view-cards'));
    await waitFor(() => expect(screen.getByText('Coffee deal')).toBeTruthy());

    const params = nearbyParams(getSpy);
    expect(params.length).toBe(1);
    expect(params[0]).toEqual(expect.objectContaining({ lat: 24.7136, lon: 46.6753, radius: 10000 }));
    expect(byCy('location-label').textContent).toBe(nearCityLabel('riyadh'));
  });

  it('uses_last_chosen_city_and_labels_it', async () => {
    localStorage.setItem('mfg.browse.city', 'KHOBAR');
    const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse({ nearby: [makeOffer()] }) } as never);

    renderResults();

    await waitFor(() => expect(nearbyParams(getSpy).length).toBeGreaterThan(0));
    const params = nearbyParams(getSpy);
    expect(params[0]).toEqual(expect.objectContaining({ lat: 26.2172, lon: 50.1971, radius: 10000 }));
    expect(byCy('location-label').textContent).toContain(translate('mfgBrowse.city.khobar'));
  });

  it('geolocation_refines_and_removes_default_label', async () => {
    const getSpy = vi
      .spyOn(axios, 'get')
      .mockResolvedValue({ data: makeResponse({ nearby: [makeOffer({ id: 3, distanceMetres: 500 })] }) } as never);
    installGeolocation(success => success({ coords: { latitude: 24.69, longitude: 46.72 } }));

    renderResults();

    await waitFor(() => {
      const params = nearbyParams(getSpy);
      expect(params.length).toBeGreaterThanOrEqual(2);
      expect(params[params.length - 1]).toEqual(expect.objectContaining({ lat: 24.69, lon: 46.72, radius: 10000 }));
    });

    const geolocation = (navigator as unknown as { geolocation: { getCurrentPosition: ReturnType<typeof vi.fn> } }).geolocation;
    expect(geolocation.getCurrentPosition).toHaveBeenCalledWith(
      expect.any(Function),
      expect.any(Function),
      expect.objectContaining({ timeout: 5000, maximumAge: 300000 }),
    );
    const label = byCy('location-label').textContent;
    expect(label).not.toBe(nearCityLabel('riyadh'));
    expect(label).toBe(translate('mfgBrowse.city.riyadh'));
    fireEvent.click(byCy('offer-view-cards'));
    await waitFor(() => expect(byCy('result-card')).toBeTruthy());
  });

  it('geolocation_denied_keeps_default_city_label_without_blocking_results', async () => {
    const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse({ nearby: [makeOffer({ id: 5 })] }) } as never);
    installGeolocation((_success, error) => error?.({ code: 1, message: 'denied' }));

    renderResults();
    fireEvent.click(byCy('offer-view-cards'));

    await waitFor(() => expect(screen.getByText('Coffee deal')).toBeTruthy());
    expect(byCy('location-label').textContent).toBe(nearCityLabel('riyadh'));
    expect(nearbyParams(getSpy).length).toBe(1);
    expect(byCy('result-card')).toBeTruthy();
  });

  it('manual_city_picker_updates_centre_and_persists', async () => {
    const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse({ nearby: [makeOffer()] }) } as never);

    renderResults();
    await waitFor(() => expect(nearbyParams(getSpy).length).toBe(1));

    fireEvent.click(screen.getByRole('button', { name: translate('mfgBrowse.city.khobar') }));

    await waitFor(() => {
      expect(lastNearbyParams(getSpy)).toEqual(expect.objectContaining({ lat: 26.2172, lon: 50.1971, radius: 10000 }));
    });
    expect(localStorage.getItem('mfg.browse.city')).toBe('KHOBAR');
    expect(byCy('location-label').textContent).toBe(translate('mfgBrowse.city.khobar'));

    fireEvent.click(screen.getByRole('button', { name: translate('mfgBrowse.city.riyadh') }));

    await waitFor(() => {
      expect(lastNearbyParams(getSpy)).toEqual(expect.objectContaining({ lat: 24.7136, lon: 46.6753 }));
    });
    expect(localStorage.getItem('mfg.browse.city')).toBe('RIYADH');
  });

  it('manual_city_selection_ignores_late_geolocation_response', async () => {
    const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse({ nearby: [makeOffer()] }) } as never);
    let resolvePosition: ((position: { coords: { latitude: number; longitude: number } }) => void) | undefined;
    installGeolocation(success => {
      resolvePosition = success;
    });

    renderResults();
    await waitFor(() => expect(nearbyParams(getSpy).length).toBe(1));
    expect(resolvePosition).toBeTruthy();

    fireEvent.click(screen.getByRole('button', { name: translate('mfgBrowse.city.khobar') }));
    await waitFor(() => {
      expect(lastNearbyParams(getSpy)).toEqual(expect.objectContaining({ lat: 26.2172, lon: 50.1971, radius: 10000 }));
    });
    const callsAfterManual = nearbyParams(getSpy).length;

    act(() => {
      resolvePosition?.({ coords: { latitude: 24.69, longitude: 46.72 } });
    });

    expect(nearbyParams(getSpy).length).toBe(callsAfterManual);
    expect(lastNearbyParams(getSpy)).toEqual(expect.objectContaining({ lat: 26.2172, lon: 50.1971 }));
    expect(byCy('location-label').textContent).toBe(translate('mfgBrowse.city.khobar'));
    expect(screen.getByRole('button', { name: translate('mfgBrowse.city.khobar') }).getAttribute('aria-pressed')).toBe('true');
  });

  it('what_do_you_want_opens_intent_panel_above_results', async () => {
    const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse({ nearby: [makeOffer()] }) } as never);

    renderResults();
    fireEvent.click(byCy('offer-view-cards'));
    await waitFor(() => expect(byCy('result-card')).toBeTruthy());
    const callsBefore = nearbyParams(getSpy).length;

    fireEvent.click(byCy('intent-button'));

    const panel = byCy('intent-panel');
    expect(within(panel).getByRole('button', { name: translate('mfgBrowse.intent.eat') })).toBeTruthy();
    expect(within(panel).getByRole('button', { name: translate('mfgBrowse.intent.fun') })).toBeTruthy();
    expect(within(panel).getByRole('button', { name: translate('mfgBrowse.intent.shop') })).toBeTruthy();
    expect(within(panel).getByLabelText(translate('mfgBrowse.intent.freeTextLabel'))).toBeTruthy();
    expect(within(panel).getByRole('button', { name: translate('mfgBrowse.intent.apply') })).toBeTruthy();
    expect(byCy('result-card')).toBeTruthy();
    expect(document.querySelector('.modal-backdrop')).toBeNull();
    expect(nearbyParams(getSpy).length).toBe(callsBefore);
  });

  it('chips_narrow_via_categories_mapping', async () => {
    const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse({ nearby: [makeOffer()] }) } as never);

    renderResults();
    fireEvent.click(byCy('offer-view-cards'));
    await waitFor(() => expect(byCy('result-card')).toBeTruthy());
    fireEvent.click(byCy('intent-button'));
    const panel = byCy('intent-panel');

    fireEvent.click(within(panel).getByRole('button', { name: translate('mfgBrowse.intent.eat') }));
    await waitFor(() => expect(lastNearbyParams(getSpy)?.categories).toBe('DINING,GROCERY'));

    fireEvent.click(within(panel).getByRole('button', { name: translate('mfgBrowse.intent.eat') }));
    await waitFor(() => expect(lastNearbyParams(getSpy)?.categories).toBeUndefined());

    fireEvent.click(within(panel).getByRole('button', { name: translate('mfgBrowse.intent.fun') }));
    await waitFor(() => expect(lastNearbyParams(getSpy)?.categories).toBe('ENTERTAINMENT'));

    fireEvent.click(within(panel).getByRole('button', { name: translate('mfgBrowse.intent.fun') }));
    await waitFor(() => expect(lastNearbyParams(getSpy)?.categories).toBeUndefined());

    fireEvent.click(within(panel).getByRole('button', { name: translate('mfgBrowse.intent.shop') }));
    await waitFor(() => expect(lastNearbyParams(getSpy)?.categories).toBe('SHOPPING'));

    fireEvent.click(within(panel).getByRole('button', { name: translate('mfgBrowse.intent.clear') }));
    await waitFor(() => {
      const last = lastNearbyParams(getSpy);
      expect(last?.categories).toBeUndefined();
      expect(last?.q).toBeUndefined();
    });
  });

  it('free_text_applies_query_and_clear_resets_intent', async () => {
    const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse({ nearby: [makeOffer()] }) } as never);

    renderResults();
    fireEvent.click(byCy('offer-view-cards'));
    await waitFor(() => expect(byCy('result-card')).toBeTruthy());
    fireEvent.click(byCy('intent-button'));
    const panel = byCy('intent-panel');
    const input = within(panel).getByLabelText(translate('mfgBrowse.intent.freeTextLabel'));

    fireEvent.change(input, { target: { value: 'coffee' } });
    fireEvent.click(byCy('intent-text-apply'));
    await waitFor(() => expect(lastNearbyParams(getSpy)?.q).toBe('coffee'));

    fireEvent.click(within(panel).getByRole('button', { name: translate('mfgBrowse.intent.clear') }));
    await waitFor(() => {
      const last = lastNearbyParams(getSpy);
      expect(last?.q).toBeUndefined();
      expect(last?.categories).toBeUndefined();
    });
    expect((input as HTMLInputElement).value).toBe('');
  });

  it('online_offers_render_in_online_group_without_distance', async () => {
    const nearbyOffer = makeOffer({ id: 11, titleEn: 'Nearby coffee', distanceMetres: 1200, channel: 'IN_STORE' });
    const onlineOffer = makeOffer({ id: 12, titleEn: 'Online flight', channel: 'ONLINE', distanceMetres: null });
    vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse({ nearby: [nearbyOffer], online: [onlineOffer] }) } as never);

    renderResults();
    fireEvent.click(byCy('offer-view-cards'));

    await waitFor(() => expect(byCy('results-nearby')).toBeTruthy());
    const nearbySection = byCy('results-nearby');
    const onlineSection = byCy('results-online');
    expect(within(nearbySection).getByText('Nearby coffee')).toBeTruthy();
    expect(within(onlineSection).getByText('Online flight')).toBeTruthy();
    expect(nearbySection.querySelector('[data-cy="result-card-distance"]')?.textContent).toBe(
      translate('mfgBrowse.offer.distanceKm', { distance: 1.2 }),
    );
    expect(onlineSection.querySelector('[data-cy="result-card-distance"]')).toBeNull();
  });

  it('card_shows_price_original_condition_unlock_valid_window', () => {
    const onOpen = vi.fn();
    const fullOffer = makeOffer({
      id: 7,
      titleEn: 'Brunch buffet',
      merchantNameEn: 'Cafe',
      price: 25,
      originalPrice: 40,
      currency: 'SAR',
      condition: 'NEW',
      eligibilityKind: 'CARD',
      eligibilityTextEn: 'Visa card required',
      validFrom: '2026-01-01T00:00:00',
      validTo: '2026-12-31T00:00:00',
      distanceMetres: 900,
    });
    const programmeOffer = makeOffer({ id: 8, titleEn: 'Programme offer', eligibilityKind: 'PROGRAMME' });
    const noneOffer = makeOffer({ id: 9, titleEn: 'Open offer', eligibilityKind: 'NONE' });
    const sparseOffer = makeOffer({
      id: 10,
      titleEn: 'Sparse offer',
      price: null,
      originalPrice: null,
      condition: null,
      eligibilityKind: null,
      validFrom: null,
      validTo: null,
      distanceMetres: null,
    });

    const { container } = render(
      <div>
        <div data-testid="full-card">
          <ResultCard offer={fullOffer} locale="en" onOpen={onOpen} />
        </div>
        <div data-testid="programme-card">
          <ResultCard offer={programmeOffer} locale="en" onOpen={onOpen} />
        </div>
        <div data-testid="none-card">
          <ResultCard offer={noneOffer} locale="en" onOpen={onOpen} />
        </div>
        <div data-testid="sparse-card">
          <ResultCard offer={sparseOffer} locale="en" onOpen={onOpen} />
        </div>
      </div>,
    );

    const fullCard = screen.getByTestId('full-card');
    const priceText = translate('mfgBrowse.offer.priceValue', { amount: 25, currency: 'SAR' });
    const originalText = translate('mfgBrowse.offer.priceValue', { amount: 40, currency: 'SAR' });
    expect(within(fullCard).getByText(translate('mfgBrowse.offer.price', { price: priceText }))).toBeTruthy();
    expect(within(fullCard).getByText(translate('mfgBrowse.offer.was', { price: originalText }))).toBeTruthy();
    expect(within(fullCard).getByText(translate('mfgBrowse.offer.condition.NEW'))).toBeTruthy();
    expect(within(fullCard).getByText(translate('mfgBrowse.offer.unlock.card'))).toBeTruthy();
    expect(within(fullCard).getByText('Visa card required')).toBeTruthy();
    const fromLabel = translate('mfgBrowse.offer.validFrom', { date: '2026-01-01' });
    const toLabel = translate('mfgBrowse.offer.validTo', { date: '2026-12-31' });
    expect(fullCard.textContent).toContain(fromLabel);
    expect(fullCard.textContent).toContain(toLabel);
    expect(fullCard.textContent).toContain(translate('mfgBrowse.offer.validRange', { from: fromLabel, to: toLabel }));
    expect(within(fullCard).getByText(translate('mfgBrowse.offer.distanceMetres', { distance: 900 }))).toBeTruthy();

    expect(within(screen.getByTestId('programme-card')).getByText(translate('mfgBrowse.offer.unlock.programme'))).toBeTruthy();
    expect(within(screen.getByTestId('none-card')).getByText(translate('mfgBrowse.offer.unlock.none'))).toBeTruthy();

    const sparseCard = screen.getByTestId('sparse-card');
    const pricePrefix = (translate('mfgBrowse.offer.price', { price: '' }) as string).trim();
    const wasPrefix = (translate('mfgBrowse.offer.was', { price: '' }) as string).trim();
    expect(sparseCard.textContent).not.toContain(pricePrefix);
    expect(sparseCard.textContent).not.toContain(wasPrefix);
    expect(within(sparseCard).getByText(translate('mfgBrowse.offer.unbounded'))).toBeTruthy();
    expect(sparseCard.querySelector('[data-cy="result-card-distance"]')).toBeNull();

    const fullCardElement = container.querySelector('[data-testid="full-card"] [data-cy="result-card"]') as HTMLElement;
    fireEvent.click(fullCardElement);
    expect(onOpen).toHaveBeenCalledWith(7);
    expect(cardsCount(container)).toBe(4);
  });

  it('defaults_to_map_view_with_cards_hidden', async () => {
    vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse({ nearby: [makeOffer({ id: 81 })] }) } as never);

    renderResults();

    await waitFor(() => expect(byCy('offer-map-mock')).toBeTruthy());
    expect(byCy('offer-view-map').getAttribute('aria-pressed')).toBe('true');
    expect(byCy('offer-view-cards').getAttribute('aria-pressed')).toBe('false');
    expect(document.querySelector('[data-cy="results-nearby"]')).toBeNull();
    expect(byCy('offer-map-mock').getAttribute('data-lat')).toBe('24.7136');
    expect(byCy('offer-map-mock').getAttribute('data-lon')).toBe('46.6753');
  });

  it('defaults to map and toggles without crashing when accessing window.localStorage throws', async () => {
    vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse({ nearby: [makeOffer({ id: 89 })] }) } as never);
    Object.defineProperty(window, 'localStorage', {
      configurable: true,
      get() {
        throw new Error('storage blocked');
      },
    });

    renderResults();

    await waitFor(() => expect(byCy('offer-map-mock')).toBeTruthy());
    expect(byCy('offer-view-map').getAttribute('aria-pressed')).toBe('true');
    expect(byCy('offer-view-cards').getAttribute('aria-pressed')).toBe('false');

    fireEvent.click(byCy('offer-view-cards'));
    await waitFor(() => expect(byCy('results-nearby')).toBeTruthy());

    fireEvent.click(byCy('offer-view-map'));
    await waitFor(() => expect(byCy('offer-map-mock')).toBeTruthy());
  });

  it('toggles_map_view_with_nearby_offers_and_city_centre_while_keeping_online', async () => {
    const nearbyOffers = [
      makeOffer({ id: 91, titleEn: 'Nearby coffee', channel: 'IN_STORE' }),
      makeOffer({ id: 92, titleEn: 'Nearby brunch', channel: 'IN_STORE' }),
    ];
    const onlineOffer = makeOffer({ id: 93, titleEn: 'Online flight', channel: 'ONLINE', distanceMetres: null });
    vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse({ nearby: nearbyOffers, online: [onlineOffer] }) } as never);

    renderResults();
    await waitFor(() => expect(byCy('offer-map-mock')).toBeTruthy());

    expect(localStorage.getItem('mfg.browse.view')).toBeNull();
    expect(byCy('offer-map-mock').getAttribute('data-offers')).toBe('2');
    expect(byCy('offer-map-mock').getAttribute('data-lat')).toBe('24.7136');
    expect(byCy('offer-map-mock').getAttribute('data-lon')).toBe('46.6753');
    expect(byCy('offer-view-map').getAttribute('aria-pressed')).toBe('true');
    expect(byCy('results-online').textContent).toContain('Online flight');

    fireEvent.click(byCy('offer-view-cards'));

    await waitFor(() => expect(byCy('results-nearby')).toBeTruthy());
    expect(localStorage.getItem('mfg.browse.view')).toBe('cards');
    expect(document.querySelector('[data-cy="offer-map-mock"]')).toBeNull();
    expect(document.querySelector('[data-cy="results-map"]')).toBeNull();
    expect(byCy('offer-view-cards').getAttribute('aria-pressed')).toBe('true');
    expect(byCy('results-online')).toBeTruthy();

    fireEvent.click(byCy('offer-view-map'));

    await waitFor(() => expect(byCy('offer-map-mock')).toBeTruthy());
    expect(localStorage.getItem('mfg.browse.view')).toBe('map');
    expect(byCy('results-map')).toBeTruthy();
    expect(document.querySelector('[data-cy="results-nearby"]')).toBeNull();
  });

  it('renders_the_map_initially_when_the_remembered_view_is_map', async () => {
    localStorage.setItem('mfg.browse.view', 'map');
    vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse({ nearby: [makeOffer({ id: 94 })] }) } as never);

    renderResults();

    await waitFor(() => expect(byCy('offer-map-mock')).toBeTruthy());
    expect(byCy('offer-map-mock').getAttribute('data-offers')).toBe('1');
    expect(byCy('offer-map-mock').getAttribute('data-lat')).toBe('24.7136');
    expect(byCy('offer-map-mock').getAttribute('data-lon')).toBe('46.6753');
    expect(document.querySelector('[data-cy="results-nearby"]')).toBeNull();
  });

  it('centres_the_map_on_geolocation_coordinates_when_available', async () => {
    localStorage.setItem('mfg.browse.view', 'map');
    installGeolocation(success => success({ coords: { latitude: 24.69, longitude: 46.72 } }));
    vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse({ nearby: [makeOffer({ id: 95 })] }) } as never);

    renderResults();

    await waitFor(() => expect(byCy('offer-map-mock').getAttribute('data-lat')).toBe('24.69'));
    expect(byCy('offer-map-mock').getAttribute('data-lon')).toBe('46.72');
    expect(byCy('offer-map-mock').getAttribute('data-offers')).toBe('1');
  });

  it('selects_a_new_registry_city_and_requests_its_centre', async () => {
    const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse({ nearby: [makeOffer()] }) } as never);

    renderResults();
    await waitFor(() => expect(nearbyParams(getSpy).length).toBe(1));

    fireEvent.change(byCy('city-search'), { target: { value: 'mecca' } });
    fireEvent.click(byCy('city-option-mecca'));

    await waitFor(() => {
      expect(lastNearbyParams(getSpy)).toEqual(expect.objectContaining({ lat: 21.3891, lon: 39.8579, radius: 10000 }));
    });
    expect(localStorage.getItem('mfg.browse.city')).toBe('MECCA');
    expect(byCy('location-label').textContent).toContain(translate('mfgBrowse.city.mecca'));
  });

  it('gap_city_shows_honest_empty_state_without_hiding_city', async () => {
    const emptySpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse() } as never);

    const emptyView = renderResults();
    await waitFor(() => expect(byCy('results-empty')).toBeTruthy());

    fireEvent.change(byCy('city-search'), { target: { value: 'arar' } });
    fireEvent.click(byCy('city-option-arar'));

    await waitFor(() => {
      expect(lastNearbyParams(emptySpy)).toEqual(expect.objectContaining({ lat: 30.9754, lon: 41.0381, radius: 10000 }));
    });
    expect(byCy('results-empty').textContent).toBe(translate('mfgBrowse.results.empty'));
    expect(byCy('city-option-arar').getAttribute('aria-pressed')).toBe('true');
    expect(byCy('location-label').textContent).toContain(translate('mfgBrowse.city.arar'));
    emptyView.unmount();
    vi.restoreAllMocks();

    vi.spyOn(axios, 'get').mockResolvedValue({
      data: makeResponse({
        online: [makeOffer({ id: 55, titleEn: 'Online flight', channel: 'ONLINE', distanceMetres: null })],
      }),
    } as never);

    renderResults();
    await waitFor(() => expect(byCy('results-online')).toBeTruthy());

    fireEvent.change(byCy('city-search'), { target: { value: 'arar' } });
    fireEvent.click(byCy('city-option-arar'));

    await waitFor(() => expect(byCy('results-online').textContent).toContain('Online flight'));
    expect(document.querySelector('[data-cy="results-nearby"]')).toBeNull();
    expect(document.querySelector('[data-cy="results-empty"]')).toBeNull();
    expect(byCy('location-label').textContent).toContain(translate('mfgBrowse.city.arar'));
  });

  it('loading_empty_and_error_states', async () => {
    const pending = new Promise(() => undefined);
    const loadingSpy = vi.spyOn(axios, 'get').mockImplementation(() => pending as never);
    const loadingView = renderResults();
    expect(screen.getByText(translate('mfgBrowse.results.loading'))).toBeTruthy();
    loadingView.unmount();
    loadingSpy.mockRestore();

    vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse() } as never);
    const emptyView = renderResults();
    await waitFor(() => expect(screen.getByText(translate('mfgBrowse.results.empty'))).toBeTruthy());
    emptyView.unmount();
    vi.restoreAllMocks();

    const getSpy = vi
      .spyOn(axios, 'get')
      .mockRejectedValueOnce(new Error('network down'))
      .mockResolvedValueOnce({ data: makeResponse({ nearby: [makeOffer({ id: 21 })] }) } as never);
    renderResults();
    fireEvent.click(byCy('offer-view-cards'));

    await waitFor(() => expect(screen.getByText(translate('mfgBrowse.results.error'))).toBeTruthy());
    fireEvent.click(screen.getByRole('button', { name: translate('mfgBrowse.results.retry') }));
    await waitFor(() => expect(screen.getByText('Coffee deal')).toBeTruthy());
    expect(nearbyParams(getSpy).length).toBe(2);
  });
});

const cardsCount = (container: HTMLElement): number => container.querySelectorAll('[data-cy="result-card"]').length;
