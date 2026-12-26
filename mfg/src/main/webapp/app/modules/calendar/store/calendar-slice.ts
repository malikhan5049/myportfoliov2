import { createAsyncThunk, createSlice, type PayloadAction } from '@reduxjs/toolkit';

import { radiusKmToMetres } from '../../browse/location';
import { ensureAnonymousIdentity, mergeAnonymous } from '../../plan/api/plan-api';
import { createOccasion, deleteOccasion, fetchCalendar, updateOccasion } from '../api/calendar-api';
import type { CalendarMonthView, OccasionRequest } from '../api/types';
import { CALENDAR_DEFAULT_RADIUS_KM, clampCalendarRadiusKm, currentMonthKey } from '../calendar-utils';

export interface CalendarCoords {
  lat: number;
  lon: number;
}

export interface CalendarState {
  month: string;
  coords: CalendarCoords | null;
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

export interface CalendarRequestSelection {
  month: string;
  coords: CalendarCoords | null;
  radiusKm: number;
}

export interface LoadCalendarResult {
  data: CalendarMonthView;
  selection: CalendarRequestSelection;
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
  coords: null,
  radiusKm: CALENDAR_DEFAULT_RADIUS_KM,
  data: null,
  loading: false,
  error: null,
  savingOccasion: false,
  occasionError: null,
};

let latestLoadRequestId: string | null = null;

const selectionOf = (state: CalendarState): CalendarRequestSelection => ({
  month: state.month,
  coords: state.coords,
  radiusKm: state.radiusKm,
});

const sameCoords = (left: CalendarCoords | null, right: CalendarCoords | null): boolean => {
  if (left === right) {
    return true;
  }
  return left !== null && right !== null && left.lat === right.lat && left.lon === right.lon;
};

const fetchCalendarForSelection = (selection: CalendarRequestSelection): Promise<CalendarMonthView> => {
  if (!selection.coords) {
    return Promise.reject(new Error('Location is required to load the calendar'));
  }
  return fetchCalendar(selection.month, selection.coords.lat, selection.coords.lon, radiusKmToMetres(selection.radiusKm));
};

export const loadCalendar = createAsyncThunk<LoadCalendarResult, void, { state: CalendarThunkState }>(
  'calendar/loadCalendar',
  async (_arg, { getState, requestId }) => {
    latestLoadRequestId = requestId;
    if (!getState().calendar.coords) {
      throw new Error('Location is required to load the calendar');
    }
    const authenticated = Boolean(getState().authentication?.isAuthenticated);
    if (authenticated) {
      await mergeAnonymous();
    } else {
      // A direct anonymous load may have no mfg_anon cookie yet; issue or reuse the identity before reading.
      await ensureAnonymousIdentity();
    }
    // Read the selection after the identity await so a month/coords/radius change made while it was pending is honoured.
    const selection = selectionOf(getState().calendar);
    const data = await fetchCalendarForSelection(selection);
    return { data, selection };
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
    return fetchCalendarForSelection(selectionOf(getState().calendar));
  },
);

export const removeOccasion = createAsyncThunk<CalendarMonthView, number, { state: CalendarThunkState }>(
  'calendar/removeOccasion',
  async (id, { getState }) => {
    await deleteOccasion(id);
    return fetchCalendarForSelection(selectionOf(getState().calendar));
  },
);

const calendarSlice = createSlice({
  name: 'calendar',
  initialState,
  reducers: {
    setMonth(state, action: PayloadAction<string>) {
      state.month = action.payload;
    },
    setCoords(state, action: PayloadAction<CalendarCoords | null>) {
      state.coords = action.payload;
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
        if (action.meta.requestId !== latestLoadRequestId) {
          return;
        }
        state.loading = false;
        const { data, selection } = action.payload;
        const matchesCurrentSelection =
          selection.month === state.month && sameCoords(selection.coords, state.coords) && selection.radiusKm === state.radiusKm;
        if (!matchesCurrentSelection) {
          return;
        }
        state.error = null;
        state.data = data;
      })
      .addCase(loadCalendar.rejected, (state, action) => {
        if (action.meta.requestId !== latestLoadRequestId) {
          return;
        }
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

export const { setMonth, setCoords, setRadiusKm } = calendarSlice.actions;

export const selectCalendar = (state: CalendarRootState): CalendarState => state.calendar;
export const selectCalendarData = (state: CalendarRootState): CalendarMonthView | null => state.calendar.data;
export const selectCalendarLoading = (state: CalendarRootState): boolean => state.calendar.loading;
export const selectCalendarError = (state: CalendarRootState): string | null => state.calendar.error;

export default calendarSlice.reducer;
