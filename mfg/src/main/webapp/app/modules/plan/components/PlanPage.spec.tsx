import React from 'react';
import { configureStore } from '@reduxjs/toolkit';
import axios from 'axios';
import { Provider } from 'react-redux';
import { TranslatorContext, translate } from 'react-jhipster';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import localeReducer from 'app/shared/reducers/locale';

import arPlan from '../../../../i18n/ar-ly/mfgPlan.json';
import enPlan from '../../../../i18n/en/mfgPlan.json';
import { API_BASE, type CommitmentView, type ConfirmResponse, type LedgerResponse, type MergeResponse } from '../api/plan-api';
import { formatAmount, formatDateTime } from '../plan-format';
import { shareSavingsCard, type ShareCardOutcome } from '../share-card';
import planReducer from '../store/plan-slice';
import { PlanPage } from './PlanPage';

vi.mock('../share-card', async importOriginal => {
  const actual = await importOriginal<typeof import('../share-card')>();
  return { ...actual, shareSavingsCard: vi.fn() };
});

const shareMock = vi.mocked(shareSavingsCard);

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

const byCy = (cy: string): HTMLElement => {
  const element = document.querySelector(`[data-cy="${cy}"]`);
  if (!element) {
    throw new Error(`Missing element with data-cy="${cy}"`);
  }
  return element as HTMLElement;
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

const confirmedCommitments: CommitmentView[] = [
  {
    id: 1,
    kind: 'PLAN',
    status: 'OPEN',
    city: 'Riyadh',
    budgetAmount: null,
    startsAt: null,
    deadline: null,
    items: [{ id: 21, offerId: 7, plannedAmount: 75, outcome: 'USED', resolvedAt: '2026-12-01T10:00:00Z' }],
  },
];

const initialLedger: LedgerResponse = {
  totalSaved: 245.5,
  events: [
    { id: 1, commitmentItemId: 20, offerId: 5, amount: 100, grade: 'SELF_REPORTED', occurredAt: '2026-11-01T10:00:00Z' },
    { id: 2, commitmentItemId: 19, offerId: 6, amount: 145.5, grade: 'SELF_REPORTED', occurredAt: '2026-11-15T10:00:00Z' },
  ],
  credits: { countingConfirmations: 2, selfReportedCounted: 2, mapSessionCredits: 3, routeSearchCredits: 1 },
};

const updatedLedger: LedgerResponse = {
  totalSaved: 320.5,
  events: [
    ...initialLedger.events,
    { id: 3, commitmentItemId: 21, offerId: 7, amount: 75, grade: 'SELF_REPORTED', occurredAt: '2026-12-01T10:00:00Z' },
  ],
  credits: { countingConfirmations: 3, selfReportedCounted: 3, mapSessionCredits: 3, routeSearchCredits: 1 },
};

const confirmResponse: ConfirmResponse = {
  item: { id: 21, offerId: 7, plannedAmount: 75, outcome: 'USED', resolvedAt: '2026-12-01T10:00:00Z' },
  savingsEvent: { id: 3, commitmentItemId: 21, offerId: 7, amount: 75, grade: 'SELF_REPORTED', occurredAt: '2026-12-01T10:00:00Z' },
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
  shareMock.mockReset();
  TranslatorContext.registerTranslations('en', enPlan);
  TranslatorContext.registerTranslations('ar-ly', arPlan);
  TranslatorContext.setLocale('en');
});

afterEach(() => {
  vi.restoreAllMocks();
  localStorage.clear();
  TranslatorContext.setLocale('en');
});

