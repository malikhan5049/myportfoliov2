import React, { useEffect, useState } from 'react';
import { useSelector } from 'react-redux';
import { Link } from 'react-router';
import { Translate, translate } from 'react-jhipster';

import { useAppDispatch, useAppSelector } from 'app/config/store';

import type {
  CardMatchKind,
  CardSuggestionView,
  FavouriteView,
  GoodTimeReason,
  GoodTimeVerdict,
  OfferCardView,
  OfferInterestView,
  SuggestionView,
} from '../api/favourites-api';
import {
  loadFavourites,
  removeFavouriteForOffer,
  removeInterestForOffer,
  saveInterest,
  selectFavouritesState,
  type FavouritesState,
} from '../store/favourites-slice';

const VERDICT_KEYS: ReadonlySet<GoodTimeVerdict> = new Set(['GOOD_NOW', 'WAIT', 'UNKNOWN']);

const REASON_KEYS: ReadonlySet<GoodTimeReason> = new Set([
  'TIMING_BUY_NOW',
  'OFFER_EXPIRING_SOON',
  'DISCOUNT_THRESHOLD',
  'TIMING_WAIT',
  'OFFER_UNAVAILABLE',
  'NO_SIGNAL',
]);

const MATCH_KIND_KEYS: ReadonlySet<CardMatchKind> = new Set(['EXACT_CARD', 'NETWORK_MATCH', 'TYPE_MATCH', 'ISSUER_MATCH']);

const clean = (value?: string | null): string => (typeof value === 'string' ? value.trim() : '');

const localizedOfferText = (en: string | null | undefined, ar: string | null | undefined, locale: string): string => {
  const english = clean(en);
  const arabic = clean(ar);
  return locale.startsWith('ar') ? arabic || english : english || arabic;
};

const offerTitle = (offer: OfferCardView, locale: string): string => {
  const localized = localizedOfferText(offer.titleEn, offer.titleAr, locale);
  if (localized) {
    return localized;
  }
  return translate('mfgFavourites.item.untitled', { id: offer.id }) as string;
};

const offerPrice = (offer: OfferCardView): string => {
  const parts: string[] = [];
  if (offer.price != null) {
    parts.push(String(offer.price));
  }
  if (offer.currency) {
    parts.push(offer.currency);
  }
  return parts.join(' ');
};

const reasonText = (reason: string): string =>
  REASON_KEYS.has(reason as GoodTimeReason) ? (translate(`mfgFavourites.suggestion.reason.${reason}`) as string) : reason;

const verdictText = (verdict: GoodTimeVerdict, waitUntil: string | null): string => {
  if (verdict === 'WAIT' && waitUntil) {
    return translate('mfgFavourites.suggestion.waitUntil', { date: waitUntil }) as string;
  }
  return VERDICT_KEYS.has(verdict)
    ? (translate(`mfgFavourites.suggestion.verdict.${verdict}`) as string)
    : (translate('mfgFavourites.suggestion.verdict.UNKNOWN') as string);
};

const matchKindText = (kind: CardMatchKind): string =>
  MATCH_KIND_KEYS.has(kind) ? (translate(`mfgFavourites.suggestion.matchKind.${kind}`) as string) : kind;

const BestCard = ({ card }: { card: CardSuggestionView }) => (
  <div className="favourites-card__best-card" data-cy="best-card">
    <span className="badge text-bg-primary" data-cy="best-card-heading">
      {translate('mfgFavourites.suggestion.bestCard')}
    </span>
    <div className="favourites-card__best-name" data-cy="best-card-name">
      {card.name}
    </div>
    <div className="small text-body-secondary" data-cy="best-card-issuer">
      {translate('mfgFavourites.suggestion.cardIssuer', { issuer: card.issuer })}
    </div>
    {card.network ? (
      <div className="small" data-cy="best-card-network">
        {translate('mfgFavourites.suggestion.cardNetwork', { network: card.network })}
      </div>
    ) : null}
    {card.tier ? (
      <div className="small" data-cy="best-card-tier">
        {translate('mfgFavourites.suggestion.cardTier', { tier: card.tier })}
      </div>
    ) : null}
    {card.type ? (
      <div className="small" data-cy="best-card-type">
        {translate('mfgFavourites.suggestion.cardType', { type: card.type })}
      </div>
    ) : null}
    <div className="small" data-cy="best-card-match-kind">
      {translate('mfgFavourites.suggestion.matchKindLabel', { kind: matchKindText(card.matchKind) })}
    </div>
  </div>
);

const SuggestionPanel = ({ suggestion }: { suggestion: SuggestionView }) => {
  const { bestTime, bestCard } = suggestion;
  return (
    <div className="favourites-card__suggestion" data-cy="suggestion-panel">
      <div className="favourites-card__suggestion-row">
        {bestTime.goodTimeNow ? (
          <span className="badge text-bg-success" data-cy="good-time-badge">
            {translate('mfgFavourites.suggestion.goodTimeNow')}
          </span>
        ) : (
          <span className="badge text-bg-secondary" data-cy="timing-verdict">
            {verdictText(bestTime.verdict, bestTime.waitUntil)}
          </span>
        )}
        <span className="small text-body-secondary" data-cy="timing-reason">
          {reasonText(bestTime.reason)}
        </span>
      </div>
      {bestCard ? <BestCard card={bestCard} /> : null}
    </div>
  );
};

