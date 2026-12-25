import axios from 'axios';

import { DEFAULT_RADIUS_M } from '../location';

import type { CardProductView, NearbyQueryParams, NearbySearchResponse, OfferDetail, SocialProof, TimingAnswerView } from './types';

export const API_BASE = '/services/mfg/api';

export const serializeNearbyParams = (params: NearbyQueryParams): Record<string, string | number> => {
  const serialized: Record<string, string | number> = {
    lat: params.lat,
    lon: params.lon,
    radius: params.radius ?? DEFAULT_RADIUS_M,
  };

  if (params.limit !== undefined) {
    serialized.limit = params.limit;
  }

  if (params.categories && params.categories.length > 0) {
    serialized.categories = params.categories.join(',');
  }

  const q = params.q?.trim();
  if (q) {
    serialized.q = q;
  }

  if (params.cardProductIds && params.cardProductIds.length > 0) {
    serialized.cardProductIds = params.cardProductIds.join(',');
  }

  return serialized;
};

export const fetchNearby = async (params: NearbyQueryParams): Promise<NearbySearchResponse> => {
  const response = await axios.get<NearbySearchResponse>(`${API_BASE}/offers/nearby`, {
    params: serializeNearbyParams(params),
  });
  return response.data;
};

export const fetchOfferDetail = async (id: number): Promise<OfferDetail> => {
  const response = await axios.get<OfferDetail>(`${API_BASE}/public/offers/${id}`);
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
