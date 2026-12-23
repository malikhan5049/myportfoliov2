import React, { useEffect, useState } from 'react';
import { useSelector } from 'react-redux';
import { Translate, translate } from 'react-jhipster';

import { useAppDispatch, useAppSelector } from 'app/config/store';

import type { CommitmentItemView } from '../api/plan-api';
import { confirmItem, loadPlanData, selectPlan, type PlanState } from '../store/plan-slice';

const formatAmount = (amount: number | string | null | undefined): string => Number(amount ?? 0).toFixed(2);

interface PlanItemRowProps {
  item: CommitmentItemView;
  authenticated: boolean;
  confirming: boolean;
}

const PlanItemRow = ({ item, authenticated, confirming }: PlanItemRowProps) => {
  const dispatch = useAppDispatch();
  const [amount, setAmount] = useState<string>(
    item.plannedAmount !== null && item.plannedAmount !== undefined ? String(item.plannedAmount) : '',
  );

  if (item.outcome === 'USED') {
    return (
      <li data-cy={`plan-item-${item.id}`} data-outcome="USED">
        <span>{translate('mfgPlan.item.confirmedUsed')}</span>
      </li>
    );
  }

  if (item.outcome === 'NOT_USED') {
    return (
      <li data-cy={`plan-item-${item.id}`} data-outcome="NOT_USED">
        <span>{translate('mfgPlan.item.confirmedNotUsed')}</span>
      </li>
    );
  }

  if (item.outcome === 'LAPSED') {
    return (
      <li data-cy={`plan-item-${item.id}`} data-outcome="LAPSED">
        <span>{translate('mfgPlan.item.confirmedLapsed')}</span>
      </li>
    );
  }

  if (!authenticated) {
    return (
      <li data-cy={`plan-item-${item.id}`}>
        <span>{translate('mfgPlan.item.unavailable')}</span>
      </li>
    );
  }

  const parsedAmount = Number(amount);
  const canConfirmUsed = amount.trim() !== '' && Number.isFinite(parsedAmount) && parsedAmount > 0;
  const amountInputId = `confirm-amount-input-${item.id}`;

  return (
    <li data-cy={`plan-item-${item.id}`}>
      <label htmlFor={amountInputId}>{translate('mfgPlan.item.amountLabel')}</label>
      <input
        id={amountInputId}
        data-cy={`confirm-amount-${item.id}`}
        type="number"
        min="0"
        step="0.01"
        value={amount}
        onChange={event => setAmount(event.target.value)}
      />
      <button
        type="button"
        data-cy={`confirm-used-${item.id}`}
        disabled={!canConfirmUsed || confirming}
        onClick={() => dispatch(confirmItem({ id: item.id, outcome: 'USED', amount: parsedAmount }))}
      >
        {translate('mfgPlan.item.confirmUsed')}
      </button>
      <button
        type="button"
        data-cy={`confirm-not-used-${item.id}`}
        disabled={confirming}
        onClick={() => dispatch(confirmItem({ id: item.id, outcome: 'NOT_USED', amount: null }))}
      >
        {translate('mfgPlan.item.confirmNotUsed')}
      </button>
      <button
        type="button"
        data-cy={`confirm-lapsed-${item.id}`}
        disabled={confirming}
        onClick={() => dispatch(confirmItem({ id: item.id, outcome: 'LAPSED', amount: null }))}
      >
        {translate('mfgPlan.item.confirmLapsed')}
      </button>
    </li>
  );
};

export const PlanPage = () => {
  const dispatch = useAppDispatch();
  const plan = useSelector<{ plan: PlanState }, PlanState>(selectPlan);
  const isAuthenticated = Boolean(useAppSelector(state => state.authentication?.isAuthenticated));

  useEffect(() => {
    dispatch(loadPlanData());
  }, [dispatch]);

  return (
    <div className="plan-page" data-testid="plan-page">
      <h1>
        <Translate contentKey="mfgPlan.title" />
      </h1>
      {plan.loading && (
        <p data-cy="plan-loading">
          <Translate contentKey="mfgPlan.loading" />
        </p>
      )}
      {plan.error && (
        <div role="alert" data-cy="plan-error">
          <span>{translate('mfgPlan.error')}</span>{' '}
          <button type="button" data-cy="plan-retry" onClick={() => dispatch(loadPlanData())}>
            {translate('mfgPlan.retry')}
          </button>
        </div>
      )}
      {!isAuthenticated && (
        <p data-cy="plan-sign-in">
          <Translate contentKey="mfgPlan.signInPrompt" />
        </p>
      )}
      {isAuthenticated && plan.ledger && (
        <section data-cy="ledger">
          <h2>
            <Translate contentKey="mfgPlan.ledger.title" />
          </h2>
          <p data-cy="ledger-total">{translate('mfgPlan.ledger.total', { amount: formatAmount(plan.ledger.totalSaved) })}</p>
          <h3>
            <Translate contentKey="mfgPlan.ledger.events" />
          </h3>
          {plan.ledger.events.length === 0 ? (
            <p data-cy="ledger-empty">
              <Translate contentKey="mfgPlan.ledger.empty" />
            </p>
          ) : (
            <ul data-cy="ledger-events">
              {plan.ledger.events.map(event => (
                <li key={event.id} data-cy={`ledger-event-${event.id}`}>
                  <span>{formatAmount(event.amount)}</span> <span>{event.grade}</span> <span>{event.occurredAt}</span>
                </li>
              ))}
            </ul>
          )}
          <h3>
            <Translate contentKey="mfgPlan.ledger.credits" />
          </h3>
          <div data-cy="ledger-credits">
            <span>{translate('mfgPlan.ledger.mapCredits', { credits: plan.ledger.credits.mapSessionCredits })}</span>{' '}
            <span>{translate('mfgPlan.ledger.routeCredits', { credits: plan.ledger.credits.routeSearchCredits })}</span>
          </div>
        </section>
      )}
      <section data-cy="commitments">
        <h2>
          <Translate contentKey="mfgPlan.commitments.title" />
        </h2>
        {plan.commitments.length === 0 ? (
          <p data-cy="commitments-empty">
            <Translate contentKey="mfgPlan.commitments.empty" />
          </p>
        ) : (
          <ul>
            {plan.commitments.map(commitment => (
              <li key={commitment.id} data-cy={`commitment-${commitment.id}`}>
                <span>{commitment.kind}</span> <span>{commitment.status}</span>
                <ul>
                  {commitment.items.map(item => (
                    <PlanItemRow key={item.id} item={item} authenticated={isAuthenticated} confirming={plan.confirmingId === item.id} />
                  ))}
                </ul>
              </li>
            ))}
          </ul>
        )}
      </section>
    </div>
  );
};

export default PlanPage;
