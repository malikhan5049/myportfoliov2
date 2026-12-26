import React, { useState } from 'react';
import { translate } from 'react-jhipster';

import { useAppDispatch } from 'app/config/store';

import type { CommitmentItemView, CommitmentOutcome } from '../api/plan-api';
import { formatAmount, outcomeLabelKey } from '../plan-format';
import { confirmItem } from '../store/plan-slice';

const OUTCOME_BADGE: Record<CommitmentOutcome, string> = {
  USED: 'success',
  NOT_USED: 'neutral',
  LAPSED: 'danger',
};

interface PlanItemRowProps {
  item: CommitmentItemView;
  authenticated: boolean;
  confirming: boolean;
  locale: string;
}

export const PlanItemRow = ({ item, authenticated, confirming, locale }: PlanItemRowProps) => {
  const dispatch = useAppDispatch();
  const [amount, setAmount] = useState<string>(
    item.plannedAmount !== null && item.plannedAmount !== undefined ? String(item.plannedAmount) : '',
  );

  const plannedHint =
    item.plannedAmount !== null && item.plannedAmount !== undefined ? (
      <span className="plan-item__planned">
        {translate('mfgPlan.item.plannedAmount', { amount: formatAmount(item.plannedAmount, locale) })}
      </span>
    ) : null;

  if (item.outcome) {
    const labelKey: string | undefined = outcomeLabelKey(item.outcome);
    const outcomeLabel = labelKey ? translate(labelKey) : item.outcome;
    const variant = OUTCOME_BADGE[item.outcome] ?? 'neutral';
    return (
      <li className="plan-item" data-cy={`plan-item-${item.id}`} data-outcome={item.outcome}>
        <div className="plan-item__summary">
          {plannedHint}
          <span className={`plan-badge plan-badge--${variant}`}>{outcomeLabel}</span>
        </div>
      </li>
    );
  }

  if (!authenticated) {
    return (
      <li className="plan-item" data-cy={`plan-item-${item.id}`} data-outcome={undefined}>
        {plannedHint && <div className="plan-item__summary">{plannedHint}</div>}
        <span className="plan-item__hint">{translate('mfgPlan.item.unavailable')}</span>
      </li>
    );
  }

  const parsedAmount = Number(amount);
  const canConfirmUsed = amount.trim() !== '' && Number.isFinite(parsedAmount) && parsedAmount > 0;
  const amountInputId = `confirm-amount-input-${item.id}`;

  return (
    <li className="plan-item" data-cy={`plan-item-${item.id}`} data-outcome={undefined}>
      {plannedHint && <div className="plan-item__summary">{plannedHint}</div>}
      <div className="plan-item__actions" aria-busy={confirming || undefined}>
        <div className="plan-item__field">
          <label className="form-label plan-item__label" htmlFor={amountInputId}>
            {translate('mfgPlan.item.amountLabel')}
          </label>
          <input
            id={amountInputId}
            className="form-control form-control-sm plan-item__input"
            data-cy={`confirm-amount-${item.id}`}
            type="number"
            min="0"
            step="0.01"
            value={amount}
            onChange={event => setAmount(event.target.value)}
          />
        </div>
        <div className="plan-item__buttons">
          <button
            type="button"
            className="btn btn-sm btn-primary"
            data-cy={`confirm-used-${item.id}`}
            disabled={!canConfirmUsed || confirming}
            onClick={() => dispatch(confirmItem({ id: item.id, outcome: 'USED', amount: parsedAmount }))}
          >
            {translate('mfgPlan.item.confirmUsed')}
          </button>
          <button
            type="button"
            className="btn btn-sm btn-outline-secondary"
            data-cy={`confirm-not-used-${item.id}`}
            disabled={confirming}
            onClick={() => dispatch(confirmItem({ id: item.id, outcome: 'NOT_USED', amount: null }))}
          >
            {translate('mfgPlan.item.confirmNotUsed')}
          </button>
          <button
            type="button"
            className="btn btn-sm btn-outline-danger"
            data-cy={`confirm-lapsed-${item.id}`}
            disabled={confirming}
            onClick={() => dispatch(confirmItem({ id: item.id, outcome: 'LAPSED', amount: null }))}
          >
            {translate('mfgPlan.item.confirmLapsed')}
          </button>
        </div>
      </div>
    </li>
  );
};

export default PlanItemRow;
