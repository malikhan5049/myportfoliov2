import React from 'react';
import { combineReducers, configureStore } from '@reduxjs/toolkit';
import axios from 'axios';
import { Provider } from 'react-redux';
import { TranslatorContext } from 'react-jhipster';
import { MemoryRouter, Route, Routes } from 'react-router';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import type { InjectableStore } from 'app/config/store';
import localeReducer from 'app/shared/reducers/locale';

import enBrowse from '../../../i18n/en/mfgBrowse.json';
import enWeekend from '../../../i18n/en/mfgWeekend.json';
import BrowsePage from './browse';

// Host-like store: like the gateway store, it starts without the browse reducer and only knows a shared locale
// slice; BrowsePage must inject its own reducer into it.
const createHostStore = () => {
  const baseReducers = { locale: localeReducer };
  const store = configureStore({ reducer: baseReducers }) as unknown as InjectableStore;
  store.asyncReducers = {};
  store.injectReducer = (key, asyncReducer) => {
    store.asyncReducers[key] = asyncReducer;
    store.replaceReducer(combineReducers({ ...baseReducers, ...store.asyncReducers }));
  };
  return store;
};

const renderBrowseWithStore = (store: InjectableStore, path: string, mountPath = '/browse/*') =>
  render(
    <Provider store={store}>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path={mountPath} element={<BrowsePage />} />
        </Routes>
      </MemoryRouter>
    </Provider>,
  );

const renderBrowseAt = (path: string, mountPath = '/browse/*') => {
  const store = createHostStore();
  return { store, ...renderBrowseWithStore(store, path, mountPath) };
};

const routeDetail = {
  id: 42,
  offerKey: 'offer-42',
  titleEn: 'Route offer',
  titleAr: null,
  category: 'DINING',
  channel: 'ONLINE',
  sourceUrl: 'https://example.test/offer-42',
  lastVerifiedAt: '2026-12-18T00:00:00Z',
  eligibility: [],
  windows: [],
};

describe('BrowsePage', () => {
  beforeEach(() => {
    localStorage.clear();
    TranslatorContext.registerTranslations('en', enBrowse);
    TranslatorContext.registerTranslations('en', enWeekend);
    TranslatorContext.setLocale('en');
    Object.defineProperty(navigator, 'geolocation', { value: undefined, configurable: true });
    vi.spyOn(axios, 'get').mockResolvedValue({
      data: { nearby: [], online: [], centreLatitude: 24.7136, centreLongitude: 46.6753, radiusMetres: 10000 },
    } as never);
  });

  afterEach(() => {
    vi.restoreAllMocks();
    localStorage.clear();
  });

  it('renders the browse shell at /browse without authentication and injects its reducer into a host store', async () => {
    const store = createHostStore();
    expect(store.getState()).not.toHaveProperty('browse');

    renderBrowseWithStore(store, '/browse');

    expect(screen.getByTestId('browse-page')).toBeTruthy();
    expect(screen.getByTestId('browse-results')).toBeTruthy();
    expect(store.getState()).toHaveProperty('browse');
    await waitFor(() => expect(axios.get).toHaveBeenCalled());
  });

  it('renders the offer detail shell at /browse/offers/:id without authentication', async () => {
    vi.mocked(axios.get).mockResolvedValue({ data: routeDetail } as never);

    renderBrowseAt('/browse/offers/42');

    expect(screen.getByTestId('browse-page')).toBeTruthy();
    expect(screen.getByTestId('browse-offer-detail')).toBeTruthy();
    await waitFor(() => expect(screen.getByText('Route offer')).toBeTruthy());
    expect(axios.get).toHaveBeenCalledWith('/services/mfg/api/public/offers/42');
    const backLink = document.querySelector('[data-cy="offer-back-link"]') as HTMLAnchorElement;
    expect(backLink.getAttribute('href')).toBe('/browse');
  });

  it('keeps the offer detail back link under the gateway mount prefix', async () => {
    const emptyResults = { nearby: [], online: [], centreLatitude: 24.7136, centreLongitude: 46.6753, radiusMetres: 10000 };
    vi.mocked(axios.get).mockImplementation(((url: string) =>
      Promise.resolve({
        data: url.includes('/offers/42') ? routeDetail : emptyResults,
      })) as never);

    renderBrowseAt('/mfg/browse/offers/42', '/mfg/browse/*');

    await waitFor(() => expect(screen.getByText('Route offer')).toBeTruthy());
    const backLink = document.querySelector('[data-cy="offer-back-link"]') as HTMLAnchorElement;
    expect(backLink.getAttribute('href')).toBe('/mfg/browse');

    fireEvent.click(backLink);

    await waitFor(() => expect(screen.getByTestId('browse-results')).toBeTruthy());
  });

  it('renders the weekend family mode page at /browse/weekend without authentication', async () => {
    vi.mocked(axios.get).mockResolvedValue({ data: { plans: [], missingCategories: [] } } as never);

    renderBrowseAt('/browse/weekend');

    expect(screen.getByTestId('browse-page')).toBeTruthy();
    expect(screen.getByTestId('weekend-page')).toBeTruthy();
    await waitFor(() => expect(axios.get).toHaveBeenCalledWith('/services/mfg/api/offers/weekend-plans', expect.anything()));
  });

  it('renders the weekend page under the gateway mount prefix at /mfg/browse/weekend', async () => {
    vi.mocked(axios.get).mockResolvedValue({ data: { plans: [], missingCategories: [] } } as never);

    renderBrowseAt('/mfg/browse/weekend', '/mfg/browse/*');

    expect(screen.getByTestId('weekend-page')).toBeTruthy();
    await waitFor(() => expect(axios.get).toHaveBeenCalledWith('/services/mfg/api/offers/weekend-plans', expect.anything()));
  });

  it('renders not-found for a non-numeric offer id without an endless loader', () => {
    renderBrowseAt('/browse/offers/abc');

    expect(screen.getByTestId('browse-page')).toBeTruthy();
    expect(document.querySelector('[data-cy="offer-not-found"]')).not.toBeNull();
    expect(document.querySelector('[data-cy="offer-loading"]')).toBeNull();
    expect(axios.get).not.toHaveBeenCalled();
  });
});
