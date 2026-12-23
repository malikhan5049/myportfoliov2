import { createAsyncThunk, createSlice } from '@reduxjs/toolkit';

import {
  type CommitmentOutcome,
  type CommitmentView,
  type LedgerResponse,
  confirmCommitmentItem,
  ensureAnonymousIdentity,
  fetchLedger,
  listCommitments,
  mergeAnonymous,
} from '../api/plan-api';

export interface PlanState {
  commitments: CommitmentView[];
  ledger: LedgerResponse | null;
  loading: boolean;
  error: string | null;
  confirmingId: number | null;
}

export interface PlanDataResult {
  commitments: CommitmentView[];
  ledger: LedgerResponse | null;
  authenticated: boolean;
}

export interface ConfirmItemArgs {
  id: number;
  outcome: CommitmentOutcome;
  amount?: number | null;
}

interface PlanThunkState {
  authentication?: { isAuthenticated?: boolean };
}

interface PlanRootState {
  plan: PlanState;
}

const initialState: PlanState = {
  commitments: [],
  ledger: null,
  loading: false,
  error: null,
  confirmingId: null,
};

export const loadPlanData = createAsyncThunk<PlanDataResult, void, { state: PlanThunkState }>(
  'plan/loadPlanData',
  async (_arg, { getState }) => {
    const authenticated = Boolean(getState().authentication?.isAuthenticated);
    if (authenticated) {
      await mergeAnonymous();
      const [commitments, ledger] = await Promise.all([listCommitments(), fetchLedger()]);
      return { commitments, ledger, authenticated };
    }
    // A direct anonymous load may have no mfg_anon cookie yet; issue or reuse the identity before listing.
    await ensureAnonymousIdentity();
    const commitments = await listCommitments();
    return { commitments, ledger: null, authenticated };
  },
);

export const confirmItem = createAsyncThunk<PlanDataResult, ConfirmItemArgs, { state: PlanThunkState }>(
  'plan/confirmItem',
  async ({ id, outcome, amount }, { getState }) => {
    const authenticated = Boolean(getState().authentication?.isAuthenticated);
    await confirmCommitmentItem(id, { outcome, amount: outcome === 'USED' ? (amount ?? null) : null });
    if (authenticated) {
      const [commitments, ledger] = await Promise.all([listCommitments(), fetchLedger()]);
      return { commitments, ledger, authenticated };
    }
    const commitments = await listCommitments();
    return { commitments, ledger: null, authenticated };
  },
);

const planSlice = createSlice({
  name: 'plan',
  initialState,
  reducers: {},
  extraReducers(builder) {
    builder
      .addCase(loadPlanData.pending, state => {
        state.loading = true;
        state.error = null;
      })
      .addCase(loadPlanData.fulfilled, (state, action) => {
        state.loading = false;
        state.error = null;
        state.commitments = action.payload.commitments;
        state.ledger = action.payload.ledger;
      })
      .addCase(loadPlanData.rejected, (state, action) => {
        state.loading = false;
        state.error = action.error.message ?? 'Request failed';
      })
      .addCase(confirmItem.pending, (state, action) => {
        state.confirmingId = action.meta.arg.id;
        state.error = null;
      })
      .addCase(confirmItem.fulfilled, (state, action) => {
        state.confirmingId = null;
        state.error = null;
        state.commitments = action.payload.commitments;
        state.ledger = action.payload.ledger;
      })
      .addCase(confirmItem.rejected, (state, action) => {
        state.confirmingId = null;
        state.error = action.error.message ?? 'Request failed';
      });
  },
});

export const selectPlan = (state: PlanRootState): PlanState => state.plan;
export const selectPlanLedger = (state: PlanRootState): LedgerResponse | null => state.plan.ledger;
export const selectPlanCommitments = (state: PlanRootState): CommitmentView[] => state.plan.commitments;
export const selectPlanError = (state: PlanRootState): string | null => state.plan.error;

export default planSlice.reducer;
