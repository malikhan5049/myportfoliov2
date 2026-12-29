import axios from 'axios';

import { DEFAULT_RADIUS_M } from '../location';

import type {
  CardProductView,
  NearbyQueryParams,
  NearbySearchResponse,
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

export const fetchNearby = async (params: NearbyQueryParams): Promise<NearbySearchResponse> => {
  const response = await axios.get<NearbySearchResponse>(`${API_BASE}/offers/nearby`, {
    params: serializeNearbyParams(params),
  });
  return response.data;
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