const InterestForm = ({ offerId, saving }: { offerId: number; saving: boolean }) => {
  const dispatch = useAppDispatch();
  const [targetPrice, setTargetPrice] = useState('');
  const [targetDate, setTargetDate] = useState('');
  const [saved, setSaved] = useState(false);
  const priceId = `favourite-interest-price-${offerId}`;
  const dateId = `favourite-interest-date-${offerId}`;

  const handleSubmit = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setSaved(false);
    const trimmedPrice = targetPrice.trim();
    const parsedPrice = trimmedPrice === '' ? null : Number(trimmedPrice);
    const price = parsedPrice !== null && Number.isFinite(parsedPrice) ? parsedPrice : null;
    const date = targetDate.trim() === '' ? null : targetDate.trim();
    try {
      await dispatch(saveInterest({ offerId, targetPrice: price, targetDate: date })).unwrap();
      setSaved(true);
    } catch {
      setSaved(false);
    }
  };

  return (
    <form className="favourites-interest-form" data-cy={`interest-form-${offerId}`} onSubmit={handleSubmit}>
      <div className="favourites-interest-form__field">
        <label htmlFor={priceId} className="form-label small mb-1">
          {translate('mfgFavourites.interests.targetPrice')}
        </label>
        <input
          id={priceId}
          type="number"
          min="0"
          step="0.01"
          className="form-control form-control-sm"
          data-cy={`interest-target-price-${offerId}`}
          placeholder={translate('mfgFavourites.interests.targetPricePlaceholder') as string}
          value={targetPrice}
          onChange={event => setTargetPrice(event.target.value)}
        />
      </div>
      <div className="favourites-interest-form__field">
        <label htmlFor={dateId} className="form-label small mb-1">
          {translate('mfgFavourites.interests.targetDate')}
        </label>
        <input
          id={dateId}
          type="date"
          className="form-control form-control-sm"
          data-cy={`interest-target-date-${offerId}`}
          value={targetDate}
          onChange={event => setTargetDate(event.target.value)}
        />
      </div>
      <div className="favourites-interest-form__actions">
        <button type="submit" className="btn btn-sm btn-outline-primary" data-cy={`interest-submit-${offerId}`} disabled={saving}>
          {saving ? translate('mfgFavourites.interests.saving') : translate('mfgFavourites.interests.submit')}
        </button>
        {saved ? (
          <span role="status" className="small text-success" data-cy={`interest-saved-${offerId}`}>
            {translate('mfgFavourites.interests.saved')}
          </span>
        ) : null}
      </div>
    </form>
  );
};

const FavouriteItem = ({
  favourite,
  locale,
  savingOfferId,
  onRemove,
}: {
  favourite: FavouriteView;
  locale: string;
  savingOfferId: number | null;
  onRemove: (offerId: number) => void;
}) => {
  const { offer, suggestion, offerId } = favourite;
  const merchant = localizedOfferText(offer.merchantNameEn, offer.merchantNameAr, locale);
  const price = offerPrice(offer);
  const saving = savingOfferId === offerId;
  return (
    <li className="favourites-card" data-cy={`favourite-${offerId}`}>
      <div className="favourites-card__header">
        <h3 className="favourites-card__title" data-cy={`favourite-title-${offerId}`}>
          {offerTitle(offer, locale)}
        </h3>
        {merchant ? (
          <span className="small text-body-secondary" data-cy={`favourite-merchant-${offerId}`}>
            {merchant}
          </span>
        ) : null}
      </div>
      {price ? (
        <div className="small" data-cy={`favourite-price-${offerId}`}>
          {translate('mfgFavourites.item.price', { price })}
        </div>
      ) : null}
      {offer.deepLink ? (
        <div className="small">
          <a href={offer.deepLink} target="_blank" rel="noopener noreferrer" data-cy={`favourite-deep-link-${offerId}`}>
            {translate('mfgFavourites.item.openOffer')}
          </a>
        </div>
      ) : null}
      <SuggestionPanel suggestion={suggestion} />
      <InterestForm offerId={offerId} saving={saving} />
      <div className="favourites-card__actions">
        <button
          type="button"
          className="btn btn-sm btn-outline-danger"
          data-cy={`favourite-remove-${offerId}`}
          disabled={saving}
          onClick={() => onRemove(offerId)}
        >
          {saving ? translate('mfgFavourites.item.removing') : translate('mfgFavourites.item.remove')}
        </button>
      </div>
    </li>
  );
};

