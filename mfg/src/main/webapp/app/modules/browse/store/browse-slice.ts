import { PayloadAction, createAsyncThunk, createSlice } from '@reduxjs/toolkit';

import { fetchInsights, fetchNearby, fetchOfferDetail, fetchSocialProof, fetchTaxonomy, serializeNearbyParams } from '../api/browse-api';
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
export const NEARBY_CACHE_TTL_MS = 60_000;
export const NEARBY_CACHE_MAX_ENTRIES = 12;

export interface NearbyCacheEntry {
  response: NearbySearchResponse;
  cachedAt: number;
}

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
  loadingMoreRequestId: string | null;
  nearbyRequestSeq: number;
  nearbyRequestId: string | null;
  nearbyCache: Record<string, NearbyCacheEntry>;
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
  loadingMoreRequestId: null,
  nearbyRequestSeq: 0,
  nearbyRequestId: null,
  nearbyCache: {},
  error: null,
  insights: null,
  insightsUnavailable: false,
  detail: null,
  detailNotFound: false,
  socialProof: null,
};

const appendUniqueById = (existing: OfferSummary[], incoming?: OfferSummary[] | null): OfferSummary[] => {
  const seen = new Set(existing.map(offer => offer.id));
  const merged = [...existing];
  for (const offer of incoming ?? []) {
    if (offer && !seen.has(offer.id)) {
      seen.add(offer.id);
      merged.push(offer);
    }
  }
  return merged;
};

const displayedCount = (state: BrowseState): number => state.nearby.length + state.online.length + state.unmatched.length;

