import React, { RefObject, useEffect, useRef, useState } from 'react';
import { translate } from 'react-jhipster';
import { Link, useLocation, useNavigate } from 'react-router';

import { useAppDispatch, useAppSelector } from 'app/config/store';
import { addFavourite } from 'app/modules/favourites/api/favourites-api';
import { createCommitment, ensureAnonymousIdentity } from 'app/modules/plan/api/plan-api';

import type { OfferDetail as OfferDetailModel, SocialProof, TimingAnswerView } from '../api/types';
import { fetchOfferTiming } from '../api/browse-api';
import { cityLabelKeyByNameEn } from '../cities';
import { displayLocalized, formatVerifiedAge, formatWindow, type TranslateFn } from '../display-text';
import { resolveTaxonomyLabel } from '../taxonomy';
import { loadOfferDetail, loadSocialProof, selectDetailNotFound } from '../store/browse-slice';
import TimingBadge from '../../calendar/components/TimingBadge';
import EligibilityRuleLine from './EligibilityRuleLine';
import MatchReason from './MatchReason';

export interface OfferDetailProps {
  offerId: number;
}

const CONDITION_KEYS: Record<string, string> = {
  NEW: 'mfgBrowse.offer.condition.NEW',
  REFURBISHED: 'mfgBrowse.offer.condition.REFURBISHED',
  USED: 'mfgBrowse.offer.condition.USED',
  SERVICE: 'mfgBrowse.offer.condition.SERVICE',
};

const TIMING_ANSWERS: ReadonlySet<string> = new Set(['BUY_NOW', 'WAIT_UNTIL', 'UNKNOWN']);
const TIMING_CONFIDENCES: ReadonlySet<string> = new Set(['HIGH', 'MEDIUM', 'LOW']);

const isTimingAnswerView = (value: unknown): value is TimingAnswerView => {
  if (!value || typeof value !== 'object') {
    return false;
  }
  const candidate = value as Record<string, unknown>;
  return (
    typeof candidate.answer === 'string' &&
    TIMING_ANSWERS.has(candidate.answer) &&
    typeof candidate.confidence === 'string' &&
    TIMING_CONFIDENCES.has(candidate.confidence)
  );
};

const clean = (value?: string | null): string => (typeof value === 'string' ? value.trim() : '');

const t: TranslateFn = (key, params) => translate(key, params) as string;

const formatAmount = (amount: number, currency?: string | null): string =>
  currency ? t('mfgBrowse.offer.priceValue', { amount, currency }) : `${amount}`;

const BENEFIT_TYPES: ReadonlySet<string> = new Set([
  'PERCENT',
  'FIXED_AMOUNT',
  'BOGO',
  'FREE_ITEM',
  'FREE_DELIVERY',
  'CASHBACK',
  'POINTS',
  'BUNDLE',
  'UPGRADE',
  'TRIAL',
  'PROMO_PRICE',
  'OTHER',
]);

const formatBenefitValue = (benefitType: string, value: number, currency?: string | null): string => {
  if (benefitType === 'PERCENT') {
    return `${value}%`;
  }
  if (benefitType === 'FIXED_AMOUNT') {
    return formatAmount(value, currency);
  }
  return `${value}`;
};

const BenefitLine = ({ offer }: { offer: OfferDetailModel }) => {
  const rawType = clean(offer.benefitType);
  const benefitValue = offer.benefitValue;
  const hasValue = benefitValue != null && Number.isFinite(benefitValue);
  if (!rawType && !hasValue) {
    return null;
  }
  const typeLabel = rawType ? (BENEFIT_TYPES.has(rawType) ? t(`mfgBrowse.benefit.${rawType}`) : rawType) : '';
  const valueText = hasValue && benefitValue != null ? formatBenefitValue(rawType, benefitValue, offer.currency) : '';
  const summary = [typeLabel, valueText].filter(Boolean).join(' ');
  if (!summary) {
    return null;
  }
  return (
    <div className="browse-offer-detail__benefit mb-3" data-cy="detail-benefit">
      {t('mfgBrowse.detail.benefit', { benefit: summary })}
    </div>
  );
};

