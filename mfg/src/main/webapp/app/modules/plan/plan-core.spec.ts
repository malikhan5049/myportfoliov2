import { existsSync, readFileSync } from 'node:fs';
import { resolve as resolvePath } from 'node:path';

import { configureStore } from '@reduxjs/toolkit';
import axios from 'axios';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import {
  ANON_ID_STORAGE_KEY,
  API_BASE,
  type CommitmentView,
  type ConfirmResponse,
  type CreateCommitmentRequest,
  type LedgerResponse,
  type MergeResponse,
  confirmCommitmentItem,
  createCommitment,
  ensureAnonymousIdentity,
  fetchLedger,
  listCommitments,
  mergeAnonymous,
} from './api/plan-api';
import planReducer, {
  confirmItem,
  loadPlanData,
  selectPlan,
  selectPlanCommitments,
  selectPlanError,
  selectPlanLedger,
} from './store/plan-slice';

const makeStore = (isAuthenticated?: boolean) =>
  configureStore({
    reducer: {
      plan: planReducer,
      authentication: (state: { isAuthenticated?: boolean } = { isAuthenticated }) => state,
    },
  });

type TestState = ReturnType<ReturnType<typeof makeStore>['getState']>;

const makeCommitment = (overrides: Partial<CommitmentView> = {}): CommitmentView => ({
  id: 1,
  kind: 'PLAN',
  status: 'OPEN',
  city: 'Riyadh',
  budgetAmount: null,
  startsAt: null,
  deadline: null,
  items: [{ id: 11, offerId: 7, plannedAmount: 75, outcome: null, resolvedAt: null }],
  ...overrides,
});

const makeLedger = (totalSaved: number): LedgerResponse => ({
  totalSaved,
  events: [
    {
      id: 1,
      commitmentItemId: 11,
      offerId: 7,
      amount: totalSaved,
      grade: 'SELF_REPORTED',
      occurredAt: '2026-12-01T10:00:00Z',
    },
  ],
  credits: {
    countingConfirmations: 1,
    selfReportedCounted: 1,
    mapSessionCredits: 2,
    routeSearchCredits: 1,
  },
});

const mergeResponse: MergeResponse = { status: 'MERGED', userKey: 'user-1', merged: true };

const makeConfirmResponse = (outcome: 'USED' | 'NOT_USED' | 'LAPSED'): ConfirmResponse => ({
  item: { id: 11, offerId: 7, plannedAmount: 75, outcome, resolvedAt: '2026-12-01T10:00:00Z' },
  savingsEvent:
    outcome === 'USED'
      ? { id: 1, commitmentItemId: 11, offerId: 7, amount: 75, grade: 'SELF_REPORTED', occurredAt: '2026-12-01T10:00:00Z' }
      : null,
});

const mockPlanGet = (commitments: CommitmentView[], ledger: LedgerResponse | null) =>
  vi.spyOn(axios, 'get').mockImplementation(async (url: string) => {
    await Promise.resolve();
    if (url === `${API_BASE}/me/commitments`) {
      return { data: commitments } as never;
    }
    if (ledger && url === `${API_BASE}/me/ledger`) {
      return { data: ledger } as never;
    }
    throw new Error(`unexpected GET ${url}`);
  });

afterEach(() => {
  vi.restoreAllMocks();
});

