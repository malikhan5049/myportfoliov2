import React from 'react';
import { configureStore } from '@reduxjs/toolkit';
import axios from 'axios';
import { Provider } from 'react-redux';
import { TranslatorContext } from 'react-jhipster';
import { MemoryRouter, Route, Routes } from 'react-router';
import { render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import localeReducer from 'app/shared/reducers/locale';

import enBrowse from '../../../i18n/en/mfgBrowse.json';
import BrowsePage from './browse';
import browseReducer from './store/browse-slice';

const renderBrowseAt = (path: string) => {
  const store = configureStore({ reducer: { browse: browseReducer, locale: localeReducer } });
  return render(
    <Provider store={store}>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path="/browse/*" element={<BrowsePage />} />
        </Routes>
      </MemoryRouter>
    </Provider>,
  );
};

describe('BrowsePage', () => {
  beforeEach(() => {
    localStorage.clear();
    TranslatorContext.registerTranslations('en', enBrowse);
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

  it('renders the browse shell at /browse without authentication', async () => {
    renderBrowseAt('/browse');
    expect(screen.getByTestId('browse-page')).toBeTruthy();
    expect(screen.getByTestId('browse-results')).toBeTruthy();
    await waitFor(() => expect(axios.get).toHaveBeenCalled());
  });

  it('renders the offer detail shell at /browse/offers/:id without authentication', () => {
    renderBrowseAt('/browse/offers/42');
    expect(screen.getByTestId('browse-page')).toBeTruthy();
    expect(screen.getByTestId('browse-offer-detail')).toBeTruthy();
  });
});
