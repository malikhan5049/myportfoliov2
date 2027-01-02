import type { CityKey } from '../cities';

export type { CityKey };

export type OfferCategory = 'DINING' | 'GROCERY' | 'ENTERTAINMENT' | 'SHOPPING';

export type OfferChannel = 'IN_STORE' | 'ONLINE' | 'BOTH';

export type OfferConfidence = 'HIGH' | 'MEDIUM' | 'LOW';

export type TimingAnswer = 'BUY_NOW' | 'WAIT_UNTIL' | 'UNKNOWN';

export type TimingReasonCode = 'SALE_SEASON_ACTIVE' | 'SALE_SEASON_UPCOMING' | 'OFFER_WINDOW_CURRENT' | 'OFFER_WINDOW_NEXT' | 'NO_SIGNAL';

export interface TimingAnswerView {
  offerId: number;
  answer: TimingAnswer;
  waitUntil?: string | null;
  reasonCode: TimingReasonCode;
  seasonKey?: string | null;
  seasonNameEn?: string | null;
  seasonNameAr?: string | null;
  confidence: OfferConfidence;
  evaluatedOn: string;
}

export type EligibilityKind = 'CARD' | 'PROGRAMME' | 'NONE';

export interface Coordinates {
  lat: number;
  lon: number;
}

export type TaxonomyDimension = 'DOMAIN' | 'OFFER_TYPE';

export interface TaxonomyTerm {
  code: string;
  dimension: TaxonomyDimension;
  parentCode?: string | null;
  labelEn: string;
  labelAr: string;
  sortOrder: number;
  active?: boolean;
}

export interface OfferCategoryTerm {
  code: string;
  dimension: TaxonomyDimension;
  confidence: number;
  isPrimary: boolean;
}

export interface MatchAnchor {
  type: 'BRANCH' | 'BUSINESS' | 'CITY';
  businessPlaceId?: number | null;
  nameEn?: string | null;
  nameAr?: string | null;
  latitude?: number | null;
  longitude?: number | null;
  source: 'INTERNAL' | 'OSM' | 'CITY';
}

export interface OfferMatch {
  method: 'BRANCH' | 'CITY' | 'BRAND' | 'PRODUCT_EXACT' | 'WEBSITE' | 'PRODUCT_CATEGORY' | 'KEYWORD' | 'NONE';
  reasonCode: string;
  confidence: number;
  restriction: 'NONE' | 'BRANCH' | 'CITY' | 'BRANCH_AND_CITY';
  restrictionMatch?: string | null;
  anchor?: MatchAnchor | null;
  distanceMetres?: number | null;
}

export interface FacetEntry {
  code: string;
  count: number;
}

export interface FacetCounts {
  domain: FacetEntry[];
  offerType: FacetEntry[];
}

export interface AppliedFilters {
  category: string[];
  offerTypes: string[];
  merchantIds: number[];
  issuers: string[];
}

export interface OfferInsights {
  scope: 'ALL_ACTIVE';
  asOf: string;
  totalOffers: number;
  totalStores: number;
  totalIssuers: number;
  banks: { issuer: string; offerCount: number; cardCount: number }[];
  stores: {
    merchantId: number;
    merchantSlug?: string | null;
    brandKey?: string | null;
    nameEn?: string | null;
    nameAr?: string | null;
    offerCount: number;
  }[];
  categories: { code: string; offerCount: number }[];
  offerTypes: { code: string; offerCount: number }[];
}

export type OfferInsightsResponse = OfferInsights;

export interface OfferDetailContext {
  lat: number;
  lon: number;
  radius?: number;
}

export interface NearbyQueryParams {
  lat: number;
  lon: number;
  radius?: number;
  limit?: number;
  offset?: number;
  category?: string[];
  offerTypes?: string[];
  q?: string;
  cardProductIds?: number[];
  merchantIds?: number[];
  brandKeys?: string[];
  issuers?: string[];
  countryCode?: string;
}

