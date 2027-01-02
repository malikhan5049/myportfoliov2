import { createAsyncThunk, createSlice } from '@reduxjs/toolkit';

import {
  type FavouriteView,
  type OfferInterestView,
  addFavourite,
  listFavourites,
  listInterests,
  removeFavourite,
  removeInterest,
  upsertInterest,
} from '../api/favourites-api';

export interface FavouritesState {
  favourites: FavouriteView[];
  interests: OfferInterestView[];
  loading: boolean;
  savingOfferId: number | null;
  error: string | null;
  loaded: boolean;
}

export interface FavouritesLoadResult {
  favourites: FavouriteView[];
  interests: OfferInterestView[];
}

export interface SaveInterestArgs {
  offerId: number;
  targetPrice?: number | null;
  targetDate?: string | null;
}

interface FavouritesRootState {
  favourites: FavouritesState;
}

const initialState: FavouritesState = {
  favourites: [],
  interests: [],
  loading: false,
  savingOfferId: null,
  error: null,
  loaded: false,
};

export const loadFavourites = createAsyncThunk<FavouritesLoadResult, void>('favourites/loadFavourites', async () => {
  const [favourites, interests] = await Promise.all([listFavourites(), listInterests()]);
  return { favourites, interests };
});

export const addFavouriteForOffer = createAsyncThunk<FavouriteView, number>('favourites/addFavourite', async offerId =>
  addFavourite(offerId),
);

export const removeFavouriteForOffer = createAsyncThunk<number, number>('favourites/removeFavourite', async offerId => {
  await removeFavourite(offerId);
  return offerId;
});

export const saveInterest = createAsyncThunk<OfferInterestView, SaveInterestArgs>(
  'favourites/saveInterest',
  async ({ offerId, targetPrice, targetDate }) =>
    upsertInterest(offerId, {
      targetPrice: targetPrice ?? null,
      targetDate: targetDate ?? null,
    }),
);

export const removeInterestForOffer = createAsyncThunk<number, number>('favourites/removeInterest', async offerId => {
  await removeInterest(offerId);
  return offerId;
});

const favouritesSlice = createSlice({
  name: 'favourites',
  initialState,
  reducers: {},
  extraReducers(builder) {
    builder
      .addCase(loadFavourites.pending, state => {
        state.loading = true;
        state.error = null;
      })
      .addCase(loadFavourites.fulfilled, (state, action) => {
        state.loading = false;
        state.loaded = true;
        state.error = null;
        state.favourites = action.payload.favourites;
        state.interests = action.payload.interests;
      })
      .addCase(loadFavourites.rejected, (state, action) => {
        state.loading = false;
        state.error = action.error.message ?? 'Request failed';
      })
      .addCase(addFavouriteForOffer.pending, (state, action) => {
        state.savingOfferId = action.meta.arg;
        state.error = null;
      })
      .addCase(addFavouriteForOffer.fulfilled, (state, action) => {
        state.savingOfferId = null;
        state.error = null;
        const index = state.favourites.findIndex(favourite => favourite.offerId === action.payload.offerId);
        if (index >= 0) {
          state.favourites[index] = action.payload;
        } else {
          state.favourites.push(action.payload);
        }
      })
      .addCase(addFavouriteForOffer.rejected, (state, action) => {
        state.savingOfferId = null;
        state.error = action.error.message ?? 'Request failed';
      })
      .addCase(removeFavouriteForOffer.pending, (state, action) => {
        state.savingOfferId = action.meta.arg;
        state.error = null;
      })
      .addCase(removeFavouriteForOffer.fulfilled, (state, action) => {
        state.savingOfferId = null;
        state.error = null;
        state.favourites = state.favourites.filter(favourite => favourite.offerId !== action.payload);
      })
      .addCase(removeFavouriteForOffer.rejected, (state, action) => {
        state.savingOfferId = null;
        state.error = action.error.message ?? 'Request failed';
      })
      .addCase(saveInterest.pending, (state, action) => {
        state.savingOfferId = action.meta.arg.offerId;
        state.error = null;
      })
      .addCase(saveInterest.fulfilled, (state, action) => {
        state.savingOfferId = null;
        state.error = null;
        const index = state.interests.findIndex(interest => interest.offerId === action.payload.offerId);
        if (index >= 0) {
          state.interests[index] = action.payload;
        } else {
          state.interests.push(action.payload);
        }
      })
      .addCase(saveInterest.rejected, (state, action) => {
        state.savingOfferId = null;
        state.error = action.error.message ?? 'Request failed';
      })
      .addCase(removeInterestForOffer.pending, (state, action) => {
        state.savingOfferId = action.meta.arg;
        state.error = null;
      })
      .addCase(removeInterestForOffer.fulfilled, (state, action) => {
        state.savingOfferId = null;
        state.error = null;
        state.interests = state.interests.filter(interest => interest.offerId !== action.payload);
      })
      .addCase(removeInterestForOffer.rejected, (state, action) => {
        state.savingOfferId = null;
        state.error = action.error.message ?? 'Request failed';
      });
  },
});

export const selectFavouritesState = (state: FavouritesRootState): FavouritesState => state.favourites;
export const selectFavouriteList = (state: FavouritesRootState): FavouriteView[] => state.favourites.favourites;
export const selectInterestList = (state: FavouritesRootState): OfferInterestView[] => state.favourites.interests;
export const selectFavouritesLoading = (state: FavouritesRootState): boolean => state.favourites.loading;
export const selectFavouritesError = (state: FavouritesRootState): string | null => state.favourites.error;
export const selectFavouritesLoaded = (state: FavouritesRootState): boolean => state.favourites.loaded;
export const selectSavingOfferId = (state: FavouritesRootState): number | null => state.favourites.savingOfferId;

export default favouritesSlice.reducer;