const PromoCodeSection = ({ code }: { code: string }) => {
  const [copied, setCopied] = useState(false);

  const handleCopy = async (event: React.MouseEvent<HTMLButtonElement>) => {
    event.preventDefault();
    event.stopPropagation();
    const clipboard = typeof navigator !== 'undefined' ? navigator.clipboard : undefined;
    if (!clipboard || typeof clipboard.writeText !== 'function') {
      return;
    }
    try {
      await clipboard.writeText(code);
      setCopied(true);
    } catch {
      // Clipboard access can be denied by the browser; leave the copied indicator off.
    }
  };

  return (
    <section className="browse-offer-detail__promo-code mb-4" data-cy="detail-promo-code">
      <div className="d-flex flex-wrap align-items-center gap-2">
        <span className="fw-semibold">{translate('mfgBrowse.detail.promoCode')}</span>
        <code data-cy="detail-promo-code-value">{code}</code>
        <button
          type="button"
          className="btn btn-sm btn-outline-secondary"
          data-cy="detail-promo-code-copy"
          aria-label={t('mfgBrowse.detail.copyCodeAria', { code })}
          onClick={handleCopy}
        >
          {translate('mfgBrowse.detail.copyCode')}
        </button>
        {copied ? (
          <span className="badge text-bg-success" data-cy="detail-promo-code-copied">
            {translate('mfgBrowse.detail.copied')}
          </span>
        ) : null}
      </div>
    </section>
  );
};

const RegionLine = ({ offer }: { offer: OfferDetailModel }) => {
  const parts = [clean(offer.countryCode), clean(offer.cityKey), clean(offer.marketScope)].filter(Boolean);
  if (parts.length === 0) {
    return null;
  }
  return (
    <div className="small text-body-secondary browse-offer-detail__region mb-3" data-cy="detail-region">
      {t('mfgBrowse.detail.region', { region: parts.join(translate('mfgBrowse.detail.separator') as string) })}
    </div>
  );
};

const EnglishOnlyBadge = () => (
  <span className="badge text-bg-warning" data-cy="english-only-badge">
    {translate('mfgBrowse.englishOnly')}
  </span>
);

interface SectionProps {
  offer: OfferDetailModel;
  locale: string;
}

const OfferHeader = ({ offer, locale, headingRef }: SectionProps & { headingRef: RefObject<HTMLHeadingElement | null> }) => {
  const title = displayLocalized(offer.titleEn, offer.titleAr, locale);
  const titleText = title.text || clean(offer.offerKey) || `#${offer.id}`;
  const merchant = displayLocalized(offer.merchantNameEn, offer.merchantNameAr, locale);
  const summary = displayLocalized(offer.summaryEn, offer.summaryAr, locale);
  const condition = clean(offer.condition);
  const conditionKey = CONDITION_KEYS[condition];

  return (
    <header className="browse-offer-detail__header mb-4">
      <div className="d-flex flex-wrap align-items-center gap-2">
        <h1 className="mb-0" data-cy="offer-title" tabIndex={-1} ref={headingRef}>
          {titleText}
        </h1>
        {title.englishOnlyBadge ? <EnglishOnlyBadge /> : null}
      </div>

      {merchant.text ? (
        <div className="d-flex flex-wrap align-items-center gap-2 mt-2">
          <span className="text-body-secondary browse-offer-detail__merchant" data-cy="offer-merchant">
            {merchant.text}
          </span>
          {merchant.englishOnlyBadge ? <EnglishOnlyBadge /> : null}
        </div>
      ) : null}

      {summary.text ? (
        <div className="d-flex flex-wrap align-items-center gap-2 mt-2">
          <p className="mb-0 browse-offer-detail__summary" data-cy="offer-summary">
            {summary.text}
          </p>
          {summary.englishOnlyBadge ? <EnglishOnlyBadge /> : null}
        </div>
      ) : null}

      <div className="d-flex flex-wrap align-items-center gap-2 mt-3">
        {offer.price != null ? (
          <span className="fw-semibold browse-offer-detail__price" data-cy="offer-price">
            {t('mfgBrowse.offer.price', { price: formatAmount(offer.price, offer.currency) })}
          </span>
        ) : null}
        {offer.originalPrice != null ? (
          <span className="small text-body-secondary text-decoration-line-through" data-cy="offer-original-price">
            {t('mfgBrowse.offer.was', { price: formatAmount(offer.originalPrice, offer.currency) })}
          </span>
        ) : null}
        {condition ? (
          <span className="badge text-bg-secondary" data-cy="offer-condition">
            {conditionKey ? translate(conditionKey) : condition}
          </span>
        ) : null}
      </div>
    </header>
  );
};

