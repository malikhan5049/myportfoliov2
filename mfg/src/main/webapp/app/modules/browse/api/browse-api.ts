import axios from 'axios';

import { DEFAULT_RADIUS_M } from '../location';

import type {
  CardProductView,
  NearbyQueryParams,
  NearbySearchResponse,
  OfferSearchIntentParams,
  OfferSearchIntentResponse,
  OfferDetail,
  OfferDetailContext,
  OfferInsights,
  SocialProof,
  TaxonomyTerm,
  TimingAnswerView,
} from './types';

export const API_BASE = '/services/mfg/api';

const appendCommaList = (serialized: Record<string, string | number>, key: string, values?: (string | number)[]): void => {
  if (values && values.length > 0) {
    serialized[key] = values.join(',');
  }
};

export const serializeNearbyParams = (params: NearbyQueryParams): Record<string, string | number> => {
  const serialized: Record<string, string | number> = {
    lat: params.lat,
    lon: params.lon,
    radius: params.radius ?? DEFAULT_RADIUS_M,
  };

  if (params.limit !== undefined) {
    serialized.limit = params.limit;
  }

  if (params.offset !== undefined && params.offset > 0) {
    serialized.offset = params.offset;
  }

  appendCommaList(serialized, 'category', params.category);
  appendCommaList(serialized, 'offerTypes', params.offerTypes);
  appendCommaList(serialized, 'cardProductIds', params.cardProductIds);
  appendCommaList(serialized, 'merchantIds', params.merchantIds);
  appendCommaList(serialized, 'brandKeys', params.brandKeys);
  appendCommaList(serialized, 'issuers', params.issuers);

  const q = params.q?.trim();
  if (q) {
    serialized.q = q;
  }

  const countryCode = params.countryCode?.trim();
  if (countryCode) {
    serialized.countryCode = countryCode;
  }

  return serialized;
};

export const serializeSearchIntentParams = (params: OfferSearchIntentParams): Record<string, string | number> => {
  const serialized: Record<string, string | number> = {
    q: params.q.trim(),
  };

  if (params.lat !== undefined && params.lon !== undefined) {
    serialized.lat = params.lat;
    serialized.lon = params.lon;
  }

  if (params.radius !== undefined) {
    serialized.radius = params.radius;
  }

  if (params.limit !== undefined) {
    serialized.limit = params.limit;
  }

  if (params.offset !== undefined && params.offset > 0) {
    serialized.offset = params.offset;
  }

  const countryCode = params.countryCode?.trim();
  if (countryCode) {
    serialized.countryCode = countryCode;
  }

  return serialized;
};

const MAX_RETRY_AFTER_SECONDS = 5;
const DEFAULT_RETRY_AFTER_SECONDS = 1;

const responseStatus = (error: unknown): number | undefined =>
  (error as { response?: { status?: number } } | null | undefined)?.response?.status;

const responseRetryAfter = (error: unknown): unknown => {
  const headers = (error as { response?: { headers?: Record<string, unknown> & { get?: (name: string) => unknown } } } | null | undefined)
    ?.response?.headers;
  if (!headers) {
    return undefined;
  }
  if (typeof headers.get === 'function') {
    return headers.get('retry-after');
  }
  return headers['retry-after'] ?? headers['Retry-After'];
};

export const parseRetryAfterSeconds = (retryAfter: unknown): number => {
  const raw = Array.isArray(retryAfter) ? retryAfter[0] : retryAfter;
  if (raw === undefined || raw === null || raw === '') {
    return DEFAULT_RETRY_AFTER_SECONDS;
  }
  const seconds = Number(raw);
  if (Number.isFinite(seconds) && seconds >= 0) {
    return seconds;
  }
  return DEFAULT_RETRY_AFTER_SECONDS;
};

/** Delay in milliseconds before the single 429 retry, or null when the server asks to wait too long. */
export const retryDelayMsFor = (retryAfter: unknown): number | null => {
  const seconds = parseRetryAfterSeconds(retryAfter);
  if (seconds > MAX_RETRY_AFTER_SECONDS) {
    return null;
  }
  return Math.round(seconds * 1000);
};

const delay = (ms: number): Promise<void> =>
  new Promise(resolve => {
    setTimeout(resolve, ms);
  });

export const fetchNearby = async (params: NearbyQueryParams): Promise<NearbySearchResponse> => {
  const request = () =>
    axios.get<NearbySearchResponse>(`${API_BASE}/offers/nearby`, {
      params: serializeNearbyParams(params),
    });

  try {
    const response = await request();
    return response.data;
  } catch (error) {
    if (responseStatus(error) !== 429) {
      throw error;
    }
    const delayMs = retryDelayMsFor(responseRetryAfter(error));
    if (delayMs === null) {
      throw error;
    }
    await delay(delayMs);
    const response = await request();
    return response.data;
  }
};

export const fetchSearchIntent = async (params: OfferSearchIntentParams): Promise<OfferSearchIntentResponse> => {
  const request = () =>
    axios.get<OfferSearchIntentResponse>(`${API_BASE}/public/offers/search-intent`, {
      params: serializeSearchIntentParams(params),
    });

  try {
    const response = await request();
    return response.data;
  } catch (error) {
    if (responseStatus(error) !== 429) {
      throw error;
    }
    const delayMs = retryDelayMsFor(responseRetryAfter(error));
    if (delayMs === null) {
      throw error;
    }
    await delay(delayMs);
    const response = await request();
    return response.data;
  }
};

export const fetchTaxonomy = async (): Promise<TaxonomyTerm[]> => {
  const response = await axios.get<TaxonomyTerm[]>(`${API_BASE}/public/offers/taxonomy`);
  return response.data;
};

export const fetchInsights = async (countryCode?: string): Promise<OfferInsights> => {
  const url = `${API_BASE}/offers/insights`;
  const response = countryCode ? await axios.get<OfferInsights>(url, { params: { countryCode } }) : await axios.get<OfferInsights>(url);
  return response.data;
};

export const fetchOfferDetail = async (id: number, context?: OfferDetailContext): Promise<OfferDetail> => {
  const url = `${API_BASE}/public/offers/${id}`;
  const response = context
    ? await axios.get<OfferDetail>(url, {
        params: { lat: context.lat, lon: context.lon, radius: context.radius ?? DEFAULT_RADIUS_M },
      })
    : await axios.get<OfferDetail>(url);
  return response.data;
};

export const fetchOfferTiming = async (offerId: number): Promise<TimingAnswerView> => {
  const response = await axios.get<TimingAnswerView>(`${API_BASE}/public/offers/${offerId}/timing`);
  return response.data;
};

export const fetchCardProducts = async (): Promise<CardProductView[]> => {
  const response = await axios.get<CardProductView[]>(`${API_BASE}/public/card-products`);
  return response.data;
};

export const fetchSocialProof = async (id: number): Promise<SocialProof> => {
  const response = await axios.get<SocialProof>(`${API_BASE}/public/offers/${id}/social-proof`);
  return response.data;
};
