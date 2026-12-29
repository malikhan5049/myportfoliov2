import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Button } from 'react-bootstrap';
import { translate } from 'react-jhipster';
import { useNavigate } from 'react-router';

import { useAppDispatch, useAppSelector } from 'app/config/store';

import type { OfferSummary } from '../api/types';
import type { IntentChip } from '../intent';
import { clearIntent, loadNearby, setGeolocationCoords, setIntentChips, setQueryText } from '../store/browse-slice';
import IntentPanel from './IntentPanel';
import ResultCard from './ResultCard';

const GEOLOCATION_OPTIONS: PositionOptions = {
  timeout: 5000,
  maximumAge: 300000,
};

export const BrowseResults = () => {
  const dispatch = useAppDispatch();
  const navigate = useNavigate();

  const locationSource = useAppSelector(state => state.browse.locationSource);
  const selectedChips = useAppSelector(state => state.browse.selectedChips);
  const queryText = useAppSelector(state => state.browse.queryText);
  const nearby = useAppSelector(state => state.browse.nearby);
  const online = useAppSelector(state => state.browse.online);
  const loading = useAppSelector(state => state.browse.loading);
  const error = useAppSelector(state => state.browse.error);
  const locale = useAppSelector(state => state.locale?.currentLocale || 'en');

  const [intentOpen, setIntentOpen] = useState(false);
  const mountedRef = useRef(false);
  const geolocationGenerationRef = useRef(0);

  const requestGeolocation = useCallback(() => {
    if (typeof navigator === 'undefined' || !navigator.geolocation) {
      return;
    }
    const generation = geolocationGenerationRef.current + 1;
    geolocationGenerationRef.current = generation;
    try {
      navigator.geolocation.getCurrentPosition(
        position => {
          if (!mountedRef.current || geolocationGenerationRef.current !== generation) {
            return;
          }
          const { latitude, longitude } = position.coords;
          dispatch(setGeolocationCoords({ lat: latitude, lon: longitude }));
          dispatch(loadNearby({ lat: latitude, lon: longitude }));
        },
        () => {
          // Denied or unavailable: keep the default or fallback location.
        },
        GEOLOCATION_OPTIONS,
      );
    } catch {
      // Geolocation is optional; results remain usable with the default centre.
    }
  }, [dispatch]);

  useEffect(() => {
    if (mountedRef.current) {
      return;
    }
    mountedRef.current = true;

    dispatch(loadNearby());
    requestGeolocation();

    return () => {
      mountedRef.current = false;
      geolocationGenerationRef.current += 1;
    };
  }, []);

  const locationLabel =
    locationSource === 'default' ? (translate('mfgBrowse.location.fallback') as string) : (translate('mfgBrowse.title') as string);

  const handleToggleChip = (chip: IntentChip) => {
    const next = selectedChips.includes(chip) ? selectedChips.filter(item => item !== chip) : [...selectedChips, chip];
    dispatch(setIntentChips(next));
    dispatch(loadNearby());
  };

  const handleApplyText = (text: string) => {
    dispatch(setQueryText(text));
    dispatch(loadNearby());
  };

  const handleClear = () => {
    dispatch(clearIntent());
    dispatch(loadNearby());
  };

  const handleOpen = (id: number) => {
    navigate(`offers/${id}`);
  };

  const nearbyOffers = useMemo<OfferSummary[]>(() => nearby, [nearby]);
  const onlineOffers = useMemo<OfferSummary[]>(() => online, [online]);

  const showEmpty = !loading && !error && nearbyOffers.length === 0 && onlineOffers.length === 0;

  return (
    <div className="browse-results" data-testid="browse-results" data-cy="browse-results">
      <header className="browse-results__header d-flex flex-wrap justify-content-between align-items-start gap-3 mb-3">
        <div>
          <h1 className="mb-1">{translate('mfgBrowse.title')}</h1>
          <p className="text-body-secondary mb-0" data-cy="location-label">
            {locationLabel}
          </p>
        </div>
      </header>

      <div className="browse-results__toolbar mb-3 d-flex flex-wrap align-items-center gap-2">
        <Button
          type="button"
          variant={intentOpen ? 'primary' : 'outline-secondary'}
          aria-expanded={intentOpen}
          aria-controls="browse-intent-panel"
          onClick={() => setIntentOpen(open => !open)}
          data-cy="intent-button"
        >
          {translate('mfgBrowse.whatDoYouWant')}
        </Button>
      </div>

      <IntentPanel
        open={intentOpen}
        selectedChips={selectedChips}
        queryText={queryText}
        onToggleChip={handleToggleChip}
        onApplyText={handleApplyText}
        onClear={handleClear}
        onClose={() => setIntentOpen(false)}
      />

      {loading ? (
        <div className="browse-results__loading text-body-secondary mb-3" role="status" data-cy="browse-loading">
          {translate('mfgBrowse.results.loading')}
        </div>
      ) : null}

      {error ? (
        <div
          className="browse-results__error alert alert-danger d-flex flex-wrap align-items-center gap-3"
          role="alert"
          data-cy="browse-error"
        >
          <span>{translate('mfgBrowse.results.error')}</span>
          <Button type="button" size="sm" variant="outline-danger" onClick={() => dispatch(loadNearby())} data-cy="results-retry">
            {translate('mfgBrowse.results.retry')}
          </Button>
        </div>
      ) : null}

      {showEmpty ? (
        <div className="browse-results__empty text-body-secondary" data-cy="results-empty">
          {translate('mfgBrowse.results.empty')}
        </div>
      ) : null}

      {nearbyOffers.length > 0 ? (
        <section
          className="browse-results__section mb-4"
          data-cy="results-nearby"
          aria-label={translate('mfgBrowse.results.nearby') as string}
        >
          <h2 className="h5 mb-3">{translate('mfgBrowse.results.nearby')}</h2>
          <div className="row g-3">
            {nearbyOffers.map(offer => (
              <div className="col-12 col-md-6 col-xl-4" key={offer.id}>
                <ResultCard offer={offer} locale={locale} onOpen={handleOpen} />
              </div>
            ))}
          </div>
        </section>
      ) : null}

      {onlineOffers.length > 0 ? (
        <section
          className="browse-results__section mb-4"
          data-cy="results-online"
          aria-label={translate('mfgBrowse.results.online') as string}
        >
          <h2 className="h5 mb-3">{translate('mfgBrowse.results.online')}</h2>
          <div className="row g-3">
            {onlineOffers.map(offer => (
              <div className="col-12 col-md-6 col-xl-4" key={offer.id}>
                <ResultCard offer={offer} locale={locale} onOpen={handleOpen} />
              </div>
            ))}
          </div>
        </section>
      ) : null}
    </div>
  );
};

export default BrowseResults;
