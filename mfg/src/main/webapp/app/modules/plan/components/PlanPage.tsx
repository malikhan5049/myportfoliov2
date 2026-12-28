import React, { useEffect, useState } from 'react';
import { useSelector } from 'react-redux';
import { Translate, translate } from 'react-jhipster';

import { useAppDispatch, useAppSelector } from 'app/config/store';

import { formatAmount, formatDateTime, savingsGradeKey } from '../plan-format';
import { buildShareCardModel, shareSavingsCard } from '../share-card';
import { loadPlanData, selectPlan, type PlanState } from '../store/plan-slice';
import { CommitmentCard } from './CommitmentCard';

export const PlanPage = () => {
  const dispatch = useAppDispatch();
  const plan = useSelector<{ plan: PlanState }, PlanState>(selectPlan);
  const isAuthenticated = Boolean(useAppSelector(state => state.authentication?.isAuthenticated));
  const locale = useSelector<{ locale?: { currentLocale?: string } }, string | undefined>(state => state.locale?.currentLocale) || 'en';
  const [shareBusy, setShareBusy] = useState(false);
  const [shareStatusKey, setShareStatusKey] = useState<string | null>(null);

  useEffect(() => {
    dispatch(loadPlanData());
  }, [dispatch]);

  const handleShare = async () => {
    const ledger = plan.ledger;
    if (!ledger || shareBusy) {
      return;
    }
    setShareBusy(true);
    setShareStatusKey(null);
    try {
      const copy = {
        headline: translate('mfgPlan.share.headline') as string,
        subline: translate('mfgPlan.share.subline') as string,
        brand: translate('mfgPlan.share.brand') as string,
      };
      const model = buildShareCardModel({ totalSaved: ledger.totalSaved, locale, copy });
      const outcome = await shareSavingsCard(model);
      if (outcome === 'shared') {
        setShareStatusKey('mfgPlan.share.shared');
      } else if (outcome === 'downloaded') {
        setShareStatusKey('mfgPlan.share.downloaded');
      } else if (outcome === 'cancelled') {
        setShareStatusKey(null);
      } else {
        setShareStatusKey('mfgPlan.share.error');
      }
    } catch {
      setShareStatusKey('mfgPlan.share.error');
    } finally {
      setShareBusy(false);
    }
  };

  return (
    <div className="plan-page" data-testid="plan-page">
      <header className="plan-page__header">
        <h1 className="plan-page__title">
          <Translate contentKey="mfgPlan.title" />
        </h1>
        <p className="plan-page__subtitle">
          <Translate contentKey="mfgPlan.subtitle" />
        </p>
      </header>
      {plan.loading && (
        <div className="plan-page__state" data-cy="plan-loading" role="status">
          <span className="spinner-border spinner-border-sm" aria-hidden="true" />
          <span>
            <Translate contentKey="mfgPlan.loading" />
          </span>
        </div>
      )}
      {plan.error && (
        <div className="alert alert-danger plan-alert" role="alert" data-cy="plan-error">
          <span>{translate('mfgPlan.error')}</span>
          <button type="button" className="btn btn-sm btn-outline-danger" data-cy="plan-retry" onClick={() => dispatch(loadPlanData())}>
            {translate('mfgPlan.retry')}
          </button>
        </div>
      )}
      {!isAuthenticated && (
        <div className="plan-callout" data-cy="plan-sign-in">
          <p className="plan-callout__text">
            <Translate contentKey="mfgPlan.signInPrompt" />
          </p>
        </div>
      )}
      {isAuthenticated && plan.ledger && (
        <section className="plan-section" data-cy="ledger">
          <div className="d-flex flex-wrap align-items-center justify-content-between gap-2">
            <h2 className="plan-section__title">
              <Translate contentKey="mfgPlan.ledger.title" />
            </h2>
            <button
              type="button"
              className="btn btn-sm btn-outline-primary plan-share"
              data-cy="share-card"
              disabled={shareBusy}
              onClick={handleShare}
            >
              {translate(shareBusy ? 'mfgPlan.share.preparing' : 'mfgPlan.share.button')}
            </button>
          </div>
          {shareStatusKey && (
            <p role="status" data-cy="share-status" className="plan-share__status small text-body-secondary">
              {translate(shareStatusKey)}
            </p>
          )}
          <div className="plan-summary-grid">
            <div className="plan-stat plan-stat--accent">
              <p className="plan-stat__value" data-cy="ledger-total">
                {translate('mfgPlan.ledger.total', { amount: formatAmount(plan.ledger.totalSaved, locale) })}
              </p>
            </div>
            <div className="plan-stat">
              <span className="plan-stat__label">
                <Translate contentKey="mfgPlan.ledger.credits" />
              </span>
              <ul className="plan-credit-list" data-cy="ledger-credits">
                <li>{translate('mfgPlan.ledger.mapCredits', { credits: plan.ledger.credits.mapSessionCredits })}</li>
                <li>{translate('mfgPlan.ledger.routeCredits', { credits: plan.ledger.credits.routeSearchCredits })}</li>
              </ul>
            </div>
          </div>
          <div className="plan-panel">
            <h3 className="plan-panel__title">
              <Translate contentKey="mfgPlan.ledger.events" />
            </h3>
            {plan.ledger.events.length === 0 ? (
              <p className="plan-empty" data-cy="ledger-empty">
                <Translate contentKey="mfgPlan.ledger.empty" />
              </p>
            ) : (
              <ul className="plan-events" data-cy="ledger-events">
                {plan.ledger.events.map(event => {
                  const gradeKey: string | undefined = savingsGradeKey(event.grade);
                  const gradeVariant = event.grade === 'VERIFIED' ? 'success' : 'neutral';
                  return (
                    <li key={event.id} className="plan-event" data-cy={`ledger-event-${event.id}`}>
                      <span className="plan-event__amount">{formatAmount(event.amount, locale)}</span>
                      <span className={`plan-badge plan-badge--${gradeVariant}`}>{gradeKey ? translate(gradeKey) : event.grade}</span>
                      <time className="plan-event__date" dateTime={event.occurredAt}>
                        {formatDateTime(event.occurredAt, locale)}
                      </time>
                    </li>
                  );
                })}
              </ul>
            )}
          </div>
        </section>
      )}
      <section className="plan-section" data-cy="commitments">
        <h2 className="plan-section__title">
          <Translate contentKey="mfgPlan.commitments.title" />
        </h2>
        <p className="plan-section__subtitle">
          <Translate contentKey="mfgPlan.commitments.subtitle" />
        </p>
        {plan.commitments.length === 0 ? (
          <p className="plan-empty" data-cy="commitments-empty">
            <Translate contentKey="mfgPlan.commitments.empty" />
          </p>
        ) : (
          <div className="plan-commitments">
            {plan.commitments.map(commitment => (
              <CommitmentCard
                key={commitment.id}
                commitment={commitment}
                authenticated={isAuthenticated}
                confirmingId={plan.confirmingId}
                locale={locale}
              />
            ))}
          </div>
        )}
      </section>
    </div>
  );
};

export default PlanPage;
