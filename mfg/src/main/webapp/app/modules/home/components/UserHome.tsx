import React, { Suspense, useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';
import {
  faArrowRight,
  faCalendarDays,
  faCircleInfo,
  faCreditCard,
  faPiggyBank,
  faStar,
  type IconDefinition,
} from '@fortawesome/free-solid-svg-icons';
import { Button } from 'react-bootstrap';
import { translate } from 'react-jhipster';
import { Link, useNavigate } from 'react-router';

import { useAppSelector } from 'app/config/store';
import { registerTranslations } from 'app/shared/reducers/locale';

import { fetchNearby, fetchSearchIntent } from '../../browse/api/browse-api';
import type { Coordinates, NearbySearchResponse, OfferSummary } from '../../browse/api/types';
import IntentPanel from '../../browse/components/IntentPanel';
import LocationFallbackNotice from '../../browse/components/LocationFallbackNotice';
import { LazyOfferMap } from '../../browse/components/OfferMapLoader';
import RadiusSlider from '../../browse/components/RadiusSlider';
import ResultCard from '../../browse/components/ResultCard';
import { categoriesForChips, type IntentChip } from '../../browse/intent';
import { CITY_CENTRES, DEFAULT_CITY, DEFAULT_RADIUS_KM, MAX_RADIUS_KM, radiusKmToMetres } from '../../browse/location';

import '../home.scss';

// Register the microfrontend translations before the user landing is rendered by the host application.
await registerTranslations();

const PREVIEW_LIMIT = 6;

const GEOLOCATION_OPTIONS: PositionOptions = {
  timeout: 10000,
  maximumAge: 300000,
};

type LocationStatus = 'locating' | 'ready' | 'fallback';

interface SpineTile {
  id: string;
  icon: IconDefinition;
  titleKey: string;
  emptyKey: string;
  whyKey: string;
}

const SPINE_TILES: SpineTile[] = [
  {
    id: 'cards',
    icon: faCreditCard,
    titleKey: 'home.user.cards.title',
    emptyKey: 'home.user.cards.empty',
    whyKey: 'home.user.cards.why',
  },
  {
    id: 'plan',
    icon: faCalendarDays,
    titleKey: 'home.user.plan.title',
    emptyKey: 'home.user.plan.empty',
    whyKey: 'home.user.plan.why',
  },
  {
    id: 'calendar',
    icon: faCalendarDays,
    titleKey: 'home.user.calendar.title',
    emptyKey: 'home.user.calendar.empty',
    whyKey: 'home.user.calendar.why',
  },
  {
    id: 'savings',
    icon: faPiggyBank,
    titleKey: 'home.user.savings.title',
    emptyKey: 'home.user.savings.empty',
    whyKey: 'home.user.savings.why',
  },
];

export const UserHome = () => {
  const navigate = useNavigate();
  const account = useAppSelector(state => state.authentication?.account);
  const locale = useAppSelector(state => state.locale?.currentLocale || 'en');

  const [coords, setCoords] = useState<Coordinates | null>(null);
  const [locationStatus, setLocationStatus] = useState<LocationStatus>('locating');
  const [radiusKm, setRadiusKm] = useState<number>(DEFAULT_RADIUS_KM);
  const [intentOpen, setIntentOpen] = useState(false);
  const [selectedChips, setSelectedChips] = useState<IntentChip[]>([]);
  const [queryText, setQueryText] = useState('');
  const [nearbyOffers, setNearbyOffers] = useState<OfferSummary[]>([]);
  const [onlineOffers, setOnlineOffers] = useState<OfferSummary[]>([]);
  const [unmatchedOffers, setUnmatchedOffers] = useState<OfferSummary[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(false);
  const [reloadKey, setReloadKey] = useState(0);

  const mountedRef = useRef(false);
  const geolocationGenerationRef = useRef(0);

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
    const trimmedQuery = queryText.trim();
    const queryRadius = radiusKmToMetres(radiusKm);
    const request: Promise<NearbySearchResponse> = trimmedQuery
      ? fetchSearchIntent({
          q: trimmedQuery,
          lat: coords.lat,
          lon: coords.lon,
          radius: queryRadius,
          limit: PREVIEW_LIMIT,
        }).then(res => res.results)
      : fetchNearby({
          lat: coords.lat,
          lon: coords.lon,
          radius: queryRadius,
          limit: PREVIEW_LIMIT,
          category: categoriesForChips(selectedChips),
        });
    request
      .then(res => {
        if (active) {
          setNearbyOffers(res.nearby ?? []);
          setOnlineOffers(res.online ?? []);
          setUnmatchedOffers(res.unmatched ?? []);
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
  }, [coords, radiusKm, selectedChips, queryText, reloadKey]);

  const handleRadiusChange = useCallback((km: number) => {
    setRadiusKm(km);
  }, []);

  const handleToggleChip = useCallback((chip: IntentChip) => {
    setSelectedChips(current => (current.includes(chip) ? current.filter(item => item !== chip) : [...current, chip]));
  }, []);

  const handleClear = useCallback(() => {
    setSelectedChips([]);
    setQueryText('');
  }, []);

  const handleOpenOffer = useCallback(
    (id: number) => {
      navigate(`browse/offers/${id}`);
    },
    [navigate],
  );

  const displayName = account?.firstName || account?.login || '';
  const greeting = displayName
    ? (translate('home.user.greeting', { name: displayName }) as string)
    : (translate('home.user.greetingPlain') as string);
  const radiusMetres = radiusKmToMetres(radiusKm);
  const showFallbackNotice = locationStatus === 'fallback';
  const moreOffers = useMemo(() => [...onlineOffers, ...unmatchedOffers], [onlineOffers, unmatchedOffers]);
  const emptyBanner = (
    <div className="mfg-user-home__empty-banner" data-cy="landing-offers-empty" role="status">
      <FontAwesomeIcon icon={faCircleInfo} className="mfg-user-home__empty-icon" aria-hidden="true" />
      <div className="mfg-user-home__empty-copy">
        <p className="mfg-user-home__empty-title mb-1">{translate('mfgHome.noMatchedTitle')}</p>
        <p className="mfg-user-home__empty-hint mb-1">{translate('mfgHome.noMatchedHint')}</p>
        <p className="mfg-user-home__empty-hint mb-0" data-cy="landing-widen-hint">
          {translate('mfgBrowse.results.widenRadiusHint')}
        </p>
      </div>
    </div>
  );

  return (
    <div className="mfg-home mfg-user-home" data-testid="user-home">
      <header className="mfg-home__hero mfg-user-home__hero">
        <div className="mfg-home__hero-copy">
          <span className="mfg-home__badge">
            <span className="mfg-home__badge-dot" aria-hidden="true" />
            {translate('home.user.eyebrow')}
          </span>
          <h1 className="mfg-home__title">{greeting}</h1>
          <p className="mfg-home__subtitle">{translate('home.user.subtitle')}</p>
        </div>
      </header>

      <div className="mfg-user-home__intent">
        <div className="mfg-user-home__intent-row">
          <Button
            type="button"
            className="mfg-user-home__intent-btn"
            data-cy="landing-intent-button"
            aria-expanded={intentOpen}
            aria-controls="browse-intent-panel"
            onClick={() => setIntentOpen(open => !open)}
          >
            <FontAwesomeIcon icon={faStar} aria-hidden="true" />
            {translate('home.user.whatDoYouWant')}
          </Button>

          <span className="mfg-user-home__intent-hint">{translate('home.user.intentHint')}</span>
        </div>
        <IntentPanel
          open={intentOpen}
          selectedChips={selectedChips}
          queryText={queryText}
          onToggleChip={handleToggleChip}
          onApplyText={setQueryText}
          onClear={handleClear}
          onClose={() => setIntentOpen(false)}
        />
      </div>

      <section className="mfg-user-home__offers" aria-labelledby="mfg-user-nearby-heading">
        <div className="mfg-user-home__section-head">
          <h2 id="mfg-user-nearby-heading">{translate('home.user.nearbyOffers')}</h2>
          <div className="d-flex flex-wrap align-items-center gap-2">
            <Link to="browse" className="mfg-user-home__link" data-cy="landing-browse-all">
              {translate('home.user.browseAll')}
              <FontAwesomeIcon icon={faArrowRight} aria-hidden="true" />
            </Link>
          </div>
        </div>

        {!coords ? (
          <p className="mfg-user-home__state" data-cy="landing-location-loading" role="status">
            {translate('mfgBrowse.results.loading')}
          </p>
        ) : (
          <div className="mfg-user-home__explore" data-cy="landing-explore">
            {showFallbackNotice ? <LocationFallbackNotice onRetry={requestLocation} /> : null}
            <div data-cy="landing-radius-control">
              <RadiusSlider id="mfg-user-home-radius" valueKm={radiusKm} minKm={1} maxKm={MAX_RADIUS_KM} onChange={handleRadiusChange} />
            </div>

            {loading ? (
              <p className="mfg-user-home__state" data-cy="landing-offers-loading">
                {translate('mfgBrowse.results.loading')}
              </p>
            ) : error ? (
              <div className="alert alert-danger mfg-user-home__alert" role="alert">
                <span>{translate('mfgBrowse.results.error')}</span>
                <Button
                  type="button"
                  size="sm"
                  variant="outline-danger"
                  data-cy="landing-offers-retry"
                  onClick={() => setReloadKey(key => key + 1)}
                >
                  {translate('mfgBrowse.results.retry')}
                </Button>
              </div>
            ) : (
              <>
                <div className="mfg-user-home__offers-map" data-cy="landing-map">
                  <Suspense
                    fallback={
                      <p className="mfg-user-home__state" data-cy="landing-map-loading">
                        {translate('mfgBrowse.map.loading')}
                      </p>
                    }
                  >
                    <LazyOfferMap
                      offers={nearbyOffers}
                      centre={coords}
                      locale={locale}
                      onOpen={handleOpenOffer}
                      radiusMetres={radiusMetres}
                    />
                  </Suspense>
                  {nearbyOffers.length === 0 ? emptyBanner : null}
                </div>

                {nearbyOffers.length > 0 ? (
                  <section className="mfg-user-home__matched" data-cy="landing-matched-offers" aria-labelledby="mfg-user-matched-heading">
                    <h3 id="mfg-user-matched-heading" className="mfg-user-home__subsection-heading">
                      {translate('mfgHome.matchedOffers')}
                    </h3>
                    <div className="mfg-user-home__offers-grid">
                      {nearbyOffers.map(offer => (
                        <ResultCard key={offer.id} offer={offer} locale={locale} onOpen={handleOpenOffer} />
                      ))}
                    </div>
                  </section>
                ) : null}

                {moreOffers.length > 0 ? (
                  <section className="mfg-user-home__more" data-cy="landing-more-offers" aria-labelledby="mfg-user-more-heading">
                    <h3 id="mfg-user-more-heading" className="mfg-user-home__subsection-heading">
                      {translate('mfgHome.moreOffers')}
                    </h3>
                    <p className="small text-body-secondary" data-cy="landing-offline-hint">
                      {translate('mfgHome.offlineHint')}
                    </p>
                    <div className="mfg-user-home__offers-grid">
                      {moreOffers.map(offer => (
                        <ResultCard key={`more-${offer.id}`} offer={offer} locale={locale} onOpen={handleOpenOffer} />
                      ))}
                    </div>
                  </section>
                ) : null}
              </>
            )}
          </div>
        )}
      </section>

      <section className="mfg-user-home__spine" aria-labelledby="mfg-user-finance-heading">
        <div className="mfg-user-home__section-head">
          <h2 id="mfg-user-finance-heading">{translate('home.user.financeTitle')}</h2>
        </div>
        <div className="mfg-user-home__spine-grid">
          {SPINE_TILES.map(tile => {
            const card = (
              <article className="mfg-user-home__spine-card" data-cy={`spine-${tile.id}`}>
                <span className="mfg-user-home__spine-icon" aria-hidden="true">
                  <FontAwesomeIcon icon={tile.icon} aria-hidden="true" />
                </span>
                <div className="mfg-user-home__spine-body">
                  <div className="mfg-user-home__spine-top">
                    <h3>{translate(tile.titleKey)}</h3>
                    {tile.id !== 'calendar' ? <span className="mfg-user-home__soon">{translate('home.user.comingSoon')}</span> : null}
                  </div>
                  <p className="mfg-user-home__spine-empty">{translate(tile.emptyKey)}</p>
                  <p className="mfg-user-home__spine-why">{translate(tile.whyKey)}</p>
                </div>
              </article>
            );
            if (tile.id === 'calendar') {
              return (
                <Link key={tile.id} to="calendar" className="mfg-user-home__spine-link" data-cy="spine-calendar-link">
                  {card}
                </Link>
              );
            }
            return tile.id === 'savings' ? (
              <Link key={tile.id} to="plan" className="mfg-user-home__spine-link" data-cy="spine-savings-link">
                {card}
              </Link>
            ) : (
              <React.Fragment key={tile.id}>{card}</React.Fragment>
            );
          })}
        </div>
      </section>
    </div>
  );
};

export default UserHome;
