import { PayloadAction, createAsyncThunk, createSlice } from '@reduxjs/toolkit';

import { fetchNearby, fetchOfferDetail, fetchSocialProof } from '../api/browse-api';
import type { CityKey, Coordinates, NearbySearchResponse, OfferCategory, OfferDetail, OfferSummary, SocialProof } from '../api/types';
import { categoriesForChips, type IntentChip } from '../intent';
import { CITY_CENTRES, DEFAULT_CITY, DEFAULT_RADIUS_M, readLastCity, writeLastCity, type LocationSource } from '../location';

export interface BrowseState {
  city: CityKey;
  locationSource: LocationSource;
  coords: Coordinates | null;
  radiusMetres: number;
  selectedChips: IntentChip[];
  queryText: string;
  nearby: OfferSummary[];
  online: OfferSummary[];
  loading: boolean;
  error: string | null;
  detail: OfferDetail | null;
  detailNotFound: boolean;
  socialProof?: SocialProof | null;
}

export interface OfferDetailRejection {
  message: string;
  status?: number;
}

export interface LoadNearbyOverrides {
  lat?: number;
  lon?: number;
  city?: CityKey;
  radius?: number;
  limit?: number;
  categories?: OfferCategory[];
  q?: string;
  cardProductIds?: number[];
}

interface BrowseRootState {
  browse: BrowseState;
}

const initialCity = (): CityKey => {
  try {
    if (typeof localStorage !== 'undefined') {
      return readLastCity(localStorage);
    }
  } catch {
    // storage unavailable — fall back to the default city
  }
  return DEFAULT_CITY;
};

const persistCity = (city: CityKey): void => {
  try {
    if (typeof localStorage !== 'undefined') {
      writeLastCity(localStorage, city);
    }
  } catch {
    // storage unavailable — keep the city in memory only
  }
};

const initialState: BrowseState = {
  city: initialCity(),
  locationSource: 'default',
  coords: null,
  radiusMetres: DEFAULT_RADIUS_M,
  selectedChips: [],
  queryText: '',
  nearby: [],
  online: [],
  loading: false,
  error: null,
  detail: null,
  detailNotFound: false,
  socialProof: null,
};

export const loadNearby = createAsyncThunk<NearbySearchResponse, LoadNearbyOverrides | undefined, { state: BrowseRootState }>(
  'browse/loadNearby',
  async (overrides = {}, { getState }) => {
    const { browse } = getState();
    const city = overrides.city ?? browse.city;
    const centre = CITY_CENTRES[city] ?? CITY_CENTRES[DEFAULT_CITY];
    const lat = overrides.lat ?? browse.coords?.lat ?? centre.lat;
    const lon = overrides.lon ?? browse.coords?.lon ?? centre.lon;
    const categories = overrides.categories ?? categoriesForChips(browse.selectedChips);
    const q = overrides.q ?? browse.queryText;
    return fetchNearby({
      lat,
      lon,
      radius: overrides.radius ?? browse.radiusMetres,
      limit: overrides.limit,
      categories,
      q,
      cardProductIds: overrides.cardProductIds,
    });
  },
);

export const loadOfferDetail = createAsyncThunk<OfferDetail, number, { state: BrowseRootState; rejectValue: OfferDetailRejection }>(
  'browse/loadOfferDetail',
  async (id: number, { rejectWithValue }) => {
    try {
      return await fetchOfferDetail(id);
    } catch (error) {
      const errorWithResponse = error as { message?: string; response?: { status?: number }; status?: number };
      return rejectWithValue({
        message: errorWithResponse?.message ?? 'Request failed',
        status: errorWithResponse?.response?.status ?? errorWithResponse?.status,
      });
    }
  },
);

export const loadSocialProof = createAsyncThunk<SocialProof | null, number>('browse/loadSocialProof', async (id: number) => {
  try {
    return await fetchSocialProof(id);
  } catch {
    return null;
  }
});

const browseSlice = createSlice({
  name: 'browse',
  initialState,
  reducers: {
    setCity(state, action: PayloadAction<CityKey>) {
      state.city = action.payload;
      state.locationSource = 'manual';
      state.coords = null;
      persistCity(action.payload);
    },
    setGeolocationCoords(state, action: PayloadAction<Coordinates & { city?: CityKey }>) {
      const { lat, lon, city } = action.payload;
      state.coords = { lat, lon };
      state.locationSource = 'geolocation';
      if (city) {
        state.city = city;
        persistCity(city);
      }
    },
    toggleChip(state, action: PayloadAction<IntentChip>) {
      const index = state.selectedChips.indexOf(action.payload);
      if (index >= 0) {
        state.selectedChips.splice(index, 1);
      } else {
        state.selectedChips.push(action.payload);
      }
    },
    setQueryText(state, action: PayloadAction<string>) {
      state.queryText = action.payload;
    },
    clearIntent(state) {
      state.selectedChips = [];
      state.queryText = '';
    },
  },
  extraReducers(builder) {
    builder
      .addCase(loadNearby.pending, state => {
        state.loading = true;
        state.error = null;
      })
      .addCase(loadNearby.fulfilled, (state, action) => {
        state.loading = false;
        state.error = null;
        state.nearby = action.payload.nearby;
        state.online = action.payload.online;
      })
      .addCase(loadNearby.rejected, (state, action) => {
        state.loading = false;
        state.error = action.error.message ?? 'Request failed';
      })
      .addCase(loadOfferDetail.pending, state => {
        state.loading = true;
        state.error = null;
        state.detail = null;
        state.detailNotFound = false;
        state.socialProof = null;
      })
      .addCase(loadOfferDetail.fulfilled, (state, action) => {
        state.loading = false;
        state.error = null;
        state.detail = action.payload;
        state.detailNotFound = false;
      })
      .addCase(loadOfferDetail.rejected, (state, action) => {
        state.loading = false;
        state.detail = null;
        state.error = action.payload?.message ?? action.error.message ?? 'Request failed';
        state.detailNotFound = action.payload?.status === 404;
        state.socialProof = null;
      })
      .addCase(loadSocialProof.pending, state => {
        state.socialProof = null;
      })
      .addCase(loadSocialProof.fulfilled, (state, action) => {
        state.socialProof = action.payload;
      })
      .addCase(loadSocialProof.rejected, state => {
        state.socialProof = null;
      });
  },
});

export const { setCity, setGeolocationCoords, toggleChip, setQueryText, clearIntent } = browseSlice.actions;

export const selectNearby = (state: BrowseRootState): OfferSummary[] => state.browse.nearby;
export const selectOnline = (state: BrowseRootState): OfferSummary[] => state.browse.online;
export const selectShowSetLocationLabel = (state: BrowseRootState): boolean => state.browse.locationSource === 'default';
export const selectDetailNotFound = (state: BrowseRootState): boolean => state.browse.detailNotFound;

export default browseSlice.reducer;
