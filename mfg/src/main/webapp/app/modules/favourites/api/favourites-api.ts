import axios from 'axios';

export const API_BASE = '/services/mfg/api';

export interface OfferCardView {
  id: number;
  titleEn: string;
  titleAr: string | null;
  merchantNameEn: string | null;
  merchantNameAr: string | null;
  price: number | null;
  originalPrice: number | null;
  currency: string | null;
  deepLink: string | null;
  status: string | null;
  benefitType: string | null;
  benefitValue: number | null;
}

export type GoodTimeVerdict = 'GOOD_NOW' | 'WAIT' | 'UNKNOWN';

export type GoodTimeReason =
  'TIMING_BUY_NOW' | 'OFFER_EXPIRING_SOON' | 'DISCOUNT_THRESHOLD' | 'TIMING_WAIT' | 'OFFER_UNAVAILABLE' | 'NO_SIGNAL';

export interface GoodTimeView {
  goodTimeNow: boolean;
  verdict: GoodTimeVerdict;
  reason: GoodTimeReason;
  waitUntil: string | null;
  windowEndsOn: string | null;
}

export type CardMatchKind = 'EXACT_CARD' | 'NETWORK_MATCH' | 'TYPE_MATCH' | 'ISSUER_MATCH';

export interface CardSuggestionView {
  cardProductId: number;
  issuer: string;
  name: string;
  network: string | null;
  type: string | null;
  tier: string | null;
  label: string | null;
  matchKind: CardMatchKind;
}

export interface SuggestionView {
  bestTime: GoodTimeView;
  bestCard: CardSuggestionView | null;
}

export interface FavouriteView {
  id: number;
  offerId: number;
  createdAt: string;
  offer: OfferCardView;
  suggestion: SuggestionView;
}

export interface OfferInterestView {
  id: number;
  offerId: number;
  targetPrice: number | null;
  targetDate: string | null;
  createdAt: string;
  updatedAt: string;
  offer: OfferCardView;
  suggestion: SuggestionView;
}

export interface InterestRequest {
  targetPrice?: number | null;
  targetDate?: string | null;
}

export const listFavourites = async (): Promise<FavouriteView[]> => {
  const response = await axios.get<FavouriteView[]>(`${API_BASE}/me/favourites`);
  return response.data;
};

export const addFavourite = async (offerId: number): Promise<FavouriteView> => {
  const response = await axios.post<FavouriteView>(`${API_BASE}/me/favourites/${offerId}`);
  return response.data;
};

export const removeFavourite = async (offerId: number): Promise<void> => {
  await axios.delete<void>(`${API_BASE}/me/favourites/${offerId}`);
};

export const listInterests = async (): Promise<OfferInterestView[]> => {
  const response = await axios.get<OfferInterestView[]>(`${API_BASE}/me/interests`);
  return response.data;
};

export const upsertInterest = async (offerId: number, request: InterestRequest = {}): Promise<OfferInterestView> => {
  const response = await axios.put<OfferInterestView>(`${API_BASE}/me/interests/${offerId}`, request);
  return response.data;
};

export const removeInterest = async (offerId: number): Promise<void> => {
  await axios.delete<void>(`${API_BASE}/me/interests/${offerId}`);
};