const resetPaging = (state: BrowseState): void => {
  state.nextOffset = 0;
  state.nearbyRequestSeq += 1;
  state.loadingMore = false;
  state.loadingMoreRequestId = null;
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

let activeNearbyAbort: AbortController | null = null;

const beginNearbyAbort = (): AbortController => {
  activeNearbyAbort?.abort();
  const controller = new AbortController();
  activeNearbyAbort = controller;
  return controller;
};

const clearNearbyAbort = (controller: AbortController): void => {
  if (activeNearbyAbort === controller) {
    activeNearbyAbort = null;
  }
};

const nearbyCacheKey = (query: NearbyQueryParams): string => JSON.stringify(serializeNearbyParams(query));

const pruneNearbyCache = (cache: Record<string, NearbyCacheEntry>, now: number): void => {
  for (const [key, entry] of Object.entries(cache)) {
    if (now - entry.cachedAt >= NEARBY_CACHE_TTL_MS) {
      delete cache[key];
    }
  }
  const keys = Object.keys(cache);
  if (keys.length > NEARBY_CACHE_MAX_ENTRIES) {
    keys.sort((a, b) => cache[a].cachedAt - cache[b].cachedAt);
    for (const key of keys.slice(0, keys.length - NEARBY_CACHE_MAX_ENTRIES)) {
      delete cache[key];
    }
  }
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

export interface LoadNearbyResult {
  response: NearbySearchResponse;
  cacheKey: string;
  cacheable: boolean;
  cachedAt: number;
}

export const loadNearby = createAsyncThunk<LoadNearbyResult, LoadNearbyOverrides | undefined, { state: BrowseRootState }>(
  'browse/loadNearby',
  async (overrides = {}, { getState }) => {
    const state = getState();
    const query = buildNearbyQuery(state.browse, overrides, 0);
    const cacheKey = nearbyCacheKey(query);
    const controller = beginNearbyAbort();
    try {
      const cached = state.browse.nearbyCache[cacheKey];
      const now = Date.now();
      if (cached && now - cached.cachedAt < NEARBY_CACHE_TTL_MS) {
        return { response: cached.response, cacheKey, cacheable: true, cachedAt: cached.cachedAt };
      }
      const response = await fetchNearby(query, { signal: controller.signal });
      return { response, cacheKey, cacheable: true, cachedAt: Date.now() };
    } finally {
      clearNearbyAbort(controller);
    }
  },
);

export interface LoadMoreNearbyResult {
  response: NearbySearchResponse;
  requestSeq: number;
}

export const loadMoreNearby = createAsyncThunk<LoadMoreNearbyResult, void, { state: BrowseRootState }>(
  'browse/loadMoreNearby',
  async (_: void, { getState }) => {
    const { browse } = getState();
    const requestSeq = browse.nearbyRequestSeq;
    const controller = beginNearbyAbort();
    try {
      const response = await fetchNearby(buildNearbyQuery(browse, {}, browse.nextOffset), { signal: controller.signal });
      return { response, requestSeq };
    } finally {
      clearNearbyAbort(controller);
    }
  },
  {
    condition(_: void, { getState }) {
      const { browse } = getState();
      return !browse.loadingMore && !browse.loading && browse.hasMore;
    },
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
      resetPaging(state);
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
      resetPaging(state);
    },
    setRadiusMetres(state, action: PayloadAction<number>) {
      const requested = action.payload;
      state.radiusMetres = Number.isFinite(requested) ? Math.min(MAX_RADIUS_M, Math.max(MIN_RADIUS_M, requested)) : DEFAULT_RADIUS_M;
      resetPaging(state);
    },
    setFilters(state, action: PayloadAction<BrowseFilters>) {
      state.filters = action.payload;
      state.queryText = action.payload.q;
      resetPaging(state);
    },
    toggleDomainSelection(state, action: PayloadAction<string>) {
      state.filters = toggleCategory(state.filters, action.payload, state.taxonomyTerms);
      resetPaging(state);
    },
    toggleOfferTypeSelection(state, action: PayloadAction<string>) {
      state.filters = toggleOfferType(state.filters, action.payload, state.taxonomyTerms);
      resetPaging(state);
    },
    removeActiveFilter: {
      reducer(state, action: PayloadAction<{ kind: keyof BrowseFilters; value?: string | number }>) {
        state.filters = removeFilter(state.filters, action.payload.kind, action.payload.value);
        state.queryText = state.filters.q;
        resetPaging(state);
      },
      prepare(kind: keyof BrowseFilters, value?: string | number) {
        return { payload: { kind, value } };
      },
    },
    clearAllFilters(state) {
      state.filters = clearFilters();
      state.queryText = '';
      state.selectedChips = [];
      resetPaging(state);
    },
    setQueryText(state, action: PayloadAction<string>) {
      state.queryText = action.payload;
      state.filters = { ...state.filters, q: action.payload };
      resetPaging(state);
    },
    applyInsightFilter: {
      reducer(state, action: PayloadAction<{ kind: InsightFilterKind; item: InsightFilterItem }>) {
        state.filters = applyInsightFilterToFilters(state.filters, action.payload.kind, action.payload.item);
        resetPaging(state);
      },
      prepare(kind: InsightFilterKind, item: InsightFilterItem) {
        return { payload: { kind, item } };
      },
    },
    setIntentChips(state, action: PayloadAction<IntentChip[]>) {
      state.selectedChips = action.payload;
      state.filters = { ...state.filters, category: categoriesForChips(action.payload) };
      resetPaging(state);
    },
    clearIntent(state) {
      state.selectedChips = [];
      state.queryText = '';
      state.filters = { ...state.filters, category: [], q: '' };
      resetPaging(state);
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
      .addCase(loadNearby.pending, (state, action) => {
        state.loading = true;
        state.error = null;
        state.nearbyRequestSeq += 1;
        state.nearbyRequestId = action.meta.requestId;
        state.loadingMore = false;
        state.loadingMoreRequestId = null;
      })
      .addCase(loadNearby.fulfilled, (state, action) => {
        if (action.meta.requestId !== state.nearbyRequestId) {
          return;
        }
        const { response: payload, cacheKey, cacheable, cachedAt } = action.payload;
        state.nearbyRequestId = null;
        state.loading = false;
        state.loadingMore = false;
        state.loadingMoreRequestId = null;
        state.error = null;
        state.nearby = payload.nearby ?? [];
        state.online = payload.online ?? [];
        state.unmatched = payload.unmatched ?? [];
        state.total = payload.total ?? 0;
        state.returned = displayedCount(state);
        state.hasMore = payload.hasMore ?? false;
        state.nextOffset = payload.nextOffset ?? 0;
        state.facets = payload.facets ?? emptyFacets();
        state.applied = payload.applied ?? emptyApplied();
        state.marketResolved = payload.marketResolved ?? false;
        state.resolvedCountry = payload.resolvedCountry ?? null;
        state.taxonomyVersion = payload.taxonomyVersion ?? 0;
        if (cacheable) {
          state.nearbyCache[cacheKey] = { response: payload, cachedAt };
          pruneNearbyCache(state.nearbyCache, Date.now());
        }
      })
      .addCase(loadNearby.rejected, (state, action) => {
        if (action.meta.requestId !== state.nearbyRequestId) {
          return;
        }
        state.nearbyRequestId = null;
        state.loading = false;
        state.error = action.error.message ?? 'Request failed';
      })
      .addCase(loadMoreNearby.pending, (state, action) => {
        state.loadingMore = true;
        state.loadingMoreRequestId = action.meta.requestId;
        state.error = null;
      })
      .addCase(loadMoreNearby.fulfilled, (state, action) => {
        if (action.meta.requestId !== state.loadingMoreRequestId) {
          return;
        }
        if (action.payload.requestSeq !== state.nearbyRequestSeq) {
          return;
        }
        const payload = action.payload.response;
        state.loadingMore = false;
        state.loadingMoreRequestId = null;
        state.error = null;
        state.nearby = appendUniqueById(state.nearby, payload.nearby);
        state.online = appendUniqueById(state.online, payload.online);
        state.unmatched = appendUniqueById(state.unmatched, payload.unmatched);
        state.total = payload.total ?? state.total;
        state.returned = displayedCount(state);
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
        if (action.meta.requestId !== state.loadingMoreRequestId) {
          return;
        }
        state.loadingMore = false;
        state.loadingMoreRequestId = null;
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