const BranchSection = ({ offer, locale }: SectionProps) => {
  const address = displayLocalized(offer.branchAddressEn, offer.branchAddressAr, locale);
  const hasCoords =
    typeof offer.branchLatitude === 'number' &&
    Number.isFinite(offer.branchLatitude) &&
    typeof offer.branchLongitude === 'number' &&
    Number.isFinite(offer.branchLongitude);
  const mapHref = hasCoords
    ? `https://www.openstreetmap.org/?mlat=${offer.branchLatitude}&mlon=${offer.branchLongitude}#map=16/${offer.branchLatitude}/${offer.branchLongitude}`
    : null;
  const cityLabelKey = cityLabelKeyByNameEn(offer.branchCity);
  const cityText = cityLabelKey ? t(cityLabelKey) : clean(offer.branchCity);
  const hasBranch = offer.branchId != null || Boolean(address.text) || Boolean(cityText) || Boolean(clean(offer.branchHours)) || hasCoords;

  if (!hasBranch) {
    return null;
  }

  return (
    <section className="browse-offer-detail__branch mb-4" data-cy="branch-info">
      <h2 className="h5">{translate('mfgBrowse.detail.address')}</h2>
      {address.text ? (
        <div className="d-flex flex-wrap align-items-center gap-2">
          <span data-cy="branch-address">{address.text}</span>
          {address.englishOnlyBadge ? <EnglishOnlyBadge /> : null}
        </div>
      ) : null}
      {cityText ? (
        <div className="small text-body-secondary" data-cy="branch-city">
          {cityText}
        </div>
      ) : null}
      {clean(offer.branchHours) ? (
        <div className="mt-2">
          <span className="fw-semibold">{translate('mfgBrowse.detail.hours')}</span> <span data-cy="branch-hours">{offer.branchHours}</span>
        </div>
      ) : null}
      {mapHref ? (
        <div className="mt-2">
          <a href={mapHref} target="_blank" rel="noopener noreferrer" data-cy="offer-map-link">
            {translate('mfgBrowse.detail.map')}
          </a>
        </div>
      ) : null}
    </section>
  );
};

const ContactSection = ({ offer }: { offer: OfferDetailModel }) => {
  const website = clean(offer.merchantWebsite);
  const phone = clean(offer.merchantPhone);
  const appUrl = clean(offer.merchantAppUrl);
  const deepLink = clean(offer.deepLink);

  if (!website && !phone && !appUrl && !deepLink) {
    return null;
  }

  return (
    <section className="browse-offer-detail__contact mb-4" data-cy="offer-contact">
      <dl className="row mb-0">
        {website ? (
          <>
            <dt className="col-sm-3">{translate('mfgBrowse.detail.website')}</dt>
            <dd className="col-sm-9">
              <a href={website} target="_blank" rel="noopener noreferrer" data-cy="offer-website-link">
                {website}
              </a>
            </dd>
          </>
        ) : null}
        {phone ? (
          <>
            <dt className="col-sm-3">{translate('mfgBrowse.detail.phone')}</dt>
            <dd className="col-sm-9">
              <a href={`tel:${phone}`} data-cy="offer-phone-link">
                {phone}
              </a>
            </dd>
          </>
        ) : null}
        {appUrl ? (
          <>
            <dt className="col-sm-3">{translate('mfgBrowse.detail.app')}</dt>
            <dd className="col-sm-9">
              <a href={appUrl} target="_blank" rel="noopener noreferrer" data-cy="offer-app-link">
                {appUrl}
              </a>
            </dd>
          </>
        ) : null}
        {deepLink ? (
          <>
            <dt className="col-sm-3">{translate('mfgBrowse.detail.deepLink')}</dt>
            <dd className="col-sm-9">
              <a href={deepLink} target="_blank" rel="noopener noreferrer" data-cy="offer-deep-link">
                {deepLink}
              </a>
            </dd>
          </>
        ) : null}
      </dl>
    </section>
  );
};

