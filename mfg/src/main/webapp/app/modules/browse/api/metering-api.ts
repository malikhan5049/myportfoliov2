import axios from 'axios';

export const API_BASE = '/services/mfg/api';

export interface UsageResponse {
  allowed: boolean;
  feature: string;
  costUnits: number;
  used: number;
  limit: number;
  earnedCredits: number;
  remaining: number;
  periodStart: string;
  periodEnd: string;
}

export const ensureAnonymousIdentity = async (): Promise<string> => {
  const response = await axios.post<{ userKey: string }>(`${API_BASE}/identity/anonymous`, {});
  return response.data.userKey;
};

export const recordUsage = async (feature: string): Promise<UsageResponse> => {
  const response = await axios.post<UsageResponse>(`${API_BASE}/me/usage`, { feature });
  return response.data;
};
