import { createAsyncThunk, createSlice, type PayloadAction } from '@reduxjs/toolkit';

import { CITY_CENTRES, DEFAULT_CITY, type CityKey } from '../../browse/location';
import { ensureAnonymousIdentity, mergeAnonymous } from '../../plan/api/plan-api';
import { createOccasion, deleteOccasion, fetchCalendar, updateOccasion } from '../api/calendar-api';
import type { CalendarMonthView, OccasionRequest } from '../api/types';
import { CALENDAR_DEFAULT_RADIUS_KM, clampCalendarRadiusKm, currentMonthKey } from '../calendar-utils';

export interface CalendarState {
  month: string;
  city: CityKey;
  radiusKm: number;
  data: CalendarMonthView | null;
  loading: boolean;
  error: string | null;
  savingOccasion: boolean;
  occasionError: string | null;
}

export interface SaveOccasionArgs {
  id?: number;
  request: OccasionRequest;
}

interface CalendarThunkState {
  calendar: CalendarState;
  authentication?: { isAuthenticated?: boolean };
}

interface CalendarRootState {
  calendar: CalendarState;
}

const initialState: CalendarState = {
  month: currentMonthKey(),
  city: DEFAULT_CITY,
  radiusKm: CALENDAR_DEFAULT_RADIUS_KM,
  data: null,
  loading: false,
  error: null,
  savingOccasion: false,
  occasionError: null,
};

const fetchCalendarForState = (state: CalendarState): Promise<CalendarMonthView> => {
  const centre = CITY_CENTRES[state.city] ?? CITY_CENTRES[DEFAULT_CITY];
  return fetchCalendar(state.month, centre.lat, centre.lon, Math.round(state.radiusKm * 1000));
};

export const loadCalendar = createAsyncThunk<CalendarMonthView, void, { state: CalendarThunkState }>(
  'calendar/loadCalendar',
  async (_arg, { getState }) => {
    const state = getState();
    const authenticated = Boolean(state.authentication?.isAuthenticated);
    if (authenticated) {
      await mergeAnonymous();
    } else {
      // A direct anonymous load may have no mfg_anon cookie yet; issue or reuse the identity before reading.
      await ensureAnonymousIdentity();
    }
    return fetchCalendarForState(state.calendar);
  },
);

export const saveOccasion = createAsyncThunk<CalendarMonthView, SaveOccasionArgs, { state: CalendarThunkState }>(
  'calendar/saveOccasion',
  async ({ id, request }, { getState }) => {
    if (id !== undefined) {
      await updateOccasion(id, request);
    } else {
      await createOccasion(request);
    }
    return fetchCalendarForState(getState().calendar);
  },
);

export const removeOccasion = createAsyncThunk<CalendarMonthView, number, { state: CalendarThunkState }>(
  'calendar/removeOccasion',
  async (id, { getState }) => {
    await deleteOccasion(id);
    return fetchCalendarForState(getState().calendar);
  },
);

const calendarSlice = createSlice({
  name: 'calendar',
  initialState,
  reducers: {
    setMonth(state, action: PayloadAction<string>) {
      state.month = action.payload;
    },
    setCity(state, action: PayloadAction<CityKey>) {
      state.city = action.payload;
    },
    setRadiusKm(state, action: PayloadAction<number>) {
      state.radiusKm = clampCalendarRadiusKm(action.payload);
    },
  },
  extraReducers(builder) {
    builder
      .addCase(loadCalendar.pending, state => {
        state.loading = true;
        state.error = null;
      })
      .addCase(loadCalendar.fulfilled, (state, action) => {
        state.loading = false;
        state.error = null;
        state.data = action.payload;
      })
      .addCase(loadCalendar.rejected, (state, action) => {
        state.loading = false;
        state.error = action.error.message ?? 'Request failed';
      })
      .addCase(saveOccasion.pending, state => {
        state.savingOccasion = true;
        state.occasionError = null;
      })
      .addCase(saveOccasion.fulfilled, (state, action) => {
        state.savingOccasion = false;
        state.occasionError = null;
        state.data = action.payload;
      })
      .addCase(saveOccasion.rejected, (state, action) => {
        state.savingOccasion = false;
        state.occasionError = action.error.message ?? 'Request failed';
      })
      .addCase(removeOccasion.pending, state => {
        state.savingOccasion = true;
        state.occasionError = null;
      })
      .addCase(removeOccasion.fulfilled, (state, action) => {
        state.savingOccasion = false;
        state.occasionError = null;
        state.data = action.payload;
      })
      .addCase(removeOccasion.rejected, (state, action) => {
        state.savingOccasion = false;
        state.occasionError = action.error.message ?? 'Request failed';
      });
  },
});

export const { setMonth, setCity, setRadiusKm } = calendarSlice.actions;

export const selectCalendar = (state: CalendarRootState): CalendarState => state.calendar;
export const selectCalendarData = (state: CalendarRootState): CalendarMonthView | null => state.calendar.data;
export const selectCalendarLoading = (state: CalendarRootState): boolean => state.calendar.loading;
export const selectCalendarError = (state: CalendarRootState): string | null => state.calendar.error;

export default calendarSlice.reducer;
