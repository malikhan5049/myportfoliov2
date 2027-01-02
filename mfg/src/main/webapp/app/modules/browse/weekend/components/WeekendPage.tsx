import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Button } from 'react-bootstrap';
import { translate } from 'react-jhipster';
import { Link } from 'react-router';
import { useAppSelector } from 'app/config/store';

import LocationFallbackNotice from '../../components/LocationFallbackNotice';
import RadiusSlider from '../../components/RadiusSlider';
import { displayLocalized, formatVerifiedAge, formatWindow, type TranslateFn } from '../../display-text';
import { CITY_CENTRES, DEFAULT_CITY, MAX_RADIUS_KM } from '../../location';
import {
  fetchWeekendPlans,
  KIDS_AGE_BANDS,
  WEEKEND_CATEGORIES,
  type KidsAgeBand,
  type WeekendCategory,
  type WeekendPlan,
  type WeekendPlansResponse,
  type WeekendPlanStop,
} from '../api/weekend-api';
import {
  buildPlanShareText,
  computeWeekendWindow,
  formatDistance,
  formatMoney,
  kidsAgeBandLabelKey,
  orderedStops,
  stopStackingKey,
  WEEKEND_WINDOW_PRESETS,
  weekendCategoryLabelKey,
  type WeekendWindowPreset,
} from '../weekend-format';
import { readWeekendProfile, writeWeekendProfile, type WeekendProfile } from '../weekend-profile';

import '../weekend.scss';

const GEOLOCATION_OPTIONS: PositionOptions = {
  timeout: 10000,
  maximumAge: 300000,
};

type LocationStatus = 'locating' | 'ready' | 'fallback';
type ShareStatus = 'shared' | 'copied' | 'error';

const t: TranslateFn = (key, params) => translate(key, params) as string;

const windowPresetLabelKey = (preset: WeekendWindowPreset): string => `mfgWeekend.form.window-${preset}`;

const shareStatusKey = (status: ShareStatus): string => `mfgWeekend.plan.${status}`;

