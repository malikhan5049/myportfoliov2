import { PayloadAction, createAsyncThunk, createSlice } from '@reduxjs/toolkit';

import { fetchInsights, fetchNearby, fetchOfferDetail, fetchSocialProof, fetchTaxonomy } from '../api/browse-api';
import type {
  AppliedFilters,
  Coordinates,
  FacetCounts,
  NearbyQueryParams,
  NearbySearchResponse,
  OfferDetail,
  OfferDetailContext,
  OfferInsights,
  OfferSummary,
  SocialProof,
  TaxonomyTerm,
} from '../api/types';
import {
  applyInsightFilter as applyInsightFilterToFilters,
  clearAllFilters as clearFilters,
  emptyFilters,
  removeFilter,
  toggleCategory,
  toggleOfferType,
} from '../browse-filters';
import type { BrowseFilters, InsightFilterItem, InsightFilterKind } from '../browse-filters';
import { categoriesForChips, type IntentChip } from '../intent';
import {
  CITY_CENTRES,
  DEFAULT_CITY,
  DEFAULT_RADIUS_M,
  MAX_RADIUS_M,
  MIN_RADIUS_M,
  getLocalStorage,
  writeLastLocation,
  type LocationSource,
} from '../location';

export const BROWSE_PAGE_SIZE = 50;

export interface BrowseState {
  coords: Coordinates | null;
  locationSource: LocationSource;
  approximate: boolean;
  radiusMetres: number;
  filters: BrowseFilters;
  selectedChips: IntentChip[];
  queryText: string;
  taxonomyTerms: TaxonomyTerm[];
  nearby: OfferSummary[];
  online: OfferSummary[];
  unmatched: OfferSummary[];
  total: number;
  returned: number;
  hasMore: boolean;
  nextOffset: number;
  facets: FacetCounts;
  applied: AppliedFilters;
  marketResolved: boolean;
  resolvedCountry: string | null;
  taxonomyVersion: number;
  loading: boolean;
  loadingMore: boolean;
  error: string | null;
  insights: OfferInsights | null;
  insightsUnavailable: boolean;
  detail: OfferDetail | null;
  detailNotFound: boolean;
  socialProof?: SocialProof | null;
}

export interface OfferDetailRejection {
  message: string;
  status?: number;
}

export interface LoadOfferDetailArg {
  id: number;
  context?: OfferDetailContext;
}

export interface LoadNearbyOverrides {
  lat?: number;
  lon?: number;
  radius?: number;
  limit?: number;
  category?: string[];
  offerTypes?: string[];
  q?: string;
  cardProductIds?: number[];
  merchantIds?: number[];
  brandKeys?: string[];
  issuers?: string[];
  countryCode?: string;
}

interface BrowseRootState {
  browse: BrowseState;
}

const emptyFacets = (): FacetCounts => ({ domain: [], offerType: [] });

const emptyApplied = (): AppliedFilters => ({ category: [], offerTypes: [], merchantIds: [], issuers: [] });

const initialState: BrowseState = {
  coords: null,
  locationSource: 'default',
  approximate: false,
  radiusMetres: DEFAULT_RADIUS_M,
  filters: emptyFilters(),
  selectedChips: [],
  queryText: '',
  taxonomyTerms: [],
  nearby: [],
  online: [],
  unmatched: [],
  total: 0,
  returned: 0,
  hasMore: false,
  nextOffset: 0,
  facets: emptyFacets(),
  applied: emptyApplied(),
  marketResolved: false,
  resolvedCountry: null,
  taxonomyVersion: 0,
  loading: false,
  loadingMore: false,
  error: null,
  insights: null,
  insightsUnavailable: false,
  detail: null,
  detailNotFound: false,
  socialProof: null,
};

const buildNearbyQuery = (state: BrowseState, overrides: LoadNearbyOverrides = {}, offset = 0): NearbyQueryParams => {
  const centre = state.coords ?? CITY_CENTRES[DEFAULT_CITY];
  const q = overrides.q ?? (state.filters.q.trim() || state.queryText.trim());
  return {
    lat: overrides.lat ?? centre.lat,
    lon: overrides.lon ?? centre.lon,
    radius: overrides.radius ?? state.radiusMetres,
    limit: overrides.limit ?? BROWSE_PAGE_SIZE,
    offset,
    category: overrides.category ?? state.filters.category,
    offerTypes: overrides.offerTypes ?? state.filters.offerTypes,
    q,
    cardProductIds: overrides.cardProductIds,
    merchantIds: overrides.merchantIds ?? state.filters.merchantIds,
    brandKeys: overrides.brandKeys ?? state.filters.brandKeys,
    issuers: overrides.issuers ?? state.filters.issuers,
    countryCode: overrides.countryCode,
  };
};