const TaxonomySummary = ({ offer, locale }: SectionProps) => {
  const rawPath =
    Array.isArray(offer.categoryPaths) && offer.categoryPaths.length > 0 && Array.isArray(offer.categoryPaths[0])
      ? offer.categoryPaths[0]
      : [];
  const categoryPath = rawPath.filter(code => typeof code === 'string' && code.trim().length > 0);
  const offerTypes = (Array.isArray(offer.offerTypes) ? offer.offerTypes : []).filter(
    code => typeof code === 'string' && code.trim().length > 0,
  );
  const brand = clean(offer.brandKey);
  const match = offer.match ? { ...offer.match, distanceMetres: offer.match.distanceMetres ?? offer.distanceMetres ?? null } : offer.match;
  const hasMatch = Boolean(match && match.method !== 'NONE');

  if (categoryPath.length === 0 && offerTypes.length === 0 && !brand && !hasMatch) {
    return null;
  }

  return (
    <section className="browse-offer-detail__taxonomy d-flex flex-column gap-2 mb-3" data-testid="offer-taxonomy">
      {categoryPath.length > 0 ? (
        <nav className="small" aria-label={translate('mfgBrowse.detail.categoryPath') as string} data-testid="category-path">
          <span className="text-body-secondary">{translate('mfgBrowse.detail.categoryPath') as string}: </span>
          {categoryPath.map((code, index) => (
            <React.Fragment key={`${code}-${index}`}>
              {index > 0 ? <span aria-hidden="true">{translate('mfgBrowse.detail.separator') as string}</span> : null}
              <span>{resolveTaxonomyLabel({ code, dimension: 'DOMAIN' }, locale)}</span>
            </React.Fragment>
          ))}
        </nav>
      ) : null}

      {offerTypes.length > 0 ? (
        <div className="d-flex flex-wrap align-items-center gap-1" data-testid="offer-types">
          {offerTypes.map((code, index) => {
            const label = resolveTaxonomyLabel({ code, dimension: 'OFFER_TYPE' }, locale);
            return (
              <span
                key={`${code}-${index}`}
                className="badge text-bg-light"
                data-testid="offer-type-badge"
                title={translate('mfgBrowse.offer.typeBadge', { type: label }) as string}
              >
                {label}
              </span>
            );
          })}
        </div>
      ) : null}

      {brand ? (
        <div className="small" data-testid="offer-brand">
          {translate('mfgBrowse.detail.brand') as string}: <span className="fw-semibold">{brand}</span>
        </div>
      ) : null}

      <MatchReason match={match} locale={locale} />
    </section>
  );
};

