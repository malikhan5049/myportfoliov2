import React from 'react';
import { configureStore } from '@reduxjs/toolkit';
import axios from 'axios';
import { Provider } from 'react-redux';
import { TranslatorContext, translate } from 'react-jhipster';
import { MemoryRouter, Route, Routes } from 'react-router';
import { act, fireEvent, render, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import localeReducer from 'app/shared/reducers/locale';

import arBrowse from '../../../../i18n/ar-ly/mfgBrowse.json';
import enBrowse from '../../../../i18n/en/mfgBrowse.json';
import type { UsageResponse } from '../api/metering-api';
import type { NearbySearchResponse, OfferSummary } from '../api/types';
import browseReducer from '../store/browse-slice';
import BrowseResults from './BrowseResults';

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

const makeResponse = (nearby: OfferSummary[] = [makeOffer()]): NearbySearchResponse => ({
  nearby,
  online: [],
  centreLatitude: 24.7136,
  centreLongitude: 46.6753,
  radiusMetres: 10000,
});

const makeUsage = (overrides: Partial<UsageResponse> = {}): UsageResponse => ({
  allowed: true,
  feature: 'map_session',
  costUnits: 1,
  used: 1,
  limit: 120,
  earnedCredits: 0,
  remaining: 119,
  periodStart: '2026-12-01T00:00:00Z',
  periodEnd: '2027-01-01T00:00:00Z',
  ...overrides,
});

const byCy = (cy: string): HTMLElement => {
  const element = document.querySelector(`[data-cy="${cy}"]`);
  if (!element) {
    throw new Error(`Missing element with data-cy="${cy}"`);
  }
  return element as HTMLElement;
};

const installGeolocation = () => {
  Object.defineProperty(navigator, 'geolocation', { value: undefined, configurable: true });
};

interface RenderOptions {
  authenticated?: boolean;
}

const renderResults = ({ authenticated = false }: RenderOptions = {}) => {
  const authentication = (state = { isAuthenticated: authenticated }, action: { type: string; payload?: unknown }) =>
    action.type === 'test/setAuthenticated' ? { isAuthenticated: Boolean(action.payload) } : state;
  const store = configureStore({
    reducer: { browse: browseReducer, locale: localeReducer, authentication },
  });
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

type PostSpy = { mock: { calls: readonly (readonly unknown[])[] } };

const postUrls = (spy: PostSpy): string[] => spy.mock.calls.map(call => String(call[0]));

const identityCalls = (spy: PostSpy): readonly (readonly unknown[])[] =>
  spy.mock.calls.filter(call => call[0] === '/services/mfg/api/identity/anonymous');

const usageCalls = (spy: PostSpy): readonly (readonly unknown[])[] =>
  spy.mock.calls.filter(call => call[0] === '/services/mfg/api/me/usage');

beforeEach(() => {
  localStorage.clear();
  TranslatorContext.registerTranslations('en', enBrowse);
  TranslatorContext.registerTranslations('ar-ly', arBrowse);
  TranslatorContext.setLocale('en');
  installGeolocation();
});

afterEach(() => {
  vi.restoreAllMocks();
  localStorage.clear();
  TranslatorContext.setLocale('en');
});

describe('BrowseResults map-session metering gate', () => {
  it('issues an anonymous identity before usage, then renders the map and remaining sessions when allowed', async () => {
    vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse() } as never);
    const postSpy = vi.spyOn(axios, 'post').mockImplementation((url: string) => {
      if (url === '/services/mfg/api/identity/anonymous') {
        return Promise.resolve({ data: { userKey: 'anon:test' } } as never);
      }
      return Promise.resolve({ data: makeUsage({ remaining: 42 }) } as never);
    });

    renderResults();

    await waitFor(() => expect(byCy('offer-map-mock')).toBeTruthy());
    expect(byCy('results-map')).toBeTruthy();
    expect(byCy('map-sessions-remaining').textContent).toBe(translate('mfgBrowse.map.sessionsRemaining', { remaining: 42 }));
    expect(document.querySelector('[data-cy="results-nearby"]')).toBeNull();
    expect(document.querySelector('[data-cy="map-session-notice"]')).toBeNull();
    expect(postUrls(postSpy)).toEqual(['/services/mfg/api/identity/anonymous', '/services/mfg/api/me/usage']);
    expect(identityCalls(postSpy)[0]).toEqual(['/services/mfg/api/identity/anonymous', {}]);
    expect(usageCalls(postSpy)[0]).toEqual(['/services/mfg/api/me/usage', { feature: 'map_session' }]);
  });

  it('degrades to the nearby cards grid with a quotaExhausted notice when denied', async () => {
    vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse() } as never);
    const postSpy = vi.spyOn(axios, 'post').mockImplementation((url: string) => {
      if (url === '/services/mfg/api/identity/anonymous') {
        return Promise.resolve({ data: { userKey: 'anon:test' } } as never);
      }
      return Promise.resolve({ data: makeUsage({ allowed: false, used: 120, remaining: 0 }) } as never);
    });

    renderResults();

    await waitFor(() => expect(byCy('map-session-notice')).toBeTruthy());
    const notice = byCy('map-session-notice');
    expect(notice.getAttribute('role')).toBe('status');
    expect(notice.textContent).toBe(translate('mfgBrowse.map.quotaExhausted'));
    expect(document.querySelector('[data-cy="offer-map-mock"]')).toBeNull();
    expect(document.querySelector('[data-cy="results-map"]')).toBeNull();
    expect(document.querySelector('[data-cy="map-sessions-remaining"]')).toBeNull();
    expect(byCy('results-nearby')).toBeTruthy();
    expect(byCy('result-card').textContent).toContain('Coffee deal');
    expect(postUrls(postSpy)).toEqual(['/services/mfg/api/identity/anonymous', '/services/mfg/api/me/usage']);
  });

  it('degrades to cards with an unavailable notice when metering fails', async () => {
    vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse() } as never);
    vi.spyOn(axios, 'post').mockImplementation((url: string) => {
      if (url === '/services/mfg/api/identity/anonymous') {
        return Promise.resolve({ data: { userKey: 'anon:test' } } as never);
      }
      return Promise.reject(new Error('network down'));
    });

    renderResults();

    await waitFor(() => expect(byCy('map-session-notice')).toBeTruthy());
    const notice = byCy('map-session-notice');
    expect(notice.getAttribute('role')).toBe('status');
    expect(notice.textContent).toBe(translate('mfgBrowse.map.unavailable'));
    expect(document.querySelector('[data-cy="offer-map-mock"]')).toBeNull();
    expect(document.querySelector('[data-cy="results-map"]')).toBeNull();
    expect(byCy('results-nearby')).toBeTruthy();
    expect(byCy('result-card').textContent).toContain('Coffee deal');
  });

  it('skips anonymous identity and only records usage when authenticated', async () => {
    vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse() } as never);
    const postSpy = vi.spyOn(axios, 'post').mockResolvedValue({ data: makeUsage() } as never);

    renderResults({ authenticated: true });

    await waitFor(() => expect(byCy('offer-map-mock')).toBeTruthy());
    expect(identityCalls(postSpy)).toEqual([]);
    expect(usageCalls(postSpy)).toEqual([['/services/mfg/api/me/usage', { feature: 'map_session' }]]);
  });

  it('re-checks metering on each cards to map activation', async () => {
    vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse() } as never);
    const postSpy = vi.spyOn(axios, 'post').mockResolvedValue({ data: makeUsage() } as never);

    renderResults({ authenticated: true });
    await waitFor(() => expect(byCy('offer-map-mock')).toBeTruthy());

    fireEvent.click(byCy('offer-view-cards'));
    await waitFor(() => expect(byCy('results-nearby')).toBeTruthy());
    expect(usageCalls(postSpy).length).toBe(1);

    fireEvent.click(byCy('offer-view-map'));
    await waitFor(() => expect(byCy('offer-map-mock')).toBeTruthy());
    expect(usageCalls(postSpy).length).toBe(2);
    expect(document.querySelector('[data-cy="results-nearby"]')).toBeNull();
  });

  it('shows checking status and ignores stale completions when switching view mid-check', async () => {
    vi.spyOn(axios, 'get').mockResolvedValue({ data: makeResponse() } as never);
    const deferreds: ((value: { data: UsageResponse }) => void)[] = [];
    const postSpy = vi.spyOn(axios, 'post').mockImplementation((url: string) => {
      if (url === '/services/mfg/api/identity/anonymous') {
        return Promise.resolve({ data: { userKey: 'anon:test' } } as never);
      }
      return new Promise(resolve => {
        deferreds.push(resolve as (value: { data: UsageResponse }) => void);
      }) as never;
    });

    renderResults();

    await waitFor(() => expect(deferreds.length).toBe(1));
    const checking = byCy('map-session-checking');
    expect(checking.getAttribute('role')).toBe('status');
    expect(checking.textContent).toBe(translate('mfgBrowse.map.loading'));
    expect(document.querySelector('[data-cy="offer-map-mock"]')).toBeNull();
    expect(document.querySelector('[data-cy="results-map"]')).toBeNull();

    fireEvent.click(byCy('offer-view-cards'));
    await waitFor(() => expect(byCy('results-nearby')).toBeTruthy());
    fireEvent.click(byCy('offer-view-map'));
    await waitFor(() => expect(deferreds.length).toBe(2));
    await waitFor(() => expect(byCy('map-session-checking')).toBeTruthy());

    await act(async () => {
      deferreds[0]({ data: makeUsage({ remaining: 42 }) });
      await Promise.resolve();
    });

    expect(byCy('map-session-checking')).toBeTruthy();
    expect(document.querySelector('[data-cy="offer-map-mock"]')).toBeNull();
    expect(document.querySelector('[data-cy="map-sessions-remaining"]')).toBeNull();

    await act(async () => {
      deferreds[1]({ data: makeUsage({ remaining: 17 }) });
      await Promise.resolve();
    });

    await waitFor(() => expect(byCy('offer-map-mock')).toBeTruthy());
    expect(byCy('map-sessions-remaining').textContent).toBe(translate('mfgBrowse.map.sessionsRemaining', { remaining: 17 }));
    expect(postSpy).toHaveBeenCalledTimes(4);
  });
});