export const loadTaxonomy = createAsyncThunk<TaxonomyTerm[], void>('browse/loadTaxonomy', async () => {
  try {
    return await fetchTaxonomy();
  } catch {
    return [];
  }
});

export const loadInsights = createAsyncThunk<OfferInsights | null, string | undefined>(
  'browse/loadInsights',
  async (countryCode?: string) => {
    try {
      return await fetchInsights(countryCode);
    } catch {
      return null;
    }
  },
);

export const loadNearby = createAsyncThunk<NearbySearchResponse, LoadNearbyOverrides | undefined, { state: BrowseRootState }>(
  'browse/loadNearby',
  async (overrides = {}, { getState }) => fetchNearby(buildNearbyQuery(getState().browse, overrides, 0)),
);

export const loadMoreNearby = createAsyncThunk<NearbySearchResponse, void, { state: BrowseRootState }>(
  'browse/loadMoreNearby',
  async (_: void, { getState }) => {
    const { browse } = getState();
    return fetchNearby(buildNearbyQuery(browse, {}, browse.nextOffset));
  },
);

export const loadOfferDetail = createAsyncThunk<
  OfferDetail,
  number | LoadOfferDetailArg,
  { state: BrowseRootState; rejectValue: OfferDetailRejection }
>('browse/loadOfferDetail', async (arg, { getState, rejectWithValue }) => {
  const id = typeof arg === 'number' ? arg : arg.id;
  const explicitContext = typeof arg === 'number' ? undefined : arg.context;
  const { browse } = getState();
  const activeContext = browse.coords ? { lat: browse.coords.lat, lon: browse.coords.lon, radius: browse.radiusMetres } : undefined;
  const context = explicitContext ?? activeContext;
  try {
    return context ? await fetchOfferDetail(id, context) : await fetchOfferDetail(id);
  } catch (error) {
    const errorWithResponse = error as { message?: string; response?: { status?: number }; status?: number };
    const message = errorWithResponse?.message ?? 'Request failed';
    const status = errorWithResponse?.response?.status ?? errorWithResponse?.status ?? (message.trim() === '404' ? 404 : undefined);
    return rejectWithValue({ message, status });
  }
});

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
    setGeolocationCoords(state, action: PayloadAction<Coordinates>) {
      const { lat, lon } = action.payload;
      state.coords = { lat, lon };
      state.locationSource = 'geolocation';
      state.approximate = false;
      state.nextOffset = 0;
      try {
        writeLastLocation(getLocalStorage(), state.coords);
      } catch {
        // storage unavailable - keep the location in memory only
      }
    },
    setFallbackLocation(state) {
      state.coords = { ...CITY_CENTRES[DEFAULT_CITY] };
      state.locationSource = 'default';
      state.approximate = true;
      state.nextOffset = 0;
    },
    setRadiusMetres(state, action: PayloadAction<number>) {
      const requested = action.payload;
      state.radiusMetres = Number.isFinite(requested) ? Math.min(MAX_RADIUS_M, Math.max(MIN_RADIUS_M, requested)) : DEFAULT_RADIUS_M;
      state.nextOffset = 0;
    },
    setFilters(state, action: PayloadAction<BrowseFilters>) {
      state.filters = action.payload;
      state.queryText = action.payload.q;
      state.nextOffset = 0;
    },
    toggleDomainSelection(state, action: PayloadAction<string>) {
      state.filters = toggleCategory(state.filters, action.payload, state.taxonomyTerms);
      state.nextOffset = 0;
    },
    toggleOfferTypeSelection(state, action: PayloadAction<string>) {
      state.filters = toggleOfferType(state.filters, action.payload, state.taxonomyTerms);
      state.nextOffset = 0;
    },
    removeActiveFilter: {
      reducer(state, action: PayloadAction<{ kind: keyof BrowseFilters; value?: string | number }>) {
        state.filters = removeFilter(state.filters, action.payload.kind, action.payload.value);
        state.queryText = state.filters.q;
        state.nextOffset = 0;
      },
      prepare(kind: keyof BrowseFilters, value?: string | number) {
        return { payload: { kind, value } };
      },
    },
    clearAllFilters(state) {
      state.filters = clearFilters();
      state.queryText = '';
      state.selectedChips = [];
      state.nextOffset = 0;
    },
    setQueryText(state, action: PayloadAction<string>) {
      state.queryText = action.payload;
      state.filters = { ...state.filters, q: action.payload };
      state.nextOffset = 0;
    },
    applyInsightFilter: {
      reducer(state, action: PayloadAction<{ kind: InsightFilterKind; item: InsightFilterItem }>) {
        state.filters = applyInsightFilterToFilters(state.filters, action.payload.kind, action.payload.item);
        state.nextOffset = 0;
      },
      prepare(kind: InsightFilterKind, item: InsightFilterItem) {
        return { payload: { kind, item } };
      },
    },
    setIntentChips(state, action: PayloadAction<IntentChip[]>) {
      state.selectedChips = action.payload;
      state.filters = { ...state.filters, category: categoriesForChips(action.payload) };
      state.nextOffset = 0;
    },
    clearIntent(state) {
      state.selectedChips = [];
      state.queryText = '';
      state.filters = { ...state.filters, category: [], q: '' };
      state.nextOffset = 0;
    },
  },
  extraReducers(builder) {
    builder
      .addCase(loadTaxonomy.fulfilled, (state, action) => {
        state.taxonomyTerms = action.payload;
      })
      .addCase(loadTaxonomy.rejected, state => {
        state.taxonomyTerms = [];
      })
      .addCase(loadInsights.pending, state => {
        state.insightsUnavailable = false;
      })
      .addCase(loadInsights.fulfilled, (state, action) => {
        if (action.payload) {
          state.insights = action.payload;
          state.insightsUnavailable = false;
        } else {
          state.insights = null;
          state.insightsUnavailable = true;
        }
      })
      .addCase(loadInsights.rejected, state => {
        state.insights = null;
        state.insightsUnavailable = true;
      })
      .addCase(loadNearby.pending, state => {
        state.loading = true;
        state.error = null;
      })
      .addCase(loadNearby.fulfilled, (state, action) => {
        const payload = action.payload;
        state.loading = false;
        state.error = null;
        state.nearby = payload.nearby ?? [];
        state.online = payload.online ?? [];
        state.unmatched = payload.unmatched ?? [];
        state.total = payload.total ?? 0;
        state.returned = payload.returned ?? 0;
        state.hasMore = payload.hasMore ?? false;
        state.nextOffset = payload.nextOffset ?? 0;
        state.facets = payload.facets ?? emptyFacets();
        state.applied = payload.applied ?? emptyApplied();
        state.marketResolved = payload.marketResolved ?? false;
        state.resolvedCountry = payload.resolvedCountry ?? null;
        state.taxonomyVersion = payload.taxonomyVersion ?? 0;
      })
      .addCase(loadNearby.rejected, (state, action) => {
        state.loading = false;
        state.error = action.error.message ?? 'Request failed';
      })
      .addCase(loadMoreNearby.pending, state => {
        state.loadingMore = true;
        state.error = null;
      })
      .addCase(loadMoreNearby.fulfilled, (state, action) => {
        const payload = action.payload;
        state.loadingMore = false;
        state.error = null;
        state.nearby = [...state.nearby, ...(payload.nearby ?? [])];
        state.online = [...state.online, ...(payload.online ?? [])];
        state.unmatched = [...state.unmatched, ...(payload.unmatched ?? [])];
        state.total = payload.total ?? state.total;
        state.returned = payload.returned ?? state.returned;
        state.hasMore = payload.hasMore ?? false;
        state.nextOffset = payload.nextOffset ?? state.nextOffset;
        if (payload.facets) {
          state.facets = payload.facets;
        }
        if (payload.applied) {
          state.applied = payload.applied;
        }
        if (payload.marketResolved !== undefined) {
          state.marketResolved = payload.marketResolved;
        }
        if (payload.resolvedCountry !== undefined) {
          state.resolvedCountry = payload.resolvedCountry;
        }
        if (payload.taxonomyVersion !== undefined) {
          state.taxonomyVersion = payload.taxonomyVersion;
        }
      })
      .addCase(loadMoreNearby.rejected, (state, action) => {
        state.loadingMore = false;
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

export const {
  applyInsightFilter,
  clearAllFilters,
  clearIntent,
  removeActiveFilter,
  setFallbackLocation,
  setFilters,
  setGeolocationCoords,
  setIntentChips,
  setQueryText,
  setRadiusMetres,
  toggleDomainSelection,
  toggleOfferTypeSelection,
} = browseSlice.actions;

export const selectNearby = (state: BrowseRootState): OfferSummary[] => state.browse.nearby;
export const selectOnline = (state: BrowseRootState): OfferSummary[] => state.browse.online;
export const selectUnmatched = (state: BrowseRootState): OfferSummary[] => state.browse.unmatched;
export const selectShowSetLocationLabel = (state: BrowseRootState): boolean => state.browse.locationSource === 'default';
export const selectDetailNotFound = (state: BrowseRootState): boolean => state.browse.detailNotFound;

export default browseSlice.reducer;
