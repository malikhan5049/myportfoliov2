import React from 'react';
import { translate } from 'react-jhipster';

import type { EligibilityKind, EligibilityRuleView } from '../api/types';
import { displayLocalized } from '../display-text';

export interface EligibilityRuleLineProps {
  rule: EligibilityRuleView;
  locale: string;
}

const KIND_KEYS: Record<EligibilityKind, string> = {
  CARD: 'mfgBrowse.offer.unlock.card',
  PROGRAMME: 'mfgBrowse.offer.unlock.programme',
  NONE: 'mfgBrowse.offer.unlock.none',
};

const clean = (value?: string | null): string => (typeof value === 'string' ? value.trim() : '');

const t = (key: string, params?: Record<string, unknown>): string => translate(key, params) as string;

export const EligibilityRuleLine = ({ rule, locale }: EligibilityRuleLineProps) => {
  const kindKey = KIND_KEYS[rule.kind];
  const localized = displayLocalized(rule.textEn, rule.textAr, locale);

  const scopeFields: string[] = [];
  const cardProductName = clean(rule.cardProductNameEn);
  if (cardProductName) {
    scopeFields.push(t('mfgBrowse.detail.eligibilityFields.cardProduct', { cardProduct: cardProductName }));
  }
  const cardIssuer = clean(rule.cardIssuer);
  if (cardIssuer) {
    scopeFields.push(t('mfgBrowse.detail.eligibilityFields.issuer', { issuer: cardIssuer }));
  }
  const cardNetwork = clean(rule.cardNetwork);
  if (cardNetwork) {
    scopeFields.push(t('mfgBrowse.detail.eligibilityFields.network', { network: cardNetwork }));
  }
  const cardType = clean(rule.cardType);
  if (cardType) {
    scopeFields.push(t('mfgBrowse.detail.eligibilityFields.cardType', { cardType }));
  }
  const programmeName = clean(rule.programmeName);
  if (programmeName) {
    scopeFields.push(t('mfgBrowse.detail.eligibilityFields.programme', { programme: programmeName }));
  }

  return (
    <li className="browse-eligibility-rule mb-2" data-cy="eligibility-rule">
      <div className="d-flex flex-wrap align-items-center gap-2">
        {kindKey ? (
          <span className="badge text-bg-secondary" data-cy="eligibility-kind">
            {translate(kindKey)}
          </span>
        ) : null}
        {scopeFields.length > 0 ? (
          <span className="small browse-eligibility-rule__scope" data-cy="eligibility-scope">
            {scopeFields.join(' · ')}
          </span>
        ) : null}
        {localized.text && localized.englishOnlyBadge ? (
          <span className="badge text-bg-warning" data-cy="english-only-badge">
            {translate('mfgBrowse.englishOnly')}
          </span>
        ) : null}
      </div>
      {localized.text ? (
        <div className="small text-body-secondary browse-eligibility-rule__text" data-cy="eligibility-rule-text">
          {localized.text}
        </div>
      ) : null}
    </li>
  );
};

export default EligibilityRuleLine;
