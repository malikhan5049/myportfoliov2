import type { OfferCategory, OfferChannel, OfferConfidence, TimingAnswerView } from '../../browse/api/types';

export interface CalendarSeasonView {
  id: number;
  key: string;
  nameEn: string;
  nameAr: string;
  startDate: string;
  endDate: string;
  region: string;
  confidence?: OfferConfidence | null;
  sourceUrl?: string | null;
  lastVerifiedAt?: string | null;
}

export interface CalendarOccurrenceView {
  date: string;
  startTime?: string | null;
  endTime?: string | null;
}

export interface CalendarOfferView {
  id: number;
  offerKey: string;
  titleEn: string;
  titleAr?: string | null;
  summaryEn?: string | null;
  summaryAr?: string | null;
  category: OfferCategory;
  channel: OfferChannel;
  price?: number | null;
  originalPrice?: number | null;
  currency?: string | null;
  merchantNameEn?: string | null;
  merchantNameAr?: string | null;
  branchCity?: string | null;
  eligibilityTextEn?: string | null;
  eligibilityTextAr?: string | null;
  sourceUrl: string;
  lastVerifiedAt: string;
  confidence?: OfferConfidence | null;
  branchId?: number | null;
  distanceMetres?: number | null;
  occurrences: CalendarOccurrenceView[];
  timing: TimingAnswerView;
}

export interface OccasionView {
  id: number;
  title: string;
  date: string;
  city?: string | null;
  budgetAmount?: number | null;
}

export interface OccasionRequest {
  title: string;
  date: string;
  city?: string | null;
  budgetAmount?: number | null;
}

export interface CalendarMonthView {
  month: string;
  seasons: CalendarSeasonView[];
  offers: CalendarOfferView[];
  occasions: OccasionView[];
}
