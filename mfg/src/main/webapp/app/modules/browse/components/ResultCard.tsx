import React from 'react';
import { translate } from 'react-jhipster';

import type { EligibilityKind, OfferSummary } from '../api/types';
import { displayLocalized } from '../display-text';

export interface ResultCardProps {
  offer: OfferSummary;
  locale: string;
  onOpen: (id: number) => void;
}

const UNLOCK_KEYS: Record<EligibilityKind, string> = {
  CARD: 'mfgBrowse.offer.unlock.card',
  PROGRAMME: 'mfgBrowse.offer.unlock.programme',
  NONE: 'mfgBrowse.offer.unlock.none',
};

const CONDITION_KEYS: Record<string, string> = {
  NEW: 'mfgBrowse.offer.condition.NEW',
  REFURBISHED: 'mfgBrowse.offer.condition.REFURBISHED',
  USED: 'mfgBrowse.offer.condition.USED',
  SERVICE: 'mfgBrowse.offer.condition.SERVICE',
};

const formatAmount = (amount: number, currency?: string | null): string => {
  if (currency) {
    return translate('mfgBrowse.offer.priceValue', { amount, currency }) as string;
  }
  return `${amount}`;
};

const formatDistance = (metres: number): string => {
  if (metres < 1000) {
    return translate('mfgBrowse.offer.distanceMetres', { distance: Math.round(metres) }) as string;
  }
  const km = Math.round((metres / 1000) * 10) / 10;
  return translate('mfgBrowse.offer.distanceKm', { distance: km }) as string;
};

const toDateOnly = (value?: string | null): string | null => (value ? value.slice(0, 10) : null);

export const ResultCard = ({ offer, locale, onOpen }: ResultCardProps) => {
  const title = displayLocalized(offer.titleEn, offer.titleAr, locale);
  const merchant = displayLocalized(offer.merchantNameEn, offer.merchantNameAr, locale);
  const eligibilityText = displayLocalized(offer.eligibilityTextEn, offer.eligibilityTextAr, locale);
  const showEnglishBadge = title.englishOnlyBadge || (merchant.englishOnlyBadge && Boolean((offer.merchantNameEn ?? '').trim()));
  const showDistance = offer.distanceMetres != null && offer.channel !== 'ONLINE';
  const condition = (offer.condition ?? '').trim();
  const conditionKey = CONDITION_KEYS[condition];
  const unlockLabel = offer.eligibilityKind ? UNLOCK_KEYS[offer.eligibilityKind] : undefined;
  const validFrom = toDateOnly(offer.validFrom);
  const validTo = toDateOnly(offer.validTo);
  const fromLabel = validFrom ? (translate('mfgBrowse.offer.validFrom', { date: validFrom }) as string) : null;
  const toLabel = validTo ? (translate('mfgBrowse.offer.validTo', { date: validTo }) as string) : null;
  const validRange = fromLabel && toLabel ? (translate('mfgBrowse.offer.validRange', { from: fromLabel, to: toLabel }) as string) : null;

  const handleKeyDown = (event: React.KeyboardEvent<HTMLDivElement>) => {
    if (event.key === 'Enter' || event.key === ' ') {
      event.preventDefault();
      onOpen(offer.id);
    }
  };

  return (
    <div
      className="card browse-result-card h-100"
      role="button"
      tabIndex={0}
      data-cy="result-card"
      onClick={() => onOpen(offer.id)}
      onKeyDown={handleKeyDown}
    >
      <div className="card-body d-flex flex-column gap-2">
        <div className="d-flex justify-content-between align-items-start gap-2">
          <div>
            {merchant.text ? <div className="small text-body-secondary browse-result-card__merchant">{merchant.text}</div> : null}
            <h3 className="h5 mb-0 browse-result-card__title" data-cy="offer-title">
              {title.text}
            </h3>
          </div>
          {showDistance ? (
            <span className="badge text-bg-light browse-result-card__distance" data-cy="result-card-distance">
              {formatDistance(offer.distanceMetres as number)}
            </span>
          ) : null}
        </div>

        {showEnglishBadge ? (
          <div>
            <span className="badge text-bg-warning" data-cy="english-only-badge">
              {translate('mfgBrowse.englishOnly')}
            </span>
          </div>
        ) : null}

        <div className="d-flex flex-wrap align-items-center gap-2">
          {offer.price != null ? (
            <span className="fw-semibold browse-result-card__price">
              {translate('mfgBrowse.offer.price', { price: formatAmount(offer.price, offer.currency) })}
            </span>
          ) : null}
          {offer.originalPrice != null ? (
            <span className="small text-body-secondary text-decoration-line-through browse-result-card__original-price">
              {translate('mfgBrowse.offer.was', { price: formatAmount(offer.originalPrice, offer.currency) })}
            </span>
          ) : null}
          {condition ? (
            <span className="badge text-bg-secondary browse-result-card__condition" data-cy="result-card-condition">
              {conditionKey ? translate(conditionKey) : condition}
            </span>
          ) : null}
        </div>

        {unlockLabel || eligibilityText.text ? (
          <div className="small browse-result-card__eligibility">
            {unlockLabel ? <div data-cy="result-card-unlock">{translate(unlockLabel)}</div> : null}
            {eligibilityText.text ? <div className="text-body-secondary">{eligibilityText.text}</div> : null}
          </div>
        ) : null}

        <div className="small text-body-secondary browse-result-card__validity" data-cy="result-card-validity">
          {validRange ? <span>{validRange}</span> : null}
          {!validRange && fromLabel ? <span>{fromLabel}</span> : null}
          {!validRange && toLabel ? <span>{toLabel}</span> : null}
          {!fromLabel && !toLabel ? <span>{translate('mfgBrowse.offer.unbounded')}</span> : null}
        </div>
      </div>
    </div>
  );
};

export default ResultCard;