const OfferDetailContent = ({
  offer,
  locale,
  headingRef,
  socialProof,
}: SectionProps & { headingRef: RefObject<HTMLHeadingElement | null>; socialProof?: SocialProof | null }) => {
  const eligibility = Array.isArray(offer.eligibility) ? offer.eligibility : [];
  const windows = Array.isArray(offer.windows) ? offer.windows : [];
  const flyerUrl = clean(offer.flyerUrl);
  const sourceUrl = clean(offer.sourceUrl);
  const sourceName = clean(offer.sourceName);
  const sourceLicense = clean(offer.sourceLicense);
  const sourceAttributionUrl = clean(offer.sourceAttributionUrl);
  const promoCode = clean(offer.promoCode);
  const [now] = useState(() => new Date());
  const navigate = useNavigate();
  const location = useLocation();
  const isAuthenticated = useAppSelector(state => state.authentication?.isAuthenticated);
  const [planning, setPlanning] = useState(false);
  const [planError, setPlanError] = useState(false);
  const [favouriteSaving, setFavouriteSaving] = useState(false);
  const [favouriteSaved, setFavouriteSaved] = useState(false);
  const [favouriteError, setFavouriteError] = useState(false);

  const handleFavourite = async () => {
    setFavouriteSaving(true);
    setFavouriteError(false);
    try {
      await addFavourite(offer.id);
      setFavouriteSaved(true);
    } catch {
      setFavouriteError(true);
    } finally {
      setFavouriteSaving(false);
    }
  };

  const handlePlan = async () => {
    setPlanning(true);
    setPlanError(false);
    try {
      if (!isAuthenticated) {
        await ensureAnonymousIdentity();
      }
      await createCommitment({ kind: 'PLAN', offerId: offer.id, plannedAmount: offer.price ?? null });
      navigate(/^\/mfg(?:\/|$)/.test(location.pathname) ? '/mfg/plan' : '/plan');
    } catch {
      setPlanError(true);
      setPlanning(false);
    }
  };

  return (
    <>
      <OfferHeader offer={offer} locale={locale} headingRef={headingRef} />

      <TaxonomySummary offer={offer} locale={locale} />

      <BenefitLine offer={offer} />

      {socialProof?.visible ? (
        <div className="browse-offer-detail__social-proof d-flex flex-wrap align-items-center gap-2 mb-3">
          <span className="badge text-bg-success" data-cy="offer-social-proof">
            {translate('mfgBrowse.detail.socialProof', { count: socialProof.distinctSavers })}
          </span>
          {socialProof.demoData ? (
            <span className="badge text-bg-info" data-cy="offer-demo-badge">
              {translate('mfgBrowse.detail.demoBadge')}
            </span>
          ) : null}
        </div>
      ) : null}

      {flyerUrl || offer.flyerPages != null ? (
        <section className="browse-offer-detail__flyer mb-3" data-cy="offer-flyer">
          <div className="d-flex flex-wrap align-items-center gap-2">
            {flyerUrl ? (
              <a href={flyerUrl} target="_blank" rel="noopener noreferrer" data-cy="offer-flyer-link">
                {translate('mfgBrowse.detail.flyer')}
              </a>
            ) : null}
            {offer.flyerPages != null ? (
              <span className="small text-body-secondary" data-cy="offer-flyer-pages">
                {t('mfgBrowse.detail.pagesCount', { pages: offer.flyerPages })}
              </span>
            ) : null}
          </div>
        </section>
      ) : null}

      {promoCode ? <PromoCodeSection code={promoCode} /> : null}

      <section className="browse-offer-detail__source mb-4" data-cy="offer-source">
        <div className="d-flex flex-wrap align-items-center gap-3">
          {sourceUrl ? (
            <a href={sourceUrl} target="_blank" rel="noopener noreferrer" data-cy="offer-source-link">
              {translate('mfgBrowse.detail.source')}
            </a>
          ) : null}
          {sourceName ? <span data-cy="detail-source-name">{t('mfgBrowse.detail.sourceName', { name: sourceName })}</span> : null}
          {sourceLicense ? (
            <span className="small text-body-secondary" data-cy="detail-source-license">
              {t('mfgBrowse.detail.license', { license: sourceLicense })}
            </span>
          ) : null}
          {sourceAttributionUrl ? (
            <a href={sourceAttributionUrl} target="_blank" rel="noopener noreferrer" data-cy="detail-source-attribution">
              {translate('mfgBrowse.detail.attribution')}
            </a>
          ) : null}
          <span className="small text-body-secondary" data-cy="offer-verified">
            {formatVerifiedAge(offer.lastVerifiedAt, now, t)}
          </span>
        </div>
      </section>

      <RegionLine offer={offer} />

      <BranchSection offer={offer} locale={locale} />
      <ContactSection offer={offer} />

      {eligibility.length > 0 ? (
        <section className="browse-offer-detail__eligibility mb-4" data-cy="offer-eligibility">
          <h2 className="h5">{translate('mfgBrowse.detail.eligibility')}</h2>
          <ul className="list-unstyled mb-0">
            {eligibility.map(rule => (
              <EligibilityRuleLine key={rule.id} rule={rule} locale={locale} />
            ))}
          </ul>
        </section>
      ) : null}

      {windows.length > 0 ? (
        <section className="browse-offer-detail__windows mb-4" data-cy="offer-windows-section">
          <h2 className="h5">{translate('mfgBrowse.detail.windows')}</h2>
          <ul className="list-unstyled mb-0" data-cy="offer-windows">
            {windows.map(win => (
              <li key={win.id} data-cy="offer-window">
                {formatWindow(win, t)}
              </li>
            ))}
          </ul>
        </section>
      ) : null}

      <section className="browse-offer-detail__favourite mb-4" data-cy="offer-favourite-section">
        {isAuthenticated ? (
          <>
            <button
              type="button"
              className="btn btn-outline-primary"
              data-cy="offer-favourite-button"
              disabled={favouriteSaving || favouriteSaved}
              onClick={handleFavourite}
            >
              {favouriteSaved
                ? translate('mfgFavourites.offer.saved')
                : favouriteSaving
                  ? translate('mfgFavourites.offer.saving')
                  : translate('mfgFavourites.offer.addButton')}
            </button>
            {favouriteError ? (
              <div className="alert alert-danger mt-3" role="alert" aria-live="assertive" data-cy="favourite-error">
                {translate('mfgFavourites.offer.saveError')}
              </div>
            ) : null}
          </>
        ) : (
          <p className="small text-body-secondary mb-0" data-cy="offer-favourite-sign-in">
            {translate('mfgFavourites.offer.signInHint')}{' '}
            <Link to={/^\/mfg(?:\/|$)/.test(location.pathname) ? '/mfg/favourites' : '/favourites'} data-cy="offer-favourite-sign-in-link">
              {translate('mfgFavourites.offer.signInLink')}
            </Link>
          </p>
        )}
      </section>

      <section className="browse-offer-detail__plan mb-4" data-cy="offer-plan-section">
        <button type="button" className="btn btn-primary" data-cy="offer-plan-button" disabled={planning} onClick={handlePlan}>
          {planning ? translate('mfgPlan.offer.planning') : translate('mfgPlan.offer.planButton')}
        </button>
        {planError ? (
          <div className="alert alert-danger mt-3" role="alert" aria-live="assertive" data-cy="plan-error">
            {translate('mfgPlan.offer.planError')}
          </div>
        ) : null}
      </section>
    </>
  );
};