export interface OfferSummary {
  id: number;
  offerKey: string;
  titleEn: string;
  titleAr?: string | null;
  summaryEn?: string | null;
  summaryAr?: string | null;
  category: OfferCategory;
  channel: string;
  condition?: string | null;
  price?: number | null;
  originalPrice?: number | null;
  currency?: string | null;
  flyerUrl?: string | null;
  flyerPages?: number | null;
  merchantSlug?: string | null;
  merchantNameEn?: string | null;
  merchantNameAr?: string | null;
  branchId?: number | null;
  branchAddressEn?: string | null;
  branchCity?: string | null;
  branchLatitude?: number | null;
  branchLongitude?: number | null;
  distanceMetres?: number | null;
  lastObservedAt?: string | null;
  sourceId?: string | null;
  categoryPaths?: string[][];
  categoryTerms?: OfferCategoryTerm[];
  offerTypes?: string[];
  brandKey?: string | null;
  match?: OfferMatch | null;
  anchorType?: 'BRANCH' | 'BUSINESS' | 'CITY' | 'NONE';
  sourceUrl: string;
  lastVerifiedAt: string;
  confidence?: string | null;
  deepLink?: string | null;
  eligibilityKind?: EligibilityKind | null;
  eligibilityTextEn?: string | null;
  eligibilityTextAr?: string | null;
  validFrom?: string | null;
  validTo?: string | null;
  promoCode?: string | null;
  benefitType?: string | null;
  benefitValue?: number | null;
  countryCode?: string | null;
  marketScope?: string | null;
  cityKey?: string | null;
  sourceName?: string | null;
  sourceLicense?: string | null;
  sourceAttributionUrl?: string | null;
}

export interface NearbySearchResponse {
  nearby: OfferSummary[];
  online: OfferSummary[];
  unmatched: OfferSummary[];
  centreLatitude: number;
  centreLongitude: number;
  radiusMetres: number;
  total: number;
  returned: number;
  hasMore: boolean;
  nextOffset: number;
  marketResolved: boolean;
  resolvedCountry?: string | null;
  taxonomyVersion: number;
  applied: AppliedFilters;
  facets: FacetCounts;
}

export interface SearchIntent {
  categories: string[];
  keywords?: string | null;
  latitude?: number | null;
  longitude?: number | null;
  radiusMetres?: number | null;
  minPrice?: number | null;
  maxPrice?: number | null;
  countryCode?: string | null;
}

export interface OfferSearchIntentParams {
  q: string;
  lat?: number;
  lon?: number;
  radius?: number;
  limit?: number;
  offset?: number;
  countryCode?: string;
}

export interface OfferSearchIntentResponse {
  query: string;
  intent: SearchIntent;
  results: NearbySearchResponse;
}

export interface EligibilityRuleView {
  id: number;
  kind: EligibilityKind;
  cardProductId?: number | null;
  cardProductNameEn?: string | null;
  cardIssuer?: string | null;
  cardNetwork?: string | null;
  cardType?: string | null;
  programmeId?: number | null;
  programmeName?: string | null;
  textEn?: string | null;
  textAr?: string | null;
}

export interface OfferWindowView {
  id: number;
  validFrom: string;
  validTo?: string | null;
  daysOfWeek?: string | null;
  startTime?: string | null;
  endTime?: string | null;
  timezone?: string | null;
}

export interface OfferDetail {
  id: number;
  offerKey: string;
  titleEn: string;
  titleAr?: string | null;
  summaryEn?: string | null;
  summaryAr?: string | null;
  category: OfferCategory;
  channel: string;
  condition?: string | null;
  price?: number | null;
  originalPrice?: number | null;
  currency?: string | null;
  flyerUrl?: string | null;
  flyerPages?: number | null;
  sourceUrl: string;
  lastVerifiedAt: string;
  lastObservedAt?: string | null;
  categoryPaths?: string[][];
  categoryTerms?: OfferCategoryTerm[];
  offerTypes?: string[];
  brandKey?: string | null;
  match?: OfferMatch | null;
  anchorType?: 'BRANCH' | 'BUSINESS' | 'CITY' | 'NONE';
  distanceMetres?: number | null;
  deepLink?: string | null;
  confidence?: string | null;
  merchantId?: number | null;
  merchantSlug?: string | null;
  merchantNameEn?: string | null;
  merchantNameAr?: string | null;
  merchantWebsite?: string | null;
  merchantPhone?: string | null;
  merchantAppUrl?: string | null;
  merchantLogoUrl?: string | null;
  branchId?: number | null;
  branchCity?: string | null;
  branchAddressEn?: string | null;
  branchAddressAr?: string | null;
  branchHours?: string | null;
  branchLatitude?: number | null;
  branchLongitude?: number | null;
  promoCode?: string | null;
  benefitType?: string | null;
  benefitValue?: number | null;
  countryCode?: string | null;
  marketScope?: string | null;
  cityKey?: string | null;
  sourceName?: string | null;
  sourceLicense?: string | null;
  sourceAttributionUrl?: string | null;
  eligibility: EligibilityRuleView[];
  windows: OfferWindowView[];
}

export interface SocialProof {
  offerId: number;
  distinctSavers: number | null;
  threshold: number;
  visible: boolean;
  demoData: boolean;
}

export interface CardProductView {
  id: number;
  issuer: string;
  nameEn: string;
  nameAr?: string | null;
  network?: string | null;
  type?: string | null;
  tier?: string | null;
  imageUrl?: string | null;
}