const InterestItem = ({
  interest,
  locale,
  savingOfferId,
  onRemove,
}: {
  interest: OfferInterestView;
  locale: string;
  savingOfferId: number | null;
  onRemove: (offerId: number) => void;
}) => {
  const { offer, suggestion, offerId, targetPrice, targetDate } = interest;
  const saving = savingOfferId === offerId;
  return (
    <li className="favourites-card" data-cy={`interest-${offerId}`}>
      <div className="favourites-card__header">
        <h3 className="favourites-card__title" data-cy={`interest-title-${offerId}`}>
          {offerTitle(offer, locale)}
        </h3>
      </div>
      {targetPrice != null ? (
        <div className="small" data-cy={`interest-target-price-value-${offerId}`}>
          {translate('mfgFavourites.interests.targetPriceValue', { price: targetPrice })}
        </div>
      ) : null}
      {targetDate ? (
        <div className="small" data-cy={`interest-target-date-value-${offerId}`}>
          {translate('mfgFavourites.interests.targetDateValue', { date: targetDate })}
        </div>
      ) : null}
      <SuggestionPanel suggestion={suggestion} />
      <div className="favourites-card__actions">
        <button
          type="button"
          className="btn btn-sm btn-outline-danger"
          data-cy={`interest-remove-${offerId}`}
          disabled={saving}
          onClick={() => onRemove(offerId)}
        >
          {translate('mfgFavourites.interests.remove')}
        </button>
      </div>
    </li>
  );
};

export const FavouritesPage = () => {
  const dispatch = useAppDispatch();
  const favourites = useSelector<{ favourites: FavouritesState }, FavouritesState>(selectFavouritesState);
  const isAuthenticated = Boolean(useAppSelector(state => state.authentication?.isAuthenticated));
  const locale = useAppSelector(state => state.locale?.currentLocale || 'en');

  useEffect(() => {
    if (isAuthenticated) {
      dispatch(loadFavourites());
    }
  }, [dispatch, isAuthenticated]);

  return (
    <div className="favourites-page" data-testid="favourites-page">
      <header className="favourites-page__header">
        <h1 className="favourites-page__title">
          <Translate contentKey="mfgFavourites.title" />
        </h1>
        <p className="favourites-page__subtitle">
          <Translate contentKey="mfgFavourites.subtitle" />
        </p>
      </header>

      {!isAuthenticated && (
        <div className="favourites-callout" data-cy="favourites-sign-in">
          <p className="favourites-callout__text">
            <Translate contentKey="mfgFavourites.signIn.prompt" />
          </p>
          <Link to="/sign-in" className="btn btn-sm btn-primary" data-cy="favourites-sign-in-link">
            {translate('mfgFavourites.signIn.button')}
          </Link>
        </div>
      )}

      {isAuthenticated && favourites.loading && (
        <div className="favourites-page__state" data-cy="favourites-loading" role="status">
          <span className="spinner-border spinner-border-sm" aria-hidden="true" />
          <span>
            <Translate contentKey="mfgFavourites.loading" />
          </span>
        </div>
      )}

      {isAuthenticated && favourites.error && (
        <div className="alert alert-danger favourites-alert" role="alert" data-cy="favourites-error">
          <span>{translate('mfgFavourites.error')}</span>
          <button
            type="button"
            className="btn btn-sm btn-outline-danger"
            data-cy="favourites-retry"
            onClick={() => dispatch(loadFavourites())}
          >
            {translate('mfgFavourites.retry')}
          </button>
        </div>
      )}

      {isAuthenticated && (
        <>
          <section className="favourites-section" data-cy="favourites-list-section">
            <h2 className="favourites-section__title">
              <Translate contentKey="mfgFavourites.favourites.title" />
            </h2>
            {favourites.favourites.length === 0 ? (
              <p className="favourites-empty" data-cy="favourites-empty">
                <Translate contentKey="mfgFavourites.favourites.empty" />
              </p>
            ) : (
              <ul className="favourites-list" data-cy="favourites-list">
                {favourites.favourites.map(favourite => (
                  <FavouriteItem
                    key={favourite.id}
                    favourite={favourite}
                    locale={locale}
                    savingOfferId={favourites.savingOfferId}
                    onRemove={offerId => dispatch(removeFavouriteForOffer(offerId))}
                  />
                ))}
              </ul>
            )}
          </section>

          <section className="favourites-section" data-cy="interests-list-section">
            <h2 className="favourites-section__title">
              <Translate contentKey="mfgFavourites.interests.title" />
            </h2>
            {favourites.interests.length === 0 ? (
              <p className="favourites-empty" data-cy="interests-empty">
                <Translate contentKey="mfgFavourites.interests.empty" />
              </p>
            ) : (
              <ul className="favourites-list" data-cy="interests-list">
                {favourites.interests.map(interest => (
                  <InterestItem
                    key={interest.id}
                    interest={interest}
                    locale={locale}
                    savingOfferId={favourites.savingOfferId}
                    onRemove={offerId => dispatch(removeInterestForOffer(offerId))}
                  />
                ))}
              </ul>
            )}
          </section>
        </>
      )}
    </div>
  );
};

export default FavouritesPage;
