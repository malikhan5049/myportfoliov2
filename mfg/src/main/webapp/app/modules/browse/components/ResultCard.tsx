import React from 'react';
import { translate } from 'react-jhipster';

import type { EligibilityKind, OfferCategory, OfferSummary } from '../api/types';
import { offerOutboundUrl } from '../api/browse-api';
import { displayLocalized } from '../display-text';
import { resolveTaxonomyLabel } from '../taxonomy';
import MatchReason from './MatchReason';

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

const translateCategory = (category: OfferCategory): string => {
  const key = `mfgApp.OfferCategory.${category}`;
  const translated = translate(key) as string | null | undefined;
  if (typeof translated === 'string' && translated.trim() && translated !== key && !translated.includes('[translation-not-found')) {
    return translated;
  }
  return category;
};

const resolveDomainPath = (paths: string[][] | undefined, locale: string): string[] => {
  const first = Array.isArray(paths) && paths.length > 0 && Array.isArray(paths[0]) ? paths[0] : [];
  return first
    .filter(code => typeof code === 'string' && code.trim().length > 0)
    .map(code => resolveTaxonomyLabel({ code, dimension: 'DOMAIN' }, locale));
};

const resolveOfferTypes = (offerTypes: string[] | undefined, locale: string): string[] =>
  (Array.isArray(offerTypes) ? offerTypes : [])
    .filter(code => typeof code === 'string' && code.trim().length > 0)
    .map(code => resolveTaxonomyLabel({ code, dimension: 'OFFER_TYPE' }, locale));

const hostnameOf = (url?: string | null): string => {
  const value = (url ?? '').trim();
  if (!value) {
    return '';
  }
  try {
    return new URL(value).hostname || value;
  } catch {
    return value;
  }
};

const AffiliateOutbound = ({ offer }: { offer: OfferSummary }) => {
  if (!(offer.affiliateDisclosure || offer.affiliateProgram?.trim())) {
    return null;
  }
  return (
    <div className="small browse-result-card__affiliate d-flex flex-wrap align-items-center gap-2">
      <span className="badge text-bg-light browse-result-card__affiliate-disclosure" data-cy="offer-affiliate-disclosure">
        {translate('mfgBrowse.offer.affiliateDisclosure')}
      </span>
      <a
        href={offerOutboundUrl(offer.id)}
        target="_blank"
        rel="noopener noreferrer"
        className="browse-result-card__affiliate-link"
        data-cy="offer-affiliate-link"
        onClick={event => event.stopPropagation()}
        onKeyDown={event => event.stopPropagation()}
      >
        {translate('mfgBrowse.offer.viewAtMerchant')}
      </a>
    </div>
  );
};

const ResultCardTaxonomy = ({ offer, locale }: { offer: OfferSummary; locale: string }) => {
  const categoryPath = resolveDomainPath(offer.categoryPaths, locale);
  const offerTypeLabels = resolveOfferTypes(offer.offerTypes, locale);
  const brandName = (offer.brandKey ?? '').trim();
  const match = offer.match ? { ...offer.match, distanceMetres: offer.match.distanceMetres ?? offer.distanceMetres ?? null } : offer.match;

  return (
    <>
      {categoryPath.length > 0 ? (
        <nav
          className="small text-body-secondary browse-result-card__category-path"
          aria-label={translate('mfgBrowse.detail.categoryPath') as string}
          data-testid="category-path"
        >
          {categoryPath.map((label, index) => (
            <React.Fragment key={`${label}-${index}`}>
              {index > 0 ? <span aria-hidden="true">{translate('mfgBrowse.detail.separator') as string}</span> : null}
              <span>{label}</span>
            </React.Fragment>
          ))}
        </nav>
      ) : null}

      {offerTypeLabels.length > 0 ? (
        <div className="d-flex flex-wrap align-items-center gap-1" data-testid="offer-types">
          {offerTypeLabels.map((label, index) => (
            <span
              key={`${label}-${index}`}
              className="badge text-bg-light browse-result-card__offer-type"
              data-testid="offer-type-badge"
              title={translate('mfgBrowse.offer.typeBadge', { type: label }) as string}
            >
              {label}
            </span>
          ))}
        </div>
      ) : null}

      {brandName ? (
        <div className="small browse-result-card__brand" data-testid="offer-brand">
          {translate('mfgBrowse.detail.brand') as string}: <span className="fw-semibold">{brandName}</span>
        </div>
      ) : null}

      <MatchReason match={match} locale={locale} />
    </>
  );
};