describe('PlanPage', () => {
  it('authenticated render shows the ledger total, events and credits, and confirms an item', async () => {
    let confirmed = false;
    const postSpy = vi.spyOn(axios, 'post').mockImplementation(async (url: string, body?: unknown) => {
      await Promise.resolve();
      if (url === `${API_BASE}/identity/merge`) {
        return { data: mergeResponse } as never;
      }
      if (url === `${API_BASE}/me/commitment-items/21/confirm`) {
        expect(body).toEqual({ outcome: 'USED', amount: 90 });
        confirmed = true;
        return { data: confirmResponse } as never;
      }
      throw new Error(`unexpected POST ${url}`);
    });
    const getSpy = vi.spyOn(axios, 'get').mockImplementation(async (url: string) => {
      await Promise.resolve();
      if (url === `${API_BASE}/me/commitments`) {
        return { data: confirmed ? confirmedCommitments : openCommitments } as never;
      }
      if (url === `${API_BASE}/me/ledger`) {
        return { data: confirmed ? updatedLedger : initialLedger } as never;
      }
      throw new Error(`unexpected GET ${url}`);
    });

    renderPlanPage(true);

    await waitFor(() => expect(document.querySelector('[data-cy="ledger-total"]')).toBeTruthy());
    expect(byCy('ledger-total').textContent).toBe(translate('mfgPlan.ledger.total', { amount: formatAmount(245.5, 'en') }));
    const events = byCy('ledger-events');
    expect(events.querySelectorAll('li').length).toBe(2);
    expect(events.textContent).toContain('100.00');
    expect(events.textContent).toContain('145.50');
    expect(screen.getByText(translate('mfgPlan.ledger.mapCredits', { credits: 3 }))).toBeTruthy();
    expect(screen.getByText(translate('mfgPlan.ledger.routeCredits', { credits: 1 }))).toBeTruthy();
    expect(postSpy).toHaveBeenCalledWith(`${API_BASE}/identity/merge`, {});
    expect(getSpy).toHaveBeenCalledWith(`${API_BASE}/me/ledger`);

    const amountInput = byCy('confirm-amount-21') as HTMLInputElement;
    expect(amountInput.value).toBe('75');
    fireEvent.change(amountInput, { target: { value: '90' } });
    expect(byCy('confirm-used-21').hasAttribute('disabled')).toBe(false);
    fireEvent.click(byCy('confirm-used-21'));

    await waitFor(() =>
      expect(postSpy).toHaveBeenCalledWith(`${API_BASE}/me/commitment-items/21/confirm`, { outcome: 'USED', amount: 90 }),
    );
    await waitFor(() =>
      expect(byCy('ledger-total').textContent).toBe(translate('mfgPlan.ledger.total', { amount: formatAmount(320.5, 'en') })),
    );
    await waitFor(() => expect(byCy('ledger-events').querySelectorAll('li').length).toBe(3));
    await waitFor(() => expect(screen.getByText(translate('mfgPlan.item.confirmedUsed'))).toBeTruthy());
  });

  it('disables the used button when the amount is not positive', async () => {
    vi.spyOn(axios, 'post').mockResolvedValue({ data: mergeResponse } as never);
    vi.spyOn(axios, 'get').mockImplementation(async (url: string) => {
      await Promise.resolve();
      if (url === `${API_BASE}/me/commitments`) {
        return { data: openCommitments } as never;
      }
      if (url === `${API_BASE}/me/ledger`) {
        return { data: initialLedger } as never;
      }
      throw new Error(`unexpected GET ${url}`);
    });

    renderPlanPage(true);

    await waitFor(() => expect(byCy('confirm-amount-21')).toBeTruthy());
    const amountInput = byCy('confirm-amount-21') as HTMLInputElement;
    fireEvent.change(amountInput, { target: { value: '0' } });
    expect(byCy('confirm-used-21').hasAttribute('disabled')).toBe(true);
    fireEvent.change(amountInput, { target: { value: '' } });
    expect(byCy('confirm-used-21').hasAttribute('disabled')).toBe(true);
    fireEvent.change(amountInput, { target: { value: '-5' } });
    expect(byCy('confirm-used-21').hasAttribute('disabled')).toBe(true);
    expect(byCy('confirm-not-used-21').hasAttribute('disabled')).toBe(false);
    expect(byCy('confirm-lapsed-21').hasAttribute('disabled')).toBe(false);
  });

  it('anonymous render shows the sign-in prompt and commitments without calling the ledger', async () => {
    const postSpy = vi.spyOn(axios, 'post').mockImplementation(async (url: string) => {
      await Promise.resolve();
      if (url === `${API_BASE}/identity/anonymous`) {
        return { data: { userKey: 'anon:existing' } } as never;
      }
      throw new Error(`unexpected POST ${url}`);
    });
    const getSpy = vi.spyOn(axios, 'get').mockImplementation(async (url: string) => {
      await Promise.resolve();
      if (url === `${API_BASE}/me/commitments`) {
        return { data: anonymousCommitments } as never;
      }
      throw new Error(`unexpected GET ${url}`);
    });

    renderPlanPage(false);

    await waitFor(() => expect(byCy('commitment-5')).toBeTruthy());
    expect(screen.getByText(translate('mfgPlan.signInPrompt'))).toBeTruthy();
    expect(screen.getByText(translate('mfgPlan.item.unavailable'))).toBeTruthy();
    expect(document.querySelector('[data-cy="ledger-total"]')).toBeNull();
    expect(document.querySelector('[data-cy="confirm-used-51"]')).toBeNull();
    expect(getSpy.mock.calls.map(call => call[0])).toEqual([`${API_BASE}/me/commitments`]);
    expect(postSpy).toHaveBeenCalledWith(`${API_BASE}/identity/anonymous`);
    expect(postSpy).not.toHaveBeenCalledWith(`${API_BASE}/identity/merge`, {});
  });

  it('direct anonymous load with no existing identity issues an identity and renders without an error', async () => {
    localStorage.clear();
    const postSpy = vi.spyOn(axios, 'post').mockImplementation(async (url: string) => {
      await Promise.resolve();
      if (url === `${API_BASE}/identity/anonymous`) {
        return { data: { userKey: 'anon:new' } } as never;
      }
      throw new Error(`unexpected POST ${url}`);
    });
    const getSpy = vi.spyOn(axios, 'get').mockImplementation(async (url: string) => {
      await Promise.resolve();
      if (url === `${API_BASE}/me/commitments`) {
        return { data: anonymousCommitments } as never;
      }
      throw new Error(`unexpected GET ${url}`);
    });

    renderPlanPage(false);

    await waitFor(() => expect(byCy('commitment-5')).toBeTruthy());
    expect(document.querySelector('[data-cy="plan-error"]')).toBeNull();
    expect(screen.queryByText(translate('mfgPlan.error'))).toBeNull();
    expect(screen.getByText(translate('mfgPlan.signInPrompt'))).toBeTruthy();
    expect(postSpy).toHaveBeenCalledWith(`${API_BASE}/identity/anonymous`);
    expect(postSpy.mock.invocationCallOrder[0]).toBeLessThan(getSpy.mock.invocationCallOrder[0]);
    expect(getSpy.mock.calls.map(call => call[0])).toEqual([`${API_BASE}/me/commitments`]);
  });

  it('failed load shows the translated error and a retry button that reloads', async () => {
    vi.spyOn(axios, 'post').mockResolvedValue({ data: { userKey: 'anon:test' } } as never);
    const getSpy = vi
      .spyOn(axios, 'get')
      .mockRejectedValueOnce(new Error('network down'))
      .mockImplementationOnce(() => Promise.resolve({ data: anonymousCommitments } as never));

    renderPlanPage(false);

    await waitFor(() => expect(byCy('plan-error')).toBeTruthy());
    expect(screen.getByRole('alert').textContent).toContain(translate('mfgPlan.error'));
    const retry = screen.getByRole('button', { name: translate('mfgPlan.retry') });
    fireEvent.click(retry);

    await waitFor(() => expect(byCy('commitment-5')).toBeTruthy());
    expect(getSpy).toHaveBeenCalledTimes(2);
    expect(document.querySelector('[data-cy="plan-error"]')).toBeNull();
  });

  it('shows translated labels, formatted metadata and no raw machine values', async () => {
    const taggedCommitments: CommitmentView[] = [
      {
        id: 9,
        kind: 'PLAN',
        title: 'Winter dining plan',
        status: 'ACTIVE',
        city: 'Riyadh',
        budgetAmount: 500,
        startsAt: '2026-12-01T08:00:00Z',
        deadline: '2026-12-31T20:00:00Z',
        items: [{ id: 21, offerId: 7, plannedAmount: 75, outcome: null, resolvedAt: null }],
      },
    ];
    vi.spyOn(axios, 'post').mockResolvedValue({ data: mergeResponse } as never);
    vi.spyOn(axios, 'get').mockImplementation(async (url: string) => {
      await Promise.resolve();
      if (url === `${API_BASE}/me/commitments`) {
        return { data: taggedCommitments } as never;
      }
      if (url === `${API_BASE}/me/ledger`) {
        return { data: initialLedger } as never;
      }
      throw new Error(`unexpected GET ${url}`);
    });

    renderPlanPage(true);
    await waitFor(() => expect(byCy('commitment-9')).toBeTruthy());
    expect(screen.getByText('Winter dining plan')).toBeTruthy();
    expect(screen.getByText(translate('mfgPlan.commitment.kind.PLAN'))).toBeTruthy();
    expect(screen.getByText(translate('mfgPlan.commitment.status.ACTIVE'))).toBeTruthy();
    expect(screen.getByText('Riyadh')).toBeTruthy();
    expect(byCy('commitment-9').textContent).toContain(translate('mfgPlan.commitments.budget', { amount: formatAmount(500, 'en') }));
    expect(byCy('commitment-9').textContent).toContain(
      translate('mfgPlan.commitments.startsAt', { date: formatDateTime('2026-12-01T08:00:00Z', 'en') }),
    );
    expect(byCy('commitment-9').textContent).toContain(
      translate('mfgPlan.commitments.deadline', { date: formatDateTime('2026-12-31T20:00:00Z', 'en') }),
    );
    expect(screen.getAllByText(translate('mfgPlan.ledger.grade.SELF_REPORTED')).length).toBeGreaterThan(0);
    expect(screen.queryByText('SELF_REPORTED')).toBeNull();
    expect(screen.queryByText('ACTIVE')).toBeNull();
    expect(byCy('ledger').textContent).not.toContain('2026-11-01T10:00:00Z');
    expect(byCy('commitment-9').textContent).not.toContain('2026-12-31T20:00:00Z');
  });

  it('labels the amount input and shows the planned amount hint', async () => {
    vi.spyOn(axios, 'post').mockResolvedValue({ data: mergeResponse } as never);
    vi.spyOn(axios, 'get').mockImplementation(async (url: string) => {
      await Promise.resolve();
      if (url === `${API_BASE}/me/commitments`) {
        return { data: openCommitments } as never;
      }
      if (url === `${API_BASE}/me/ledger`) {
        return { data: initialLedger } as never;
      }
      throw new Error(`unexpected GET ${url}`);
    });

    renderPlanPage(true);
    await waitFor(() => expect(byCy('confirm-amount-21')).toBeTruthy());
    expect(screen.getByLabelText(translate('mfgPlan.item.amountLabel'))).toBe(byCy('confirm-amount-21'));
    expect(byCy('plan-item-21').textContent).toContain(translate('mfgPlan.item.plannedAmount', { amount: formatAmount(75, 'en') }));
  });

  it('falls back to raw labels for unknown kind/status and omits null metadata', async () => {
    const customCommitments: CommitmentView[] = [
      {
        id: 10,
        kind: 'CUSTOM',
        title: null,
        status: 'PAUSED',
        city: null,
        budgetAmount: null,
        startsAt: null,
        deadline: null,
        items: [],
      },
    ];
    vi.spyOn(axios, 'post').mockResolvedValue({ data: mergeResponse } as never);
    vi.spyOn(axios, 'get').mockImplementation(async (url: string) => {
      await Promise.resolve();
      if (url === `${API_BASE}/me/commitments`) {
        return { data: customCommitments } as never;
      }
      if (url === `${API_BASE}/me/ledger`) {
        return { data: initialLedger } as never;
      }
      throw new Error(`unexpected GET ${url}`);
    });

    renderPlanPage(true);
    await waitFor(() => expect(byCy('commitment-10')).toBeTruthy());
    expect(screen.getByText('CUSTOM')).toBeTruthy();
    expect(screen.getByText('PAUSED')).toBeTruthy();
    expect(byCy('commitment-10').textContent).not.toContain('null');
    expect(screen.getByText(translate('mfgPlan.commitments.noItems'))).toBeTruthy();
  });

  it('shows the share action with the ledger and reports shared status with the formatted amount', async () => {
    vi.spyOn(axios, 'post').mockResolvedValue({ data: mergeResponse } as never);
    vi.spyOn(axios, 'get').mockImplementation(async (url: string) => {
      await Promise.resolve();
      if (url === `${API_BASE}/me/commitments`) {
        return { data: openCommitments } as never;
      }
      if (url === `${API_BASE}/me/ledger`) {
        return { data: initialLedger } as never;
      }
      throw new Error(`unexpected GET ${url}`);
    });
    let resolveShare: (outcome: ShareCardOutcome) => void = () => undefined;
    shareMock.mockImplementation(
      () =>
        new Promise<ShareCardOutcome>(resolve => {
          resolveShare = resolve;
        }),
    );

    renderPlanPage(true);
    await waitFor(() => expect(byCy('share-card')).toBeTruthy());
    expect(byCy('share-card').textContent).toBe(translate('mfgPlan.share.button'));
    expect(byCy('share-card').hasAttribute('disabled')).toBe(false);
    expect(document.querySelector('[data-cy="share-status"]')).toBeNull();

    fireEvent.click(byCy('share-card'));
    await waitFor(() => expect(shareMock).toHaveBeenCalledTimes(1));
    expect(byCy('share-card').textContent).toBe(translate('mfgPlan.share.preparing'));
    expect(byCy('share-card').hasAttribute('disabled')).toBe(true);

    const expectedAmount = formatAmount(initialLedger.totalSaved, 'en');
    const model = shareMock.mock.calls[0][0];
    expect(model.locale).toBe('en');
    expect(model.dir).toBe('ltr');
    expect(model.amount).toBe(expectedAmount);
    expect(model.headline).toBe(translate('mfgPlan.share.headline', { amount: expectedAmount }));
    expect(model.headline).toContain(expectedAmount);
    expect(model.subline).toBe(translate('mfgPlan.share.subline'));
    expect(model.brand).toBe(translate('mfgPlan.share.brand'));

    resolveShare('shared');
    await waitFor(() => expect(byCy('share-status').textContent).toBe(translate('mfgPlan.share.shared')));
    expect(byCy('share-status').getAttribute('role')).toBe('status');
    expect(byCy('share-card').hasAttribute('disabled')).toBe(false);
    expect(byCy('share-card').textContent).toBe(translate('mfgPlan.share.button'));
  });

  it('shows the downloaded status and clears it when sharing is cancelled', async () => {
    vi.spyOn(axios, 'post').mockResolvedValue({ data: mergeResponse } as never);
    vi.spyOn(axios, 'get').mockImplementation(async (url: string) => {
      await Promise.resolve();
      if (url === `${API_BASE}/me/commitments`) {
        return { data: openCommitments } as never;
      }
      if (url === `${API_BASE}/me/ledger`) {
        return { data: initialLedger } as never;
      }
      throw new Error(`unexpected GET ${url}`);
    });
    shareMock.mockResolvedValueOnce('downloaded').mockResolvedValueOnce('cancelled');

    renderPlanPage(true);
    await waitFor(() => expect(byCy('share-card')).toBeTruthy());
    fireEvent.click(byCy('share-card'));

    await waitFor(() => expect(byCy('share-status').textContent).toBe(translate('mfgPlan.share.downloaded')));
    await waitFor(() => expect(byCy('share-card').hasAttribute('disabled')).toBe(false));

    fireEvent.click(byCy('share-card'));
    await waitFor(() => expect(shareMock).toHaveBeenCalledTimes(2));
    await waitFor(() => expect(document.querySelector('[data-cy="share-status"]')).toBeNull());
    expect(byCy('share-card').hasAttribute('disabled')).toBe(false);
  });

  it('shows the error status when share card creation fails', async () => {
    vi.spyOn(axios, 'post').mockResolvedValue({ data: mergeResponse } as never);
    vi.spyOn(axios, 'get').mockImplementation(async (url: string) => {
      await Promise.resolve();
      if (url === `${API_BASE}/me/commitments`) {
        return { data: openCommitments } as never;
      }
      if (url === `${API_BASE}/me/ledger`) {
        return { data: initialLedger } as never;
      }
      throw new Error(`unexpected GET ${url}`);
    });
    shareMock.mockResolvedValue('error');

    renderPlanPage(true);
    await waitFor(() => expect(byCy('share-card')).toBeTruthy());
    fireEvent.click(byCy('share-card'));

    await waitFor(() => expect(byCy('share-status').textContent).toBe(translate('mfgPlan.share.error')));
    expect(byCy('share-card').hasAttribute('disabled')).toBe(false);
  });

  it('maps a thrown share failure to the error status', async () => {
    vi.spyOn(axios, 'post').mockResolvedValue({ data: mergeResponse } as never);
    vi.spyOn(axios, 'get').mockImplementation(async (url: string) => {
      await Promise.resolve();
      if (url === `${API_BASE}/me/commitments`) {
        return { data: openCommitments } as never;
      }
      if (url === `${API_BASE}/me/ledger`) {
        return { data: initialLedger } as never;
      }
      throw new Error(`unexpected GET ${url}`);
    });
    shareMock.mockRejectedValue(new Error('share exploded'));

    renderPlanPage(true);
    await waitFor(() => expect(byCy('share-card')).toBeTruthy());
    fireEvent.click(byCy('share-card'));

    await waitFor(() => expect(byCy('share-status').textContent).toBe(translate('mfgPlan.share.error')));
    expect(byCy('share-card').hasAttribute('disabled')).toBe(false);
  });

  it('hides the share action when not authenticated', async () => {
    vi.spyOn(axios, 'post').mockResolvedValue({ data: { userKey: 'anon:existing' } } as never);
    vi.spyOn(axios, 'get').mockImplementation(async (url: string) => {
      await Promise.resolve();
      if (url === `${API_BASE}/me/commitments`) {
        return { data: anonymousCommitments } as never;
      }
      throw new Error(`unexpected GET ${url}`);
    });

    renderPlanPage(false);
    await waitFor(() => expect(byCy('commitment-5')).toBeTruthy());
    expect(document.querySelector('[data-cy="share-card"]')).toBeNull();
    expect(document.querySelector('[data-cy="share-status"]')).toBeNull();
    expect(shareMock).not.toHaveBeenCalled();
  });
});
