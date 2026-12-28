import React from 'react';
import { configureStore } from '@reduxjs/toolkit';
import axios from 'axios';
import { Provider } from 'react-redux';
import { TranslatorContext } from 'react-jhipster';
import { cleanup, render, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import localeReducer from 'app/shared/reducers/locale';

import arPlan from '../../../../i18n/ar-ly/mfgPlan.json';
import enPlan from '../../../../i18n/en/mfgPlan.json';
import { summarizeAxeViolations, runAxe } from '../../../test-utils/axe';
import { API_BASE, type CommitmentView, type LedgerResponse, type MergeResponse } from '../api/plan-api';
import planReducer from '../store/plan-slice';
import { PlanPage } from './PlanPage';

vi.mock('../share-card', async importOriginal => {
  const actual = await importOriginal<typeof import('../share-card')>();
  return { ...actual, shareSavingsCard: vi.fn() };
});

const makeStore = (isAuthenticated: boolean) =>
  configureStore({
    reducer: {
      plan: planReducer,
      authentication: (state: { isAuthenticated: boolean } = { isAuthenticated }) => state,
      locale: localeReducer,
    },
  });

const renderPlanPage = (isAuthenticated: boolean) => {
  const store = makeStore(isAuthenticated);
  return render(
    <Provider store={store}>
      <PlanPage />
    </Provider>,
  );
};

const mergeResponse: MergeResponse = { status: 'MERGED', userKey: 'user-1', merged: true };

const openCommitments: CommitmentView[] = [
  {
    id: 1,
    kind: 'PLAN',
    status: 'OPEN',
    city: 'Riyadh',
    budgetAmount: null,
    startsAt: null,
    deadline: null,
    items: [{ id: 21, offerId: 7, plannedAmount: 75, outcome: null, resolvedAt: null }],
  },
];

const ledger: LedgerResponse = {
  totalSaved: 245.5,
  events: [
    { id: 1, commitmentItemId: 20, offerId: 5, amount: 100, grade: 'SELF_REPORTED', occurredAt: '2026-11-01T10:00:00Z' },
    { id: 2, commitmentItemId: 19, offerId: 6, amount: 145.5, grade: 'SELF_REPORTED', occurredAt: '2026-11-15T10:00:00Z' },
  ],
  credits: { countingConfirmations: 2, selfReportedCounted: 2, mapSessionCredits: 3, routeSearchCredits: 1 },
};

const anonymousCommitments: CommitmentView[] = [
  {
    id: 5,
    kind: 'PLAN',
    status: 'DRAFT',
    city: null,
    budgetAmount: null,
    startsAt: null,
    deadline: null,
    items: [{ id: 51, offerId: 8, plannedAmount: 40, outcome: null, resolvedAt: null }],
  },
];

beforeEach(() => {
  localStorage.clear();
  TranslatorContext.registerTranslations('en', enPlan);
  TranslatorContext.registerTranslations('ar-ly', arPlan);
  TranslatorContext.setLocale('en');
});

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
  vi.unstubAllGlobals();
  localStorage.clear();
  TranslatorContext.setLocale('en');
});

describe('PlanPage accessibility', () => {
  it('renders the authenticated ledger and commitments state with zero axe violations', async () => {
    vi.spyOn(axios, 'post').mockResolvedValue({ data: mergeResponse } as never);
    vi.spyOn(axios, 'get').mockImplementation(async (url: string) => {
      await Promise.resolve();
      if (url === `${API_BASE}/me/commitments`) {
        return { data: openCommitments } as never;
      }
      if (url === `${API_BASE}/me/ledger`) {
        return { data: ledger } as never;
      }
      throw new Error(`unexpected GET ${url}`);
    });

    const { container } = renderPlanPage(true);

    await waitFor(() => expect(document.querySelector('[data-cy="ledger-total"]')).toBeTruthy());
    await waitFor(() => expect(document.querySelector('[data-cy="commitment-1"]')).toBeTruthy());

    const violations = await runAxe(container);

    expect(summarizeAxeViolations(violations)).toEqual([]);
  });

  it('renders the anonymous sign-in and commitments state with zero axe violations', async () => {
    vi.spyOn(axios, 'post').mockImplementation(async (url: string) => {
      await Promise.resolve();
      if (url === `${API_BASE}/identity/anonymous`) {
        return { data: { userKey: 'anon:existing' } } as never;
      }
      throw new Error(`unexpected POST ${url}`);
    });
    vi.spyOn(axios, 'get').mockImplementation(async (url: string) => {
      await Promise.resolve();
      if (url === `${API_BASE}/me/commitments`) {
        return { data: anonymousCommitments } as never;
      }
      throw new Error(`unexpected GET ${url}`);
    });

    const { container } = renderPlanPage(false);

    await waitFor(() => expect(document.querySelector('[data-cy="commitment-5"]')).toBeTruthy());
    await waitFor(() => expect(document.querySelector('[data-cy="plan-sign-in"]')).toBeTruthy());

    const violations = await runAxe(container);

    expect(summarizeAxeViolations(violations)).toEqual([]);
  });
});