export const ResultCard = ({ offer, locale, onOpen }: ResultCardProps) => {
  const [copied, setCopied] = React.useState(false);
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
  const categoryLabel = translateCategory(offer.category);
  const promoCode = (offer.promoCode ?? '').trim();
  const sourceName = (offer.sourceName ?? '').trim();
  const sourceUrl = (offer.sourceUrl ?? '').trim();
  const sourceLabel = sourceName || hostnameOf(sourceUrl);
  const showSource = Boolean(sourceUrl || sourceName);
  const sourceCreditText = showSource ? (translate('mfgBrowse.offer.sourceCredit', { source: sourceLabel }) as string) : null;

  const handleCopyCode = (event: React.MouseEvent<HTMLButtonElement>) => {
    event.stopPropagation();
    event.preventDefault();
    try {
      const writeResult = navigator.clipboard?.writeText(promoCode);
      if (writeResult && typeof writeResult.catch === 'function') {
        writeResult.catch(() => undefined);
      }
    } catch {
      // Ignore clipboard failures; the card still reflects the copied state.
    }
    setCopied(true);
  };

  return (
    <article className="card browse-result-card h-100" data-cy="result-card" onClick={() => onOpen(offer.id)}>
      <div className="card-body d-flex flex-column gap-2">
        <div className="d-flex justify-content-between align-items-start gap-2">
          <div>
            {merchant.text ? <div className="small text-body-secondary browse-result-card__merchant">{merchant.text}</div> : null}
            <h3 className="h5 mb-0 browse-result-card__title" data-cy="offer-title">
              <button
                type="button"
                className="btn btn-link p-0 text-start text-reset browse-result-card__open"
                onClick={event => {
                  event.stopPropagation();
                  onOpen(offer.id);
                }}
              >
                {title.text}
              </button>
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
          <span className="badge text-bg-light browse-result-card__category" data-cy="offer-category">
            {categoryLabel}
          </span>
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

        <ResultCardTaxonomy offer={offer} locale={locale} />

        {promoCode ? (
          <div className="d-flex flex-wrap align-items-center gap-2" data-cy="offer-code-row">
            <span className="small text-body-secondary">{translate('mfgBrowse.offer.codeLabel')}</span>
            <span className="badge text-bg-info browse-result-card__code" data-cy="offer-code">
              {promoCode}
            </span>
            <button
              type="button"
              className="btn btn-sm btn-outline-secondary"
              data-cy="offer-code-copy"
              aria-label={translate('mfgBrowse.offer.copyCodeAria', { code: promoCode }) as string}
              onClick={handleCopyCode}
              onKeyDown={event => event.stopPropagation()}
            >
              {translate('mfgBrowse.offer.copyCode')}
            </button>
            {copied ? (
              <span className="small text-success" data-cy="offer-code-copied">
                {translate('mfgBrowse.offer.copied')}
              </span>
            ) : null}
          </div>
        ) : null}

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

        <AffiliateOutbound offer={offer} />

        {showSource ? (
          <div className="small text-body-secondary browse-result-card__source">
            {sourceUrl ? (
              <a
                href={sourceUrl}
                target="_blank"
                rel="noopener noreferrer"
                data-cy="offer-source-credit"
                onClick={event => event.stopPropagation()}
                onKeyDown={event => event.stopPropagation()}
              >
                {sourceCreditText}
              </a>
            ) : (
              <span data-cy="offer-source-credit" onClick={event => event.stopPropagation()}>
                {sourceCreditText}
              </span>
            )}
          </div>
        ) : null}
      </div>
    </article>
  );
};

export default ResultCard;
