import axios from 'axios';

export const API_BASE = '/services/mfg/api';
export const ANON_ID_STORAGE_KEY = 'mfg.identity.anonId';

export type CommitmentOutcome = 'USED' | 'NOT_USED' | 'LAPSED';

export interface AnonymousIdentityResponse {
  userKey: string;
}

export interface MergeResponse {
  status: string;
  userKey: string;
  merged: boolean;
}

export interface CreateCommitmentRequest {
  kind: string;
  city?: string | null;
  budgetAmount?: number | null;
  deadline?: string | null;
  offerId?: number | null;
  plannedAmount?: number | null;
}

export interface ConfirmItemRequest {
  outcome: CommitmentOutcome;
  amount: number | null;
}

export interface CommitmentItemView {
  id: number;
  offerId: number | null;
  plannedAmount: number | null;
  outcome: CommitmentOutcome | null;
  resolvedAt: string | null;
}

export interface CommitmentView {
  id: number;
  kind: string;
  title?: string | null;
  status: string;
  city: string | null;
  budgetAmount: number | null;
  startsAt: string | null;
  deadline: string | null;
  items: CommitmentItemView[];
}

export interface SavingsEventView {
  id: number;
  commitmentItemId: number | null;
  offerId: number | null;
  amount: number;
  grade: string;
  occurredAt: string;
}

export interface CreditSummary {
  countingConfirmations: number;
  selfReportedCounted: number;
  mapSessionCredits: number;
  routeSearchCredits: number;
}

export interface LedgerResponse {
  totalSaved: number;
  events: SavingsEventView[];
  credits: CreditSummary;
}

export interface ConfirmResponse {
  item: CommitmentItemView;
  savingsEvent: SavingsEventView | null;
}

const persistAnonymousKey = (userKey: string): void => {
  try {
    if (typeof localStorage !== 'undefined') {
      localStorage.setItem(ANON_ID_STORAGE_KEY, userKey);
    }
  } catch {
    // storage unavailable — the HttpOnly cookie still carries the anonymous identity
  }
};

export const ensureAnonymousIdentity = async (): Promise<AnonymousIdentityResponse> => {
  const response = await axios.post<AnonymousIdentityResponse>(`${API_BASE}/identity/anonymous`);
  const data = response.data;
  if (data?.userKey) {
    persistAnonymousKey(data.userKey);
  }
  return data;
};

export const mergeAnonymous = async (): Promise<MergeResponse> => {
  const response = await axios.post<MergeResponse>(`${API_BASE}/identity/merge`, {});
  return response.data;
};

export const createCommitment = async (request: CreateCommitmentRequest): Promise<CommitmentView> => {
  const response = await axios.post<CommitmentView>(`${API_BASE}/me/commitments`, request);
  return response.data;
};

export const listCommitments = async (): Promise<CommitmentView[]> => {
  const response = await axios.get<CommitmentView[]>(`${API_BASE}/me/commitments`);
  return response.data;
};

export const confirmCommitmentItem = async (id: number, request: ConfirmItemRequest): Promise<ConfirmResponse> => {
  const response = await axios.post<ConfirmResponse>(`${API_BASE}/me/commitment-items/${id}/confirm`, request);
  return response.data;
};

export const fetchLedger = async (): Promise<LedgerResponse> => {
  const response = await axios.get<LedgerResponse>(`${API_BASE}/me/ledger`);
  return response.data;
};