describe('plan API client', () => {
  beforeEach(() => {
    localStorage.clear();
  });

  it('exposes the gateway-relative API base', () => {
    expect(API_BASE).toBe('/services/mfg/api');
  });

  it('ensureAnonymousIdentity posts to the identity endpoint and stores mfg.identity.anonId', async () => {
    const postSpy = vi.spyOn(axios, 'post').mockResolvedValue({ data: { userKey: 'anon:abc' } } as never);

    const result = await ensureAnonymousIdentity();

    expect(postSpy).toHaveBeenCalledWith('/services/mfg/api/identity/anonymous');
    expect(result).toEqual({ userKey: 'anon:abc' });
    expect(localStorage.getItem(ANON_ID_STORAGE_KEY)).toBe('anon:abc');
    expect(localStorage.getItem('mfg.identity.anonId')).toBe('anon:abc');
  });

  it('ensureAnonymousIdentity still resolves when localStorage throws', async () => {
    vi.spyOn(axios, 'post').mockResolvedValue({ data: { userKey: 'anon:xyz' } } as never);
    const originalSetItem = Storage.prototype.setItem;
    Storage.prototype.setItem = () => {
      throw new Error('storage blocked');
    };
    try {
      const result = await ensureAnonymousIdentity();
      expect(result).toEqual({ userKey: 'anon:xyz' });
    } finally {
      Storage.prototype.setItem = originalSetItem;
    }
  });

  it('mergeAnonymous posts an empty object to the merge endpoint', async () => {
    const postSpy = vi.spyOn(axios, 'post').mockResolvedValue({ data: mergeResponse } as never);

    const result = await mergeAnonymous();

    expect(postSpy).toHaveBeenCalledWith('/services/mfg/api/identity/merge', {});
    expect(result).toEqual(mergeResponse);
  });

  it('createCommitment posts the request body to /me/commitments', async () => {
    const commitment = makeCommitment();
    const postSpy = vi.spyOn(axios, 'post').mockResolvedValue({ data: commitment } as never);
    const request: CreateCommitmentRequest = { kind: 'PLAN', offerId: 7, plannedAmount: 75 };

    const result = await createCommitment(request);

    expect(postSpy).toHaveBeenCalledWith('/services/mfg/api/me/commitments', request);
    expect(result).toEqual(commitment);
  });

  it('listCommitments fetches /me/commitments', async () => {
    const commitments = [makeCommitment()];
    const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: commitments } as never);

    const result = await listCommitments();

    expect(getSpy).toHaveBeenCalledWith('/services/mfg/api/me/commitments');
    expect(result).toEqual(commitments);
  });

  it('confirmCommitmentItem posts the outcome and amount to the confirm endpoint', async () => {
    const confirmResponse = makeConfirmResponse('USED');
    const postSpy = vi.spyOn(axios, 'post').mockResolvedValue({ data: confirmResponse } as never);

    const result = await confirmCommitmentItem(11, { outcome: 'USED', amount: 75 });

    expect(postSpy).toHaveBeenCalledWith('/services/mfg/api/me/commitment-items/11/confirm', { outcome: 'USED', amount: 75 });
    expect(result).toEqual(confirmResponse);
  });

  it('fetchLedger fetches /me/ledger', async () => {
    const ledger = makeLedger(245.5);
    const getSpy = vi.spyOn(axios, 'get').mockResolvedValue({ data: ledger } as never);

    const result = await fetchLedger();

    expect(getSpy).toHaveBeenCalledWith('/services/mfg/api/me/ledger');
    expect(result).toEqual(ledger);
  });
});

