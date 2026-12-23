import React, { Suspense, useCallback, useEffect, useState } from 'react';
import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';
import {
  faArrowRight,
  faCalendarDays,
  faCreditCard,
  faLocationDot,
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
import type { CityKey, OfferSummary } from '../../browse/api/types';
import { cityLabelKey } from '../../browse/cities';
import IntentPanel from '../../browse/components/IntentPanel';
import LocationPicker from '../../browse/components/LocationPicker';
import { LazyOfferMap } from '../../browse/components/OfferMapLoader';
import OfferViewToggle from '../../browse/components/OfferViewToggle';
import ResultCard from '../../browse/components/ResultCard';
import { categoriesForChips, type IntentChip } from '../../browse/intent';
import {
  CITY_CENTRES,
  DEFAULT_RADIUS_M,
  getLocalStorage,
  readLastCity,
  readLastView,
  writeLastCity,
  writeLastView,
  type OfferView,
} from '../../browse/location';

import '../home.scss';

// Register the microfrontend translations before the user landing is rendered by the host application.
await registerTranslations();

const PREVIEW_LIMIT = 6;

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

  const [city, setCity] = useState<CityKey>(() => readLastCity(getLocalStorage()));
  const [view, setView] = useState<OfferView>(() => readLastView(getLocalStorage()));
  const [intentOpen, setIntentOpen] = useState(false);
  const [selectedChips, setSelectedChips] = useState<IntentChip[]>([]);
  const [queryText, setQueryText] = useState('');
  const [nearbyOffers, setNearbyOffers] = useState<OfferSummary[]>([]);
  const [onlineOffers, setOnlineOffers] = useState<OfferSummary[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(false);
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    let active = true;
    const centre = CITY_CENTRES[city];
    setLoading(true);
    setError(false);
    fetchNearby({
      lat: centre.lat,
      lon: centre.lon,
      radius: DEFAULT_RADIUS_M,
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
  }, [city, selectedChips, queryText, reloadKey]);

  const handleCity = useCallback((next: CityKey) => {
    setCity(next);
    writeLastCity(getLocalStorage(), next);
  }, []);

  const handleViewChange = useCallback((next: OfferView) => {
    setView(next);
    writeLastView(getLocalStorage(), next);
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
  const cityLabel = translate(cityLabelKey(city)) as string;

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
        <LocationPicker city={city} onSelectCity={handleCity} onUseMyLocation={() => navigate('browse')} />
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
            {nearbyOffers.length > 0 ? <OfferViewToggle view={view} onChange={handleViewChange} /> : null}
            <Link to="browse" className="mfg-user-home__link" data-cy="landing-browse-all">
              {translate('home.user.browseAll')}
              <FontAwesomeIcon icon={faArrowRight} aria-hidden="true" />
            </Link>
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
        ) : nearbyOffers.length === 0 && onlineOffers.length === 0 ? (
          <p className="mfg-user-home__state" data-cy="landing-offers-empty">
            {translate('mfgBrowse.results.empty')}
          </p>
        ) : (
          <>
            {nearbyOffers.length > 0 ? (
              view === 'map' ? (
                <div className="mfg-user-home__offers-map" data-cy="landing-map">
                  <Suspense
                    fallback={
                      <p className="mfg-user-home__state" data-cy="landing-map-loading">
                        {translate('mfgBrowse.map.loading')}
                      </p>
                    }
                  >
                    <LazyOfferMap offers={nearbyOffers} centre={CITY_CENTRES[city]} locale={locale} onOpen={handleOpenOffer} />
                  </Suspense>
                </div>
              ) : (
                <div className="mfg-user-home__offers-grid" data-cy="landing-offers">
                  {nearbyOffers.map(offer => (
                    <ResultCard key={offer.id} offer={offer} locale={locale} onOpen={handleOpenOffer} />
                  ))}
                </div>
              )
            ) : (
              <p className="mfg-user-home__state" data-cy="landing-nearby-empty">
                {translate('mfgBrowse.results.nearbyEmpty')}
              </p>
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
                    <span className="mfg-user-home__soon">{translate('home.user.comingSoon')}</span>
                  </div>
                  <p className="mfg-user-home__spine-empty">{translate(tile.emptyKey)}</p>
                  <p className="mfg-user-home__spine-why">{translate(tile.whyKey)}</p>
                </div>
              </article>
            );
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

      <footer className="mfg-user-home__note" data-cy="landing-city-note">
        <FontAwesomeIcon icon={faLocationDot} aria-hidden="true" />
        <span>{translate('home.user.cityNote', { city: cityLabel })}</span>
      </footer>
    </div>
  );
};

export default UserHome;
