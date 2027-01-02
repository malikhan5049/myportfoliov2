import { configureStore } from '@reduxjs/toolkit';
import axios from 'axios';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { API_BASE, type FavouriteView, type OfferCardView, type OfferInterestView, type SuggestionView } from '../api/favourites-api';
import favouritesReducer, {
  addFavouriteForOffer,
  loadFavourites,
  removeFavouriteForOffer,
  removeInterestForOffer,
  saveInterest,
  selectFavouriteList,
  selectFavouritesError,
  selectFavouritesLoaded,
  selectFavouritesLoading,
  selectFavouritesState,
  selectInterestList,
  selectSavingOfferId,
  type FavouritesState,
} from './favourites-slice';

const emptyState: FavouritesState = {
  favourites: [],
  interests: [],
  loading: false,
  savingOfferId: null,
  error: null,
  loaded: false,
};

const makeStore = (preloadedState?: Partial<FavouritesState>) =>
  configureStore({
    reducer: { favourites: favouritesReducer },
    preloadedState: preloadedState ? { favourites: { ...emptyState, ...preloadedState } } : undefined,
  });

type TestState = ReturnType<ReturnType<typeof makeStore>['getState']>;

const offer: OfferCardView = {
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

const favourite: FavouriteView = {
  id: 1,
  offerId: 42,
  createdAt: '2027-01-01T10:00:00Z',
  offer,
  suggestion: goodSuggestion,
};

const interest: OfferInterestView = {
  id: 2,
  offerId: 42,
  targetPrice: 20,
  targetDate: '2027-03-01',
  createdAt: '2027-01-01T10:00:00Z',
  updatedAt: '2027-01-01T10:00:00Z',
  offer,
  suggestion: goodSuggestion,
};

afterEach(() => {
  vi.restoreAllMocks();
});

describe('favourites slice', () => {
  it('starts with empty favourites and interests and idle flags', () => {
    const store = makeStore();
    const state = store.getState().favourites;

    expect(state).toEqual(emptyState);
    expect(selectFavouritesState(store.getState() as TestState)).toEqual(state);
    expect(selectFavouriteList(store.getState() as TestState)).toEqual([]);
    expect(selectInterestList(store.getState() as TestState)).toEqual([]);
    expect(selectFavouritesLoading(store.getState() as TestState)).toBe(false);
    expect(selectFavouritesError(store.getState() as TestState)).toBeNull();
    expect(selectFavouritesLoaded(store.getState() as TestState)).toBe(false);
    expect(selectSavingOfferId(store.getState() as TestState)).toBeNull();
  });

  it('loadFavourites fetches favourites and interests in parallel and marks the slice loaded', async () => {
    const getSpy = vi.spyOn(axios, 'get').mockImplementation(async (url: string) => {
      await Promise.resolve();
      if (url === `${API_BASE}/me/favourites`) {
        return { data: [favourite] } as never;
      }
      if (url === `${API_BASE}/me/interests`) {
        return { data: [interest] } as never;
      }
      throw new Error(`unexpected GET ${url}`);
    });

    const store = makeStore();
    await store.dispatch(loadFavourites());

    expect(getSpy).toHaveBeenCalledWith(`${API_BASE}/me/favourites`);
    expect(getSpy).toHaveBeenCalledWith(`${API_BASE}/me/interests`);
    const state = store.getState().favourites;
    expect(state.loading).toBe(false);
    expect(state.loaded).toBe(true);
    expect(state.error).toBeNull();
    expect(state.favourites).toEqual([favourite]);
    expect(state.interests).toEqual([interest]);
  });

  it('loadFavourites rejection clears loading and records the error without marking loaded', async () => {
    vi.spyOn(axios, 'get').mockRejectedValue(new Error('load failed'));

    const store = makeStore();
    await store.dispatch(loadFavourites());

    const state = store.getState().favourites;
    expect(state.loading).toBe(false);
    expect(state.loaded).toBe(false);
    expect(state.error).toBe('load failed');
    expect(selectFavouritesError(store.getState() as TestState)).toBe('load failed');
  });

  it('addFavouriteForOffer posts the offer id, sets savingOfferId and merges the favourite', async () => {
    const postSpy = vi.spyOn(axios, 'post').mockResolvedValue({ data: favourite } as never);
    const store = makeStore({ loaded: true });

    const promise = store.dispatch(addFavouriteForOffer(42));
    expect(store.getState().favourites.savingOfferId).toBe(42);
    await promise;

    expect(postSpy).toHaveBeenCalledWith(`${API_BASE}/me/favourites/42`);
    const state = store.getState().favourites;
    expect(state.savingOfferId).toBeNull();
    expect(state.error).toBeNull();
    expect(state.favourites).toEqual([favourite]);

    // Adding the same offer again replaces the existing entry instead of duplicating it.
    await store.dispatch(addFavouriteForOffer(42));
    expect(store.getState().favourites.favourites).toHaveLength(1);
  });

  it('addFavouriteForOffer rejection clears savingOfferId and records the error', async () => {
    vi.spyOn(axios, 'post').mockRejectedValue(new Error('add failed'));
    const store = makeStore({ loaded: true });

    await store.dispatch(addFavouriteForOffer(42));

    const state = store.getState().favourites;
    expect(state.savingOfferId).toBeNull();
    expect(state.error).toBe('add failed');
    expect(state.favourites).toEqual([]);
  });

  it('removeFavouriteForOffer deletes the offer favourite and filters it out', async () => {
    const deleteSpy = vi.spyOn(axios, 'delete').mockResolvedValue({} as never);
    const store = makeStore({ favourites: [favourite], loaded: true });

    await store.dispatch(removeFavouriteForOffer(42));

    expect(deleteSpy).toHaveBeenCalledWith(`${API_BASE}/me/favourites/42`);
    expect(store.getState().favourites.favourites).toEqual([]);
    expect(store.getState().favourites.savingOfferId).toBeNull();
    expect(store.getState().favourites.error).toBeNull();
  });

  it('removeFavouriteForOffer rejection keeps the favourite and records the error', async () => {
    vi.spyOn(axios, 'delete').mockRejectedValue(new Error('remove failed'));
    const store = makeStore({ favourites: [favourite], loaded: true });

    await store.dispatch(removeFavouriteForOffer(42));

    expect(store.getState().favourites.favourites).toEqual([favourite]);
    expect(store.getState().favourites.error).toBe('remove failed');
    expect(store.getState().favourites.savingOfferId).toBeNull();
  });

  it('saveInterest puts the target price and date and merges the returned interest', async () => {
    const updated: OfferInterestView = { ...interest, targetPrice: 18, targetDate: '2027-04-01' };
    const putSpy = vi.spyOn(axios, 'put').mockResolvedValue({ data: updated } as never);
    const store = makeStore({ loaded: true });

    const promise = store.dispatch(saveInterest({ offerId: 42, targetPrice: 18, targetDate: '2027-04-01' }));
    expect(store.getState().favourites.savingOfferId).toBe(42);
    await promise;

    expect(putSpy).toHaveBeenCalledWith(`${API_BASE}/me/interests/42`, { targetPrice: 18, targetDate: '2027-04-01' });
    const state = store.getState().favourites;
    expect(state.savingOfferId).toBeNull();
    expect(state.error).toBeNull();
    expect(state.interests).toEqual([updated]);

    // A second save for the same offer replaces the existing interest entry.
    await store.dispatch(saveInterest({ offerId: 42 }));
    expect(putSpy).toHaveBeenLastCalledWith(`${API_BASE}/me/interests/42`, { targetPrice: null, targetDate: null });
    expect(store.getState().favourites.interests).toHaveLength(1);
  });

  it('saveInterest rejection clears savingOfferId and records the error', async () => {
    vi.spyOn(axios, 'put').mockRejectedValue(new Error('save failed'));
    const store = makeStore({ loaded: true });

    await store.dispatch(saveInterest({ offerId: 42, targetPrice: 18, targetDate: null }));

    const state = store.getState().favourites;
    expect(state.savingOfferId).toBeNull();
    expect(state.error).toBe('save failed');
    expect(state.interests).toEqual([]);
  });

  it('removeInterestForOffer deletes the interest and filters it out', async () => {
    const deleteSpy = vi.spyOn(axios, 'delete').mockResolvedValue({} as never);
    const store = makeStore({ interests: [interest], loaded: true });

    await store.dispatch(removeInterestForOffer(42));

    expect(deleteSpy).toHaveBeenCalledWith(`${API_BASE}/me/interests/42`);
    expect(store.getState().favourites.interests).toEqual([]);
    expect(store.getState().favourites.savingOfferId).toBeNull();
    expect(store.getState().favourites.error).toBeNull();
  });

  it('removeInterestForOffer rejection keeps the interest and records the error', async () => {
    vi.spyOn(axios, 'delete').mockRejectedValue(new Error('interest remove failed'));
    const store = makeStore({ interests: [interest], loaded: true });

    await store.dispatch(removeInterestForOffer(42));

    expect(store.getState().favourites.interests).toEqual([interest]);
    expect(store.getState().favourites.error).toBe('interest remove failed');
    expect(store.getState().favourites.savingOfferId).toBeNull();
  });
});