describe('plan slice', () => {
  it('starts with empty commitments, no ledger and no error', () => {
    const store = makeStore(true);
    const state = store.getState().plan;

    expect(state).toEqual({
      commitments: [],
      ledger: null,
      loading: false,
      error: null,
      confirmingId: null,
    });
    expect(selectPlan(store.getState() as TestState)).toEqual(state);
    expect(selectPlanLedger(store.getState() as TestState)).toBeNull();
    expect(selectPlanCommitments(store.getState() as TestState)).toEqual([]);
    expect(selectPlanError(store.getState() as TestState)).toBeNull();
  });

  it('loadPlanData merges then loads commitments and ledger when authenticated', async () => {
    const commitments = [makeCommitment()];
    const ledger = makeLedger(245.5);
    const postSpy = vi.spyOn(axios, 'post').mockResolvedValue({ data: mergeResponse } as never);
    const getSpy = mockPlanGet(commitments, ledger);
    const store = makeStore(true);

    await store.dispatch(loadPlanData());

    expect(postSpy).toHaveBeenCalledWith('/services/mfg/api/identity/merge', {});
    expect(getSpy).toHaveBeenCalledWith('/services/mfg/api/me/commitments');
    expect(getSpy).toHaveBeenCalledWith('/services/mfg/api/me/ledger');
    expect(postSpy.mock.invocationCallOrder[0]).toBeLessThan(getSpy.mock.invocationCallOrder[0]);
    const state = store.getState().plan;
    expect(state.loading).toBe(false);
    expect(state.error).toBeNull();
    expect(state.commitments).toEqual(commitments);
    expect(state.ledger).toEqual(ledger);
    expect(selectPlanLedger(store.getState() as TestState)).toEqual(ledger);
  });

  it('loadPlanData issues an anonymous identity then loads commitments when anonymous', async () => {
    const commitments = [makeCommitment()];
    const postSpy = vi.spyOn(axios, 'post').mockResolvedValue({ data: { userKey: 'anon:existing' } } as never);
    const getSpy = mockPlanGet(commitments, null);
    const store = makeStore(false);

    await store.dispatch(loadPlanData());

    expect(postSpy).toHaveBeenCalledTimes(1);
    expect(postSpy).toHaveBeenCalledWith('/services/mfg/api/identity/anonymous');
    expect(postSpy).not.toHaveBeenCalledWith('/services/mfg/api/identity/merge', {});
    expect(postSpy.mock.invocationCallOrder[0]).toBeLessThan(getSpy.mock.invocationCallOrder[0]);
    expect(getSpy.mock.calls.map(call => call[0])).toEqual(['/services/mfg/api/me/commitments']);
    const state = store.getState().plan;
    expect(state.loading).toBe(false);
    expect(state.error).toBeNull();
    expect(state.commitments).toEqual(commitments);
    expect(state.ledger).toBeNull();
  });

  it('loadPlanData issues an anonymous identity on a direct load with no existing identity', async () => {
    localStorage.clear();
    const commitments = [makeCommitment()];
    const postSpy = vi.spyOn(axios, 'post').mockResolvedValue({ data: { userKey: 'anon:new' } } as never);
    const getSpy = mockPlanGet(commitments, null);
    const store = makeStore(false);

    await store.dispatch(loadPlanData());

    expect(postSpy).toHaveBeenCalledWith('/services/mfg/api/identity/anonymous');
    expect(postSpy.mock.invocationCallOrder[0]).toBeLessThan(getSpy.mock.invocationCallOrder[0]);
    expect(getSpy.mock.calls.map(call => call[0])).toEqual(['/services/mfg/api/me/commitments']);
    expect(localStorage.getItem(ANON_ID_STORAGE_KEY)).toBe('anon:new');
    const state = store.getState().plan;
    expect(state.loading).toBe(false);
    expect(state.error).toBeNull();
    expect(state.commitments).toEqual(commitments);
    expect(state.ledger).toBeNull();
  });

  it('loadPlanData records an error and clears loading on failure', async () => {
    vi.spyOn(axios, 'post').mockResolvedValue({ data: { userKey: 'anon:test' } } as never);
    vi.spyOn(axios, 'get').mockRejectedValueOnce(new Error('network down'));
    const store = makeStore(false);

    await store.dispatch(loadPlanData());

    const state = store.getState().plan;
    expect(state.loading).toBe(false);
    expect(state.error).toBe('network down');
    expect(selectPlanError(store.getState() as TestState)).toBe('network down');
  });

  it('confirmItem posts the exact body and reloads commitments and ledger', async () => {
    const updatedCommitments = [
      makeCommitment({ items: [{ id: 11, offerId: 7, plannedAmount: 75, outcome: 'USED', resolvedAt: '2026-12-01T10:00:00Z' }] }),
    ];
    const updatedLedger = makeLedger(75);
    const postSpy = vi.spyOn(axios, 'post').mockResolvedValue({ data: makeConfirmResponse('USED') } as never);
    const getSpy = mockPlanGet(updatedCommitments, updatedLedger);
    const store = makeStore(true);

    await store.dispatch(confirmItem({ id: 11, outcome: 'USED', amount: 75 }));

    expect(postSpy).toHaveBeenCalledWith('/services/mfg/api/me/commitment-items/11/confirm', { outcome: 'USED', amount: 75 });
    expect(getSpy).toHaveBeenCalledWith('/services/mfg/api/me/commitments');
    expect(getSpy).toHaveBeenCalledWith('/services/mfg/api/me/ledger');
    const state = store.getState().plan;
    expect(state.confirmingId).toBeNull();
    expect(state.error).toBeNull();
    expect(state.commitments).toEqual(updatedCommitments);
    expect(state.ledger).toEqual(updatedLedger);
  });

  it('confirmItem sends a null amount for NOT_USED and LAPSED', async () => {
    const postSpy = vi.spyOn(axios, 'post').mockResolvedValue({ data: makeConfirmResponse('NOT_USED') } as never);
    mockPlanGet([makeCommitment()], makeLedger(0));
    const store = makeStore(true);

    await store.dispatch(confirmItem({ id: 11, outcome: 'NOT_USED', amount: 30 }));

    expect(postSpy).toHaveBeenCalledWith('/services/mfg/api/me/commitment-items/11/confirm', { outcome: 'NOT_USED', amount: null });
  });

  it('confirmItem tracks confirmingId while pending and clears it on rejection', async () => {
    let rejectConfirm: (error: Error) => void = () => undefined;
    const postSpy = vi.spyOn(axios, 'post').mockImplementation(
      () =>
        new Promise((_resolve, reject) => {
          rejectConfirm = reject;
        }) as never,
    );
    const store = makeStore(true);

    const pending = store.dispatch(confirmItem({ id: 11, outcome: 'LAPSED', amount: null }));
    expect(store.getState().plan.confirmingId).toBe(11);

    rejectConfirm(new Error('confirm failed'));
    await pending;

    expect(store.getState().plan.confirmingId).toBeNull();
    expect(store.getState().plan.error).toBeTruthy();
    expect(postSpy).toHaveBeenCalledTimes(1);
  });
});

