import React, { Suspense, useCallback, useEffect, useRef, useState } from 'react';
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

import { fetchNearby } from '../../browse/api/browse-api';
import type { Coordinates, OfferSummary } from '../../browse/api/types';
import IntentPanel from '../../browse/components/IntentPanel';
import { LazyOfferMap } from '../../browse/components/OfferMapLoader';
import OfferViewToggle from '../../browse/components/OfferViewToggle';
import ResultCard from '../../browse/components/ResultCard';
import { categoriesForChips, type IntentChip } from '../../browse/intent';
import {
  clampRadiusKm,
  DEFAULT_RADIUS_KM,
  getLocalStorage,
  MAX_RADIUS_KM,
  MIN_RADIUS_KM,
  RADIUS_STEP_KM,
  radiusKmToMetres,
  writeLastView,
  type OfferView,
} from '../../browse/location';

import '../home.scss';

// Register the microfrontend translations before the user landing is rendered by the host application.
await registerTranslations();

const PREVIEW_LIMIT = 6;

const GEOLOCATION_OPTIONS: PositionOptions = {
  timeout: 10000,
  maximumAge: 300000,
};

type LocationStatus = 'locating' | 'ready' | 'denied';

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

  // The landing always opens on the map; a previously persisted view only applies elsewhere.
  const [view, setView] = useState<OfferView>('map');
  const [coords, setCoords] = useState<Coordinates | null>(null);
  const [locationStatus, setLocationStatus] = useState<LocationStatus>('locating');
  const [radiusKm, setRadiusKm] = useState<number>(DEFAULT_RADIUS_KM);
  const [intentOpen, setIntentOpen] = useState(false);
  const [selectedChips, setSelectedChips] = useState<IntentChip[]>([]);
  const [queryText, setQueryText] = useState('');
  const [nearbyOffers, setNearbyOffers] = useState<OfferSummary[]>([]);
  const [onlineOffers, setOnlineOffers] = useState<OfferSummary[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(false);
  const [reloadKey, setReloadKey] = useState(0);

  const mountedRef = useRef(false);
  const geolocationGenerationRef = useRef(0);

  const requestLocation = useCallback(() => {
    const generation = geolocationGenerationRef.current + 1;
    geolocationGenerationRef.current = generation;
    setLocationStatus('locating');
    if (typeof navigator === 'undefined' || !navigator.geolocation || typeof navigator.geolocation.getCurrentPosition !== 'function') {
      setCoords(null);
      setNearbyOffers([]);
      setOnlineOffers([]);
      setLocationStatus('denied');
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
          setCoords(null);
          setNearbyOffers([]);
          setOnlineOffers([]);
          setLocationStatus('denied');
        },
        GEOLOCATION_OPTIONS,
      );
    } catch {
      if (mountedRef.current && geolocationGenerationRef.current === generation) {
        setCoords(null);
        setNearbyOffers([]);
        setOnlineOffers([]);
        setLocationStatus('denied');
      }
    }
  }, []);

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
    fetchNearby({
      lat: coords.lat,
      lon: coords.lon,
      radius: radiusKmToMetres(radiusKm),
      limit: PREVIEW_LIMIT,
      categories: categoriesForChips(selectedChips),
      q: queryText.trim() || undefined,
    })
      .then(res => {
        if (active) {
          setNearbyOffers(res.nearby);
          setOnlineOffers(res.online);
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

  const handleViewChange = useCallback((next: OfferView) => {
    setView(next);
    writeLastView(getLocalStorage(), next);
  }, []);

  const handleRadiusChange = useCallback((event: React.ChangeEvent<HTMLInputElement>) => {
    setRadiusKm(clampRadiusKm(Number(event.target.value)));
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
  const locationKnown = locationStatus === 'ready' && coords != null;
  const radiusMetres = radiusKmToMetres(radiusKm);
  const radiusProgress = ((radiusKm - MIN_RADIUS_KM) / (MAX_RADIUS_KM - MIN_RADIUS_KM)) * 100;
  const emptyBanner = (
    <div className="mfg-user-home__empty-banner" data-cy="landing-offers-empty" role="status">
      <FontAwesomeIcon icon={faCircleInfo} className="mfg-user-home__empty-icon" aria-hidden="true" />
      <p className="mfg-user-home__empty-copy">
        <span className="mfg-user-home__empty-title">{translate('mfgBrowse.results.noOffersNearby')}</span>{' '}
        <span className="mfg-user-home__empty-hint" data-cy="landing-widen-hint">
          {translate('mfgBrowse.results.widenRadiusHint')}
        </span>
      </p>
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
            {locationKnown ? <OfferViewToggle view={view} onChange={handleViewChange} /> : null}
            <Link to="browse" className="mfg-user-home__link" data-cy="landing-browse-all">
              {translate('home.user.browseAll')}
              <FontAwesomeIcon icon={faArrowRight} aria-hidden="true" />
            </Link>
          </div>
        </div>

        {locationStatus === 'locating' ? (
          <p className="mfg-user-home__state" data-cy="landing-location-loading" role="status">
            {translate('mfgBrowse.results.loading')}
          </p>
        ) : !locationKnown || coords == null ? (
          <div className="mfg-user-home__location-needed" data-cy="landing-location-needed" role="status">
            <p className="mfg-user-home__location-title">{translate('mfgBrowse.location.geolocationNeeded')}</p>
            <p className="mfg-user-home__state">{translate('mfgBrowse.location.geolocationHint')}</p>
            <Button type="button" size="sm" variant="outline-primary" data-cy="landing-location-retry" onClick={requestLocation}>
              {translate('mfgBrowse.location.retry')}
            </Button>
          </div>
        ) : (
          <div className="mfg-user-home__explore" data-cy="landing-explore">
            <div className="mfg-user-home__radius" data-cy="landing-radius-control">
              <div className="mfg-user-home__radius-head">
                <label className="mfg-user-home__radius-label" htmlFor="mfg-user-home-radius">
                  {translate('mfgBrowse.radius.label')}
                </label>
                <span className="mfg-user-home__radius-value" data-cy="radius-value">
                  {translate('mfgBrowse.radius.value', { km: radiusKm })}
                </span>
              </div>
              <input
                id="mfg-user-home-radius"
                type="range"
                className="form-range mfg-user-home__radius-slider"
                min={MIN_RADIUS_KM}
                max={MAX_RADIUS_KM}
                step={RADIUS_STEP_KM}
                value={radiusKm}
                data-cy="radius-slider"
                aria-valuetext={translate('mfgBrowse.radius.value', { km: radiusKm }) as string}
                style={{ '--mfg-radius-progress': `${radiusProgress}%` } as React.CSSProperties}
                onChange={handleRadiusChange}
              />
              <div className="mfg-user-home__radius-scale">
                <span>{translate('mfgBrowse.radius.value', { km: MIN_RADIUS_KM })}</span>
                <span>{translate('mfgBrowse.radius.value', { km: MAX_RADIUS_KM })}</span>
              </div>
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
                {view === 'map' ? (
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
                ) : nearbyOffers.length > 0 ? (
                  <div className="mfg-user-home__offers-grid" data-cy="landing-offers">
                    {nearbyOffers.map(offer => (
                      <ResultCard key={offer.id} offer={offer} locale={locale} onOpen={handleOpenOffer} />
                    ))}
                  </div>
                ) : (
                  emptyBanner
                )}
                {onlineOffers.length > 0 ? (
                  <div className="mfg-user-home__offers-online" data-cy="landing-offers-online">
                    <h3 className="mfg-user-home__offers-online-heading">{translate('mfgBrowse.results.online')}</h3>
                    <div className="mfg-user-home__offers-grid">
                      {onlineOffers.map(offer => (
                        <ResultCard key={offer.id} offer={offer} locale={locale} onOpen={handleOpenOffer} />
                      ))}
                    </div>
                  </div>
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
