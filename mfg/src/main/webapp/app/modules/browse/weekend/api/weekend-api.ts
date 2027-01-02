import axios from 'axios';

import { API_BASE } from '../../api/browse-api';
import { DEFAULT_RADIUS_KM } from '../../location';

export const WEEKEND_CATEGORIES = ['DINING', 'KIDS', 'CINEMA', 'SHOPPING', 'PARKS'] as const;

export type WeekendCategory = (typeof WEEKEND_CATEGORIES)[number];

export const KIDS_AGE_BANDS = ['AGE_0_3', 'AGE_4_7', 'AGE_8_12', 'AGE_13_PLUS'] as const;

export type KidsAgeBand = (typeof KIDS_AGE_BANDS)[number];

export interface WeekendPlansQuery {
  lat: number;
  lon: number;
  radiusKm?: number;
  windowStart?: string;
  windowEnd?: string;
  categories?: WeekendCategory[];
  planCount?: number;
  stopsPerPlan?: number;
  budget?: number;
  familySize?: number;
  kidsAgeBands?: KidsAgeBand[];
}

export interface WeekendPlanStop {
  order: number;
  category: string;
  offerId: number;
  offerKey: string;
  titleEn: string;
  titleAr?: string | null;
  summaryEn?: string | null;
  summaryAr?: string | null;
  merchantSlug?: string | null;
  merchantNameEn?: string | null;
  merchantNameAr?: string | null;
  branchId?: number | null;
  branchAddressEn?: string | null;
  branchCity?: string | null;
  branchLatitude?: number | null;
  branchLongitude?: number | null;
  distanceFromUserMetres?: number | null;
  distanceFromPreviousStopMetres?: number | null;
  validFrom?: string | null;
  validTo?: string | null;
  expiresDuringWindow: boolean;
  lastVerifiedAt?: string | null;
  sourceUrl: string;
  deepLink?: string | null;
  estimatedCost?: number | null;
  estimatedSaving?: number | null;
  currency?: string | null;
  eligibilityKind?: string | null;
  eligibilityTextEn?: string | null;
  eligibilityTextAr?: string | null;
  stackable: boolean;
  stackingNote?: string | null;
  stackingNoteCode?: string | null;
  stackedOfferKeys?: string[];
}

export interface WeekendPlan {
  planNumber: number;
  stops: WeekendPlanStop[];
  totalEstimatedCost?: number | null;
  totalEstimatedSaving?: number | null;
  totalDistanceMetres: number;
  costComplete: boolean;
  savingComplete: boolean;
  withinBudget?: boolean | null;
  currency?: string | null;
}

export interface WeekendPlansResponse {
  generatedAt: string;
  windowStart: string;
  windowEnd: string;
  radiusKm: number;
  categories: string[];
  missingCategories: string[];
  budget?: number | null;
  withinBudget?: boolean | null;
  familySize?: number | null;
  kidsAgeBands: string[];
  plans: WeekendPlan[];
}

const appendCommaList = (serialized: Record<string, string | number>, key: string, values?: readonly string[]): void => {
  if (values && values.length > 0) {
    serialized[key] = values.join(',');
  }
};

export const serializeWeekendParams = (query: WeekendPlansQuery): Record<string, string | number> => {
  const serialized: Record<string, string | number> = {
    lat: query.lat,
    lon: query.lon,
    radiusKm: query.radiusKm ?? DEFAULT_RADIUS_KM,
  };

  if (query.windowStart) {
    serialized.windowStart = query.windowStart;
  }

  if (query.windowEnd) {
    serialized.windowEnd = query.windowEnd;
  }

  appendCommaList(serialized, 'categories', query.categories);

  if (query.planCount !== undefined) {
    serialized.planCount = query.planCount;
  }

  if (query.stopsPerPlan !== undefined) {
    serialized.stopsPerPlan = query.stopsPerPlan;
  }

  if (query.budget !== undefined && query.budget !== null && Number.isFinite(query.budget)) {
    serialized.budget = query.budget;
  }

  if (query.familySize !== undefined && query.familySize !== null && Number.isFinite(query.familySize)) {
    serialized.familySize = query.familySize;
  }

  appendCommaList(serialized, 'kidsAgeBands', query.kidsAgeBands);

  return serialized;
};

export const fetchWeekendPlans = async (query: WeekendPlansQuery): Promise<WeekendPlansResponse> => {
  const response = await axios.get<WeekendPlansResponse>(`${API_BASE}/offers/weekend-plans`, {
    params: serializeWeekendParams(query),
  });
  return response.data;
};