describe('mfgPlan i18n bundles', () => {
  const locateLocaleFile = (locale: string): string => {
    const candidates = [
      resolvePath(process.cwd(), 'src/main/webapp/i18n', locale, 'mfgPlan.json'),
      resolvePath(process.cwd(), 'mfg/src/main/webapp/i18n', locale, 'mfgPlan.json'),
      resolvePath(process.cwd(), 'i18n', locale, 'mfgPlan.json'),
    ];
    const found = candidates.find(candidate => existsSync(candidate));
    if (!found) {
      throw new Error(`mfgPlan.json for ${locale} not found`);
    }
    return found;
  };

  const readLocale = (locale: string): Record<string, unknown> =>
    JSON.parse(readFileSync(locateLocaleFile(locale), 'utf8')) as Record<string, unknown>;

  const flatten = (value: unknown, prefix = ''): Record<string, string> => {
    if (typeof value === 'string') {
      return { [prefix]: value };
    }
    if (value && typeof value === 'object') {
      return Object.entries(value as Record<string, unknown>).reduce<Record<string, string>>((acc, [key, child]) => {
        const path = prefix ? `${prefix}.${key}` : key;
        return { ...acc, ...flatten(child, path) };
      }, {});
    }
    return { [prefix]: '' };
  };

  const PINNED_KEYS = [
    'mfgPlan.title',
    'mfgPlan.loading',
    'mfgPlan.error',
    'mfgPlan.retry',
    'mfgPlan.signInPrompt',
    'mfgPlan.ledger.title',
    'mfgPlan.ledger.total',
    'mfgPlan.ledger.events',
    'mfgPlan.ledger.empty',
    'mfgPlan.ledger.credits',
    'mfgPlan.ledger.mapCredits',
    'mfgPlan.ledger.routeCredits',
    'mfgPlan.commitments.title',
    'mfgPlan.commitments.empty',
    'mfgPlan.item.amountLabel',
    'mfgPlan.item.unavailable',
    'mfgPlan.item.confirmUsed',
    'mfgPlan.item.confirmNotUsed',
    'mfgPlan.item.confirmLapsed',
    'mfgPlan.item.confirmedUsed',
    'mfgPlan.item.confirmedNotUsed',
    'mfgPlan.item.confirmedLapsed',
    'mfgPlan.offer.planButton',
    'mfgPlan.offer.planning',
    'mfgPlan.offer.planError',
  ];

  const en = flatten(readLocale('en'));
  const ar = flatten(readLocale('ar-ly'));

  it('has deep-equal, non-empty key sets in en and ar-ly', () => {
    const enKeys = Object.keys(en).sort();
    const arKeys = Object.keys(ar).sort();

    expect(enKeys.length).toBeGreaterThanOrEqual(PINNED_KEYS.length);
    expect(arKeys).toEqual(enKeys);
  });

  it('contains every pinned key non-empty in both locales', () => {
    for (const key of PINNED_KEYS) {
      expect(en[key], `en missing ${key}`).toBeTruthy();
      expect((en[key] ?? '').trim(), `en blank ${key}`).not.toBe('');
      expect(ar[key], `ar-ly missing ${key}`).toBeTruthy();
      expect((ar[key] ?? '').trim(), `ar-ly blank ${key}`).not.toBe('');
    }
  });

  it('keeps placeholders in the interpolated keys', () => {
    expect(en['mfgPlan.ledger.total']).toContain('{{amount}}');
    expect(en['mfgPlan.ledger.mapCredits']).toContain('{{credits}}');
    expect(en['mfgPlan.ledger.routeCredits']).toContain('{{credits}}');
    expect(ar['mfgPlan.ledger.total']).toContain('{{amount}}');
    expect(ar['mfgPlan.ledger.mapCredits']).toContain('{{credits}}');
    expect(ar['mfgPlan.ledger.routeCredits']).toContain('{{credits}}');
  });

  it('does not copy English values into ar-ly', () => {
    for (const key of PINNED_KEYS) {
      expect(ar[key], `ar-ly equals en for ${key}`).not.toBe(en[key]);
    }
  });
});
