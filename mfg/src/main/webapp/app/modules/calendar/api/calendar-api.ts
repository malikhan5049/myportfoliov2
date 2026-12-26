import axios from 'axios';

import type { CalendarMonthView, OccasionRequest, OccasionView } from './types';

export const API_BASE = '/services/mfg/api';

export const fetchCalendar = async (month: string, lat: number, lon: number, radiusMetres: number): Promise<CalendarMonthView> => {
  const response = await axios.get<CalendarMonthView>(`${API_BASE}/me/calendar`, {
    params: { month, lat, lon, radius: radiusMetres },
  });
  return response.data;
};

export const createOccasion = async (request: OccasionRequest): Promise<OccasionView> => {
  const response = await axios.post<OccasionView>(`${API_BASE}/me/occasions`, request);
  return response.data;
};

export const updateOccasion = async (id: number, request: OccasionRequest): Promise<OccasionView> => {
  const response = await axios.put<OccasionView>(`${API_BASE}/me/occasions/${id}`, request);
  return response.data;
};

export const deleteOccasion = async (id: number): Promise<void> => {
  await axios.delete<void>(`${API_BASE}/me/occasions/${id}`);
};