export const OfferDetail = ({ offerId }: OfferDetailProps) => {
  const dispatch = useAppDispatch();
  const detail = useAppSelector(state => state.browse.detail);
  const loading = useAppSelector(state => state.browse.loading);
  const error = useAppSelector(state => state.browse.error);
  const detailNotFound = useAppSelector(selectDetailNotFound);
  const socialProof = useAppSelector(state => state.browse.socialProof);
  const coords = useAppSelector(state => state.browse.coords);
  const radiusMetres = useAppSelector(state => state.browse.radiusMetres);
  const locale = useAppSelector(state => state.locale?.currentLocale || 'en');
  const coordsLat = coords?.lat;
  const coordsLon = coords?.lon;
  const headingRef = useRef<HTMLHeadingElement>(null);
  const [timing, setTiming] = useState<TimingAnswerView | null>(null);

  const validOfferId = Number.isFinite(offerId) && offerId > 0;

  useEffect(() => {
    if (Number.isFinite(offerId) && offerId > 0) {
      const context =
        typeof coordsLat === 'number' && Number.isFinite(coordsLat) && typeof coordsLon === 'number' && Number.isFinite(coordsLon)
          ? { lat: coordsLat, lon: coordsLon, radius: radiusMetres }
          : undefined;
      dispatch(loadOfferDetail({ id: offerId, context }));
      dispatch(loadSocialProof(offerId));
    }
  }, [dispatch, offerId, coordsLat, coordsLon, radiusMetres]);

  useEffect(() => {
    if (!validOfferId) {
      setTiming(null);
      return undefined;
    }
    let active = true;
    setTiming(null);
    fetchOfferTiming(offerId)
      .then(result => {
        if (active && isTimingAnswerView(result)) {
          setTiming(result);
        }
      })
      .catch(() => {
        // Timing is supplementary: a missing or failed timing answer never blocks the offer detail.
      });
    return () => {
      active = false;
    };
  }, [offerId, validOfferId]);

  const loadedDetail = detail;
  useEffect(() => {
    if (loadedDetail && headingRef.current) {
      headingRef.current.focus();
    }
  }, [loadedDetail]);

  const notFound = !validOfferId || detailNotFound;
  const showLoading = validOfferId && (loading || (!detail && !error));
  const showNotFound = !showLoading && notFound;
  const showError = !showLoading && !notFound && Boolean(error);
  const showDetail = validOfferId && !loading && !error && Boolean(detail);

  return (
    <section className="browse-offer-detail" data-cy="offer-detail">
      <div className="mb-3">
        <Link to=".." className="browse-offer-detail__back" data-cy="offer-back-link">
          {translate('mfgBrowse.detail.back')}
        </Link>
      </div>

      {showLoading ? (
        <div className="text-body-secondary" role="status" aria-live="polite" data-cy="offer-loading">
          {translate('mfgBrowse.detail.loading')}
        </div>
      ) : null}

      {showNotFound ? (
        <div className="browse-offer-detail__not-found" role="status" aria-live="polite" data-cy="offer-not-found">
          {translate('mfgBrowse.detail.notFound')}
        </div>
      ) : null}

      {showError ? (
        <div className="alert alert-danger" role="alert" aria-live="assertive" data-cy="offer-error">
          {translate('mfgBrowse.detail.loadError')}
        </div>
      ) : null}

      {showDetail && detail ? (
        <>
          <OfferDetailContent offer={detail} locale={locale} headingRef={headingRef} socialProof={socialProof} />
          {timing && timing.offerId === offerId ? (
            <div className="browse-offer-detail__timing mb-4" data-cy="offer-timing">
              <TimingBadge timing={timing} />
            </div>
          ) : null}
        </>
      ) : null}
    </section>
  );
};

export default OfferDetail;