export const WeekendPage = () => {
  const locale = useAppSelector(state => state.locale?.currentLocale || 'en');

  const [profile, setProfile] = useState<WeekendProfile>(() => readWeekendProfile());
  const [windowPreset, setWindowPreset] = useState<WeekendWindowPreset>('default');
  const [coords, setCoords] = useState<{ lat: number; lon: number } | null>(null);
  const [locationStatus, setLocationStatus] = useState<LocationStatus>('locating');
  const [response, setResponse] = useState<WeekendPlansResponse | null>(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(false);
  const [reloadKey, setReloadKey] = useState(0);
  const [shareStatus, setShareStatus] = useState<Record<number, ShareStatus>>({});

  const mountedRef = useRef(false);
  const geolocationGenerationRef = useRef(0);

  useEffect(() => {
    writeWeekendProfile(undefined, profile);
  }, [profile]);

  const fallbackToDefaultLocation = useCallback(() => {
    if (!mountedRef.current) {
      return;
    }
    setCoords({ ...CITY_CENTRES[DEFAULT_CITY] });
    setLocationStatus('fallback');
  }, []);

  const requestLocation = useCallback(() => {
    const generation = geolocationGenerationRef.current + 1;
    geolocationGenerationRef.current = generation;
    if (typeof navigator === 'undefined' || !navigator.geolocation || typeof navigator.geolocation.getCurrentPosition !== 'function') {
      fallbackToDefaultLocation();
      return;
    }
    try {
      navigator.geolocation.getCurrentPosition(
        position => {
          if (!mountedRef.current || geolocationGenerationRef.current !== generation) {
            return;
          }
          const { latitude, longitude } = position.coords;
          setCoords({ lat: latitude, lon: longitude });
          setLocationStatus('ready');
        },
        () => {
          if (!mountedRef.current || geolocationGenerationRef.current !== generation) {
            return;
          }
          fallbackToDefaultLocation();
        },
        GEOLOCATION_OPTIONS,
      );
    } catch {
      if (mountedRef.current && geolocationGenerationRef.current === generation) {
        fallbackToDefaultLocation();
      }
    }
  }, [fallbackToDefaultLocation]);

  useEffect(() => {
    mountedRef.current = true;
    requestLocation();
    return () => {
      mountedRef.current = false;
      geolocationGenerationRef.current += 1;
    };
  }, [requestLocation]);

  useEffect(() => {
    if (!coords) {
      return undefined;
    }
    let active = true;
    setLoading(true);
    setError(false);
    const windowRange = computeWeekendWindow(windowPreset);
    fetchWeekendPlans({
      lat: coords.lat,
      lon: coords.lon,
      radiusKm: profile.radiusKm,
      windowStart: windowRange.windowStart,
      windowEnd: windowRange.windowEnd,
      categories: profile.categories,
      budget: profile.budget ?? undefined,
      familySize: profile.familySize ?? undefined,
      kidsAgeBands: profile.kidsAgeBands,
    })
      .then(result => {
        if (active) {
          setResponse(result);
        }
      })
      .catch(() => {
        if (active) {
          setError(true);
        }
      })
      .finally(() => {
        if (active) {
          setLoading(false);
        }
      });
    return () => {
      active = false;
    };
  }, [coords, profile, windowPreset, reloadKey]);

  const plans = useMemo(() => response?.plans ?? [], [response]);
  const missingCategories = useMemo(() => response?.missingCategories ?? [], [response]);

  const updateProfile = useCallback((patch: Partial<WeekendProfile>) => {
    setProfile(current => ({ ...current, ...patch }));
  }, []);

  const handleFamilySizeChange = useCallback(
    (event: React.ChangeEvent<HTMLInputElement>) => {
      const raw = event.target.value.trim();
      const parsed = raw === '' ? null : Number(raw);
      updateProfile({ familySize: parsed !== null && Number.isFinite(parsed) && parsed > 0 ? Math.round(parsed) : null });
    },
    [updateProfile],
  );

  const handleBudgetChange = useCallback(
    (event: React.ChangeEvent<HTMLInputElement>) => {
      const raw = event.target.value.trim();
      const parsed = raw === '' ? null : Number(raw);
      updateProfile({ budget: parsed !== null && Number.isFinite(parsed) && parsed >= 0 ? parsed : null });
    },
    [updateProfile],
  );

  const handleToggleCategory = useCallback((category: WeekendCategory) => {
    setProfile(current => ({
      ...current,
      categories: current.categories.includes(category)
        ? current.categories.filter(item => item !== category)
        : [...current.categories, category],
    }));
  }, []);

  const handleToggleAgeBand = useCallback((band: KidsAgeBand) => {
    setProfile(current => ({
      ...current,
      kidsAgeBands: current.kidsAgeBands.includes(band)
        ? current.kidsAgeBands.filter(item => item !== band)
        : [...current.kidsAgeBands, band],
    }));
  }, []);

  const handleShare = useCallback(
    async (plan: WeekendPlan) => {
      const text = buildPlanShareText(plan, locale, t);
      try {
        if (typeof navigator !== 'undefined' && typeof navigator.share === 'function') {
          await navigator.share({ title: t('mfgWeekend.plan.shareTitle', { number: plan.planNumber }), text });
          setShareStatus(current => ({ ...current, [plan.planNumber]: 'shared' }));
          return;
        }
        if (typeof navigator !== 'undefined' && navigator.clipboard && typeof navigator.clipboard.writeText === 'function') {
          await navigator.clipboard.writeText(text);
          setShareStatus(current => ({ ...current, [plan.planNumber]: 'copied' }));
          return;
        }
        setShareStatus(current => ({ ...current, [plan.planNumber]: 'error' }));
      } catch {
        setShareStatus(current => ({ ...current, [plan.planNumber]: 'error' }));
      }
    },
    [locale],
  );

  const renderStop = (plan: WeekendPlan, stop: WeekendPlanStop) => {
    const title = displayLocalized(stop.titleEn, stop.titleAr, locale);
    const summary = displayLocalized(stop.summaryEn, stop.summaryAr, locale);
    const merchant = displayLocalized(stop.merchantNameEn, stop.merchantNameAr, locale);
    const eligibility = displayLocalized(stop.eligibilityTextEn, stop.eligibilityTextAr, locale);
    const fromUser = formatDistance(stop.distanceFromUserMetres, t);
    const fromPrevious = formatDistance(stop.distanceFromPreviousStopMetres, t);
    const cost = formatMoney(stop.estimatedCost, stop.currency ?? plan.currency, locale);
    const saving = formatMoney(stop.estimatedSaving, stop.currency ?? plan.currency, locale);
    const verified = stop.lastVerifiedAt ? formatVerifiedAge(stop.lastVerifiedAt, new Date(), t) : '';
    const validity =
      stop.validFrom || stop.validTo ? formatWindow({ id: stop.offerId, validFrom: stop.validFrom ?? '', validTo: stop.validTo }, t) : '';
    const stacking = stopStackingKey(stop);

    return (
      <li key={stop.offerId ?? stop.order} className="weekend-stop" data-cy={`weekend-stop-${plan.planNumber}-${stop.order}`}>
        <div className="weekend-stop__head">
          <span className="weekend-stop__category">{t(weekendCategoryLabelKey(stop.category))}</span>
          <span className="weekend-stop__order">{t('mfgWeekend.stop.order', { order: stop.order })}</span>
        </div>
        <h4 className="weekend-stop__title">
          {title.text}
          {title.englishOnlyBadge ? (
            <span className="weekend-badge weekend-badge--muted" data-cy={`weekend-stop-english-only-${plan.planNumber}-${stop.order}`}>
              {t('mfgWeekend.englishOnly')}
            </span>
          ) : null}
        </h4>
        {merchant.text ? (
          <p className="weekend-stop__merchant" data-cy={`weekend-stop-merchant-${plan.planNumber}-${stop.order}`}>
            {merchant.text}
          </p>
        ) : null}
        {summary.text ? <p className="weekend-stop__summary">{summary.text}</p> : null}
        {stop.branchAddressEn || stop.branchCity ? (
          <p className="weekend-stop__address">{[stop.branchAddressEn, stop.branchCity].filter(Boolean).join(', ')}</p>
        ) : null}
        <ul className="weekend-stop__meta">
          {fromUser ? (
            <li data-cy={`weekend-stop-distance-${plan.planNumber}-${stop.order}`}>
              {t('mfgWeekend.stop.fromYou', { distance: fromUser })}
            </li>
          ) : null}
          {fromPrevious ? (
            <li data-cy={`weekend-stop-previous-distance-${plan.planNumber}-${stop.order}`}>
              {t('mfgWeekend.stop.fromPrevious', { distance: fromPrevious })}
            </li>
          ) : null}
          {validity ? <li>{t('mfgWeekend.stop.validity', { window: validity })}</li> : null}
          {verified ? (
            <li data-cy={`weekend-stop-verified-${plan.planNumber}-${stop.order}`}>{t('mfgWeekend.stop.verified', { age: verified })}</li>
          ) : null}
        </ul>
        {stop.expiresDuringWindow ? (
          <p className="weekend-stop__expiry" data-cy={`weekend-stop-expiry-${plan.planNumber}-${stop.order}`} role="note">
            {t('mfgWeekend.stop.expiresDuringWindow')}
          </p>
        ) : null}
        <div className="weekend-stop__stacking">
          <span
            className={stop.stackable || (stop.stackedOfferKeys?.length ?? 0) > 0 ? 'weekend-badge' : 'weekend-badge weekend-badge--muted'}
            data-cy={`weekend-stop-stacking-${plan.planNumber}-${stop.order}`}
          >
            {t(stacking.key, stacking.params)}
          </span>
          {stop.stackingNote ? (
            <p className="weekend-stop__stacking-note" data-cy={`weekend-stop-stacking-note-${plan.planNumber}-${stop.order}`}>
              {stop.stackingNote}
            </p>
          ) : null}
        </div>
        {eligibility.text ? (
          <p className="weekend-stop__eligibility">{t('mfgWeekend.stop.eligibility', { text: eligibility.text })}</p>
        ) : null}
        <p className="weekend-stop__cost" data-cy={`weekend-stop-cost-${plan.planNumber}-${stop.order}`}>
          {cost ? t('mfgWeekend.stop.estimatedCost', { amount: cost }) : t('mfgWeekend.stop.costNotListed')}
        </p>
        {saving ? (
          <p className="weekend-stop__saving" data-cy={`weekend-stop-saving-${plan.planNumber}-${stop.order}`}>
            {t('mfgWeekend.stop.estimatedSaving', { amount: saving })}
          </p>
        ) : null}
        {stop.sourceUrl ? (
          <a
            className="weekend-stop__link"
            href={stop.sourceUrl}
            target="_blank"
            rel="noopener noreferrer"
            data-cy={`weekend-stop-source-${plan.planNumber}-${stop.order}`}
          >
            {t('mfgWeekend.stop.viewOffer')}
          </a>
        ) : null}
      </li>
    );
  };

  const renderPlan = (plan: WeekendPlan) => {
    const totalCost = formatMoney(plan.totalEstimatedCost, plan.currency, locale);
    const totalSaving = formatMoney(plan.totalEstimatedSaving, plan.currency, locale);
    const totalDistance = formatDistance(plan.totalDistanceMetres, t);
    const status = shareStatus[plan.planNumber];
    return (
      <article key={plan.planNumber} className="weekend-plan" data-cy={`weekend-plan-${plan.planNumber}`}>
        <header className="weekend-plan__head">
          <h3>{t('mfgWeekend.plans.planTitle', { number: plan.planNumber })}</h3>
          <Button
            type="button"
            size="sm"
            variant="outline-secondary"
            data-cy={`weekend-share-${plan.planNumber}`}
            onClick={() => handleShare(plan)}
          >
            {t('mfgWeekend.plan.share')}
          </Button>
        </header>
        {status ? (
          <p className="weekend-plan__share-status" role="status" data-cy={`weekend-share-status-${plan.planNumber}`}>
            {t(shareStatusKey(status))}
          </p>
        ) : null}
        <ol className="weekend-plan__stops">{orderedStops(plan).map(stop => renderStop(plan, stop))}</ol>
        <div className="weekend-plan__totals" data-cy={`weekend-plan-totals-${plan.planNumber}`}>
          <p>{totalCost ? t('mfgWeekend.plan.totalCost', { amount: totalCost }) : t('mfgWeekend.stop.costNotListed')}</p>
          {totalSaving ? <p>{t('mfgWeekend.plan.totalSaving', { amount: totalSaving })}</p> : null}
          {totalDistance ? <p>{t('mfgWeekend.plan.totalDistance', { distance: totalDistance })}</p> : null}
          {plan.withinBudget !== null && plan.withinBudget !== undefined ? (
            <p className="weekend-badge">{plan.withinBudget ? t('mfgWeekend.plan.withinBudget') : t('mfgWeekend.plan.overBudget')}</p>
          ) : null}
          {!plan.costComplete ? <p className="weekend-plan__note">{t('mfgWeekend.plan.costIncomplete')}</p> : null}
          {!plan.savingComplete ? <p className="weekend-plan__note">{t('mfgWeekend.plan.savingIncomplete')}</p> : null}
        </div>
      </article>
    );
  };

  return (
    <div className="weekend-page" data-testid="weekend-page">
      <header className="weekend-page__hero">
        <div>
          <Link to=".." className="weekend-page__back" data-cy="weekend-back-link">
            {t('mfgWeekend.backToBrowse')}
          </Link>
          <h1 className="weekend-page__title">{t('mfgWeekend.title')}</h1>
          <p className="weekend-page__subtitle">{t('mfgWeekend.subtitle')}</p>
        </div>
      </header>

      <form className="weekend-form" data-cy="weekend-form" onSubmit={event => event.preventDefault()}>
        <div className="weekend-form__grid">
          <div className="weekend-field">
            <label htmlFor="weekend-family-size">{t('mfgWeekend.form.familySize')}</label>
            <input
              id="weekend-family-size"
              type="number"
              min={1}
              step={1}
              className="form-control"
              placeholder={t('mfgWeekend.form.familySizePlaceholder')}
              value={profile.familySize ?? ''}
              onChange={handleFamilySizeChange}
              data-cy="weekend-family-size"
            />
          </div>
          <div className="weekend-field">
            <label htmlFor="weekend-budget">{t('mfgWeekend.form.budget')}</label>
            <input
              id="weekend-budget"
              type="number"
              min={0}
              step="0.01"
              className="form-control"
              placeholder={t('mfgWeekend.form.budgetPlaceholder')}
              value={profile.budget ?? ''}
              onChange={handleBudgetChange}
              data-cy="weekend-budget"
            />
          </div>
        </div>

        <fieldset className="weekend-fieldset" data-cy="weekend-age-bands">
          <legend>{t('mfgWeekend.form.kidsAgeBands')}</legend>
          <div className="weekend-checkboxes">
            {KIDS_AGE_BANDS.map(band => (
              <label key={band} className="weekend-checkbox">
                <input
                  type="checkbox"
                  checked={profile.kidsAgeBands.includes(band)}
                  onChange={() => handleToggleAgeBand(band)}
                  data-cy={`weekend-age-${band}`}
                />
                <span>{t(kidsAgeBandLabelKey(band))}</span>
              </label>
            ))}
          </div>
        </fieldset>

        <fieldset className="weekend-fieldset" data-cy="weekend-categories">
          <legend>{t('mfgWeekend.form.categories')}</legend>
          <div className="weekend-checkboxes">
            {WEEKEND_CATEGORIES.map(category => (
              <label key={category} className="weekend-checkbox">
                <input
                  type="checkbox"
                  checked={profile.categories.includes(category)}
                  onChange={() => handleToggleCategory(category)}
                  data-cy={`weekend-category-${category}`}
                />
                <span>{t(weekendCategoryLabelKey(category))}</span>
              </label>
            ))}
          </div>
          <p className="weekend-fieldset__hint">{t('mfgWeekend.form.categoriesHint')}</p>
        </fieldset>

        <div className="weekend-field weekend-field--radius" data-cy="weekend-radius-control">
          <RadiusSlider
            id="weekend-radius"
            valueKm={profile.radiusKm}
            minKm={1}
            maxKm={MAX_RADIUS_KM}
            onChange={km => updateProfile({ radiusKm: km })}
          />
        </div>

        <fieldset className="weekend-fieldset" data-cy="weekend-window">
          <legend>{t('mfgWeekend.form.window')}</legend>
          <div className="weekend-checkboxes">
            {WEEKEND_WINDOW_PRESETS.map(preset => (
              <label key={preset} className="weekend-checkbox">
                <input
                  type="radio"
                  name="weekend-window-preset"
                  value={preset}
                  checked={windowPreset === preset}
                  onChange={() => setWindowPreset(preset)}
                  data-cy={`weekend-window-${preset}`}
                />
                <span>{t(windowPresetLabelKey(preset))}</span>
              </label>
            ))}
          </div>
        </fieldset>
      </form>

      <section className="weekend-results" aria-labelledby="weekend-results-heading">
        <h2 id="weekend-results-heading">{t('mfgWeekend.plans.heading')}</h2>
        {locationStatus === 'fallback' ? <LocationFallbackNotice onRetry={requestLocation} /> : null}
        {!coords ? (
          <p className="weekend-state" data-cy="weekend-location-loading" role="status">
            {t('mfgWeekend.location.locating')}
          </p>
        ) : loading ? (
          <p className="weekend-state" data-cy="weekend-loading" role="status">
            {t('mfgWeekend.loading')}
          </p>
        ) : error ? (
          <div className="alert alert-danger weekend-alert" role="alert" data-cy="weekend-error">
            <span>{t('mfgWeekend.error')}</span>
            <Button type="button" size="sm" variant="outline-danger" data-cy="weekend-retry" onClick={() => setReloadKey(key => key + 1)}>
              {t('mfgWeekend.retry')}
            </Button>
          </div>
        ) : response ? (
          <>
            {missingCategories.length > 0 ? (
              <p className="alert alert-warning weekend-missing" role="status" data-cy="weekend-missing-categories">
                {t('mfgWeekend.missingCategories', {
                  categories: missingCategories.map(code => t(weekendCategoryLabelKey(code))).join('، '),
                })}
              </p>
            ) : null}
            {plans.length === 0 ? (
              <div className="weekend-state" data-cy="weekend-empty" role="status">
                <p className="mb-1">{t('mfgWeekend.empty')}</p>
                <p className="mb-0 small">{t('mfgWeekend.emptyHint')}</p>
              </div>
            ) : (
              <div className="weekend-plans">{plans.map(renderPlan)}</div>
            )}
          </>
        ) : null}
      </section>
    </div>
  );
};

export default WeekendPage;
