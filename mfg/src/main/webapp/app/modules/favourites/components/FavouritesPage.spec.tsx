import React from 'react';
import { configureStore } from '@reduxjs/toolkit';
import axios from 'axios';
import { Provider } from 'react-redux';
import { TranslatorContext, translate } from 'react-jhipster';
import { MemoryRouter } from 'react-router';
import { fireEvent, render, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import localeReducer from 'app/shared/reducers/locale';

import arFavourites from '../../../../i18n/ar-ly/mfgFavourites.json';
import enFavourites from '../../../../i18n/en/mfgFavourites.json';
import { API_BASE, type FavouriteView, type OfferCardView, type OfferInterestView, type SuggestionView } from '../api/favourites-api';
import favouritesReducer from '../store/favourites-slice';
import { FavouritesPage } from './FavouritesPage';

const makeStore = (isAuthenticated: boolean) =>
  configureStore({
    reducer: {
      favourites: favouritesReducer,
      authentication: (state: { isAuthenticated: boolean } = { isAuthenticated }) => state,
      locale: localeReducer,
    },
  });

const renderFavourites = (isAuthenticated: boolean) => {
  const store = makeStore(isAuthenticated);
  return render(
    <Provider store={store}>
      <MemoryRouter initialEntries={['/favourites']}>
        <FavouritesPage />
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

const offerCard: OfferCardView = {
  id: 42,
  titleEn: 'Coffee deal',
  titleAr: 'عرض القهوة',
  merchantNameEn: 'Cafe',
  merchantNameAr: 'مقهى',
  price: 25,
  originalPrice: 40,
  currency: 'SAR',
  deepLink: 'https://example.test/offer/42',
  status: 'ACTIVE',
  benefitType: 'PERCENT',
  benefitValue: 25,
};

const goodSuggestion: SuggestionView = {
  bestTime: {
    goodTimeNow: true,
    verdict: 'GOOD_NOW',
    reason: 'TIMING_BUY_NOW',
    waitUntil: null,
    windowEndsOn: '2027-01-15',
  },
  bestCard: {
    cardProductId: 7,
    issuer: 'Al Rajhi Bank',
    name: 'Platinum Card',
    network: 'Visa',
    type: 'CREDIT',
    tier: 'Platinum',
    label: 'Best match',
    matchKind: 'EXACT_CARD',
  },
};

const waitingSuggestion: SuggestionView = {
  bestTime: {
    goodTimeNow: false,
    verdict: 'WAIT',
    reason: 'TIMING_WAIT',
    waitUntil: '2027-02-01',
    windowEndsOn: null,
  },
  bestCard: null,
};

const favourite: FavouriteView = {
  id: 1,
  offerId: 42,
  createdAt: '2027-01-01T10:00:00Z',
  offer: offerCard,
  suggestion: goodSuggestion,
};

const interest: OfferInterestView = {
  id: 2,
  offerId: 42,
  targetPrice: 20,
  targetDate: '2027-03-01',
  createdAt: '2027-01-01T10:00:00Z',
  updatedAt: '2027-01-01T10:00:00Z',
  offer: offerCard,
  suggestion: waitingSuggestion,
};

const mockLists = (favouritesList: FavouriteView[], interestsList: OfferInterestView[]) =>
  vi.spyOn(axios, 'get').mockImplementation(async (url: string) => {
    await Promise.resolve();
    if (url === `${API_BASE}/me/favourites`) {
      return { data: favouritesList } as never;
    }
    if (url === `${API_BASE}/me/interests`) {
      return { data: interestsList } as never;
    }
    throw new Error(`unexpected GET ${url}`);
  });

const flattenLeaves = (value: unknown, prefix = ''): Record<string, string> => {
  if (typeof value === 'string') {
    return { [prefix]: value };
  }
  if (value && typeof value === 'object') {
    return Object.entries(value as Record<string, unknown>).reduce<Record<string, string>>(
      (leaves, [key, child]) => ({ ...leaves, ...flattenLeaves(child, prefix ? `${prefix}.${key}` : key) }),
      {},
    );
  }
  return {};
};

beforeEach(() => {
  localStorage.clear();
  TranslatorContext.registerTranslations('en', enFavourites);
  TranslatorContext.registerTranslations('ar-ly', arFavourites);
  TranslatorContext.setLocale('en');
});

afterEach(() => {
  vi.restoreAllMocks();
  localStorage.clear();
  TranslatorContext.setLocale('en');
});

describe('FavouritesPage', () => {
  it('shows the sign-in prompt and does not call the API when unauthenticated', () => {
    const getSpy = vi.spyOn(axios, 'get');
    renderFavourites(false);

    expect(byCy('favourites-sign-in').textContent).toContain(translate('mfgFavourites.signIn.prompt'));
    const link = byCy('favourites-sign-in-link');
    expect(link.textContent).toBe(translate('mfgFavourites.signIn.button'));
    expect(link.getAttribute('href')).toBe('/sign-in');
    expect(document.querySelector('[data-cy="favourites-list-section"]')).toBeNull();
    expect(getSpy).not.toHaveBeenCalled();
  });

  it('renders favourites with the good-time highlight and best-card suggestion, plus tracked interests', async () => {
    mockLists([favourite], [interest]);

    renderFavourites(true);

    await waitFor(() => expect(byCy('favourite-title-42')).toBeTruthy());
    expect(byCy('favourite-title-42').textContent).toBe('Coffee deal');
    expect(byCy('favourite-merchant-42').textContent).toBe('Cafe');
    expect(byCy('favourite-price-42').textContent).toBe(translate('mfgFavourites.item.price', { price: '25 SAR' }));
    expect(byCy('favourite-deep-link-42').getAttribute('href')).toBe('https://example.test/offer/42');

    const favouriteItem = byCy('favourite-42');
    expect(favouriteItem.querySelector('[data-cy="good-time-badge"]')?.textContent).toBe(translate('mfgFavourites.suggestion.goodTimeNow'));
    expect(favouriteItem.querySelector('[data-cy="timing-reason"]')?.textContent).toBe(
      translate('mfgFavourites.suggestion.reason.TIMING_BUY_NOW'),
    );
    expect(favouriteItem.querySelector('[data-cy="best-card-name"]')?.textContent).toBe('Platinum Card');
    expect(favouriteItem.querySelector('[data-cy="best-card-issuer"]')?.textContent).toBe(
      translate('mfgFavourites.suggestion.cardIssuer', { issuer: 'Al Rajhi Bank' }),
    );
    expect(favouriteItem.querySelector('[data-cy="best-card-network"]')?.textContent).toBe(
      translate('mfgFavourites.suggestion.cardNetwork', { network: 'Visa' }),
    );
    expect(favouriteItem.querySelector('[data-cy="best-card-match-kind"]')?.textContent).toContain(
      translate('mfgFavourites.suggestion.matchKind.EXACT_CARD'),
    );

    expect(byCy('interest-title-42').textContent).toBe('Coffee deal');
    expect(byCy('interest-target-price-value-42').textContent).toBe(translate('mfgFavourites.interests.targetPriceValue', { price: 20 }));
    expect(byCy('interest-target-date-value-42').textContent).toBe(
      translate('mfgFavourites.interests.targetDateValue', { date: '2027-03-01' }),
    );
    const interestItem = byCy('interest-42');
    expect(interestItem.querySelector('[data-cy="timing-verdict"]')?.textContent).toBe(
      translate('mfgFavourites.suggestion.waitUntil', { date: '2027-02-01' }),
    );
    expect(interestItem.querySelector('[data-cy="timing-reason"]')?.textContent).toBe(
      translate('mfgFavourites.suggestion.reason.TIMING_WAIT'),
    );
    expect(interestItem.querySelector('[data-cy="best-card"]')).toBeNull();
  });

  it('shows the loading state while requests are pending', async () => {
    let resolveFavourites: ((value: unknown) => void) | undefined;
    let resolveInterests: ((value: unknown) => void) | undefined;
    vi.spyOn(axios, 'get').mockImplementation(
      url =>
        new Promise(resolve => {
          if (url === `${API_BASE}/me/favourites`) {
            resolveFavourites = resolve;
          } else {
            resolveInterests = resolve;
          }
        }) as never,
    );

    renderFavourites(true);

    await waitFor(() => expect(byCy('favourites-loading')).toBeTruthy());
    expect(byCy('favourites-loading').textContent).toContain(translate('mfgFavourites.loading'));
    resolveFavourites?.({ data: [favourite] });
    resolveInterests?.({ data: [] });
    await waitFor(() => expect(byCy('favourite-title-42')).toBeTruthy());
    expect(document.querySelector('[data-cy="favourites-loading"]')).toBeNull();
  });

  it('renders empty states for favourites and interests', async () => {
    mockLists([], []);
    renderFavourites(true);

    await waitFor(() => expect(byCy('favourites-empty')).toBeTruthy());
    expect(byCy('favourites-empty').textContent).toBe(translate('mfgFavourites.favourites.empty'));
    expect(byCy('interests-empty').textContent).toBe(translate('mfgFavourites.interests.empty'));
  });

  it('shows an error alert and retries the load', async () => {
    let failures = 0;
    vi.spyOn(axios, 'get').mockImplementation(async (url: string) => {
      await Promise.resolve();
      if (failures < 2) {
        failures += 1;
        throw new Error('load failed');
      }
      if (url === `${API_BASE}/me/favourites`) {
        return { data: [favourite] } as never;
      }
      if (url === `${API_BASE}/me/interests`) {
        return { data: [] } as never;
      }
      throw new Error(`unexpected GET ${url}`);
    });

    renderFavourites(true);

    await waitFor(() => expect(byCy('favourites-error')).toBeTruthy());
    expect(byCy('favourites-error').textContent).toContain(translate('mfgFavourites.error'));
    fireEvent.click(byCy('favourites-retry'));
    await waitFor(() => expect(byCy('favourite-title-42')).toBeTruthy());
    expect(document.querySelector('[data-cy="favourites-error"]')).toBeNull();
  });

  it('removing a favourite calls DELETE and removes the item', async () => {
    mockLists([favourite], []);
    const deleteSpy = vi.spyOn(axios, 'delete').mockResolvedValue({} as never);

    renderFavourites(true);
    await waitFor(() => expect(byCy('favourite-remove-42')).toBeTruthy());

    fireEvent.click(byCy('favourite-remove-42'));

    await waitFor(() => expect(deleteSpy).toHaveBeenCalledWith(`${API_BASE}/me/favourites/42`));
    await waitFor(() => expect(document.querySelector('[data-cy="favourite-42"]')).toBeNull());
    expect(byCy('favourites-empty')).toBeTruthy();
  });

  it('submitting the interest form calls PUT with the parsed target price and date', async () => {
    mockLists([favourite], []);
    const updated: OfferInterestView = { ...interest, targetPrice: 18, targetDate: '2027-04-01' };
    const putSpy = vi.spyOn(axios, 'put').mockResolvedValue({ data: updated } as never);

    renderFavourites(true);
    await waitFor(() => expect(byCy('interest-form-42')).toBeTruthy());

    fireEvent.change(byCy('interest-target-price-42'), { target: { value: '18' } });
    fireEvent.change(byCy('interest-target-date-42'), { target: { value: '2027-04-01' } });
    fireEvent.submit(byCy('interest-form-42'));

    await waitFor(() => expect(putSpy).toHaveBeenCalledWith(`${API_BASE}/me/interests/42`, { targetPrice: 18, targetDate: '2027-04-01' }));
    await waitFor(() => expect(byCy('interest-saved-42')).toBeTruthy());
    expect(byCy('interest-saved-42').textContent).toBe(translate('mfgFavourites.interests.saved'));
    expect(byCy('interest-42')).toBeTruthy();
  });

  it('submitting an empty interest form sends null values', async () => {
    mockLists([favourite], []);
    const putSpy = vi.spyOn(axios, 'put').mockResolvedValue({ data: { ...interest, targetPrice: null, targetDate: null } } as never);

    renderFavourites(true);
    await waitFor(() => expect(byCy('interest-submit-42')).toBeTruthy());

    fireEvent.submit(byCy('interest-form-42'));

    await waitFor(() => expect(putSpy).toHaveBeenCalledWith(`${API_BASE}/me/interests/42`, { targetPrice: null, targetDate: null }));
  });

  it('removing an interest calls DELETE and removes the item', async () => {
    mockLists([], [interest]);
    const deleteSpy = vi.spyOn(axios, 'delete').mockResolvedValue({} as never);

    renderFavourites(true);
    await waitFor(() => expect(byCy('interest-remove-42')).toBeTruthy());

    fireEvent.click(byCy('interest-remove-42'));

    await waitFor(() => expect(deleteSpy).toHaveBeenCalledWith(`${API_BASE}/me/interests/42`));
    await waitFor(() => expect(document.querySelector('[data-cy="interest-42"]')).toBeNull());
    expect(byCy('interests-empty')).toBeTruthy();
  });

  it('has matching en and ar-ly translation keys with distinct Arabic values', () => {
    const english = flattenLeaves(enFavourites);
    const arabic = flattenLeaves(arFavourites);

    expect(Object.keys(english).length).toBeGreaterThan(0);
    expect(Object.keys(arabic).sort()).toEqual(Object.keys(english).sort());
    for (const key of Object.keys(english)) {
      expect(english[key].trim(), `${key} is empty in en`).not.toBe('');
      expect(arabic[key].trim(), `${key} is empty in ar-ly`).not.toBe('');
      expect(arabic[key], `${key} must differ between en and ar-ly`).not.toBe(english[key]);
    }
  });
});
