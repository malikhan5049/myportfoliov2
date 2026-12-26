import React from 'react';
import { translate } from 'react-jhipster';

import type { CommitmentView } from '../api/plan-api';
import { commitmentKindKey, commitmentStatusKey, formatAmount, formatDateTime } from '../plan-format';
import { PlanItemRow } from './PlanItemRow';

interface CommitmentCardProps {
  commitment: CommitmentView;
  authenticated: boolean;
  confirmingId: number | null;
  locale: string;
}

export const CommitmentCard = ({ commitment, authenticated, confirmingId, locale }: CommitmentCardProps) => {
  const title = commitment.title?.trim() ?? '';
  const kindKey = commitmentKindKey(commitment.kind);
  const kindLabel = kindKey ? translate(kindKey) : commitment.kind;
  const statusKey = commitmentStatusKey(commitment.status);
  const statusLabel = statusKey ? translate(statusKey) : commitment.status;
  const statusVariant = commitment.status === 'ACTIVE' || commitment.status === 'OPEN' ? 'primary' : 'neutral';

  const city = commitment.city?.trim() ?? '';
  const hasCity = city !== '';
  const hasBudget = commitment.budgetAmount !== null && commitment.budgetAmount !== undefined;
  const hasStartsAt = Boolean(commitment.startsAt);
  const hasDeadline = Boolean(commitment.deadline);
  const hasMeta = hasCity || hasBudget || hasStartsAt || hasDeadline;

  return (
    <article className="plan-commitment" data-cy={`commitment-${commitment.id}`}>
      <div className="plan-commitment__header">
        <h3 className="plan-commitment__title">{title || kindLabel}</h3>
        <div className="plan-commitment__badges">
          <span className={`plan-badge plan-badge--${statusVariant}`}>{statusLabel}</span>
          {title ? <span className="plan-badge plan-badge--neutral">{kindLabel}</span> : null}
        </div>
      </div>
      {hasMeta && (
        <p className="plan-commitment__meta">
          {hasCity && <span className="plan-chip">{city}</span>}
          {hasBudget && (
            <span className="plan-chip">
              {translate('mfgPlan.commitments.budget', { amount: formatAmount(commitment.budgetAmount, locale) })}
            </span>
          )}
          {hasStartsAt && (
            <span className="plan-chip">
              {translate('mfgPlan.commitments.startsAt', { date: formatDateTime(commitment.startsAt, locale) })}
            </span>
          )}
          {hasDeadline && (
            <span className="plan-chip">
              {translate('mfgPlan.commitments.deadline', { date: formatDateTime(commitment.deadline, locale) })}
            </span>
          )}
        </p>
      )}
      {commitment.items.length === 0 ? (
        <p className="plan-empty plan-empty--compact">{translate('mfgPlan.commitments.noItems')}</p>
      ) : (
        <ul className="plan-commitment__items">
          {commitment.items.map(item => (
            <PlanItemRow key={item.id} item={item} authenticated={authenticated} confirming={confirmingId === item.id} locale={locale} />
          ))}
        </ul>
      )}
    </article>
  );
};

export default CommitmentCard;
